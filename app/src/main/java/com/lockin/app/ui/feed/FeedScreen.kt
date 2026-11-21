package com.lockin.app.ui.feed

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lockin.app.MainViewModel
import com.lockin.app.data.CategoryEntity
import com.lockin.app.data.SessionEntity
import com.lockin.app.lockIn
import com.lockin.app.ui.common.CategoryDot
import com.lockin.app.ui.common.categoryColor
import com.lockin.app.ui.common.displayCategory
import com.lockin.app.ui.common.formatClock
import com.lockin.app.ui.common.formatDateTime
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.BigNumberStyle
import com.lockin.app.ui.theme.Danger
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.Hairline
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface1
import com.lockin.app.ui.theme.Surface2
import kotlin.math.abs

@Composable
fun FeedScreen(vm: MainViewModel, mode: Int, onMode: (Int) -> Unit, onOpen: (Long) -> Unit) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    var deleteTarget by remember { mutableStateOf<SessionEntity?>(null) }
    val listState = rememberLazyListState()

    // Only the card nearest the middle of the screen plays, like a reel feed.
    val playingId by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo
                .filter { it.key is Long }
                .minByOrNull { abs(it.offset + it.size / 2 - middle) }
                ?.key as? Long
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
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Feed", style = MaterialTheme.typography.displaySmall, color = Bone)
                    Text(
                        text = if (sessions.isEmpty()) "Your focus sessions will live here."
                        else "${sessions.size} session${if (sessions.size == 1) "" else "s"} · long-press a card to delete",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Mist,
                    )
                }
                FeedModeSwitch(mode, onMode)
            }
        }
        if (sessions.isEmpty()) {
            item(key = "empty") { EmptyFeed() }
        }
        items(sessions, key = { it.id }) { session ->
            SessionCard(
                session = session,
                categories = categories,
                playing = session.id == playingId,
                onOpen = { onOpen(session.id) },
                onDelete = { deleteTarget = session },
            )
        }
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = Surface2,
            titleContentColor = Bone,
            textContentColor = Mist,
            title = { Text("Delete this session?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("${formatClock(target.durationMs)} of ${displayCategory(target.category)} and its video will be removed for good.") },
            confirmButton = {
                TextButton(onClick = { vm.discardSession(target.id); deleteTarget = null }) {
                    Text("Delete", color = Danger)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Keep", color = Mist) } },
        )
    }
}

@Composable
private fun EmptyFeed() {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Videocam, contentDescription = null, tint = Mist, modifier = Modifier.size(40.dp))
        Text("Nothing here yet", style = MaterialTheme.typography.titleLarge, color = Bone)
        Text(
            "Finish a session and its timelapse shows up here.",
            style = MaterialTheme.typography.bodyMedium,
            color = Mist,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SessionCard(
    session: SessionEntity,
    categories: List<CategoryEntity>,
    playing: Boolean,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { context.lockIn.repository }
    val video = remember(session.videoFile) { repo.fileOf(session.videoFile)?.takeIf { it.exists() } }
    val thumb = remember(session.thumbFile) { repo.fileOf(session.thumbFile)?.takeIf { it.exists() } }
    val shape = RoundedCornerShape(24.dp)

    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Hairline, shape),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f).background(Surface2)) {
            if (thumb != null) {
                AsyncImage(
                    model = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            if (playing && video != null) {
                LoopingVideo(file = video, modifier = Modifier.matchParentSize(), crop = true, muted = true)
            }
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.78f),
                        ),
                    ),
            )
            Text(
                text = formatClock(session.durationMs),
                style = BigNumberStyle.copy(fontSize = 56.sp, lineHeight = 60.sp),
                color = Bone,
                modifier = Modifier.align(Alignment.BottomStart).padding(20.dp),
            )
            // Taps and long-presses go on a Compose layer above the video view.
            Box(
                Modifier
                    .matchParentSize()
                    .combinedClickable(onClick = onOpen, onLongClick = onDelete),
            )
        }

        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryDot(categoryColor(session.category, categories))
            Spacer(Modifier.size(8.dp))
            Column(Modifier.weight(1f)) {
                Text(displayCategory(session.category), style = MaterialTheme.typography.titleMedium, color = Bone)
                Text(formatDateTime(session.startedAt), style = MaterialTheme.typography.bodySmall, color = Mist)
            }
            if (video != null) {
                IconButton(onClick = { shareSession(context, session) }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Gold)
                }
            }
        }
        if (session.caption.isNotBlank()) {
            Text(
                text = session.caption,
                style = MaterialTheme.typography.bodyLarge,
                color = Bone,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            )
        } else {
            Spacer(Modifier.height(12.dp))
        }
    }
}
