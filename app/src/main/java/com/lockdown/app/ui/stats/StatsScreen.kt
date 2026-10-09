package com.lockdown.app.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.LockdownState
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.engine.RewardsCalc
import com.lockdown.app.ui.components.SectionTitle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun StatsScreen(state: LockdownState) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { LockdownStore.evaluateLimitDays(context) } }
    }
    val summary = RewardsCalc.summarize(state)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Stats", style = MaterialTheme.typography.headlineMedium) }
        item { SectionTitle("Rewards") }
        item { StreakCards(summary) }
        item { PushupTotals(summary) }
        item { BadgeGrid(summary.badges) }
    }
}
