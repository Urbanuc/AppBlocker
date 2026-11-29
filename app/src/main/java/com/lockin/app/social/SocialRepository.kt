package com.lockin.app.social

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.lockin.app.data.CategoryEntity
import com.lockin.app.data.LockInRepository
import com.lockin.app.data.Profile
import com.lockin.app.data.SessionEntity
import com.lockin.app.data.previewNameOf
import kotlinx.coroutines.TimeoutCancellationException
import com.lockin.app.ui.stats.mondayOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/**
 * Everything that talks to Firebase. Only created when the build contains google-services.json.
 *
 * What leaves the phone: your public profile, and for every finished session its category, start time,
 * duration, caption and a small (270x480) thumbnail stored inside the Firestore document. Videos stay on the phone,
 * and no Firebase Storage (which needs a paid plan) is used.
 */
class SocialRepository(private val context: Context) {

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
    private val profileCache = ConcurrentHashMap<String, UserProfile>()

    val uid: String? get() = auth.currentUser?.uid
    val googleName: String? get() = auth.currentUser?.displayName

    // ---- sign-in ---------------------------------------------------------------------------

    suspend fun signInWithGoogle(activity: Activity) {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        check(resId != 0) { "This build has no Firebase web client id. Re-download google-services.json after enabling Google sign-in." }
        val option = GetSignInWithGoogleOption.Builder(context.getString(resId)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val credential = CredentialManager.create(activity).getCredential(activity, request).credential
        if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            throw IllegalStateException("Unexpected sign-in response")
        }
        val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
        auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
    }

    fun signOut() {
        auth.signOut()
        profileCache.clear()
    }

    // ---- profile + username ----------------------------------------------------------------

    /** Null when signed out or when no profile has been created yet. */
    suspend fun fetchMyProfile(): UserProfile? {
        val me = uid ?: return null
        val snap = net { db.collection("users").document(me).get().await() }
        return if (snap.exists()) snap.toProfile().also { profileCache[me] = it } else null
    }

