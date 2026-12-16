package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.BrandDealEntity
import com.example.data.InviteEntity
import com.example.data.LabelReferenceData
import com.example.data.LukuluRepository
import com.example.data.RoyaltyStatementEntity
import com.example.data.SocialPostEntity
import com.example.data.TaskEntity
import com.example.data.TrackEntity
import com.example.data.WorkspaceProfileEntity
import com.example.data.WriterSplit
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

sealed interface ExportShareEvent {
    data class ShareFile(val fileName: String, val mimeType: String, val content: String) : ExportShareEvent
    data class ToastMessage(val text: String) : ExportShareEvent
}

class LukuluViewModel(private val repository: LukuluRepository) : ViewModel() {

    private val json = Json { ignoreUnknownKeys = true }

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _exportEvents = MutableSharedFlow<ExportShareEvent>()
    val exportEvents: SharedFlow<ExportShareEvent> = _exportEvents.asSharedFlow()

    val tracks: StateFlow<List<TrackEntity>> = repository.tracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackCount: StateFlow<Int> = repository.trackCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val tasks: StateFlow<List<TaskEntity>> = repository.tasks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openTasksPreview: StateFlow<List<TaskEntity>> = repository.openTasksPreview
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openTaskCount: StateFlow<Int> = repository.openTaskCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val doneTaskCount: StateFlow<Int> = repository.doneTaskCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val invites: StateFlow<List<InviteEntity>> = repository.invites
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val brandDeals: StateFlow<List<BrandDealEntity>> = repository.brandDeals
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val socialPosts: StateFlow<List<SocialPostEntity>> = repository.socialPosts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val royaltyStatements: StateFlow<List<RoyaltyStatementEntity>> = repository.royaltyStatements
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profile: StateFlow<WorkspaceProfileEntity> = repository.profile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), WorkspaceProfileEntity())

    // Catalog filters
    val catalogSearch = MutableStateFlow("")
    val catalogStageFilter = MutableStateFlow("All")
    val catalogMissingOnly = MutableStateFlow(false)

    val filteredTracks: StateFlow<List<TrackEntity>> = combine(
        tracks,
        catalogSearch,
        catalogStageFilter,
        catalogMissingOnly
    ) { all, query, stage, missingOnly ->
        val q = query.trim().lowercase()
        all.filter { t ->
            val matchesQ = q.isEmpty() ||
                t.title.lowercase().contains(q) ||
                t.artist.lowercase().contains(q) ||
                t.isrc.lowercase().contains(q) ||
                t.upc.lowercase().contains(q) ||
                t.genre.lowercase().contains(q)
            val matchesStage = stage == "All" || t.stage.equals(stage, ignoreCase = true)
            val isMissing = t.isrc.isBlank() || t.upc.isBlank() || t.genre.isBlank()
            val matchesMissing = !missingOnly || isMissing
            matchesQ && matchesStage && matchesMissing
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Task Calendar filters
    val taskSearch = MutableStateFlow("")
    val taskStatusFilter = MutableStateFlow("Open")
    val taskOrgFilter = MutableStateFlow("All")

    val filteredTasks: StateFlow<List<TaskEntity>> = combine(
        tasks,
        taskSearch,
        taskStatusFilter,
        taskOrgFilter
    ) { all, query, status, org ->
        val q = query.trim().lowercase()
        all.filter { tk ->
            val matchesQ = q.isEmpty() ||
                tk.title.lowercase().contains(q) ||
                tk.notes.lowercase().contains(q) ||
                tk.owner.lowercase().contains(q)
            val matchesStatus = status == "All" || tk.status.equals(status, ignoreCase = true)
            val matchesOrg = org == "All" || tk.organization.equals(org, ignoreCase = true)
            matchesQ && matchesStatus && matchesOrg
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        viewModelScope.launch {
            repository.initialize()
            _isLoading.value = false
        }
    }

    fun saveTrack(
        existingId: String?,
        title: String,
        artist: String,
        isrc: String,
        upc: String,
        genre: String,
        releaseDate: String,
        stage: String,
        splits: List<WriterSplit> = emptyList(),
        registrations: Map<String, String> = emptyMap(),
        notes: String = ""
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val id = existingId ?: UUID.randomUUID().toString()
            val track = TrackEntity(
                id = id,
                title = title.trim(),
                artist = artist.trim(),
                isrc = isrc.trim(),
                releaseDate = releaseDate.ifBlank { LocalDate.now().toString() },
                genre = genre.trim(),
                upc = upc.trim(),
                stage = stage.ifBlank { "Planning" },
                splitsJson = json.encodeToString(splits),
                registrationsJson = json.encodeToString(registrations),
                notes = notes.trim()
            )
            repository.upsertTrack(track, autoCreateTasks = profile.value.autoCreate)
            _exportEvents.emit(ExportShareEvent.ToastMessage("Saved track: ${track.title}"))
        }
    }

    fun deleteTrack(trackId: String) {
        viewModelScope.launch {
            repository.deleteTrack(trackId)
            _exportEvents.emit(ExportShareEvent.ToastMessage("Track removed from catalog"))
        }
    }

    fun saveTrackSplitsAndRegistrations(
        track: TrackEntity,
        splits: List<WriterSplit>,
        registrations: Map<String, String>
    ) {
        viewModelScope.launch {
            val updated = track.copy(
                splitsJson = json.encodeToString(splits),
                registrationsJson = json.encodeToString(registrations)
            )
            repository.upsertTrack(updated, autoCreateTasks = false)
            _exportEvents.emit(ExportShareEvent.ToastMessage("Updated splits & PRO registrations for ${track.title}"))
        }
    }

    fun parseSplits(splitsJson: String): List<WriterSplit> =
        runCatching { json.decodeFromString<List<WriterSplit>>(splitsJson) }.getOrDefault(emptyList())

    fun parseRegistrations(regJson: String): Map<String, String> =
        runCatching { json.decodeFromString<Map<String, String>>(regJson) }.getOrDefault(emptyMap())

    fun toggleTask(task: TaskEntity) {
        viewModelScope.launch {
            repository.toggleTaskStatus(task)
        }
    }

    fun addManualTask(title: String, date: String, owner: String, notes: String, organization: String) {
        if (title.isBlank()) return
        viewModelScope.launch {
            repository.addTask(title, date, owner, notes, organization)
            _exportEvents.emit(ExportShareEvent.ToastMessage("Task added to queue"))
        }
    }

    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
        }
    }

    fun markVisibleTasksDone(visibleIds: List<String>) {
        viewModelScope.launch {
            repository.markTasksDone(visibleIds.take(100))
            _exportEvents.emit(ExportShareEvent.ToastMessage("Marked ${minOf(visibleIds.size, 100)} tasks Done"))
        }
    }

    fun generateReviewSchedule(
        selectedOrgs: List<String>,
        frequency: String,
        startDate: String,
        endDate: String
    ) {
        viewModelScope.launch {
            val count = repository.generateReviewSchedule(selectedOrgs, frequency, startDate, endDate)
            _exportEvents.emit(
                ExportShareEvent.ToastMessage("Scheduled $count open review tasks ($frequency)")
            )
        }
    }

    fun toggleChecklistItem(index: Int) {
        viewModelScope.launch {
            val current = profile.value
            val flags = current.checklistCsv.split(",").map { it.toBoolean() }.toMutableList()
            while (flags.size < LabelReferenceData.todayChecklistLabels.size) flags.add(false)
            if (index in flags.indices) {
                flags[index] = !flags[index]
                repository.updateProfile(current.copy(checklistCsv = flags.joinToString(",")))
            }
        }
    }

    fun toggleAutoCreate(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateProfile(profile.value.copy(autoCreate = enabled))
        }
    }

    // Invites CRM
    fun addInvite(name: String, platform: String, dateInvited: String, source: String, notes: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.upsertInvite(
                InviteEntity(
                    id = UUID.randomUUID().toString().take(8),
                    name = name.trim(),
                    platform = platform,
                    dateInvited = dateInvited.ifBlank { LocalDate.now().toString() },
                    source = source.trim(),
                    notes = notes.trim(),
                    status = "Invited"
                )
            )
            _exportEvents.emit(ExportShareEvent.ToastMessage("Invite logged for ${name.trim()}"))
        }
    }

    fun updateInviteStatus(id: String, status: String) {
        viewModelScope.launch {
            repository.updateInviteStatus(id, status)
        }
    }

    fun markInvitesFollowedUp(ids: List<String>) {
        viewModelScope.launch {
            repository.markInvitesFollowedUp(ids)
            _exportEvents.emit(ExportShareEvent.ToastMessage("Marked ${ids.size} invites Followed Up"))
        }
    }

    fun deleteInvite(id: String) {
        viewModelScope.launch {
            repository.deleteInvite(id)
        }
    }

    // Brand deals & Social & Royalties
    fun upsertBrandDeal(deal: BrandDealEntity) {
        viewModelScope.launch {
            repository.upsertBrandDeal(deal)
            _exportEvents.emit(ExportShareEvent.ToastMessage("Saved brand deal: ${deal.brand}"))
        }
    }

    fun toggleSocialPost(post: SocialPostEntity) {
        viewModelScope.launch {
            repository.toggleSocialPost(post.id, !post.completed)
        }
    }

    fun addSocialPost(publishDate: String, platform: String, format: String, topic: String, copy: String, vars: String) {
        if (topic.isBlank()) return
        viewModelScope.launch {
            repository.upsertSocialPost(
                SocialPostEntity(
                    id = "soc-${UUID.randomUUID().toString().take(8)}",
                    publishDate = publishDate.ifBlank { LocalDate.now().toString() },
                    platform = platform,
                    format = format,
                    topic = topic.trim(),
                    copyBlueprint = copy.trim(),
                    variablesSource = vars.trim(),
                    completed = false
                )
            )
            _exportEvents.emit(ExportShareEvent.ToastMessage("Social post scheduled"))
        }
    }

    fun upsertRoyaltyStatement(statement: RoyaltyStatementEntity) {
        viewModelScope.launch {
            repository.upsertRoyaltyStatement(statement)
            _exportEvents.emit(ExportShareEvent.ToastMessage("Updated ${statement.carrier} statement"))
        }
    }

    // Exports & Restore
    fun exportFullBackup() {
        viewModelScope.launch {
            val data = repository.exportFullBackupJson()
            val stamp = LocalDate.now().toString()
            _exportEvents.emit(ExportShareEvent.ShareFile("lukulu-hq-backup-$stamp.json", "application/json", data))
        }
    }

    fun restoreFullBackup(rawJson: String) {
        viewModelScope.launch {
            runCatching { repository.restoreBackupJson(rawJson) }
                .onSuccess { (tCount, kCount) ->
                    _exportEvents.emit(ExportShareEvent.ToastMessage("Restored $tCount tracks and $kCount tasks"))
                }
                .onFailure {
                    _exportEvents.emit(ExportShareEvent.ToastMessage("Invalid backup JSON format"))
                }
        }
    }

    fun exportTasksIcs() {
        viewModelScope.launch {
            val ics = repository.exportTasksIcs()
            val stamp = LocalDate.now().toString()
            _exportEvents.emit(ExportShareEvent.ShareFile("lukulu-schedule-$stamp.ics", "text/calendar", ics))
        }
    }

    fun exportInvitesCsv() {
        viewModelScope.launch {
            val csv = repository.exportInvitesCsv()
            val stamp = LocalDate.now().toString()
            _exportEvents.emit(ExportShareEvent.ShareFile("lukulu-invites-$stamp.csv", "text/csv", csv))
        }
    }

    fun exportInvitesJson() {
        viewModelScope.launch {
            val data = repository.exportInvitesJson()
            val stamp = LocalDate.now().toString()
            _exportEvents.emit(ExportShareEvent.ShareFile("lukulu-invites-$stamp.json", "application/json", data))
        }
    }

    class Factory(private val repository: LukuluRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LukuluViewModel(repository) as T
        }
    }
}
