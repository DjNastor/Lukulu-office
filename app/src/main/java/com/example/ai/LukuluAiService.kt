package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.DecisionBatchType
import com.example.data.MatchScope
import com.example.data.ResearchCitation
import com.example.data.SemanticIndexEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "LukuluAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class QueryExpansionResult(
    val intentSummary: String,
    val expandedKeywords: List<String>
)

data class RerankedMatchOutput(
    val key: String,
    val similarityPct: Int,
    val reason: String
)

data class ResearchProgressEvent(
    val stage: String,
    val partialMarkdown: String,
    val citations: List<ResearchCitation>,
    val searchQueries: List<String>,
    val completed: Boolean = false
)

data class DecisionInputItem(
    val id: String,
    val title: String,
    val summary: String
)

data class DecisionOutputItem(
    val targetId: String,
    val score: Int,
    val verdict: String,
    val rationale: String,
    val recommendedAction: String
)

class LukuluAiService {

    private val querySchema = Schema.obj(
        properties = mapOf(
            "intentSummary" to Schema.string(description = "1-sentence interpretation of what the label user is looking for"),
            "expandedKeywords" to Schema.array(
                items = Schema.string(),
                description = "8 to 14 musical, sync, PRO, or CRM search keywords"
            )
        )
    )

    private val rerankSchema = Schema.obj(
        properties = mapOf(
            "matches" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "key" to Schema.string(description = "Exact key from the candidate list"),
                        "similarityPct" to Schema.integer(description = "Match percentage 0 to 100"),
                        "reason" to Schema.string(description = "Concise 1-sentence reason why this fits")
                    )
                )
            )
        )
    )

    private val decisionSchema = Schema.obj(
        properties = mapOf(
            "results" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "targetId" to Schema.string(description = "Exact targetId from input"),
                        "score" to Schema.integer(description = "Calibrated score 0 to 100"),
                        "verdict" to Schema.enumeration(
                            values = listOf("PASS", "REVIEW", "BLOCKED"),
                            description = "PASS >= 80, REVIEW 50..79, BLOCKED < 50"
                        ),
                        "rationale" to Schema.string(description = "Concise evidence-based reason"),
                        "recommendedAction" to Schema.string(description = "Specific next step for DJ Nastor / Lukulu HQ")
                    )
                )
            )
        )
    )

    private val labelSystemPrompt = content {
        text(
            "You are Lukulu HQ Intelligence for Lukulu Recordings / Phushi Plan Music (South Africa, DJ Nastor). " +
                "Genres include AfroTech, Afro House, Amapiano, and Gqom. Organizations include SAMRO, CAPASSO, SAMPRA, Sheer/Downtown, Symphonic, Content Connect, and Expand (Hollard, FNB, Hollywoodbets, SPAR). " +
                "Be concise, factual, and strictly ground answers in provided catalog/CRM records or live web search citations."
        )
    }

    private fun buildStructuredModel(modelName: String, level: ThinkingLevel, schema: Schema, maxTokens: Int = 4096): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = labelSystemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildResearchModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = labelSystemPrompt,
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryQueryModel by lazy { buildStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, querySchema) }
    private val fallbackQueryModel by lazy { buildStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, querySchema) }

    private val primaryRerankModel by lazy { buildStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, rerankSchema, maxTokens = 4096) }
    private val fallbackRerankModel by lazy { buildStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, rerankSchema, maxTokens = 4096) }

    private val primaryDecisionModel by lazy { buildStructuredModel("gemini-4-hydrogen", ThinkingLevel.LOW, decisionSchema, maxTokens = 8192) }
    private val fallbackDecisionModel by lazy { buildStructuredModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, decisionSchema, maxTokens = 8192) }

    private val primaryResearchModel by lazy { buildResearchModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackResearchModel by lazy { buildResearchModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    private fun buildTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = labelSystemPrompt,
            generationConfig = generationConfig {
                maxOutputTokens = 1024
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy { buildTextModel("gemini-4-hydrogen", ThinkingLevel.LOW) }
    private val fallbackTextModel by lazy { buildTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL) }

    suspend fun draftRadioPitch(
        track: String,
        outlet: String,
        recipientEmail: String,
        notes: String
    ): String {
        val prompt = """
            Draft a crisp, professional South African radio & curator pitch email body (120 words max) from DJ Nastor / Lukulu Recordings.
            Track: $track
            Station/Show: $outlet
            Recipient: $recipientEmail
            Context/Notes: ${notes.ifBlank { "AfroTech / Afro House release, clean WAV & 30s radio drop attached" }}
            Include a clear call to action for playlist spin consideration and Symphonic DSP metadata readiness. Output body text only.
        """.trimIndent()
        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString().trim()
        }
    }

    suspend fun draftSocialCopy(
        topic: String,
        platform: String,
        format: String,
        vars: String
    ): String {
        val prompt = """
            Write punchy, high-engagement $platform $format copy (under 80 words) for Lukulu Recordings (DJ Nastor, Durban/JHB).
            Topic: $topic
            Variables: $vars
            Include 1 strong hook, 1 CTA, and 4 relevant hashtags (#AfroTech #AfroHouse #LukuluRecordings). Plain text only.
        """.trimIndent()
        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString().trim()
        }
    }

    suspend fun generateOpsBrief(statsSummary: String): String {
        val prompt = """
            Analyze these live Lukulu Recordings HQ operations metrics and output:
            1. 2-sentence Operational Health Summary
            2. Top 3 Immediate Priority Moves for today
            Metrics:
            $statsSummary
        """.trimIndent()
        return runWithFallback(primaryTextModel, fallbackTextModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk -> buf.append(chunk.text.orEmpty()) }
            buf.toString().trim()
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun expandQueryAndMedia(
        query: String,
        scope: MatchScope,
        bitmap: Bitmap?
    ): QueryExpansionResult {
        val promptContent = content {
            if (bitmap != null) {
                image(bitmap)
            }
            text(
                "Scope: ${scope.label}. User search query: \"${query.ifBlank { "Analyze the attached cover artwork mood, tempo, and sync fit" }}\". " +
                    "Extract a 1-sentence intent summary and 10 high-signal keywords (genre, mood, BPM cues, PRO orgs, brand sync terms, or CRM status) to match Lukulu HQ records."
            )
        }

        val jsonText = runWithFallback(primaryQueryModel, fallbackQueryModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonText.isBlank()) error("Empty response while analyzing query")

        val obj = JSONObject(jsonText)
        val summary = obj.optString("intentSummary", query)
        val arr = obj.optJSONArray("expandedKeywords")
        val terms = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }
        return QueryExpansionResult(summary, terms)
    }

    suspend fun rerankCandidates(
        query: String,
        intentSummary: String,
        candidates: List<Pair<SemanticIndexEntity, Float>>
    ): List<RerankedMatchOutput> {
        if (candidates.isEmpty()) return emptyList()
        val candidateLines = candidates.joinToString("\n") { (item, cosine) ->
            "key=${item.key} | type=${item.entityType} | cosine=${(cosine * 100).toInt()}% | title=${item.displayTitle} | detail=${item.subtitle} | text=${item.searchableText.take(180)}"
        }
        val prompt = """
            User query: "$query"
            Interpreted intent: "$intentSummary"
            Rank and return the top 8 most relevant items from the candidates below using their exact `key`.
            Calibrate `similarityPct` (10-99) based on semantic fit, genre/mood alignment, sync brief relevance, or task/CRM urgency.

            CANDIDATES:
            $candidateLines
        """.trimIndent()

        val jsonText = runWithFallback(primaryRerankModel, fallbackRerankModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonText.isBlank()) error("Empty response while ranking matches")

        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("matches") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val key = item.optString("key")
                if (key.isNotBlank()) {
                    add(
                        RerankedMatchOutput(
                            key = key,
                            similarityPct = item.optInt("similarityPct", 70).coerceIn(1, 100),
                            reason = item.optString("reason", "Semantic & metadata match")
                        )
                    )
                }
            }
        }
    }

    fun streamDeepResearch(topic: String, category: String): Flow<ResearchProgressEvent> = flow {
        emit(
            ResearchProgressEvent(
                stage = "Planning queries & activating web grounding...",
                partialMarkdown = "",
                citations = emptyList(),
                searchQueries = emptyList(),
                completed = false
            )
        )

        val prompt = """
            Conduct autonomous, thorough web research for Lukulu Recordings (South Africa) on:
            Category: $category
            Research Brief: $topic

            Structure the output cleanly with:
            1. Executive Summary (3 crisp takeaways)
            2. Verified Facts, Rules, or Contact Leads (bulleted with specifics)
            3. Actionable Next Steps for Lukulu HQ (concrete items DJ Nastor can execute this week)
        """.trimIndent()

        val finalBuffer = StringBuilder()
        val citationMap = LinkedHashMap<String, ResearchCitation>()
        val queriesSet = LinkedHashSet<String>()

        runWithFallback(primaryResearchModel, fallbackResearchModel) { model ->
            finalBuffer.clear()
            citationMap.clear()
            queriesSet.clear()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    finalBuffer.append(delta)
                }
                val grounding = chunk.candidates.firstOrNull()?.groundingMetadata
                grounding?.webSearchQueries?.forEach { q ->
                    if (q.isNotBlank()) queriesSet.add(q)
                }
                grounding?.groundingChunks?.forEach { gc ->
                    val web = gc.web
                    if (web != null && !web.uri.isNullOrBlank()) {
                        val uri = web.uri.orEmpty()
                        citationMap[uri] = ResearchCitation(
                            title = web.title?.takeIf { it.isNotBlank() } ?: web.domain.orEmpty().ifBlank { "Web Source" },
                            uri = uri,
                            domain = web.domain.orEmpty()
                        )
                    }
                }
                if (finalBuffer.isNotEmpty() || queriesSet.isNotEmpty()) {
                    val stageLabel = when {
                        finalBuffer.isNotEmpty() && citationMap.isNotEmpty() ->
                            "Synthesizing brief (${citationMap.size} sources cited)..."
                        finalBuffer.isNotEmpty() ->
                            "Streaming research findings..."
                        else ->
                            "Scanning live web sources (${queriesSet.size} queries)..."
                    }
                    emit(
                        ResearchProgressEvent(
                            stage = stageLabel,
                            partialMarkdown = finalBuffer.toString(),
                            citations = citationMap.values.toList(),
                            searchQueries = queriesSet.toList(),
                            completed = false
                        )
                    )
                }
            }
        }

        val finalText = finalBuffer.toString()
        if (finalText.isBlank()) {
            error("Deep research returned an empty response.")
        }
        emit(
            ResearchProgressEvent(
                stage = "Completed (${citationMap.size} citations)",
                partialMarkdown = finalText,
                citations = citationMap.values.toList(),
                searchQueries = queriesSet.toList(),
                completed = true
            )
        )
    }

    suspend fun evaluateDecisionBatch(
        batchType: DecisionBatchType,
        items: List<DecisionInputItem>
    ): List<DecisionOutputItem> {
        if (items.isEmpty()) return emptyList()
        val rubric = when (batchType) {
            DecisionBatchType.RELEASE_READINESS ->
                "Grade music release readiness 0-100: +30 valid ISRC, +20 valid UPC, +20 genre & releaseDate, +15 splits totaling 100%, +15 SAMRO/CAPASSO/SAMPRA registrations present. BLOCKED < 50, REVIEW 50..79, PASS >= 80."
            DecisionBatchType.INVITE_CRM ->
                "Grade CRM follow-up priority 0-100 (higher = higher conversion value / action priority, or score 80+ for high-value active leads ready to close, 50-79 for 4-day DUE nudges needing DM, <50 for Declined/low-priority). Provide exact DM follow-up action."
            DecisionBatchType.BACKLOG_URGENCY ->
                "Score operational urgency 0-100 (higher = more urgent to execute immediately). Factor expired links (e.g., Hollard WeTransfer), revenue/royalty unlocks (Content Connect, Digital Retro mastering), and PRO deadlines. Verdict PASS=ready/low friction, REVIEW=schedule soon, BLOCKED=critical blocker."
        }
        val itemsBlock = items.joinToString("\n") { "targetId=${it.id} | title=${it.title} | details=${it.summary}" }
        val prompt = """
            Evaluate every item using this calibrated rubric:
            $rubric

            Return a JSON object with `results` covering each `targetId` below:
            $itemsBlock
        """.trimIndent()

        val jsonText = runWithFallback(primaryDecisionModel, fallbackDecisionModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        if (jsonText.isBlank()) error("Decision engine returned an empty response.")

        val obj = JSONObject(jsonText)
        val arr = obj.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("targetId")
                if (id.isNotBlank()) {
                    add(
                        DecisionOutputItem(
                            targetId = id,
                            score = item.optInt("score", 50).coerceIn(0, 100),
                            verdict = item.optString("verdict", "REVIEW"),
                            rationale = item.optString("rationale", ""),
                            recommendedAction = item.optString("recommendedAction", "Review item")
                        )
                    )
                }
            }
        }
    }
}
