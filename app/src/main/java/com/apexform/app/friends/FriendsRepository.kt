package com.apexform.app.friends

import android.content.Context
import com.apexform.app.data.WorkoutRepository
import com.apexform.app.data.weekdayList
import com.apexform.app.domain.Stats
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.time.LocalDate

data class Profile(val uid: String, val username: String, val friendCode: String)

data class Friend(val uid: String, val username: String, val shareDetails: Boolean)

data class FriendRequest(val id: String, val fromUid: String, val toUid: String, val fromUsername: String, val toUsername: String)

data class BlockedUser(val uid: String, val username: String)

/** What a friend (or you) publishes. Nothing else ever leaves the phone. */
data class SharedStats(
    val uid: String,
    val username: String,
    val weekSessions: Int,
    val weekReps: Int,
    val streak: Int,
    val totalSessions: Int,
    val recent: List<FeedEntry>,
)

data class FeedEntry(val username: String, val dayName: String, val finishedAt: Long, val details: List<String> = emptyList())

/** A plan a friend offered. [code] is an ordinary share code and is validated like any import. */
data class PlanShare(val id: String, val fromUid: String, val fromUsername: String, val planName: String, val code: String)

class FriendsException(message: String) : Exception(message)

/**
 * Optional online part of the app, backed by Firebase Auth (anonymous) and Firestore.
 *
 * Nothing here runs unless the user turned Friends on, and nothing works unless the app was built
 * with a google-services.json ([available]). The matching security rules are in `firestore.rules`.
 *
 * Collections:
 * - `users/{uid}`                    username, usernameLower, friendCode
 * - `users/{uid}/friends/{friendUid}` username, since, shareDetails (do I show this friend exact reps?)
 * - `users/{uid}/blocked/{otherUid}`  username
 * - `usernames/{lower}`, `codes/{code}` → uid (lookup + uniqueness)
 * - `requests/{from}_{to}`           pending friend request
 * - `stats/{uid}`                    username, sessions, reps, streak, last finished workouts (friends only)
 * - `details/{uid}`                  exact reps of the last workout (only friends with shareDetails)
 * - `planShares/{id}`                a plan one user sent to one chosen friend (readable by those two only)
 */
class FriendsRepository(private val context: Context, private val repo: WorkoutRepository) {

    /** False when the app was built without google-services.json. */
    val available: Boolean get() = FirebaseApp.getApps(context).isNotEmpty()

    private val auth get() = FirebaseAuth.getInstance()
    private val db get() = FirebaseFirestore.getInstance()
    private val uid: String? get() = if (available) auth.currentUser?.uid else null

    private fun users() = db.collection("users")
    private fun requests() = db.collection("requests")
    private fun friendDoc(owner: String, friend: String) = users().document(owner).collection("friends").document(friend)
    private fun blockedDoc(owner: String, other: String) = users().document(owner).collection("blocked").document(other)

    // ---- Account ---------------------------------------------------------------------------

    suspend fun profile(): Profile? {
        val me = uid ?: return null
        val doc = users().document(me).get().await()
        if (!doc.exists()) return null
        return Profile(me, doc.getString("username").orEmpty(), doc.getString("friendCode").orEmpty())
    }

    /** Creates the anonymous account and claims [username]. No e-mail, name or location involved. */
    suspend fun signUp(username: String): Profile {
        val name = username.trim()
        if (!USERNAME.matches(name)) throw FriendsException("Use 3–20 letters, digits or _")
        val me = auth.currentUser?.uid ?: auth.signInAnonymously().await().user?.uid
            ?: throw FriendsException("Could not sign in")
        val lower = name.lowercase()
        val code = newCode()
        val taken = runCatching { db.collection("usernames").document(lower).get().await().exists() }
            .getOrElse { throw FriendsException("Could not reach the server. Check your connection.") }
        if (taken) throw FriendsException("That username is taken")
        try {
            db.runTransaction { tx ->
                val nameRef = db.collection("usernames").document(lower)
                val codeRef = db.collection("codes").document(code)
                if (tx.get(nameRef).exists()) throw FriendsException("That username is taken")
                if (tx.get(codeRef).exists()) throw FriendsException("Please try again")
                tx.set(nameRef, mapOf("uid" to me))
                tx.set(codeRef, mapOf("uid" to me))
                tx.set(
                    users().document(me),
                    mapOf(
                        "username" to name,
                        "usernameLower" to lower,
                        "friendCode" to code,
                        "createdAt" to System.currentTimeMillis(),
                    ),
                )
                null
            }.await()
        } catch (e: Exception) {
            throw FriendsException(friendlyMessage(e))
        }
        val profile = Profile(me, name, code)
        syncStats()
        return profile
    }