    suspend fun claimUsername(raw: String, local: Profile, avatarFile: File?): ClaimResult {
        val name = raw.trim().lowercase()
        if (!USERNAME.matches(name)) return ClaimResult.Invalid
        val me = uid ?: return ClaimResult.Invalid

        val nameRef = db.collection("usernames").document(name)
        if (net { nameRef.get().await().exists() }) return ClaimResult.Taken

        val batch = db.batch()
        batch.set(nameRef, mapOf("uid" to me))
        batch.set(
            db.collection("users").document(me),
            profileFields(local, avatarFile) + mapOf("username" to name),
            SetOptions.merge(),
        )
        try {
            net { batch.commit().await() }
        } catch (e: FirebaseFirestoreException) {
            // "create" on an existing usernames/{name} is rejected by the rules: somebody took it just now.
            if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) return ClaimResult.Taken
            throw e
        }
        profileCache.remove(me)
        return ClaimResult.Ok
    }

    /** Pushes the current name, bio and avatar. Safe to call often. */
    suspend fun publishProfile(local: Profile, avatarFile: File?) {
        val me = uid ?: return
        net { db.collection("users").document(me).set(profileFields(local, avatarFile), SetOptions.merge()).await() }
        profileCache.remove(me)
    }

    private fun profileFields(local: Profile, avatarFile: File?): Map<String, Any> {
        val displayName = local.name.takeIf { it != Profile.DEFAULT_NAME } ?: googleName ?: "Student"
        val fields = hashMapOf<String, Any>(
            "displayName" to displayName,
            "bio" to local.bio,
            "updatedAt" to System.currentTimeMillis(),
        )
        avatarFile?.takeIf { it.exists() }?.let { file ->
            jpegBytes(file, maxSide = 96, quality = 75)?.let { fields["avatar"] = Blob.fromBytes(it) }
        }
        return fields
    }

    // ---- friends ---------------------------------------------------------------------------

    /** Looks a person up by username. Returns null if nobody has it. */
    suspend fun findByUsername(raw: String): UserProfile? {
        val name = raw.trim().lowercase().removePrefix("@")
        if (!USERNAME.matches(name)) return null
        val other = net { db.collection("usernames").document(name).get().await() }.getString("uid") ?: return null
        return loadProfiles(listOf(other))[other]
    }

    suspend fun loadFriendEntries(): List<FriendEntry> {
        val me = uid ?: return emptyList()
        val snap = net { db.collection("friendships").whereArrayContains("users", me).get().await() }
        val pairs = snap.documents.mapNotNull { doc ->
            val users = (doc.get("users") as? List<*>)?.filterIsInstance<String>() ?: return@mapNotNull null
            val other = users.firstOrNull { it != me } ?: return@mapNotNull null
            val kind = when {
                doc.getString("status") == "accepted" -> FriendKind.Friend
                doc.getString("requester") == me -> FriendKind.Outgoing
                else -> FriendKind.Incoming
            }
            other to kind
        }
        val profiles = loadProfiles(pairs.map { it.first })
        return pairs.mapNotNull { (other, kind) -> profiles[other]?.let { FriendEntry(it, kind) } }
    }

    suspend fun sendRequest(other: String) {
        val me = uid ?: return
        val users = listOf(me, other).sorted()
        net {
            db.collection("friendships").document(pairId(me, other)).set(
                mapOf(
                    "users" to users,
                    "requester" to me,
                    "status" to "pending",
                    "createdAt" to System.currentTimeMillis(),
                ),
            ).await()
        }
    }

    suspend fun acceptRequest(other: String) {
        val me = uid ?: return
        net { db.collection("friendships").document(pairId(me, other)).update("status", "accepted").await() }
    }

    /** Declines a request, cancels one you sent, or removes a friend. */
    suspend fun removeFriendship(other: String) {
        val me = uid ?: return
        net { db.collection("friendships").document(pairId(me, other)).delete().await() }
    }

    // ---- uploading your sessions -----------------------------------------------------------

    /** Uploads sessions that haven't been synced yet (last 60 days) and refreshes this week's totals. */
    suspend fun syncPending(local: LockInRepository, categories: List<CategoryEntity>) {
        val me = uid ?: return
        val all = local.sessions.first()
        val cutoff = System.currentTimeMillis() - 60L * 24 * 3_600_000
        for (session in all.filter { it.syncedAt == 0L && it.startedAt >= cutoff && it.category.isNotBlank() }) {
            uploadSession(me, session, local)
            local.updateSession(session.copy(syncedAt = System.currentTimeMillis()))
        }
        publishWeek(me, all, categories)
    }

    suspend fun deleteRemoteSession(session: SessionEntity, local: LockInRepository, categories: List<CategoryEntity>) {
        val me = uid ?: return
        if (session.syncedAt == 0L) return
        try {
            net { sessionRef(me, session.startedAt.toString()).collection("preview").document("clip").delete().await() }
        } catch (e: Exception) {
            Log.w(TAG, "Could not remove the preview clip", e)
        }
        net { sessionRef(me, session.startedAt.toString()).delete().await() }
        publishWeek(me, local.sessions.first().filter { it.id != session.id }, categories)
    }

    private suspend fun uploadSession(me: String, session: SessionEntity, local: LockInRepository) {
        val data = hashMapOf<String, Any>(
            "category" to session.category,
            "startedAt" to session.startedAt,
            "durationMs" to session.durationMs,
            "goalMs" to session.goalMs,
            "caption" to session.caption,
        )
        local.fileOf(session.thumbFile)?.takeIf { it.exists() }?.let { file ->
            jpegBytes(file, maxSide = 480, quality = 70)?.let { data["thumb"] = Blob.fromBytes(it) }
        }
        net { sessionRef(me, session.startedAt.toString()).set(data).await() }

        // The short preview clip goes in its own document so the feed doesn't download it for every card.
        val clip = session.videoFile?.let { local.fileOf(previewNameOf(it)) }
            ?.takeIf { it.exists() && it.length() in 1..PREVIEW_MAX_BYTES }
        if (clip != null) {
            try {
                net {
                    sessionRef(me, session.startedAt.toString()).collection("preview").document("clip")
                        .set(mapOf("video" to Blob.fromBytes(clip.readBytes()))).await()
                }
            } catch (e: FirebaseFirestoreException) {
                Log.w(TAG, "Preview not uploaded (are the Firestore rules published?)", e)
            } catch (e: TimeoutCancellationException) {
                Log.w(TAG, "Preview upload timed out", e)
            }
        }
    }

    /** The preview clip of a friend's session, or null if it has none. */
    suspend fun loadPreview(session: RemoteSession): ByteArray? =
        net { sessionRef(session.owner.uid, session.id).collection("preview").document("clip").get().await() }
            .getBlob("video")?.toBytes()

    private suspend fun publishWeek(me: String, sessions: List<SessionEntity>, categories: List<CategoryEntity>) {
        val week = computeMyWeek(sessions, categories)
        net {
            db.collection("users").document(me).collection("weeks").document(weekId()).set(
                mapOf(
                    "weekStart" to weekStartMs(),
                    "totalMs" to week.sumOf { it.ms },
                    "byCategory" to week.associate { it.name to it.ms },
                    "colors" to week.associate { it.name to it.color.toLong() },
                ),
            ).await()
        }
    }

    private fun computeMyWeek(sessions: List<SessionEntity>, categories: List<CategoryEntity>): List<CategorySlice> {
        val start = weekStartMs()
        return sessions.filter { it.startedAt >= start }
            .groupBy { it.category }
            .map { (name, list) ->
                CategorySlice(name, categories.firstOrNull { it.name == name }?.color ?: FALLBACK_COLOR, list.sumOf { it.durationMs })
            }
            .sortedByDescending { it.ms }
    }

    // ---- reading friends' data -------------------------------------------------------------

    suspend fun loadLeaderboard(
        friends: List<UserProfile>,
        me: UserProfile,
        local: LockInRepository,
        categories: List<CategoryEntity>,
    ): List<LeaderRow> {
        val mine = computeMyWeek(local.sessions.first(), categories)
        val rows = coroutineScope {
            friends.map { friend ->
                async {
                    val slices = try {
                        val snap = net { db.collection("users").document(friend.uid).collection("weeks").document(weekId()).get().await() }
                        snap.toSlices()
                    } catch (e: Exception) {
                        Log.w(TAG, "No week data for ${friend.username}", e)
                        emptyList()
                    }
                    LeaderRow(friend, slices.sumOf { it.ms }, slices, isMe = false)
                }
            }.awaitAll()
        }
        return (rows + LeaderRow(me, mine.sumOf { it.ms }, mine, isMe = true)).sortedByDescending { it.totalMs }
    }

    suspend fun loadFriendSessions(friends: List<UserProfile>, perFriend: Int = 8): List<RemoteSession> = coroutineScope {
        friends.map { friend ->
            async {
                try {
                    net {
                        db.collection("users").document(friend.uid).collection("sessions")
                            .orderBy("startedAt", Query.Direction.DESCENDING)
                            .limit(perFriend.toLong())
                            .get().await()
                    }.documents.map { doc ->
                        RemoteSession(
                            owner = friend,
                            id = doc.id,
                            category = doc.getString("category").orEmpty(),
                            startedAt = doc.getLong("startedAt") ?: 0L,
                            durationMs = doc.getLong("durationMs") ?: 0L,
                            goalMs = doc.getLong("goalMs") ?: 0L,
                            caption = doc.getString("caption").orEmpty(),
                            thumb = doc.getBlob("thumb")?.toBytes(),
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Could not load sessions of ${friend.username}", e)
                    emptyList()
                }
            }
        }.awaitAll().flatten().sortedByDescending { it.startedAt }
    }

    // ---- kudos -----------------------------------------------------------------------------

    /** Uids of everyone who gave kudos on this session. */
    suspend fun loadKudos(session: RemoteSession): Set<String> =
        net { sessionRef(session.owner.uid, session.id).collection("kudos").get().await() }.documents.map { it.id }.toSet()

    suspend fun setKudos(session: RemoteSession, give: Boolean) {
        val me = uid ?: return
        val ref = sessionRef(session.owner.uid, session.id).collection("kudos").document(me)
        net { if (give) ref.set(mapOf("at" to System.currentTimeMillis())).await() else ref.delete().await() }
    }

    // ---- helpers ---------------------------------------------------------------------------

    private fun sessionRef(owner: String, id: String): DocumentReference =
        db.collection("users").document(owner).collection("sessions").document(id)

    suspend fun loadProfiles(uids: List<String>): Map<String, UserProfile> {
        val wanted = uids.distinct()
        val missing = wanted.filter { !profileCache.containsKey(it) }
        if (missing.isNotEmpty()) {
            coroutineScope {
                missing.map { id ->
                    async {
                        try {
                            val snap = net { db.collection("users").document(id).get().await() }
                            if (snap.exists()) profileCache[id] = snap.toProfile()
                        } catch (e: Exception) {
                            Log.w(TAG, "Could not load profile $id", e)
                        }
                    }
                }.awaitAll()
            }
        }
        return wanted.mapNotNull { id -> profileCache[id]?.let { id to it } }.toMap()
    }

    fun clearProfileCache() = profileCache.clear()

    private fun DocumentSnapshot.toProfile() = UserProfile(
        uid = id,
        username = getString("username").orEmpty(),
        displayName = getString("displayName").orEmpty().ifBlank { getString("username").orEmpty() },
        bio = getString("bio").orEmpty(),
        avatar = getBlob("avatar")?.toBytes(),
    )

    private fun DocumentSnapshot.toSlices(): List<CategorySlice> {
        if (!exists()) return emptyList()
        val totals = get("byCategory") as? Map<*, *> ?: return emptyList()
        val colors = get("colors") as? Map<*, *>
        return totals.mapNotNull { (key, value) ->
            val name = key as? String ?: return@mapNotNull null
            val ms = (value as? Number)?.toLong() ?: return@mapNotNull null
            val color = (colors?.get(name) as? Number)?.toInt() ?: FALLBACK_COLOR
            CategorySlice(name, color, ms)
        }.sortedByDescending { it.ms }
    }

    /** Firestore's await() never returns while offline, so every call gets a deadline. */
    private suspend fun <T> net(block: suspend () -> T): T = withTimeout(NET_TIMEOUT_MS) { block() }

    companion object {
        private const val TAG = "SocialRepository"
        private const val NET_TIMEOUT_MS = 20_000L
        private const val PREVIEW_MAX_BYTES = 800_000L // a Firestore document may hold 1 MiB
        private const val FALLBACK_COLOR = 0xFF9AA5B8.toInt()
        private val USERNAME = Regex("[a-z0-9_]{3,20}")

        fun pairId(a: String, b: String): String = if (a < b) "${a}_$b" else "${b}_$a"

        fun weekId(): String = mondayOf(LocalDate.now()).toString()

        fun weekStartMs(): Long =
            mondayOf(LocalDate.now()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

        /** Downscaled JPEG bytes of an image file, or null if it can't be read. */
        fun jpegBytes(file: File, maxSide: Int, quality: Int): ByteArray? {
            val source = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            val scale = maxSide / maxOf(source.width, source.height).toFloat()
            val bitmap = if (scale < 1f) {
                Bitmap.createScaledBitmap(source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true)
            } else {
                source
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            if (bitmap !== source) bitmap.recycle()
            source.recycle()
            return out.toByteArray()
        }
    }
}
