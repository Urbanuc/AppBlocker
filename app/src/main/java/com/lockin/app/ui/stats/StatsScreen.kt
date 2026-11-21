package com.lockin.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lockin.app.MainViewModel
import com.lockin.app.ui.common.GoldChip
import com.lockin.app.ui.common.SectionCard
import com.lockin.app.ui.common.categoryColor
import com.lockin.app.ui.common.formatDuration
import com.lockin.app.ui.theme.BigNumberStyle
import com.lockin.app.ui.theme.Bone
import com.lockin.app.ui.theme.Gold
import com.lockin.app.ui.theme.GoldBright
import com.lockin.app.ui.theme.Hairline
import com.lockin.app.ui.theme.Ink
import com.lockin.app.ui.theme.Mist
import com.lockin.app.ui.theme.Surface1
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun StatsScreen(vm: MainViewModel) {
    val sessions by vm.sessions.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val overall = remember(sessions, today) { computeStats(sessions, today) }
    val stats = remember(sessions, filter, today) {
        val selected = filter
        if (selected == null) overall else computeStats(sessions.filter { it.category == selected }, today)
    }
    // Include categories that were deleted but still have sessions.
    val chipNames = remember(categories, sessions) {
        (categories.map { it.name } + sessions.map { it.category }).filter { it.isNotBlank() }.distinct()
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Box(Modifier.padding(horizontal = 24.dp)) {
            ProfileHeader(profile, overall.longestMs, overall.totalMs, onEdit = { editing = true })
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "all") { GoldChip("All", selected = filter == null, onClick = { filter = null }) }
            items(chipNames, key = { it }) { name ->
                GoldChip(
                    label = name,
                    selected = filter == name,
                    dotColor = categoryColor(name, categories),
                    onClick = { filter = name },
                )
            }
        }

        Row(
            Modifier.padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatTile("Sessions", stats.sessionCount.toString(), Modifier.weight(1f))
            StatTile("Total time", if (stats.totalMs > 0) formatDuration(stats.totalMs) else "0m", Modifier.weight(1f))
            StatTile("Daily avg", if (stats.dailyAvgMs > 0) formatDuration(stats.dailyAvgMs) else "0m", Modifier.weight(1f))
        }

        Box(Modifier.padding(horizontal = 24.dp)) { StreakCard(stats) }

        Box(Modifier.padding(horizontal = 24.dp)) {
            SectionCard("Focus calendar", "Last 4 months · darker to brighter gold the more you studied") {
                Heatmap(stats.perDay, today)
            }
        }

        Box(Modifier.padding(horizontal = 24.dp)) {
            SectionCard("This week", "Cumulative focus time, Monday to Sunday") {
                WeeklyChart(stats.thisWeekCumulative, stats.lastWeekCumulative)
            }
        }

        Spacer(Modifier.size(8.dp))
    }

    if (editing) {
        EditProfileDialog(
            profile = profile,
            onDismiss = { editing = false },
            onSave = { name, bio, avatar ->
                vm.saveProfile(name, bio, avatar)
                editing = false
            },
        )
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(Surface1)
            .border(1.dp, Hairline, shape)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = Mist, maxLines = 1)
        Text(value, style = BigNumberStyle.copy(fontSize = 26.sp, lineHeight = 30.sp), color = Bone, maxLines = 1)
    }
}

@Composable
private fun StreakCard(stats: Stats) {
    val today = LocalDate.now()
    SectionCard("Streak", "Days in a row with at least 25 minutes of focus") {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (stats.currentStreak > 0) GoldBright else Mist,
                    modifier = Modifier.size(40.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stats.currentStreak.toString(),
                        style = BigNumberStyle.copy(fontSize = 52.sp, lineHeight = 56.sp),
                        color = if (stats.currentStreak > 0) GoldBright else Bone,
                    )
                    Text(
                        if (stats.currentStreak == 1) "day streak" else "day streak",
                        style = MaterialTheme.typography.bodySmall,
                        color = Mist,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("BEST", style = MaterialTheme.typography.labelSmall, color = Mist)
                    Text(
                        "${stats.bestStreak} ${if (stats.bestStreak == 1) "day" else "days"}",
                        style = MaterialTheme.typography.titleLarge,
                        color = Bone,
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                stats.last7.forEach { (day, ms) ->
                    DayDot(
                        letter = day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                        done = ms >= STREAK_MIN_MS,
                        isToday = day == today,
                    )
                }
            }
        }
    }
}

@Composable
private fun DayDot(letter: String, done: Boolean, isToday: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (done) Gold else Ink)
                .border(1.dp, if (done) Gold else if (isToday) Mist else Hairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Rounded.Check, contentDescription = null, tint = Ink, modifier = Modifier.size(18.dp))
        }
        Text(letter, style = MaterialTheme.typography.labelSmall, color = if (isToday) Bone else Mist)
    }
}