    private fun newCode(): String = (1..6).map { CODE_CHARS.random() }.joinToString("")

    /** Leaves the feature: deletes every online document of this user, then the account itself. */
    suspend fun leaveAndDelete() {
        val me = uid ?: return
        val profile = profile()
        users().document(me).collection("friends").get().await().documents.forEach { doc ->
            runCatching { friendDoc(doc.id, me).delete().await() }
            doc.reference.delete().await()
        }
        users().document(me).collection("blocked").get().await().documents.forEach { it.reference.delete().await() }
        requests().whereEqualTo("from", me).get().await().documents.forEach { it.reference.delete().await() }
        requests().whereEqualTo("to", me).get().await().documents.forEach { it.reference.delete().await() }
        db.collection("planShares").whereEqualTo("from", me).get().await().documents.forEach { it.reference.delete().await() }
        db.collection("planShares").whereEqualTo("to", me).get().await().documents.forEach { it.reference.delete().await() }
        db.collection("stats").document(me).delete().await()
        db.collection("details").document(me).delete().await()
        if (profile != null) {
            runCatching { db.collection("usernames").document(profile.username.lowercase()).delete().await() }
            runCatching { db.collection("codes").document(profile.friendCode).delete().await() }
        }
        users().document(me).delete().await()
        runCatching { auth.currentUser?.delete()?.await() }
        auth.signOut()
    }

    // ---- Friends and requests --------------------------------------------------------------

    suspend fun friends(): List<Friend> {
        val me = uid ?: return emptyList()
        return users().document(me).collection("friends").get().await().documents.map {
            Friend(it.id, it.getString("username").orEmpty(), it.getBoolean("shareDetails") ?: false)
        }.sortedBy { it.username.lowercase() }
    }

    suspend fun blocked(): List<BlockedUser> {
        val me = uid ?: return emptyList()
        return users().document(me).collection("blocked").get().await().documents.map {
            BlockedUser(it.id, it.getString("username").orEmpty())
        }
    }

    suspend fun incomingRequests(): List<FriendRequest> {
        val me = uid ?: return emptyList()
        return requests().whereEqualTo("to", me).get().await().documents.map(::toRequest)
    }

    suspend fun outgoingRequests(): List<FriendRequest> {
        val me = uid ?: return emptyList()
        return requests().whereEqualTo("from", me).get().await().documents.map(::toRequest)
    }

    private fun toRequest(doc: DocumentSnapshot) = FriendRequest(
        id = doc.id,
        fromUid = doc.getString("from").orEmpty(),
        toUid = doc.getString("to").orEmpty(),
        fromUsername = doc.getString("fromUsername").orEmpty(),
        toUsername = doc.getString("toUsername").orEmpty(),
    )

    /** Sends a request to a friend code or username. Nothing is shared until it is accepted. */
    suspend fun sendRequest(codeOrUsername: String) {
        val me = profile() ?: throw FriendsException("Create your username first")
        val input = codeOrUsername.trim()
        if (input.isEmpty()) throw FriendsException("Enter a friend code or username")

        val byCode = db.collection("codes").document(input.uppercase()).get().await()
        val target = byCode.getString("uid")
            ?: db.collection("usernames").document(input.lowercase()).get().await().getString("uid")
            ?: throw FriendsException("Nobody found with that code or username")
        if (target == me.uid) throw FriendsException("That is you")
        if (friendDoc(me.uid, target).get().await().exists()) throw FriendsException("You are already friends")
        if (blockedDoc(me.uid, target).get().await().exists()) throw FriendsException("You blocked this person. Unblock first.")

        val targetName = users().document(target).get().await().getString("username").orEmpty()

        // They already asked me: accepting is what both sides want.
        val reverse = requests().document("${target}_${me.uid}").get().await()
        if (reverse.exists()) {
            accept(toRequest(reverse))
            return
        }
        try {
            requests().document("${me.uid}_$target").set(
                mapOf(
                    "from" to me.uid,
                    "to" to target,
                    "fromUsername" to me.username,
                    "toUsername" to targetName,
                    "createdAt" to System.currentTimeMillis(),
                ),
            ).await()
        } catch (e: Exception) {
            throw FriendsException("Could not send the request")
        }
    }

