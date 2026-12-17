package com.example.cloud

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.data.ApprovalItemEntity
import com.example.data.BrandDealEntity
import com.example.data.InviteEntity
import com.example.data.RadioPitchEntity
import com.example.data.TrackEntity
import com.example.data.WorkspaceProfileEntity
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class WorkspaceProfileCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val labelName: String = "Lukulu Recordings",
    val ownerEmail: String = "",
    val autoCreate: Boolean = true,
    val plannedRatePerDay: Long = 0L,
    val frequency: String = "Daily",
    val selectedOrgsCsv: String = "SAMRO Work,CAPASSO",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RadioPitchCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val track: String = "",
    val outlet: String = "",
    val recipientEmail: String = "",
    val status: String = "Draft",
    val followUpDate: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApprovalCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val area: String = "Rights",
    val owner: String = "DJ Nastor",
    val dueDate: String = "",
    val status: String = "Pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BrandDealCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val brand: String = "",
    val description: String = "",
    val status: String = "In progress",
    val actionNote: String = "",
    val atRiskFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TrackCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val artist: String = "",
    val isrc: String = "",
    val upc: String = "",
    val genre: String = "",
    val releaseDate: String = "",
    val stage: String = "Planning",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteCloud(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val platform: String = "Playlist",
    val dateInvited: String = "",
    val source: String = "",
    val notes: String = "",
    val status: String = "Invited",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeDocId(raw: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "doc_${System.currentTimeMillis()}" }
    }

    fun observeRadioPitches(userId: String): Flow<List<RadioPitchCloud>> = flow {
        val path = "users/$userId/radioPitches"
        emitAll(
            db.collection("users").document(userId).collection("radioPitches")
                .snapshots()
                .map { snap -> snap.toObjects(RadioPitchCloud::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeApprovals(userId: String): Flow<List<ApprovalCloud>> = flow {
        val path = "users/$userId/approvals"
        emitAll(
            db.collection("users").document(userId).collection("approvals")
                .snapshots()
                .map { snap -> snap.toObjects(ApprovalCloud::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBrandDeals(userId: String): Flow<List<BrandDealCloud>> = flow {
        val path = "users/$userId/brandDeals"
        emitAll(
            db.collection("users").document(userId).collection("brandDeals")
                .snapshots()
                .map { snap -> snap.toObjects(BrandDealCloud::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTracks(userId: String): Flow<List<TrackCloud>> = flow {
        val path = "users/$userId/tracks"
        emitAll(
            db.collection("users").document(userId).collection("tracks")
                .snapshots()
                .map { snap -> snap.toObjects(TrackCloud::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeInvites(userId: String): Flow<List<InviteCloud>> = flow {
        val path = "users/$userId/invites"
        emitAll(
            db.collection("users").document(userId).collection("invites")
                .snapshots()
                .map { snap -> snap.toObjects(InviteCloud::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertWorkspaceProfile(profile: WorkspaceProfileEntity, ownerEmail: String): Result<Unit> {
        var docPath = "users/unauthenticated/workspaces/hq"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("workspaces").document("hq")
            docPath = docRef.path
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(
                    mapOf(
                        "labelName" to profile.title.ifBlank { "Lukulu Recordings" }.take(120),
                        "ownerEmail" to ownerEmail.take(160),
                        "autoCreate" to profile.autoCreate,
                        "plannedRatePerDay" to profile.plannedRatePerDay.coerceIn(0, 1000),
                        "frequency" to profile.frequency.ifBlank { "Daily" }.take(40),
                        "selectedOrgsCsv" to profile.selectedOrgsCsv.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "labelName" to profile.title.ifBlank { "Lukulu Recordings" }.take(120),
                        "ownerEmail" to ownerEmail.take(160),
                        "autoCreate" to profile.autoCreate,
                        "plannedRatePerDay" to profile.plannedRatePerDay.coerceIn(0, 1000),
                        "frequency" to profile.frequency.ifBlank { "Daily" }.take(40),
                        "selectedOrgsCsv" to profile.selectedOrgsCsv.take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertRadioPitch(pitch: RadioPitchEntity): Result<Unit> {
        val docId = sanitizeDocId(pitch.id)
        var docPath = "users/unauthenticated/radioPitches/$docId"
        return try {
            val uid = requireUserId()
            val validStatus = pitch.status.takeIf {
                it in setOf("Draft", "QC pending", "Approved to send", "Sent", "Replied")
            } ?: "Draft"
            val docRef = db.collection("users").document(uid).collection("radioPitches").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "track" to pitch.track.ifBlank { "Untitled" }.take(160),
                        "outlet" to pitch.outlet.ifBlank { "Radio" }.take(160),
                        "recipientEmail" to pitch.recipientEmail.take(160),
                        "status" to validStatus,
                        "followUpDate" to pitch.followUpDate.take(32),
                        "notes" to pitch.notes.take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "track" to pitch.track.ifBlank { "Untitled" }.take(160),
                        "outlet" to pitch.outlet.ifBlank { "Radio" }.take(160),
                        "recipientEmail" to pitch.recipientEmail.take(160),
                        "status" to validStatus,
                        "followUpDate" to pitch.followUpDate.take(32),
                        "notes" to pitch.notes.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRadioPitch(id: String): Result<Unit> {
        val docId = sanitizeDocId(id)
        var docPath = "users/unauthenticated/radioPitches/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("radioPitches").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertApproval(item: ApprovalItemEntity): Result<Unit> {
        val docId = sanitizeDocId(item.id)
        var docPath = "users/unauthenticated/approvals/$docId"
        return try {
            val uid = requireUserId()
            val validStatus = item.status.takeIf { it in setOf("Pending", "Approved", "Rejected") } ?: "Pending"
            val docRef = db.collection("users").document(uid).collection("approvals").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "title" to item.title.ifBlank { "Approval" }.take(200),
                        "area" to item.area.ifBlank { "Rights" }.take(60),
                        "owner" to item.owner.ifBlank { "DJ Nastor" }.take(120),
                        "dueDate" to item.dueDate.take(32),
                        "status" to validStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to item.title.ifBlank { "Approval" }.take(200),
                        "area" to item.area.ifBlank { "Rights" }.take(60),
                        "owner" to item.owner.ifBlank { "DJ Nastor" }.take(120),
                        "dueDate" to item.dueDate.take(32),
                        "status" to validStatus,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteApproval(id: String): Result<Unit> {
        val docId = sanitizeDocId(id)
        var docPath = "users/unauthenticated/approvals/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("approvals").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertBrandDeal(deal: BrandDealEntity): Result<Unit> {
        val docId = sanitizeDocId(deal.id)
        var docPath = "users/unauthenticated/brandDeals/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("brandDeals").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "brand" to deal.brand.ifBlank { "Brand" }.take(120),
                        "description" to deal.description.take(300),
                        "status" to deal.status.ifBlank { "In progress" }.take(80),
                        "actionNote" to deal.actionNote.take(240),
                        "atRiskFlag" to deal.atRisk,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "brand" to deal.brand.ifBlank { "Brand" }.take(120),
                        "description" to deal.description.take(300),
                        "status" to deal.status.ifBlank { "In progress" }.take(80),
                        "actionNote" to deal.actionNote.take(240),
                        "atRiskFlag" to deal.atRisk,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertTrack(track: TrackEntity): Result<Unit> {
        val docId = sanitizeDocId(track.id)
        var docPath = "users/unauthenticated/tracks/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tracks").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "title" to track.title.ifBlank { "Untitled" }.take(180),
                        "artist" to track.artist.take(180),
                        "isrc" to track.isrc.take(32),
                        "upc" to track.upc.take(32),
                        "genre" to track.genre.take(80),
                        "releaseDate" to track.releaseDate.take(32),
                        "stage" to track.stage.ifBlank { "Planning" }.take(40),
                        "notes" to track.notes.take(500),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to track.title.ifBlank { "Untitled" }.take(180),
                        "artist" to track.artist.take(180),
                        "isrc" to track.isrc.take(32),
                        "upc" to track.upc.take(32),
                        "genre" to track.genre.take(80),
                        "releaseDate" to track.releaseDate.take(32),
                        "stage" to track.stage.ifBlank { "Planning" }.take(40),
                        "notes" to track.notes.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTrack(trackId: String): Result<Unit> {
        val docId = sanitizeDocId(trackId)
        var docPath = "users/unauthenticated/tracks/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("tracks").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertInvite(invite: InviteEntity): Result<Unit> {
        val docId = sanitizeDocId(invite.id)
        var docPath = "users/unauthenticated/invites/$docId"
        return try {
            val uid = requireUserId()
            val validStatus = invite.status.takeIf {
                it in setOf("Invited", "Followed Up", "Accepted", "Declined")
            } ?: "Invited"
            val docRef = db.collection("users").document(uid).collection("invites").document(docId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "name" to invite.name.ifBlank { "Curator" }.take(160),
                        "platform" to invite.platform.ifBlank { "Playlist" }.take(80),
                        "dateInvited" to invite.dateInvited.take(32),
                        "source" to invite.source.take(200),
                        "notes" to invite.notes.take(500),
                        "status" to validStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to invite.name.ifBlank { "Curator" }.take(160),
                        "platform" to invite.platform.ifBlank { "Playlist" }.take(80),
                        "dateInvited" to invite.dateInvited.take(32),
                        "source" to invite.source.take(200),
                        "notes" to invite.notes.take(500),
                        "status" to validStatus,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteInvite(id: String): Result<Unit> {
        val docId = sanitizeDocId(id)
        var docPath = "users/unauthenticated/invites/$docId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("invites").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
