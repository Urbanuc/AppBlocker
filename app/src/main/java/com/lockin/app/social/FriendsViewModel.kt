package com.lockin.app.social

import android.app.Activity
import android.app.Application
import android.util.Log
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import com.lockin.app.LockInApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class Stage { NotConfigured, Loading, SignedOut, NeedsUsername, Ready }

data class FriendsState(
    val stage: Stage,
    val me: UserProfile? = null,
    val leaderboard: List<LeaderRow> = emptyList(),
    val friends: List<UserProfile> = emptyList(),
    val incoming: List<UserProfile> = emptyList(),
    val outgoing: List<UserProfile> = emptyList(),
    val feed: List<RemoteSession> = emptyList(),
    /** RemoteSession.key -> uids that gave kudos. */
    val kudos: Map<String, Set<String>> = emptyMap(),
    val busy: Boolean = false,
    /** One-line error or hint shown on the screen. */
    val message: String? = null,
    /** Result of the last "add friend" search, shown in the dialog. */
    val searchResult: SearchResult? = null,
)

sealed interface SearchResult {
    data object NotFound : SearchResult
    data object IsMe : SearchResult
    data class Found(val profile: UserProfile, val relation: FriendKind?) : SearchResult
}

class FriendsViewModel(app: Application) : AndroidViewModel(app) {

    private val container = app as LockInApplication
    private val social = container.social
    private val local = container.repository

    private val _state = MutableStateFlow(
        FriendsState(stage = if (social == null) Stage.NotConfigured else Stage.Loading),
    )
    val state: StateFlow<FriendsState> = _state.asStateFlow()

    private var entries: List<FriendEntry> = emptyList()

    init {
        refresh()
    }