    suspend fun accept(request: FriendRequest) {
        val me = profile() ?: return
        val now = System.currentTimeMillis()
        val batch = db.batch()
        batch.set(
            friendDoc(me.uid, request.fromUid),
            mapOf("username" to request.fromUsername, "since" to now, "shareDetails" to false),
        )
        batch.set(
            friendDoc(request.fromUid, me.uid),
            mapOf("username" to me.username, "since" to now, "shareDetails" to false),
        )
        batch.delete(requests().document(request.id))
        batch.commit().await()
        syncStats()
    }

    /** Declines an incoming request or cancels an outgoing one. */
    suspend fun deleteRequest(request: FriendRequest) {
        requests().document(request.id).delete().await()
    }

    suspend fun removeFriend(friendUid: String) {
        val me = uid ?: return
        val batch = db.batch()
        batch.delete(friendDoc(me, friendUid))
        batch.delete(friendDoc(friendUid, me))
        batch.commit().await()
    }

    /** Blocks someone: the friendship ends and they can no longer send requests. */
    suspend fun block(otherUid: String, username: String) {
        val me = uid ?: return
        val batch = db.batch()
        batch.set(blockedDoc(me, otherUid), mapOf("username" to username, "at" to System.currentTimeMillis()))
        batch.delete(friendDoc(me, otherUid))
        batch.delete(friendDoc(otherUid, me))
        for (id in listOf("${me}_$otherUid", "${otherUid}_$me")) {
            val ref = requests().document(id)
            if (ref.get().await().exists()) batch.delete(ref)
        }
        batch.commit().await()
    }

    suspend fun unblock(otherUid: String) {
        val me = uid ?: return
        blockedDoc(me, otherUid).delete().await()
    }

    /** Per friend opt-in: may this friend see the exact reps of my last workout? */
    suspend fun setShareDetails(friendUid: String, share: Boolean) {
        val me = uid ?: return
        friendDoc(me, friendUid).update("shareDetails", share).await()
        syncStats()
    }

    // ---- Sharing a plan with one friend ----------------------------------------------------

    /**
     * Offers a plan to exactly one friend. It is only ever called from the Share screen when the
     * user taps that friend; nothing is shared automatically and nothing is public.
     */
    suspend fun sharePlan(friend: Friend, planName: String, code: String) {
        val me = profile() ?: throw FriendsException("Create your username first")
        if (code.length > MAX_SHARE_CODE) throw FriendsException("This plan is too large to send")
        try {
            db.collection("planShares").document().set(
                mapOf(
                    "from" to me.uid,
                    "to" to friend.uid,
                    "fromUsername" to me.username,
                    "planName" to planName.take(60),
                    "code" to code,
                    "createdAt" to System.currentTimeMillis(),
                ),
            ).await()
        } catch (e: Exception) {
            throw FriendsException("Could not send the plan")
        }
    }

    /** Plans friends offered to this user and that are still waiting for an answer. */
    suspend fun incomingPlanShares(): List<PlanShare> {
        val me = uid ?: return emptyList()
        return db.collection("planShares").whereEqualTo("to", me).get().await().documents.map {
            PlanShare(
                id = it.id,
                fromUid = it.getString("from").orEmpty(),
                fromUsername = it.getString("fromUsername").orEmpty().take(40),
                planName = it.getString("planName").orEmpty().take(60),
                code = it.getString("code").orEmpty(),
            )
        }
    }

