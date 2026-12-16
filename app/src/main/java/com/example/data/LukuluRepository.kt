package com.example.data

import android.content.Context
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
}
