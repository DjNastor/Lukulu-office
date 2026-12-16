package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

@Database(
    entities = [
        TrackEntity::class,
        TaskEntity::class,
        InviteEntity::class,
        BrandDealEntity::class,
        SocialPostEntity::class,
        RoyaltyStatementEntity::class,
        WorkspaceProfileEntity::class,
        SemanticIndexEntity::class,
        ResearchReportEntity::class,
        DecisionAuditEntity::class,
        RadioPitchEntity::class,
        ApprovalItemEntity::class,
        IntegrationConnectionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class LukuluDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun taskDao(): TaskDao
    abstract fun inviteDao(): InviteDao
    abstract fun brandDealDao(): BrandDealDao
    abstract fun socialPostDao(): SocialPostDao
    abstract fun royaltyStatementDao(): RoyaltyStatementDao
    abstract fun workspaceProfileDao(): WorkspaceProfileDao
    abstract fun semanticIndexDao(): SemanticIndexDao
    abstract fun researchReportDao(): ResearchReportDao
    abstract fun decisionAuditDao(): DecisionAuditDao
    abstract fun radioPitchDao(): RadioPitchDao
    abstract fun approvalDao(): ApprovalDao
    abstract fun integrationConnectionDao(): IntegrationConnectionDao

    companion object {
        @Volatile
        private var INSTANCE: LukuluDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `semantic_index` (
                        `key` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `entityId` TEXT NOT NULL,
                        `displayTitle` TEXT NOT NULL,
                        `subtitle` TEXT NOT NULL,
                        `searchableText` TEXT NOT NULL,
                        `vectorCsv` TEXT NOT NULL,
                        `contentHash` INTEGER NOT NULL,
                        PRIMARY KEY(`key`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_semantic_index_entityType` ON `semantic_index` (`entityType`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `research_reports` (
                        `id` TEXT NOT NULL,
                        `topic` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `summaryMarkdown` TEXT NOT NULL,
                        `citationsJson` TEXT NOT NULL,
                        `queriesJson` TEXT NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `decision_audits` (
                        `id` TEXT NOT NULL,
                        `batchType` TEXT NOT NULL,
                        `targetId` TEXT NOT NULL,
                        `targetTitle` TEXT NOT NULL,
                        `score` INTEGER NOT NULL,
                        `verdict` TEXT NOT NULL,
                        `rationale` TEXT NOT NULL,
                        `recommendedAction` TEXT NOT NULL,
                        `applied` INTEGER NOT NULL,
                        `createdAtEpochMs` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_decision_audits_batchType` ON `decision_audits` (`batchType`)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `radio_pitches` (
                        `id` TEXT NOT NULL,
                        `track` TEXT NOT NULL,
                        `outlet` TEXT NOT NULL,
                        `recipientEmail` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `followUpDate` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `approvals` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `area` TEXT NOT NULL,
                        `owner` TEXT NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `integrations` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `summary` TEXT NOT NULL,
                        `endpointUrl` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `targetHandle` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `latencyMs` INTEGER NOT NULL,
                        `lastCheckedIso` TEXT NOT NULL,
                        `liveDetail` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: Context): LukuluDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LukuluDatabase::class.java,
                    "lukulu_hq.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

object SeedDataManager {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun ensureSeeded(context: Context, db: LukuluDatabase) {
        withContext(Dispatchers.IO) {
            if (db.workspaceProfileDao().getProfile() == null) {
                db.workspaceProfileDao().upsert(WorkspaceProfileEntity())
            }

            if (db.trackDao().count() == 0) {
                runCatching {
                    val raw = context.assets.open("lukulu_hq_backup.json").bufferedReader().use { it.readText() }
                    importBackupJson(db, raw, replaceExisting = false)
                }
            }

            if (db.inviteDao().count() == 0) {
                db.inviteDao().insertAll(defaultInvites())
            }
            if (db.brandDealDao().count() == 0) {
                db.brandDealDao().insertAll(defaultBrandDeals())
            }
            if (db.socialPostDao().count() == 0) {
                db.socialPostDao().insertAll(defaultSocialPosts())
            }
            if (db.royaltyStatementDao().count() == 0) {
                db.royaltyStatementDao().insertAll(defaultRoyaltyStatements())
            }
            if (db.radioPitchDao().count() == 0) {
                db.radioPitchDao().insertAll(defaultRadioPitches())
            }
            if (db.approvalDao().count() == 0) {
                db.approvalDao().insertAll(defaultApprovals())
            }
            if (db.integrationConnectionDao().count() == 0) {
                db.integrationConnectionDao().insertAll(defaultIntegrations())
            }
        }
    }

    suspend fun importBackupJson(db: LukuluDatabase, rawJson: String, replaceExisting: Boolean): Pair<Int, Int> {
        val entries = json.decodeFromString<List<BackupEntry>>(rawJson)
        val tracks = ArrayList<TrackEntity>()
        val tasks = ArrayList<TaskEntity>()
        var importedProfile: WorkspaceProfileEntity? = null

        for (entry in entries) {
            when (entry.kind) {
                "track" -> {
                    tracks.add(
                        TrackEntity(
                            id = entry.id,
                            title = entry.title,
                            artist = entry.artist,
                            isrc = entry.isrc,
                            releaseDate = entry.date,
                            genre = entry.genre,
                            upc = entry.upc,
                            stage = entry.stage.ifBlank { "Planning" },
                            splitsJson = json.encodeToString(entry.splits),
                            registrationsJson = json.encodeToString(entry.registrations),
                            notes = ""
                        )
                    )
                }
                "task" -> {
                    val inferredOrg = when {
                        entry.source.startsWith("rights") -> "SAMRO Work"
                        entry.source.startsWith("splits") -> "CAPASSO"
                        entry.source.startsWith("metadata") -> "Metadata"
                        entry.source.startsWith("links") -> "Links"
                        else -> ""
                    }
                    tasks.add(
                        TaskEntity(
                            id = entry.id,
                            title = entry.title,
                            date = entry.date,
                            status = entry.status.ifBlank { "Open" },
                            owner = entry.owner.ifBlank { "DJ Nastor" },
                            source = entry.source,
                            notes = entry.notes,
                            trackId = entry.trackId,
                            organization = inferredOrg,
                            generated = entry.generated
                        )
                    )
                }
                "profile" -> {
                    importedProfile = WorkspaceProfileEntity(
                        id = entry.id.ifBlank { "automation-settings" },
                        title = entry.title.ifBlank { "Label automation preferences" },
                        autoCreate = entry.autoCreate
                    )
                }
            }
        }

        db.withTransaction {
            if (replaceExisting) {
                db.trackDao().clearAll()
                db.taskDao().clearAll()
            }
            tracks.chunked(400).forEach { db.trackDao().insertAll(it) }
            tasks.chunked(500).forEach { db.taskDao().insertAll(it) }
            if (importedProfile != null) {
                val existing = db.workspaceProfileDao().getProfile()
                if (existing == null) {
                    db.workspaceProfileDao().upsert(importedProfile)
                } else {
                    db.workspaceProfileDao().upsert(
                        existing.copy(
                            title = importedProfile.title,
                            autoCreate = importedProfile.autoCreate
                        )
                    )
                }
            }
        }
        return tracks.size to tasks.size
    }

    private fun defaultInvites() = listOf(
        InviteEntity("1", "Thandi Mbeki", "Facebook", "2026-05-06", "Event: Deep House JHB", "Loves AfroTech, met at Kitchener's", "Invited"),
        InviteEntity("2", "Lerato Khumalo", "Instagram", "2026-05-05", "Friend list", "", "Accepted"),
        InviteEntity("3", "Marcus de Souza", "Facebook", "2026-05-04", "Beatport followers", "Producer, Soulful house", "Followed Up"),
        InviteEntity("4", "Amahle Ndlovu", "Facebook", "2026-05-03", "Traxsource comment", "DJ at Truth", "Invited"),
        InviteEntity("5", "James Okafor", "Instagram", "2026-05-01", "Friend list", "Runs Amapiano playlist", "Declined"),
        InviteEntity("6", "Zara Patel", "Facebook", "2026-04-29", "Event: Afro House Sundays", "Promoter", "Accepted")
    )

    private fun defaultBrandDeals() = listOf(
        BrandDealEntity("deal-hollard", "Hollard", "84 mp3 60sec trim", "EXPIRED WeTransfer", "Re-upload urgent to 10 - Expand", true),
        BrandDealEntity("deal-fnb", "FNB", "Rev Nu mastered 4.74MB", "Delivered", "Client happy", false),
        BrandDealEntity("deal-hollywoodbets", "Hollywoodbets", "Q1-Q7 quiz + soundtrack", "Brief received", "In queue", false),
        BrandDealEntity("deal-spar", "SPAR", "Loyalty song", "In progress", "Mixing", false)
    )

    private fun defaultSocialPosts() = listOf(
        SocialPostEntity(
            id = "soc-1",
            publishDate = "2026-10-22",
            platform = "Instagram",
            format = "Reel",
            topic = "New Single Teaser - Abe'Belive",
            copyBlueprint = "Hook: {track} is still doing numbers 🔥 | Body: 30sec studio loop + {visual} | CTA: Drop {emoji} if spinning | Tags: @djnastor @lukulurecordings @dubnakave | Hashtags: #AbeBelive #AfroTech",
            variablesSource = "track=Abe'Belive, visual=soulful vocal overlay, emoji=💿, link=ffm.to/abelive"
        ),
        SocialPostEntity(
            id = "soc-2",
            publishDate = "2026-10-23",
            platform = "Facebook",
            format = "Video",
            topic = "Press Repurpose - iPLUG style",
            copyBlueprint = "Hook: ICYMI: {press} covered {release} | Body: Top format from history - {likes} likes | CTA: Full article in comments | Tags: @lukulurecordings",
            variablesSource = "press=Local press, release=THE RYTHM, likes=41"
        ),
        SocialPostEntity(
            id = "soc-3",
            publishDate = "2026-10-25",
            platform = "Instagram",
            format = "Carousel",
            topic = "Label Story - Lukulu Blueprint",
            copyBlueprint = "Slide1: Origin: Lukulu 2020-2026 | Slide2: Stats: {catalog} releases | Slide3: Next: Presave | CTA: Swipe 👉",
            variablesSource = "catalog=Maputo to Jozi, Ralf Gum blueprint"
        ),
        SocialPostEntity(
            id = "soc-4",
            publishDate = "2026-10-27",
            platform = "Instagram",
            format = "Post",
            topic = "Artist Portrait",
            copyBlueprint = "Visual: Red bucket hat + gold chain | Caption: New heat loading. Which cover vibe? | CTA: Comment 1/2/3",
            variablesSource = "Cover options: charcoal, gold, desert"
        ),
        SocialPostEntity(
            id = "soc-5",
            publishDate = "2026-10-29",
            platform = "Instagram",
            format = "Reel",
            topic = "Live Clip - Knysna/Fourways",
            copyBlueprint = "Hook: Crowd reaction from {venue} | Body: 15sec drop | CTA: Stream + share fave moment",
            variablesSource = "venue=Fourways, track=LOST in a dream"
        ),
        SocialPostEntity(
            id = "soc-6",
            publishDate = "2026-10-30",
            platform = "Facebook",
            format = "Post",
            topic = "Studio Late Night",
            copyBlueprint = "Visual: Silhouette DAW | Caption: What time do you create best? | CTA: Comment 🌙",
            variablesSource = "Reason 14 / Durban studio session"
        ),
        SocialPostEntity(
            id = "soc-7",
            publishDate = "2026-11-01",
            platform = "Instagram",
            format = "Post",
            topic = "Thank You - Spotify",
            copyBlueprint = "Hook: Thank you for streaming @spotifyafrica | Body: {streams} thank yous | CTA: Add to playlist link in bio",
            variablesSource = "streams=22 likes last thank you"
        ),
        SocialPostEntity(
            id = "soc-8",
            publishDate = "2026-11-03",
            platform = "Instagram",
            format = "Reel",
            topic = "Gig Alert",
            copyBlueprint = "Hook: Catch us {location} | Body: {collab} | CTA: Who's pulling up?",
            variablesSource = "location=Knysna this weekend, collab=@harrisoncrump @djmjilo"
        )
    )

    private fun defaultRoyaltyStatements() = listOf(
        RoyaltyStatementEntity("roy-mtn-zm", "MTN Zambia", "R0.01", "Mar-Aug 2025", "Very low - review", 4),
        RoyaltyStatementEntity("roy-mtn-ug", "MTN Uganda", "TBD", "Need check", "Await statement", 15),
        RoyaltyStatementEntity("roy-telkom", "Telkom / Vodacom CRBT", "TBD", "—", "CRBT pending", 10)
    )

    private fun defaultRadioPitches() = listOf(
        RadioPitchEntity(
            id = "rp-1",
            track = "iPatte",
            outlet = "Metro FM Urban Beat",
            recipientEmail = "submissions@metrofm.co.za",
            status = "QC pending",
            followUpDate = "2026-10-20",
            notes = "AfroTech single — verify clean WAV & 30sec radio drop"
        ),
        RadioPitchEntity(
            id = "rp-2",
            track = "Find A Way (Digital Retro)",
            outlet = "Gagasi FM Night Mix",
            recipientEmail = "music@gagasifm.co.za",
            status = "Approved to send",
            followUpDate = "2026-10-24",
            notes = "Lead single from Digital Retro LP • Durban home station"
        ),
        RadioPitchEntity(
            id = "rp-3",
            track = "Trooth",
            outlet = "5FM Dance & Afro House",
            recipientEmail = "music@5fm.co.za",
            status = "Sent",
            followUpDate = "2026-10-18",
            notes = "ISRC GBWUL2651894 • 118 BPM E♭m"
        )
    )

    private fun defaultApprovals() = listOf(
        ApprovalItemEntity(
            id = "ap-1",
            title = "iPatte metadata & PRO registration review",
            area = "Rights",
            owner = "DJ Nastor",
            dueDate = "2026-10-14",
            status = "Pending"
        ),
        ApprovalItemEntity(
            id = "ap-2",
            title = "Digital Retro 3000x3000 Cover.jpg Symphonic sign-off",
            area = "Release",
            owner = "DJ Nastor",
            dueDate = "2026-10-16",
            status = "Approved"
        ),
        ApprovalItemEntity(
            id = "ap-3",
            title = "Hollard 84 MP3 60s trim re-upload to 10 - Expand",
            area = "Brand Deal",
            owner = "Warren / Expand",
            dueDate = "2026-10-13",
            status = "Pending"
        )
    )

    private fun defaultIntegrations() = listOf(
        IntegrationConnectionEntity(
            id = "int-github",
            name = "GitHub (DjNastor/Lukulu-office)",
            category = "Workspace",
            summary = "Source repo, backup schema & Issue #10 tracker",
            endpointUrl = ActiveUrls.GITHUB_API_REPO,
            actionType = "GITHUB_SYNC",
            targetHandle = ActiveUrls.GITHUB_ISSUE_10,
            status = "Active",
            liveDetail = "Tap Verify or Sync GitHub for live repo & issues"
        ),
        IntegrationConnectionEntity(
            id = "int-drive",
            name = "Google Drive (Lukulu Label Ops)",
            category = "Workspace",
            summary = "14-folder master archive, 10 - Expand & 3000x3000 cover art",
            endpointUrl = ActiveUrls.DRIVE_WORKSPACE,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.DRIVE_WORKSPACE,
            status = "Active",
            liveDetail = "Permanent shared Drive workspace link"
        ),
        IntegrationConnectionEntity(
            id = "int-gmail-label",
            name = "Gmail • Lukulu Label Desk",
            category = "Comms",
            summary = "Direct label & editor dispatch (lukulurecordings@gmail.com)",
            endpointUrl = "",
            actionType = "EMAIL",
            targetHandle = "lukulurecordings@gmail.com",
            status = "Active",
            liveDetail = "Opens Android email composer with pre-filled brief"
        ),
        IntegrationConnectionEntity(
            id = "int-gmail-sakhile",
            name = "Content Connect Royalties",
            category = "Royalties",
            summary = "MTN Zambia / Uganda / CRBT invoice bundle (sakhile@contentca.co.za)",
            endpointUrl = "",
            actionType = "EMAIL",
            targetHandle = "sakhile@contentca.co.za",
            status = "Active",
            liveDetail = "Direct invoice email composer ready"
        ),
        IntegrationConnectionEntity(
            id = "int-gmail-warren",
            name = "Expand Brand Jingles",
            category = "Commercial",
            summary = "Hollard, FNB, Hollywoodbets & SPAR delivery (warren@expand.co.za)",
            endpointUrl = "",
            actionType = "EMAIL",
            targetHandle = "warren@expand.co.za",
            status = "Active",
            liveDetail = "Direct client email + Drive handoff"
        ),
        IntegrationConnectionEntity(
            id = "int-calendar",
            name = "Google Calendar Native",
            category = "Workspace",
            summary = "Insert release dates, radio follow-ups & PRO sprint events",
            endpointUrl = "",
            actionType = "CALENDAR",
            targetHandle = "Lukulu HQ Schedule",
            status = "Active",
            liveDetail = "Native CalendarContract event insertion + ICS export"
        ),
        IntegrationConnectionEntity(
            id = "int-contacts",
            name = "Google Contacts Native",
            category = "Comms",
            summary = "Save curators, collaborators & brand leads to device Contacts",
            endpointUrl = "",
            actionType = "CONTACTS",
            targetHandle = "DJ Nastor / Lukulu Contacts",
            status = "Active",
            liveDetail = "Native ContactsContract insert intent"
        ),
        IntegrationConnectionEntity(
            id = "int-symphonic",
            name = "Symphonic Distribution",
            category = "Distribution",
            summary = "Global DSP delivery (Spotify, Apple, Beatport, Traxsource)",
            endpointUrl = ActiveUrls.SYMPHONIC,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.SYMPHONIC,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-spotify",
            name = "Spotify for Artists / Catalog",
            category = "Distribution",
            summary = "Dj Nastor & Lukulu Recordings live streaming profiles",
            endpointUrl = ActiveUrls.SPOTIFY_ARTIST,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.SPOTIFY_ARTIST,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-labelradar",
            name = "LabelRadar Demo Intake",
            category = "A&R",
            summary = "MP3/WAV Afro House & AfroTech submission funnel",
            endpointUrl = ActiveUrls.LABELRADAR,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.LABELRADAR,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-samro",
            name = "SAMRO Portal",
            category = "Rights",
            summary = "Performance rights & composer work registrations",
            endpointUrl = ActiveUrls.SAMRO,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.SAMRO,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-capasso",
            name = "CAPASSO Portal",
            category = "Rights",
            summary = "Mechanical & digital licensing registrations",
            endpointUrl = ActiveUrls.CAPASSO,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.CAPASSO,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-sampra",
            name = "SAMPRA Portal",
            category = "Rights",
            summary = "Needletime master recording royalties",
            endpointUrl = ActiveUrls.SAMPRA,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.SAMPRA,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-metricool",
            name = "Metricool Social Desk",
            category = "Comms",
            summary = "IG/FB reels & carousel scheduling analytics",
            endpointUrl = ActiveUrls.METRICOOL,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.METRICOOL,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-airtable",
            name = "Airtable Base",
            category = "Workspace",
            summary = "Structured promo & label spreadsheet sync",
            endpointUrl = ActiveUrls.AIRTABLE,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.AIRTABLE,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-paradise",
            name = "Paradise Direct Pro",
            category = "Distribution",
            summary = "Electronic music distribution & catalog tools",
            endpointUrl = ActiveUrls.PARADISE_DIRECT,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.PARADISE_DIRECT,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-lar-web",
            name = "Lukulu Academy Web (lar-main)",
            category = "Workspace",
            summary = "Student courses, Reason 14 certification & Stripe portal",
            endpointUrl = ActiveUrls.LAR_MAIN_WEB,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.LAR_MAIN_WEB,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-lukulu-web",
            name = "Lukulu Recordings Web",
            category = "Distribution",
            summary = "Primary web A&R & 2026 catalog feed",
            endpointUrl = ActiveUrls.LUKULU_WEB,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.LUKULU_WEB,
            status = "Active"
        ),
        IntegrationConnectionEntity(
            id = "int-lovable",
            name = "Lovable Workspace Project",
            category = "Workspace",
            summary = "Linked web prototype (834e651a-65b1-48bd-a853-3b05512790b0)",
            endpointUrl = ActiveUrls.LOVABLE_PROJECT,
            actionType = "OPEN_URL",
            targetHandle = ActiveUrls.LOVABLE_PROJECT,
            status = "Active"
        )
    )
}