    /** Reloads everything: sign-in state, uploads anything pending, then friends, leaderboard and feed. */
    fun refresh() {
        val repo = social ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            try {
                load(repo)
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) report(e) else throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    private suspend fun load(repo: SocialRepository) {
        if (repo.uid == null) {
            _state.update { it.copy(stage = Stage.SignedOut, me = null) }
            return
        }
        val me = repo.fetchMyProfile()
        if (me == null || me.username.isBlank()) {
            _state.update { it.copy(stage = Stage.NeedsUsername, me = null) }
            return
        }
        val categories = local.categories.first()
        repo.syncPending(local, categories)

        entries = repo.loadFriendEntries()
        val friends = entries.filter { it.kind == FriendKind.Friend }.map { it.profile }
        val leaderboard = repo.loadLeaderboard(friends, me, local, categories)
        val feed = repo.loadFriendSessions(friends)
        _state.update {
            it.copy(
                stage = Stage.Ready,
                me = me,
                friends = friends,
                incoming = entries.filter { e -> e.kind == FriendKind.Incoming }.map { e -> e.profile },
                outgoing = entries.filter { e -> e.kind == FriendKind.Outgoing }.map { e -> e.profile },
                leaderboard = leaderboard,
                feed = feed,
            )
        }
    }

    fun signIn(activity: Activity) {
        val repo = social ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            try {
                repo.signInWithGoogle(activity)
                load(repo)
            } catch (e: GetCredentialCancellationException) {
                // The user closed the account picker: nothing to report.
            } catch (e: GetCredentialException) {
                Log.w(TAG, "Sign-in failed", e)
                _state.update {
                    it.copy(message = "Google sign-in failed (${e.type.substringAfterLast('.')}). Check the SHA-1 and google-services.json steps in the README.")
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) report(e) else throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun signOut() {
        social?.signOut()
        entries = emptyList()
        _state.value = FriendsState(stage = Stage.SignedOut)
    }

    fun claimUsername(raw: String) {
        val repo = social ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            try {
                val profile = container.prefs.profile.value
                val avatar = profile.avatarFile?.let { java.io.File(container.filesDir, it) }
                when (repo.claimUsername(raw, profile, avatar)) {
                    ClaimResult.Ok -> load(repo)
                    ClaimResult.Invalid -> _state.update { it.copy(message = "Use 3-20 letters, numbers or underscores.") }
                    ClaimResult.Taken -> _state.update { it.copy(message = "That username is taken. Try another one.") }
                }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) report(e) else throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    // ---- friends ---------------------------------------------------------------------------

    fun search(raw: String) {
        val repo = social ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, searchResult = null) }
            try {
                val found = repo.findByUsername(raw)
                val result = when {
                    found == null -> SearchResult.NotFound
                    found.uid == repo.uid -> SearchResult.IsMe
                    else -> SearchResult.Found(found, entries.firstOrNull { it.profile.uid == found.uid }?.kind)
                }
                _state.update { it.copy(searchResult = result) }
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) report(e) else throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    fun clearSearch() = _state.update { it.copy(searchResult = null) }

    fun sendRequest(other: UserProfile) = act { repo ->
        // If they already asked us, adding them back simply accepts.
        if (entries.any { it.profile.uid == other.uid && it.kind == FriendKind.Incoming }) repo.acceptRequest(other.uid)
        else repo.sendRequest(other.uid)
        _state.update { it.copy(searchResult = null) }
    }

    fun accept(other: UserProfile) = act { repo -> repo.acceptRequest(other.uid) }

    fun remove(other: UserProfile) = act { repo -> repo.removeFriendship(other.uid) }

    /** Runs a friend-list change, then reloads. */
    private fun act(block: suspend (SocialRepository) -> Unit) {
        val repo = social ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, message = null) }
            try {
                block(repo)
                load(repo)
            } catch (e: CancellationException) {
                if (e is TimeoutCancellationException) report(e) else throw e
            } catch (e: Exception) {
                report(e)
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }

    // ---- kudos -----------------------------------------------------------------------------

    fun loadKudos(session: RemoteSession) {
        val repo = social ?: return
        if (_state.value.kudos.containsKey(session.key)) return
        viewModelScope.launch {
            try {
                val givers = repo.loadKudos(session)
                _state.update { it.copy(kudos = it.kudos + (session.key to givers)) }
            } catch (e: CancellationException) {
                if (e !is TimeoutCancellationException) throw e
            } catch (e: Exception) {
                Log.w(TAG, "Kudos load failed", e)
            }
        }
    }

    fun toggleKudos(session: RemoteSession) {
        val repo = social ?: return
        val me = repo.uid ?: return
        val before = _state.value.kudos[session.key].orEmpty()
        val give = me !in before
        // Show the change straight away, undo it if the server says no.
        val after = if (give) before + me else before - me
        _state.update { it.copy(kudos = it.kudos + (session.key to after)) }
        viewModelScope.launch {
            try {
                repo.setKudos(session, give)
            } catch (e: CancellationException) {
                _state.update { it.copy(kudos = it.kudos + (session.key to before)) }
                if (e !is TimeoutCancellationException) throw e
            } catch (e: Exception) {
                _state.update { it.copy(kudos = it.kudos + (session.key to before)) }
                report(e)
            }
        }
    }

    // ---- preview clips ---------------------------------------------------------------------

    /** Local file of a friend's preview clip (downloaded once, then cached), or null if there is none. */
    suspend fun previewFile(session: RemoteSession): File? {
        val repo = social ?: return null
        val dir = File(container.cacheDir, "friend_previews").also { it.mkdirs() }
        val file = File(dir, "${session.owner.uid}_${session.id}.mp4")
        if (file.exists() && file.length() > 0) return file
        return try {
            val bytes = repo.loadPreview(session) ?: return null
            withContext(Dispatchers.IO) { file.writeBytes(bytes) }
            file
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) null else throw e
        } catch (e: Exception) {
            Log.w(TAG, "Preview load failed", e)
            null
        }
    }

    // ---- errors ----------------------------------------------------------------------------

    private fun report(e: Throwable) {
        Log.w(TAG, "Friends error", e)
        val text = when {
            e is TimeoutCancellationException -> "Couldn't reach the server. Check your connection and try again."
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                "Permission denied. Did you publish firestore.rules in the Firebase console? (see README)"
            e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
                "Firebase is unreachable right now. Try again in a moment."
            else -> e.message ?: "Something went wrong."
        }
        _state.update { it.copy(message = text) }
    }

    private companion object {
        const val TAG = "FriendsViewModel"
    }
}
