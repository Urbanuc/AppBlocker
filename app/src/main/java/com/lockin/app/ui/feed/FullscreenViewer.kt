package com.lockin.app.ui.feed

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lockin.app.data.CategoryEntity
import com.lockin.app.data.SessionEntity
import com.lockin.app.lockIn
import com.lockin.app.ui.common.CategoryDot
import com.lockin.app.ui.common.RoundIconButton
import com.lockin.app.ui.common.categoryColor
import com.lockin.app.ui.common.displayCategory
import com.lockin.app.ui.common.formatClock
import com.lockin.app.ui.common.formatDateTime
import com.lockin.app.ui.theme.BigNumberStyle
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Danger
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface2

/** Full-screen playback with sound. Tap the video to pause / resume. */
@Composable
fun FullscreenViewer(
    session: SessionEntity,
    categories: List<CategoryEntity>,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val repo = remember { context.lockIn.repository }
    val video = remember(session.videoFile) { repo.fileOf(session.videoFile)?.takeIf { it.exists() } }
    val thumb = remember(session.thumbFile) { repo.fileOf(session.thumbFile)?.takeIf { it.exists() } }
    var playing by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }

    BackHandler(onBack = onClose)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (video != null) {
            LoopingVideo(
                file = video,
                modifier = Modifier.matchParentSize(),
                crop = false,
                muted = false,
                playing = playing,
            )
        } else if (thumb != null) {
            AsyncImage(
                model = thumb,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.matchParentSize(),
            )
        }

        Box(
            Modifier
                .matchParentSize()
                .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {
                    playing = !playing
                },
        )

        Box(
            Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))),
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(260.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))),
        )

        if (!playing && video != null) {
            Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = "Paused",
                tint = Bone.copy(alpha = 0.9f),
                modifier = Modifier.align(Alignment.Center).size(88.dp),
            )
        }

        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundIconButton(Icons.Rounded.Close, "Close", onClick = onClose)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (video != null) {
                        RoundIconButton(Icons.Rounded.Share, "Share", onClick = { shareSession(context, session) })
                    }
                    RoundIconButton(Icons.Rounded.Delete, "Delete", tint = Danger, onClick = { confirmDelete = true })
                }
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = formatClock(session.durationMs),
                style = BigNumberStyle.copy(fontSize = 72.sp, lineHeight = 76.sp),
                color = Bone,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryDot(categoryColor(session.category, categories))
                Spacer(Modifier.size(8.dp))
                Text(displayCategory(session.category), style = MaterialTheme.typography.titleMedium, color = Bone)
                Text(
                    "  ·  ${formatDateTime(session.startedAt)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Bone.copy(alpha = 0.7f),
                )
            }
            if (session.caption.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(session.caption, style = MaterialTheme.typography.bodyLarge, color = Bone)
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Surface2,
            titleContentColor = Bone,
            textContentColor = Mist,
            title = { Text("Delete this session?", style = MaterialTheme.typography.headlineSmall) },
            text = { Text("${formatClock(session.durationMs)} of ${displayCategory(session.category)} and its video will be removed for good.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("Delete", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep", color = Mist) } },
        )
    }
}
