package com.lockin.app.ui.stats

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.lockin.app.data.Profile
import com.lockin.app.ui.common.formatClock
import com.lockin.app.ui.common.formatDuration
import com.lockin.app.ui.session.fieldColors
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.GoldDeep
import com.lockin.app.ui.theme.Hairline
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Serif
import com.lockin.app.ui.theme.Surface1
import com.lockin.app.ui.theme.Surface2
import java.io.File

@Composable
fun Avatar(profile: Profile, size: Dp, modifier: Modifier = Modifier, previewUri: Uri? = null) {
    val context = LocalContext.current
    val file = remember(profile.avatarFile) {
        profile.avatarFile?.let { File(context.filesDir, it) }?.takeIf { it.exists() }
    }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(GoldDeep)
            .border(1.dp, Gold.copy(alpha = 0.5f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            previewUri != null -> AsyncImage(previewUri, null, Modifier.size(size), contentScale = ContentScale.Crop)
            file != null -> AsyncImage(file, null, Modifier.size(size), contentScale = ContentScale.Crop)
            else -> Text(
                text = profile.name.trim().firstOrNull()?.uppercase() ?: "?",
                fontFamily = Serif,
                fontSize = (size.value * 0.46f).sp,
                color = GoldBright,
            )
        }
    }
}

@Composable
fun ProfileHeader(
    profile: Profile,
    longestMs: Long,
    totalMs: Long,
    onEdit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(profile, 76.dp)
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(profile.name, style = MaterialTheme.typography.headlineMedium, color = Bone, maxLines = 1)
                Text(
                    text = profile.bio.ifBlank { "Add a short bio" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Mist,
                    maxLines = 2,
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit profile", tint = Mist)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            HeaderStat("Longest session", if (longestMs > 0) formatClock(longestMs) else "-", Modifier.weight(1f))
            HeaderStat("Total time", if (totalMs > 0) formatDuration(totalMs) else "-", Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeaderStat(label: String, value: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Hairline, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Mist)
        Text(value, style = MaterialTheme.typography.headlineSmall, color = Bone)
    }
}

@Composable
fun EditProfileDialog(
    profile: Profile,
    onDismiss: () -> Unit,
    onSave: (name: String, bio: String, newAvatar: Uri?) -> Unit,
) {
    var name by remember { mutableStateOf(if (profile.name == Profile.DEFAULT_NAME) "" else profile.name) }
    var bio by remember { mutableStateOf(profile.bio) }
    var picked by remember { mutableStateOf<Uri?>(null) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) picked = uri
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface2,
        titleContentColor = Bone,
        title = { Text("Edit profile", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(profile.copy(name = name.ifBlank { profile.name }), 64.dp, previewUri = picked)
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = {
                        pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) { Text("Change photo", color = Gold) }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors(),
                )
                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it.take(120).replace('\n', ' ') },
                    label = { Text("Bio") },
                    placeholder = { Text("What are you working towards?") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    colors = fieldColors(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, bio, picked) }) { Text("Save", color = Gold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = Mist) } },
    )
}
