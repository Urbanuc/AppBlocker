package com.lockin.app.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lockin.app.data.CategoryEntity
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.GoldDeep
import com.lockin.app.ui.theme.Hairline
import com.lockin.app.ui.theme.Ink
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface1
import com.lockin.app.ui.theme.Surface2
import com.lockin.app.ui.theme.Surface3

/** Small caps label above a block, e.g. "CATEGORY". */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = Mist,
        modifier = modifier,
    )
}

@Composable
fun CategoryDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(modifier.size(size).clip(CircleShape).background(color))
}

/** Pill that is tap-to-select and, optionally, long-press-for-more. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun GoldChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) GoldDeep else Surface2)
            .border(BorderStroke(1.dp, if (selected) Gold else Hairline), shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dotColor != null) {
            CategoryDot(dotColor)
            Box(Modifier.size(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) GoldBright else Bone,
        )
    }
}

@Composable
fun GoldButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(60.dp),
        shape = RoundedCornerShape(30.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Gold,
            contentColor = Ink,
            disabledContainerColor = Surface3,
            disabledContentColor = Mist,
        ),
    ) {
        Text(text, style = MaterialTheme.typography.titleLarge)
    }
}

/** Translucent round button used over the camera preview. */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    container: Color = Color.Black.copy(alpha = 0.45f),
    tint: Color = Bone,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(size * 0.45f))
    }
}

fun categoryColor(name: String, categories: List<CategoryEntity>): Color {
    val match = categories.firstOrNull { it.name == name }
    if (match != null) return Color(match.color)
    // Category was deleted: derive a stable colour from the name.
    val fallback = intArrayOf(0xFFB58AD6.toInt(), 0xFFE08FA3.toInt(), 0xFF5FC4BF.toInt(), 0xFFD9D26A.toInt(), 0xFFE39B55.toInt())
    return Color(fallback[(name.hashCode() and Int.MAX_VALUE) % fallback.size])
}

/** Rounded dark card with a title and a one-line subtitle. */
@Composable
fun SectionCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Hairline, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = Bone)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Mist)
        }
        content()
    }
}
