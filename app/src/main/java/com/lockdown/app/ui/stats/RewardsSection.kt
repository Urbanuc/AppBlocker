package com.lockdown.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lockdown.app.engine.Badge
import com.lockdown.app.engine.BadgeKind
import com.lockdown.app.engine.RewardSummary
import com.lockdown.app.ui.components.SectionCard
import com.lockdown.app.ui.theme.LockdownColors

@Composable
fun StreakCards(summary: RewardSummary) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        StreakCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.LocalFireDepartment,
            accent = LockdownColors.Warning,
            value = summary.studyStreak,
            label = "day study streak",
            footnote = "Best: ${summary.bestStudyStreak}",
        )
        StreakCard(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Shield,
            accent = LockdownColors.Unlock,
            value = summary.limitStreak,
            label = "days under limits",
            footnote = when (summary.todayUnderLimits) {
                null -> "No limits set"
                true -> "Today: on track"
                false -> "Today: limit hit"
            },
        )
    }
}

@Composable
private fun StreakCard(
    modifier: Modifier,
    icon: ImageVector,
    accent: Color,
    value: Int,
    label: String,
    footnote: String,
) {
    SectionCard(modifier = modifier, container = accent.copy(alpha = 0.12f)) {
        Icon(icon, contentDescription = null, tint = accent)
        Spacer(Modifier.height(6.dp))
        Text("$value", style = MaterialTheme.typography.displaySmall, color = accent)
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        Text(footnote, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PushupTotals(summary: RewardSummary) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FitnessCenter, contentDescription = null, tint = LockdownColors.Unlock)
            Spacer(Modifier.width(10.dp))
            Text("Push-ups", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(14.dp))
        Row {
            Total("Today", summary.pushupsToday, Modifier.weight(1f))
            Total("This week", summary.pushupsWeek, Modifier.weight(1f))
            Total("All time", summary.pushupsAllTime, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Best day: ${summary.bestPushupDay} · Study sessions finished: ${summary.sessionsCompleted}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Total(label: String, value: Int, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BadgeGrid(badges: List<Badge>) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = LockdownColors.Warning)
            Spacer(Modifier.width(10.dp))
            Text(
                "Badges · ${badges.count { it.earned }} of ${badges.size}",
                style = MaterialTheme.typography.titleMedium,
            )
        }
        Spacer(Modifier.height(12.dp))
        badges.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                pair.forEach { BadgeTile(it, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BadgeTile(badge: Badge, modifier: Modifier) {
    val accent = when (badge.kind) {
        BadgeKind.PUSHUPS -> LockdownColors.Unlock
        BadgeKind.STUDY -> LockdownColors.Primary
        BadgeKind.LIMITS -> LockdownColors.Warning
    }
    val icon = when (badge.kind) {
        BadgeKind.PUSHUPS -> Icons.Rounded.FitnessCenter
        BadgeKind.STUDY -> Icons.Rounded.MenuBook
        BadgeKind.LIMITS -> Icons.Rounded.Shield
    }
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(12.dp)
            .alpha(if (badge.earned) 1f else 0.45f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).background(accent.copy(alpha = if (badge.earned) 0.25f else 0.1f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (badge.earned) accent else MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(6.dp))
        Text(badge.title, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
        Text(
            if (badge.earned) badge.description else badge.progress,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
