package com.lockin.app.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.lockin.app.MainViewModel
import com.lockin.app.session.LiveSession
import com.lockin.app.session.Phase
import com.lockin.app.social.FriendsViewModel
import com.lockin.app.ui.feed.FeedScreen
import com.lockin.app.ui.feed.FriendsFeed
import com.lockin.app.ui.feed.FullscreenViewer
import com.lockin.app.ui.friends.FriendsScreen
import com.lockin.app.ui.session.SessionScreen
import com.lockin.app.ui.stats.StatsScreen
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.GoldDeep
import com.lockin.app.ui.theme.Mist

enum class Tab(val label: String, val icon: ImageVector) {
    Session("Session", Icons.Rounded.Timer),
    Feed("Feed", Icons.Rounded.ViewAgenda),
    Stats("Stats", Icons.Rounded.BarChart),
    Friends("Friends", Icons.Rounded.Group),
}

@Composable
fun LockInApp(vm: MainViewModel = viewModel(), friendsVm: FriendsViewModel = viewModel()) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var feedMode by rememberSaveable { mutableIntStateOf(0) } // 0 = my sessions, 1 = friends
    var openId by rememberSaveable { mutableStateOf<Long?>(null) }
    val live by LiveSession.state.collectAsStateWithLifecycle()
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    // While a session is counting down, recording or being summarised the whole screen belongs to it.
    val sessionBusy = live.phase != Phase.IDLE
    val tab = if (sessionBusy) Tab.Session else Tab.entries[tabIndex]

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!sessionBusy) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        Tab.entries.forEachIndexed { index, t ->
                            NavigationBarItem(
                                selected = index == tabIndex,
                                onClick = { tabIndex = index },
                                icon = { Icon(t.icon, contentDescription = t.label) },
                                label = { Text(t.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = GoldBright,
                                    selectedTextColor = Gold,
                                    indicatorColor = GoldDeep,
                                    unselectedIconColor = Mist,
                                    unselectedTextColor = Mist,
                                ),
                            )
                        }
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (tab) {
                    Tab.Session -> SessionScreen(vm)
                    Tab.Feed -> if (feedMode == 0) {
                        FeedScreen(vm, mode = feedMode, onMode = { feedMode = it }, onOpen = { openId = it })
                    } else {
                        FriendsFeed(friendsVm, mode = feedMode, onMode = { feedMode = it })
                    }
                    Tab.Stats -> StatsScreen(vm)
                    Tab.Friends -> FriendsScreen(friendsVm)
                }
            }
        }

        // Fullscreen playback sits above everything, including the bottom bar.
        val open = openId?.let { id -> sessions.firstOrNull { it.id == id } }
        if (open != null && !sessionBusy) {
            FullscreenViewer(
                session = open,
                categories = categories,
                onClose = { openId = null },
                onDelete = {
                    vm.discardSession(open.id)
                    openId = null
                },
            )
        }
    }
}
