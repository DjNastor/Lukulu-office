package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TrackDao {
    @Query("SELECT * FROM tracks ORDER BY releaseDate DESC, title ASC")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("SELECT * FROM tracks ORDER BY releaseDate DESC, title ASC")
    suspend fun getAllSnapshot(): List<TrackEntity>

    @Query("SELECT COUNT(*) FROM tracks")
    fun observeCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tracks")
    suspend fun count(): Int

    @Query("SELECT * FROM tracks WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TrackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tracks: List<TrackEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(track: TrackEntity)

    @Query("DELETE FROM tracks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tracks")
    suspend fun clearAll()
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY CASE WHEN status = 'Open' THEN 0 ELSE 1 END, date ASC, title ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE status = 'Open' ORDER BY date ASC, title ASC LIMIT :limit")
    fun observeOpenPreview(limit: Int = 40): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks ORDER BY date ASC")
    suspend fun getAllSnapshot(): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM tasks WHERE status = 'Open'")
    fun observeOpenCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tasks WHERE status = 'Done'")
    fun observeDoneCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tasks")
    suspend fun count(): Int

    @Query("SELECT * FROM tasks WHERE trackId = :trackId")
    suspend fun getForTrack(trackId: String): List<TaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(task: TaskEntity)

    @Query("UPDATE tasks SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE tasks SET status = 'Done' WHERE id IN (:ids)")
    suspend fun markAllDone(ids: List<String>)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tasks")
    suspend fun clearAll()
}

@Dao
interface InviteDao {
    @Query("SELECT * FROM invites ORDER BY dateInvited DESC, name ASC")
    fun observeAll(): Flow<List<InviteEntity>>

    @Query("SELECT * FROM invites ORDER BY dateInvited DESC")
    suspend fun getAllSnapshot(): List<InviteEntity>

    @Query("SELECT COUNT(*) FROM invites")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(invites: List<InviteEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(invite: InviteEntity)

    @Query("UPDATE invites SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE invites SET status = 'Followed Up' WHERE id IN (:ids)")
    suspend fun markFollowedUp(ids: List<String>)

    @Query("DELETE FROM invites WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface BrandDealDao {
    @Query("SELECT * FROM brand_deals ORDER BY atRisk DESC, brand ASC")
    fun observeAll(): Flow<List<BrandDealEntity>>

    @Query("SELECT COUNT(*) FROM brand_deals")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(deals: List<BrandDealEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(deal: BrandDealEntity)

    @Query("DELETE FROM brand_deals WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface SocialPostDao {
    @Query("SELECT * FROM social_posts ORDER BY publishDate ASC")
    fun observeAll(): Flow<List<SocialPostEntity>>

    @Query("SELECT COUNT(*) FROM social_posts")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(posts: List<SocialPostEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(post: SocialPostEntity)

    @Query("UPDATE social_posts SET completed = :completed WHERE id = :id")
    suspend fun setCompleted(id: String, completed: Boolean)

    @Query("DELETE FROM social_posts WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface RoyaltyStatementDao {
    @Query("SELECT * FROM royalty_statements")
    fun observeAll(): Flow<List<RoyaltyStatementEntity>>

    @Query("SELECT COUNT(*) FROM royalty_statements")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<RoyaltyStatementEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RoyaltyStatementEntity)
}

@Dao
interface WorkspaceProfileDao {
    @Query("SELECT * FROM workspace_profile WHERE id = 'automation-settings' LIMIT 1")
    fun observeProfile(): Flow<WorkspaceProfileEntity?>

    @Query("SELECT * FROM workspace_profile WHERE id = 'automation-settings' LIMIT 1")
    suspend fun getProfile(): WorkspaceProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: WorkspaceProfileEntity)
}
