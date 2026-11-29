package com.lockin.app.ui.feed

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockin.app.social.FriendsState
import com.lockin.app.social.FriendsViewModel
import com.lockin.app.social.RemoteSession
import com.lockin.app.social.Stage
import com.lockin.app.ui.common.CategoryDot
import com.lockin.app.ui.common.GoldChip
import com.lockin.app.ui.common.categoryColor
import com.lockin.app.ui.common.formatClock
import com.lockin.app.ui.common.formatDateTime
import com.lockin.app.ui.friends.PersonAvatar
import com.lockin.app.ui.friends.rememberJpeg
import com.lockin.app.ui.theme.BigNumberStyle
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.Hairline
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface1
import com.lockin.app.ui.theme.Surface2

/** "Mine | Friends" switch shown at the top of both feeds. */
@Composable
fun FeedModeSwitch(mode: Int, onMode: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GoldChip("Mine", selected = mode == 0, onClick = { onMode(0) })
        GoldChip("Friends", selected = mode == 1, onClick = { onMode(1) })
    }
}

@Composable
fun FriendsFeed(vm: FriendsViewModel, mode: Int, onMode: (Int) -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        if (state.stage == Stage.Ready && !state.busy) vm.refresh()
    }

    val listState = rememberLazyListState()
    // Like "Mine": only the card nearest the middle of the screen plays its preview.
    val playingKey by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            val sessionKeys = state.feed.map { it.key }.toSet()
            info.visibleItemsInfo
                .filter { (it.key as? String) in sessionKeys }
                .minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - middle) }
                ?.key as? String
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Feed", style = MaterialTheme.typography.displaySmall, color = Bone)
                        Text(
                            "What your friends are working on",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Mist,
                        )
                    }
                    if (state.stage == Stage.Ready) {
                        IconButton(onClick = vm::refresh, enabled = !state.busy) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Mist)
                        }
                    }
                }
                FeedModeSwitch(mode, onMode)
            }
        }
        when {
            state.stage != Stage.Ready -> item(key = "info") {
                InfoBlock(
                    "Friends' sessions appear here",
                    when (state.stage) {
                        Stage.NotConfigured -> "Set up Firebase first - see the Friends tab for the steps."
                        Stage.Loading -> "Loading…"
                        else -> "Sign in on the Friends tab and add some friends."
                    },
                )
            }
            state.feed.isEmpty() -> item(key = "empty") {
                InfoBlock("Nothing yet", "When a friend finishes a session it shows up here. Add friends from the Friends tab.")
            }
            else -> items(state.feed, key = { it.key }) { session ->
                RemoteSessionCard(session, state, vm, playing = session.key == playingKey)
            }
        }
    }
}

@Composable
private fun InfoBlock(title: String, body: String) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = Bone)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = Mist)
    }
}

@Composable
private fun RemoteSessionCard(session: RemoteSession, state: FriendsState, vm: FriendsViewModel, playing: Boolean) {
    LaunchedEffect(session.key) { vm.loadKudos(session) }
    var clip by remember(session.key) { mutableStateOf<java.io.File?>(null) }
    LaunchedEffect(playing) {
        if (playing && clip == null) clip = vm.previewFile(session)
    }
    val givers = state.kudos[session.key].orEmpty()
    val gaveKudos = state.me?.uid?.let { it in givers } ?: false
    val thumb = rememberJpeg(session.thumb)
    val shape = RoundedCornerShape(24.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Hairline, shape),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PersonAvatar(session.owner, 38.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(session.owner.displayName, style = MaterialTheme.typography.titleMedium, color = Bone, maxLines = 1)
                Text(formatDateTime(session.startedAt), style = MaterialTheme.typography.bodySmall, color = Mist)
            }
        }

        Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f).background(Surface2)) {
            if (thumb != null) {
                Image(thumb, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            clip?.let { file ->
                if (playing) LoopingVideo(file = file, modifier = Modifier.fillMaxSize(), crop = true, muted = true)
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f))),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                Text(
                    text = formatClock(session.durationMs),
                    style = BigNumberStyle.copy(fontSize = 56.sp, lineHeight = 60.sp),
                    color = Bone,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryDot(categoryColor(session.category, emptyList()))
                    Spacer(Modifier.size(8.dp))
                    Text(session.category, style = MaterialTheme.typography.titleMedium, color = Bone)
                }
            }
        }

        if (session.caption.isNotBlank()) {
            Text(
                text = session.caption,
                style = MaterialTheme.typography.bodyLarge,
                color = Bone,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp),
            )
        }
        Row(
            Modifier
                .padding(start = 8.dp, top = 4.dp, bottom = 6.dp)
                .clip(RoundedCornerShape(50))
                .clickable { vm.toggleKudos(session) }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (gaveKudos) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (gaveKudos) "Remove kudos" else "Give kudos",
                tint = if (gaveKudos) GoldBright else Mist,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = when {
                    givers.isEmpty() -> "Give kudos"
                    givers.size == 1 -> "1 kudos"
                    else -> "${givers.size} kudos"
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (gaveKudos) GoldBright else Mist,
            )
        }
    }
}