    /** Removes an offer once it was accepted or declined. */
    suspend fun deletePlanShare(id: String) {
        if (uid == null) return
        db.collection("planShares").document(id).delete().await()
    }

    // ---- Shared stats ----------------------------------------------------------------------

    /**
     * Publishes this user's numbers. Only username, sessions, total reps, streak and the names of
     * recently finished workouts are written; exact reps go to a separate document that is only
     * filled while at least one friend has "share exact reps" switched on. Notes are never sent.
     */
    suspend fun syncStats() {
        val me = profile() ?: return
        val sessions = repo.getFinishedSessions()
        val logs = repo.getAllLogs()
        val today = LocalDate.now()
        val week = Stats.weeks(sessions, logs, 1, today).first()
        val training = repo.getActiveDays().flatMap { it.weekdayList() }.toSet()
        val recent = sessions.take(RECENT).map { mapOf("dayName" to it.dayName, "finishedAt" to (it.finishedAt ?: it.startedAt)) }

        db.collection("stats").document(me.uid).set(
            mapOf(
                "username" to me.username,
                "weekStart" to week.start.toString(),
                "weekSessions" to week.sessions,
                "weekReps" to week.reps,
                "streak" to Stats.streak(sessions, training, today),
                "totalSessions" to sessions.size,
                "recent" to recent,
                "updatedAt" to System.currentTimeMillis(),
            ),
        ).await()

        val sharing = friends().any { it.shareDetails }
        val last = sessions.firstOrNull()
        val lines = if (sharing && last != null) {
            logs.filter { it.sessionId == last.id }.groupBy { it.exerciseName }.map { (name, sets) ->
                "$name ${sets.sortedBy { it.setIndex }.joinToString("/") { it.actual.toString() }}"
            }
        } else {
            emptyList()
        }
        db.collection("details").document(me.uid).set(
            mapOf("finishedAt" to (last?.finishedAt ?: 0L), "lines" to lines),
        ).await()
    }

    /** Stats of everyone on the board: the user plus all accepted friends. */
    suspend fun leaderboard(friends: List<Friend>): List<SharedStats> {
        val me = profile() ?: return emptyList()
        val thisWeek = Stats.weekStart(LocalDate.now()).toString()
        return (listOf(me.uid to me.username) + friends.map { it.uid to it.username }).mapNotNull { (id, name) ->
            val doc = runCatching { db.collection("stats").document(id).get().await() }.getOrNull()
            val current = doc?.getString("weekStart") == thisWeek
            val details = if (id == me.uid) null else runCatching { db.collection("details").document(id).get().await() }.getOrNull()
            val detailLines = (details?.get("lines") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val detailAt = details?.getLong("finishedAt") ?: 0L
            SharedStats(
                uid = id,
                username = doc?.getString("username") ?: name,
                weekSessions = if (current) doc?.getLong("weekSessions")?.toInt() ?: 0 else 0,
                weekReps = if (current) doc?.getLong("weekReps")?.toInt() ?: 0 else 0,
                streak = doc?.getLong("streak")?.toInt() ?: 0,
                totalSessions = doc?.getLong("totalSessions")?.toInt() ?: 0,
                recent = (doc?.get("recent") as? List<*>).orEmpty().mapNotNull { item ->
                    val map = item as? Map<*, *> ?: return@mapNotNull null
                    val at = (map["finishedAt"] as? Number)?.toLong() ?: return@mapNotNull null
                    FeedEntry(
                        username = doc?.getString("username") ?: name,
                        dayName = map["dayName"] as? String ?: "a workout",
                        finishedAt = at,
                        details = if (at == detailAt) detailLines else emptyList(),
                    )
                },
            )
        }
    }

    private fun friendlyMessage(e: Exception): String = when {
        e is FriendsException -> e.message ?: "Something went wrong"
        e.cause is FriendsException -> e.cause?.message ?: "Something went wrong"
        else -> "Could not reach the server. Check your connection."
    }

    private companion object {
        val USERNAME = Regex("^[A-Za-z0-9_]{3,20}$")
        const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        const val RECENT = 5
        const val MAX_SHARE_CODE = 60_000
    }
}
