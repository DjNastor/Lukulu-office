package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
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
        WorkspaceProfileEntity::class
    ],
    version = 1,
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

    companion object {
        @Volatile
        private var INSTANCE: LukuluDatabase? = null

        fun getInstance(context: Context): LukuluDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LukuluDatabase::class.java,
                    "lukulu_hq.db"
                ).build().also { INSTANCE = it }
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
}
