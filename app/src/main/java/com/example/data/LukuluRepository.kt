package com.example.data

import android.content.Context
import com.example.ai.SemanticVectorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.UUID

class LukuluRepository(
    private val context: Context,
    private val db: LukuluDatabase
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    val tracks: Flow<List<TrackEntity>> = db.trackDao().observeAll()
    val trackCount: Flow<Int> = db.trackDao().observeCount()
    val tasks: Flow<List<TaskEntity>> = db.taskDao().observeAll()
    val openTasksPreview: Flow<List<TaskEntity>> = db.taskDao().observeOpenPreview(40)
    val openTaskCount: Flow<Int> = db.taskDao().observeOpenCount()
    val doneTaskCount: Flow<Int> = db.taskDao().observeDoneCount()
    val invites: Flow<List<InviteEntity>> = db.inviteDao().observeAll()
    val brandDeals: Flow<List<BrandDealEntity>> = db.brandDealDao().observeAll()
    val socialPosts: Flow<List<SocialPostEntity>> = db.socialPostDao().observeAll()
    val royaltyStatements: Flow<List<RoyaltyStatementEntity>> = db.royaltyStatementDao().observeAll()
    val profile: Flow<WorkspaceProfileEntity> = db.workspaceProfileDao().observeProfile()
        .map { it ?: WorkspaceProfileEntity() }
    val researchReports: Flow<List<ResearchReportEntity>> = db.researchReportDao().observeAll()
    val decisionAudits: Flow<List<DecisionAuditEntity>> = db.decisionAuditDao().observeAll()
    val radioPitches: Flow<List<RadioPitchEntity>> = db.radioPitchDao().observeAll()
    val approvals: Flow<List<ApprovalItemEntity>> = db.approvalDao().observeAll()
    val integrations: Flow<List<IntegrationConnectionEntity>> = db.integrationConnectionDao().observeAll()

    suspend fun initialize() {
        SeedDataManager.ensureSeeded(context, db)
    }

    suspend fun upsertTrack(track: TrackEntity, autoCreateTasks: Boolean = true) {
        db.trackDao().upsert(track)
        if (autoCreateTasks) {
            val existing = db.taskDao().getForTrack(track.id)
            if (existing.isEmpty()) {
                val missingFields = buildList {
                    if (track.isrc.isBlank()) add("ISRC")
                    if (track.upc.isBlank()) add("UPC")
                    if (track.genre.isBlank()) add("genre")
                    if (track.releaseDate.isBlank()) add("release date")
                }
                if (missingFields.isNotEmpty()) {
                    db.taskDao().upsert(
                        TaskEntity(
                            id = "auto-metadata-${track.id}",
                            title = "Complete metadata: ${track.title}",
                            date = LocalDate.now().toString(),
                            status = "Open",
                            owner = "DJ Nastor",
                            source = "metadata-${track.id}",
                            notes = "Missing ${missingFields.joinToString(", ")}.",
                            trackId = track.id,
                            organization = "Metadata",
                            generated = true
                        )
                    )
                }
            }
        }
    }

    suspend fun deleteTrack(trackId: String) {
        db.trackDao().deleteById(trackId)
    }

    suspend fun toggleTaskStatus(task: TaskEntity) {
        val next = if (task.status == "Open") "Done" else "Open"
        db.taskDao().updateStatus(task.id, next)
    }

    suspend fun addTask(title: String, date: String, owner: String, notes: String, organization: String, trackId: String = "") {
        db.taskDao().upsert(
            TaskEntity(
                id = "manual-${UUID.randomUUID()}",
                title = title.trim(),
                date = date.ifBlank { LocalDate.now().toString() },
                status = "Open",
                owner = owner.ifBlank { "DJ Nastor" },
                source = "manual",
                notes = notes.trim(),
                trackId = trackId,
                organization = organization,
                generated = false
            )
        )
    }

    suspend fun markTasksDone(ids: List<String>) {
        if (ids.isNotEmpty()) db.taskDao().markAllDone(ids)
    }

    suspend fun deleteTask(taskId: String) {
        db.taskDao().deleteById(taskId)
    }

    suspend fun generateReviewSchedule(
        selectedOrgs: List<String>,
        frequency: String,
        startDateStr: String,
        endDateStr: String
    ): Int = withContext(Dispatchers.IO) {
        val start = runCatching { LocalDate.parse(startDateStr) }.getOrElse { LocalDate.now() }
        val end = runCatching { LocalDate.parse(endDateStr) }.getOrElse { start.plusDays(13) }
        val safeEnd = if (end.isBefore(start)) start else end

        val validDates = buildList {
            var d = start
            while (!d.isAfter(safeEnd)) {
                val isWeekend = d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY
                if (frequency != "Weekdays" || !isWeekend) {
                    add(d.toString())
                }
                d = d.plusDays(1)
            }
        }.ifEmpty { listOf(start.toString()) }

        val orgs = selectedOrgs.ifEmpty { listOf("SAMRO Work", "CAPASSO") }
        val openTasks = db.taskDao().getAllSnapshot().filter { it.status == "Open" }

        val updatedTasks = openTasks.mapIndexed { idx, task ->
            val assignedDate = validDates[idx % validDates.size]
            val org = if (task.organization.isBlank() || task.organization in LabelReferenceData.organizations) {
                orgs[idx % orgs.size]
            } else {
                task.organization
            }
            task.copy(date = assignedDate, organization = org)
        }
        updatedTasks.chunked(500).forEach { db.taskDao().insertAll(it) }

        val daysCount = validDates.size
        val rate = if (daysCount > 0) kotlin.math.ceil(openTasks.size.toDouble() / daysCount).toInt() else 0

        val currentProfile = db.workspaceProfileDao().getProfile() ?: WorkspaceProfileEntity()
        db.workspaceProfileDao().upsert(
            currentProfile.copy(
                plannedRatePerDay = rate,
                sprintStartDate = start.toString(),
                sprintEndDate = safeEnd.toString(),
                frequency = frequency,
                selectedOrgsCsv = orgs.joinToString(",")
            )
        )
        updatedTasks.size
    }

    suspend fun updateProfile(profile: WorkspaceProfileEntity) {
        db.workspaceProfileDao().upsert(profile)
    }

    suspend fun upsertInvite(invite: InviteEntity) {
        db.inviteDao().upsert(invite)
    }

    suspend fun updateInviteStatus(id: String, status: String) {
        db.inviteDao().updateStatus(id, status)
    }

    suspend fun markInvitesFollowedUp(ids: List<String>) {
        if (ids.isNotEmpty()) db.inviteDao().markFollowedUp(ids)
    }

    suspend fun deleteInvite(id: String) {
        db.inviteDao().deleteById(id)
    }

    suspend fun upsertBrandDeal(deal: BrandDealEntity) {
        db.brandDealDao().upsert(deal)
    }

    suspend fun deleteBrandDeal(id: String) {
        db.brandDealDao().deleteById(id)
    }

    suspend fun toggleSocialPost(id: String, completed: Boolean) {
        db.socialPostDao().setCompleted(id, completed)
    }

    suspend fun upsertSocialPost(post: SocialPostEntity) {
        db.socialPostDao().upsert(post)
    }

    suspend fun upsertRoyaltyStatement(statement: RoyaltyStatementEntity) {
        db.royaltyStatementDao().upsert(statement)
    }

    suspend fun exportFullBackupJson(): String = withContext(Dispatchers.IO) {
        val tracksList = db.trackDao().getAllSnapshot().map { t ->
            BackupEntry(
                id = t.id,
                kind = "track",
                title = t.title,
                artist = t.artist,
                isrc = t.isrc,
                date = t.releaseDate,
                genre = t.genre,
                upc = t.upc,
                stage = t.stage,
                splits = runCatching { json.decodeFromString<List<WriterSplit>>(t.splitsJson) }.getOrDefault(emptyList()),
                registrations = runCatching { json.decodeFromString<Map<String, String>>(t.registrationsJson) }.getOrDefault(emptyMap())
            )
        }
        val tasksList = db.taskDao().getAllSnapshot().map { tk ->
            BackupEntry(
                id = tk.id,
                kind = "task",
                title = tk.title,
                date = tk.date,
                status = tk.status,
                owner = tk.owner,
                source = tk.source,
                notes = tk.notes,
                trackId = tk.trackId,
                generated = tk.generated
            )
        }
        val prof = db.workspaceProfileDao().getProfile() ?: WorkspaceProfileEntity()
        val profEntry = BackupEntry(
            id = prof.id,
            kind = "profile",
            title = prof.title,
            autoCreate = prof.autoCreate
        )
        json.encodeToString(tracksList + listOf(profEntry) + tasksList)
    }

    suspend fun restoreBackupJson(raw: String): Pair<Int, Int> = withContext(Dispatchers.IO) {
        SeedDataManager.importBackupJson(db, raw, replaceExisting = true)
    }

    suspend fun exportTasksIcs(): String = withContext(Dispatchers.IO) {
        val openTasks = db.taskDao().getAllSnapshot().filter { it.status == "Open" }.take(250)
        buildString {
            appendLine("BEGIN:VCALENDAR")
            appendLine("VERSION:2.0")
            appendLine("PRODID:-//Lukulu Recordings//Full Automation HQ//EN")
            for (t in openTasks) {
                val dateCompact = t.date.replace("-", "").takeIf { it.length == 8 } ?: "20261129"
                appendLine("BEGIN:VEVENT")
                appendLine("UID:${t.id}@lukuluhq")
                appendLine("DTSTART;VALUE=DATE:$dateCompact")
                appendLine("SUMMARY:${t.title.replace("\n", " ")}")
                appendLine("DESCRIPTION:Owner: ${t.owner} | Org: ${t.organization} | ${t.notes.replace("\n", " ")}")
                appendLine("END:VEVENT")
            }
            appendLine("END:VCALENDAR")
        }
    }

    suspend fun exportInvitesCsv(): String = withContext(Dispatchers.IO) {
        val list = db.inviteDao().getAllSnapshot()
        buildString {
            appendLine("Name,Platform,Date Invited,Status,Source,Notes")
            for (inv in list) {
                val escapedNotes = inv.notes.replace("\"", "\"\"")
                appendLine("\"${inv.name}\",\"${inv.platform}\",\"${inv.dateInvited}\",\"${inv.status}\",\"${inv.source}\",\"$escapedNotes\"")
            }
        }
    }

    suspend fun exportInvitesJson(): String = withContext(Dispatchers.IO) {
        val list = db.inviteDao().getAllSnapshot()
        val mapped = list.map {
            mapOf(
                "id" to it.id,
                "name" to it.name,
                "platform" to it.platform,
                "dateInvited" to it.dateInvited,
                "source" to it.source,
                "notes" to it.notes,
                "status" to it.status
            )
        }
        json.encodeToString(mapped)
    }

    suspend fun ensureSemanticIndexSynced(): Int = withContext(Dispatchers.IO) {
        val existingHashes = db.semanticIndexDao().getAllSnapshot().associate { it.key to it.contentHash }
        val toUpsert = ArrayList<SemanticIndexEntity>()

        db.trackDao().getAllSnapshot().forEach { t ->
            val searchable = listOf(t.title, t.artist, t.genre, t.stage, t.isrc, t.upc, t.releaseDate, t.notes, t.registrationsJson)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            val hash = searchable.hashCode()
            val key = "track:${t.id}"
            if (existingHashes[key] != hash) {
                val vec = SemanticVectorEngine.embedText(searchable)
                toUpsert.add(
                    SemanticIndexEntity(
                        key = key,
                        entityType = "track",
                        entityId = t.id,
                        displayTitle = t.title,
                        subtitle = "${t.artist.ifBlank { "DJ Nastor" }} • ${t.genre.ifBlank { "AfroTech" }} • ${t.stage}",
                        searchableText = searchable,
                        vectorCsv = SemanticVectorEngine.encodeToCsv(vec),
                        contentHash = hash
                    )
                )
            }
        }

        db.brandDealDao().getAllSnapshot().forEach { d ->
            val searchable = "${d.brand} ${d.description} ${d.status} ${d.actionNote} brand sync deal campaign ad"
            val hash = searchable.hashCode()
            val key = "deal:${d.id}"
            if (existingHashes[key] != hash) {
                val vec = SemanticVectorEngine.embedText(searchable)
                toUpsert.add(
                    SemanticIndexEntity(
                        key = key,
                        entityType = "deal",
                        entityId = d.id,
                        displayTitle = "${d.brand} • ${d.description}",
                        subtitle = "${d.status} • ${d.actionNote}",
                        searchableText = searchable,
                        vectorCsv = SemanticVectorEngine.encodeToCsv(vec),
                        contentHash = hash
                    )
                )
            }
        }

        db.inviteDao().getAllSnapshot().forEach { inv ->
            val searchable = "${inv.name} ${inv.platform} ${inv.source} ${inv.notes} ${inv.status} curator dj contact"
            val hash = searchable.hashCode()
            val key = "invite:${inv.id}"
            if (existingHashes[key] != hash) {
                val vec = SemanticVectorEngine.embedText(searchable)
                toUpsert.add(
                    SemanticIndexEntity(
                        key = key,
                        entityType = "invite",
                        entityId = inv.id,
                        displayTitle = inv.name,
                        subtitle = "${inv.platform} • ${inv.status} • ${inv.source}",
                        searchableText = searchable,
                        vectorCsv = SemanticVectorEngine.encodeToCsv(vec),
                        contentHash = hash
                    )
                )
            }
        }

        LabelReferenceData.contacts.forEachIndexed { idx, c ->
            val searchable = "${c.name} ${c.role} ${c.detail} ${c.category} contact directory"
            val hash = searchable.hashCode()
            val key = "contact:$idx"
            if (existingHashes[key] != hash) {
                val vec = SemanticVectorEngine.embedText(searchable)
                toUpsert.add(
                    SemanticIndexEntity(
                        key = key,
                        entityType = "contact",
                        entityId = idx.toString(),
                        displayTitle = c.name,
                        subtitle = "${c.role} • ${c.detail}",
                        searchableText = searchable,
                        vectorCsv = SemanticVectorEngine.encodeToCsv(vec),
                        contentHash = hash
                    )
                )
            }
        }

        db.taskDao().getAllSnapshot().filter { it.status == "Open" }.take(350).forEach { tk ->
            val searchable = "${tk.title} ${tk.organization} ${tk.notes} ${tk.owner} ${tk.date} task overdue open"
            val hash = searchable.hashCode()
            val key = "task:${tk.id}"
            if (existingHashes[key] != hash) {
                val vec = SemanticVectorEngine.embedText(searchable)
                toUpsert.add(
                    SemanticIndexEntity(
                        key = key,
                        entityType = "task",
                        entityId = tk.id,
                        displayTitle = tk.title,
                        subtitle = "${tk.date} • ${tk.organization.ifBlank { tk.owner }}",
                        searchableText = searchable,
                        vectorCsv = SemanticVectorEngine.encodeToCsv(vec),
                        contentHash = hash
                    )
                )
            }
        }

        toUpsert.chunked(400).forEach { db.semanticIndexDao().insertAll(it) }
        db.semanticIndexDao().count()
    }

    suspend fun searchSemanticCandidates(
        expandedQueryText: String,
        scope: MatchScope,
        limit: Int = 24
    ): List<Pair<SemanticIndexEntity, Float>> = withContext(Dispatchers.IO) {
        ensureSemanticIndexSynced()
        val types = when (scope) {
            MatchScope.ALL -> listOf("track", "deal", "invite", "contact", "task")
            MatchScope.TRACKS -> listOf("track")
            MatchScope.DEALS -> listOf("track", "deal")
            MatchScope.CRM_TASKS -> listOf("invite", "contact", "task")
        }
        val queryVec = SemanticVectorEngine.embedText(expandedQueryText)
        val tokens = expandedQueryText.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }
        val pool = db.semanticIndexDao().getByTypesSnapshot(types)
        pool.map { item ->
            val vec = SemanticVectorEngine.decodeFromCsv(item.vectorCsv)
            val cos = SemanticVectorEngine.cosineSimilarity(queryVec, vec)
            val lower = item.searchableText.lowercase()
            val lexicalBoost = if (tokens.isEmpty()) 0f else {
                val hits = tokens.count { lower.contains(it) }
                (hits.toFloat() / tokens.size) * 0.25f
            }
            item to (cos + lexicalBoost).coerceIn(0f, 1f)
        }
            .sortedByDescending { it.second }
            .take(limit)
    }

    suspend fun saveResearchReport(report: ResearchReportEntity) {
        db.researchReportDao().upsert(report)
    }

    suspend fun deleteResearchReport(id: String) {
        db.researchReportDao().deleteById(id)
    }

    suspend fun saveDecisionAudits(batchType: String, items: List<DecisionAuditEntity>) {
        db.decisionAuditDao().clearBatch(batchType)
        if (items.isNotEmpty()) {
            db.decisionAuditDao().insertAll(items)
        }
    }

    suspend fun markDecisionApplied(audit: DecisionAuditEntity) {
        db.decisionAuditDao().markApplied(audit.id)
    }

    suspend fun getTracksSnapshot(): List<TrackEntity> = withContext(Dispatchers.IO) {
        db.trackDao().getAllSnapshot()
    }

    suspend fun getInvitesSnapshot(): List<InviteEntity> = withContext(Dispatchers.IO) {
        db.inviteDao().getAllSnapshot()
    }

    suspend fun getOpenTasksSnapshot(): List<TaskEntity> = withContext(Dispatchers.IO) {
        db.taskDao().getAllSnapshot().filter { it.status == "Open" }
    }

    suspend fun findDuplicateIsrc(isrc: String, excludeTrackId: String?): TrackEntity? = withContext(Dispatchers.IO) {
        val norm = IsrcValidator.normalize(isrc)
        if (norm.isBlank()) return@withContext null
        db.trackDao().getAllSnapshot().firstOrNull {
            IsrcValidator.normalize(it.isrc) == norm && it.id != excludeTrackId
        }
    }

    suspend fun exportTracksCsv(): String = withContext(Dispatchers.IO) {
        val all = db.trackDao().getAllSnapshot()
        buildString {
            appendLine("Title,Artist,ISRC,UPC,Genre,ReleaseDate,Stage,Notes")
            for (t in all) {
                val escTitle = t.title.replace("\"", "\"\"")
                val escArtist = t.artist.replace("\"", "\"\"")
                val escNotes = t.notes.replace("\"", "\"\"")
                appendLine("\"$escTitle\",\"$escArtist\",\"${t.isrc}\",\"${t.upc}\",\"${t.genre}\",\"${t.releaseDate}\",\"${t.stage}\",\"$escNotes\"")
            }
        }
    }

    suspend fun importTracksCsv(csvText: String): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val lines = csvText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size <= 1) return@withContext 0 to 0
        val existingIsrcs = db.trackDao().getAllSnapshot()
            .mapNotNull { t -> IsrcValidator.normalize(t.isrc).takeIf { it.isNotBlank() } }
            .toMutableSet()

        val imported = ArrayList<TrackEntity>()
        var skipped = 0
        for (line in lines.drop(1)) {
            val cols = parseCsvRow(line)
            val title = cols.getOrNull(0).orEmpty().trim()
            if (title.isBlank()) {
                skipped++
                continue
            }
            val artist = cols.getOrNull(1).orEmpty().ifBlank { "DJ Nastor" }
            val rawIsrc = IsrcValidator.normalize(cols.getOrNull(2).orEmpty())
            if (rawIsrc.isNotBlank() && (!IsrcValidator.isValidFormat(rawIsrc) || rawIsrc in existingIsrcs)) {
                skipped++
                continue
            }
            if (rawIsrc.isNotBlank()) existingIsrcs.add(rawIsrc)
            imported.add(
                TrackEntity(
                    id = "csv-${UUID.randomUUID().toString().take(8)}",
                    title = title,
                    artist = artist,
                    isrc = rawIsrc,
                    upc = cols.getOrNull(3).orEmpty().trim(),
                    genre = cols.getOrNull(4).orEmpty().ifBlank { "AfroTech" },
                    releaseDate = cols.getOrNull(5).orEmpty().ifBlank { LocalDate.now().toString() },
                    stage = cols.getOrNull(6).orEmpty().ifBlank { "Planning" },
                    notes = cols.getOrNull(7).orEmpty().trim()
                )
            )
        }
        imported.chunked(200).forEach { db.trackDao().insertAll(it) }
        imported.size to skipped
    }

    private fun parseCsvRow(line: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    cur.append('"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (ch == ',' && !inQuotes) {
                out.add(cur.toString())
                cur.clear()
            } else {
                cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }

    suspend fun upsertRadioPitch(pitch: RadioPitchEntity) {
        db.radioPitchDao().upsert(pitch)
    }

    suspend fun updateRadioPitchStatus(id: String, status: String) {
        db.radioPitchDao().updateStatus(id, status)
    }

    suspend fun deleteRadioPitch(id: String) {
        db.radioPitchDao().deleteById(id)
    }

    suspend fun upsertApproval(item: ApprovalItemEntity) {
        db.approvalDao().upsert(item)
    }

    suspend fun updateApprovalStatus(id: String, status: String) {
        db.approvalDao().updateStatus(id, status)
    }

    suspend fun deleteApproval(id: String) {
        db.approvalDao().deleteById(id)
    }

    suspend fun getIntegrationsSnapshot(): List<IntegrationConnectionEntity> = withContext(Dispatchers.IO) {
        db.integrationConnectionDao().getAllSnapshot()
    }

    suspend fun upsertIntegration(item: IntegrationConnectionEntity) {
        db.integrationConnectionDao().upsert(item)
    }
}
