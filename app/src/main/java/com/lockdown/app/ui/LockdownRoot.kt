package com.lockdown.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.lockdown.app.data.LockdownStore
import com.lockdown.app.ui.components.rememberNow
import com.lockdown.app.ui.home.HomeScreen
import com.lockdown.app.ui.limits.LimitsScreen
import com.lockdown.app.ui.study.StudyScreen
import com.lockdown.app.ui.onboarding.OnboardingScreen
import com.lockdown.app.ui.onboarding.rememberPermissionStatus

enum class Tab(val label: String, val icon: ImageVector) {
    Home("Home", Icons.Outlined.Home),
    Study("Study", Icons.Outlined.School),
    Limits("Limits", Icons.Outlined.Timer),
    Stats("Stats", Icons.Outlined.BarChart),
}

@Composable
fun LockdownRoot() {
    val state by LockdownStore.state.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    var showSetup by rememberSaveable { mutableStateOf(false) }

    if (!state.onboardingDone || showSetup) {
        BackHandler(enabled = state.onboardingDone) { showSetup = false }
        OnboardingScreen(
            firstRun = !state.onboardingDone,
            onDone = {
                LockdownStore.update { it.copy(onboardingDone = true) }
                showSetup = false
            },
        )
        return
    }

    val now = rememberNow()
    val permissions = rememberPermissionStatus()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (tab) {
                Tab.Home -> HomeScreen(
                    state = state,
                    now = now,
                    permissions = permissions,
                    onOpenSetup = { showSetup = true },
                    onOpenTab = { tab = it },
                )
                Tab.Study -> StudyScreen(state, now)
                Tab.Limits -> LimitsScreen(state)
                else -> Placeholder(tab.label)
            }
        }
    }
}

@Composable
private fun Placeholder(title: String) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(
            "Coming in the next build.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
