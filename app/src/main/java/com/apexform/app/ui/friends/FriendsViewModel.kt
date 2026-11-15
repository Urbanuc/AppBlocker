package com.apexform.app.ui.friends

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.apexform.app.container
import com.apexform.app.data.SettingsStore
import com.apexform.app.friends.BlockedUser
import com.apexform.app.friends.FeedEntry
import com.apexform.app.friends.Friend
import com.apexform.app.friends.FriendRequest
import com.apexform.app.friends.FriendsException
import com.apexform.app.friends.FriendsRepository
import com.apexform.app.friends.Profile
import com.apexform.app.friends.SharedStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class BoardSort(val label: String) { SESSIONS("Sessions"), REPS("Reps"), STREAK("Streak") }

data class FriendsUi(
    /** Switched on in settings. */
    val enabled: Boolean = false,
    /** Built with google-services.json. */
    val available: Boolean = false,
    val loading: Boolean = false,
    val busy: Boolean = false,
    val profile: Profile? = null,
    val friends: List<Friend> = emptyList(),
    val incoming: List<FriendRequest> = emptyList(),
    val outgoing: List<FriendRequest> = emptyList(),
    val blocked: List<BlockedUser> = emptyList(),
    val board: List<SharedStats> = emptyList(),
    val sort: BoardSort = BoardSort.SESSIONS,
    val feed: List<FeedEntry> = emptyList(),
    val message: String? = null,
)

class FriendsViewModel(
    private val friends: FriendsRepository,
    private val settings: SettingsStore,
) : ViewModel() {

    private val state = MutableStateFlow(FriendsUi(available = friends.available))

    val ui: StateFlow<FriendsUi> = combine(state, settings.state) { s, prefs ->
        s.copy(
            enabled = prefs.friendsEnabled,
            board = when (s.sort) {
                BoardSort.SESSIONS -> s.board.sortedWith(compareByDescending<SharedStats> { it.weekSessions }.thenByDescending { it.weekReps })
                BoardSort.REPS -> s.board.sortedByDescending { it.weekReps }
                BoardSort.STREAK -> s.board.sortedByDescending { it.streak }
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), state.value)

    fun enable() {
        settings.update { it.copy(friendsEnabled = true) }
        refresh()
    }

    /** Loads everything from the server. Called when the tab opens and after every change. */
    fun refresh() {
        if (!settings.state.value.friendsEnabled || !friends.available) return
        viewModelScope.launch {
            state.update { it.copy(loading = true) }
            try {
                val profile = friends.profile()
                if (profile == null) {
                    state.update { FriendsUi(available = true, sort = it.sort, message = it.message) }
                    return@launch
                }
                runCatching { friends.syncStats() }
                val list = friends.friends()
                val board = friends.leaderboard(list)
                state.update {
                    it.copy(
                        loading = false,
                        profile = profile,
                        friends = list,
                        incoming = friends.incomingRequests(),
                        outgoing = friends.outgoingRequests(),
                        blocked = friends.blocked(),
                        board = board,
                        feed = board.flatMap { s -> s.recent }.sortedByDescending { e -> e.finishedAt }.take(30),
                    )
                }
            } catch (e: Exception) {
                state.update { it.copy(loading = false, message = "Could not load. Check your connection.") }
            }
        }
    }

    private fun act(success: String? = null, block: suspend () -> Unit) {
        viewModelScope.launch {
            state.update { it.copy(busy = true) }
            try {
                block()
                state.update { it.copy(busy = false, message = success) }
                refresh()
            } catch (e: FriendsException) {
                state.update { it.copy(busy = false, message = e.message) }
            } catch (e: Exception) {
                state.update { it.copy(busy = false, message = "That did not work. Check your connection.") }
            }
        }
    }

    fun signUp(username: String) = act { friends.signUp(username) }
    fun sendRequest(codeOrUsername: String) = act("Request sent") { friends.sendRequest(codeOrUsername) }
    fun accept(request: FriendRequest) = act { friends.accept(request) }
    fun decline(request: FriendRequest) = act { friends.deleteRequest(request) }
    fun remove(friend: Friend) = act("Removed ${friend.username}") { friends.removeFriend(friend.uid) }
    fun block(uid: String, username: String) = act("Blocked $username") { friends.block(uid, username) }
    fun unblock(user: BlockedUser) = act { friends.unblock(user.uid) }
    fun setShareDetails(friend: Friend, share: Boolean) = act { friends.setShareDetails(friend.uid, share) }

    fun leave() = act("Your online data was deleted") {
        friends.leaveAndDelete()
        settings.update { it.copy(friendsEnabled = false) }
        state.value = FriendsUi(available = friends.available)
    }

    fun setSort(sort: BoardSort) = state.update { it.copy(sort = sort) }
    fun messageShown() = state.update { it.copy(message = null) }

    companion object {
        val Factory = viewModelFactory {
            initializer { FriendsViewModel(container.friends, container.settings) }
        }
    }
}
