package com.lockdown.app.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.LockdownState
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.data.ScreenTime
import com.lockdown.app.data.UsageRepository
import com.lockdown.app.engine.RewardsCalc
import com.lockdown.app.ui.components.BigButton
import com.lockdown.app.ui.components.SectionCard
import com.lockdown.app.ui.components.SectionTitle
import com.lockdown.app.ui.onboarding.rememberPermissionStatus
import com.lockdown.app.util.Perms
import com.lockdown.app.util.startFirst
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun StatsScreen(state: LockdownState) {
    val context = LocalContext.current
    val permissions = rememberPermissionStatus()
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { runCatching { LockdownStore.evaluateLimitDays(context) } }
    }
    val screenTime by produceState<ScreenTime?>(null, permissions.usageAccess) {
        if (!permissions.usageAccess) return@produceState
        while (true) {
            value = withContext(Dispatchers.IO) { runCatching { UsageRepository.screenTime(context) }.getOrNull() }
            delay(60_000L)
        }
    }
    val summary = RewardsCalc.summarize(state)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Text("Stats", style = MaterialTheme.typography.headlineMedium) }

        val data = screenTime
        when {
            !permissions.usageAccess -> item {
                SectionCard {
                    Text("Screen time needs Usage access", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Settings → Apps → ⋮ → Special access → Usage data access → Lockdown → On.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    BigButton("Grant Usage access", onClick = {
                        LockdownStore.grantSettingsGrace()
                        context.startFirst(Perms.usageAccessIntents(context))
                    })
                }
            }
            data == null -> item {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            else -> {
                item { TodayCard(data) }
                item { WeekChart(data) }
                item { AppUsageList(data) }
            }
        }

        item { SectionTitle("Rewards") }
        item { StreakCards(summary) }
        item { PushupTotals(summary) }
        item { BadgeGrid(summary.badges) }
    }
}
