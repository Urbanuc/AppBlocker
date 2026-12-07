package com.apexform.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.apexform.app.ui.theme.ApexColors
import java.net.URLEncoder

/** YouTube search for an exercise's form, e.g. "Wall sit form". */
fun howToUrl(exerciseName: String): String =
    "https://www.youtube.com/results?search_query=" + URLEncoder.encode("${exerciseName.trim()} form", "UTF-8")

/** "How to": opens a YouTube search for the exercise in the browser or the YouTube app. */
@Composable
fun HowToButton(exerciseName: String, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    TextButton(
        onClick = { runCatching { uriHandler.openUri(howToUrl(exerciseName)) } },
        enabled = exerciseName.isNotBlank(),
        modifier = modifier,
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = ApexColors.Accent, modifier = Modifier.size(20.dp))
        Text(" How to", color = ApexColors.Accent, fontWeight = FontWeight.SemiBold)
    }
}
