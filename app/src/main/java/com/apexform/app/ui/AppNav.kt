package com.apexform.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.apexform.app.ui.friends.FriendsScreen
import com.apexform.app.ui.onboarding.OnboardingScreen
import com.apexform.app.ui.onboarding.OnboardingViewModel
import com.apexform.app.ui.plan.DayScreen
import com.apexform.app.ui.plan.ExerciseEditScreen
import com.apexform.app.ui.plan.ImportPlanScreen
import com.apexform.app.ui.plan.SharePlanScreen
import com.apexform.app.ui.plan.LibraryScreen
import com.apexform.app.ui.plan.NewPlanScreen
import com.apexform.app.ui.plan.PlanScreen
import com.apexform.app.ui.plan.PlansScreen
import com.apexform.app.ui.progress.ProgressScreen
import com.apexform.app.ui.progress.SessionDetailScreen
import com.apexform.app.ui.settings.SettingsScreen
import com.apexform.app.ui.theme.ApexColors
import com.apexform.app.ui.today.TodayScreen
import com.apexform.app.ui.workout.WorkoutScreen

object Routes {
    const val TODAY = "today"
    const val PLAN = "plan"
    const val PROGRESS = "progress"
    const val FRIENDS = "friends"
    const val SETTINGS = "settings"
    const val NEW_PLAN = "newPlan"
    const val PLAN_DETAIL = "plan/{planId}"
    const val SHARE_PLAN = "sharePlan/{planId}"
    const val IMPORT_PLAN = "importPlan"
    const val DAY = "day/{dayId}"
    const val LIBRARY = "library/{dayId}"
    const val WORKOUT = "workout/{sessionId}"
    const val EXERCISE = "exercise/{exerciseId}?new={new}"
    const val SESSION = "session/{sessionId}"

    fun planDetail(planId: Long) = "plan/$planId"
    fun sharePlan(planId: Long) = "sharePlan/$planId"
    fun day(dayId: Long) = "day/$dayId"
    fun library(dayId: Long) = "library/$dayId"
    fun workout(sessionId: Long) = "workout/$sessionId"
    fun exercise(exerciseId: Long, new: Boolean = false) = "exercise/$exerciseId?new=$new"
    fun session(sessionId: Long) = "session/$sessionId"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, "Today", Icons.Rounded.Home),
    Tab(Routes.PLAN, "Plan", Icons.AutoMirrored.Rounded.List),
    Tab(Routes.PROGRESS, "Progress", Icons.Rounded.Star),
    Tab(Routes.FRIENDS, "Friends", Icons.Rounded.Person),
)

@Composable
fun ApexApp(onboarding: OnboardingViewModel = viewModel(factory = OnboardingViewModel.Factory)) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

    // Fresh install: onboarding first. `null` = still loading, show nothing rather than flash a screen.
    val needsOnboarding by onboarding.needed.collectAsStateWithLifecycle()
    var openEditorFor by rememberSaveable { mutableStateOf<Long?>(null) }
    when (needsOnboarding) {
        null -> {
            Box(Modifier.fillMaxSize().background(ApexColors.Background))
            return
        }

        true -> {
            Scaffold(containerColor = ApexColors.Background) { padding ->
                Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                    OnboardingScreen(onboarding) { planId, openEditor -> if (openEditor) openEditorFor = planId }
                }
            }
            return
        }

        else -> Unit
    }
    // "Build your own plan" lands directly in the editor of the new plan.
    LaunchedEffect(openEditorFor) {
        openEditorFor?.let { planId ->
            nav.navigate(Routes.PLAN)
            nav.navigate(Routes.planDetail(planId))
            openEditorFor = null
        }
    }

    Scaffold(
        containerColor = ApexColors.Background,
        bottomBar = { if (tabs.any { it.route == route }) BottomBar(nav, route) },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.TODAY,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
            enterTransition = { fadeIn(tween(200)) },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(200)) },
            popExitTransition = { fadeOut(tween(120)) },
        ) {
            composable(Routes.TODAY) {
                TodayScreen(
                    onOpenWorkout = { nav.navigate(Routes.workout(it)) },
                    onOpenPlans = {
                        nav.navigate(Routes.PLAN) {
                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                )
            }
            composable(Routes.PLAN) {
                PlansScreen(
                    onOpenPlan = { nav.navigate(Routes.planDetail(it)) },
                    onNewPlan = { nav.navigate(Routes.NEW_PLAN) },
                )
            }
            composable(Routes.NEW_PLAN) {
                NewPlanScreen(
                    onBack = { nav.popBackStack() },
                    onCreated = { nav.navigate(Routes.planDetail(it)) { popUpTo(Routes.PLAN) } },
                    onImport = { nav.navigate(Routes.IMPORT_PLAN) },
                )
            }
            composable(
                Routes.PLAN_DETAIL,
                arguments = listOf(navArgument("planId") { type = NavType.LongType }),
            ) {
                PlanScreen(
                    onBack = { nav.popBackStack() },
                    onOpenDay = { nav.navigate(Routes.day(it)) },
                    onShare = { nav.navigate(Routes.sharePlan(it)) },
                )
            }
            composable(
                Routes.SHARE_PLAN,
                arguments = listOf(navArgument("planId") { type = NavType.LongType }),
            ) {
                SharePlanScreen(onBack = { nav.popBackStack() })
            }
            composable(Routes.IMPORT_PLAN) {
                ImportPlanScreen(
                    onBack = { nav.popBackStack() },
                    onImported = { nav.navigate(Routes.planDetail(it)) { popUpTo(Routes.IMPORT_PLAN) { inclusive = true } } },
                )
            }
            composable(
                Routes.DAY,
                arguments = listOf(navArgument("dayId") { type = NavType.LongType }),
            ) {
                DayScreen(
                    onBack = { nav.popBackStack() },
                    onEditExercise = { nav.navigate(Routes.exercise(it)) },
                    onAddExercise = { nav.navigate(Routes.library(it)) },
                )
            }
            composable(
                Routes.LIBRARY,
                arguments = listOf(navArgument("dayId") { type = NavType.LongType }),
            ) {
                LibraryScreen(
                    onBack = { nav.popBackStack() },
                    // The new exercise opens in its editor; Back from there returns to the day.
                    onAdded = { nav.navigate(Routes.exercise(it, new = true)) { popUpTo(Routes.LIBRARY) { inclusive = true } } },
                )
            }
            composable(Routes.PROGRESS) {
                ProgressScreen(onOpenSession = { nav.navigate(Routes.session(it)) })
            }
            composable(Routes.FRIENDS) {
                FriendsScreen(
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onPreviewPlan = { nav.navigate(Routes.IMPORT_PLAN) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBack = { nav.popBackStack() })
            }
            composable(
                Routes.WORKOUT,
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) {
                WorkoutScreen(onExit = { nav.popBackStack(Routes.TODAY, inclusive = false) })
            }
            composable(
                Routes.EXERCISE,
                arguments = listOf(
                    navArgument("exerciseId") { type = NavType.LongType },
                    navArgument("new") { type = NavType.BoolType; defaultValue = false },
                ),
            ) {
                ExerciseEditScreen(onBack = { nav.popBackStack() })
            }
            composable(
                Routes.SESSION,
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType }),
            ) {
                SessionDetailScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}

@Composable
private fun BottomBar(nav: NavHostController, route: String?) {
    NavigationBar(containerColor = ApexColors.Background) {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = route == tab.route,
                onClick = {
                    nav.navigate(tab.route) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(tab.label, fontWeight = FontWeight.SemiBold) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = ApexColors.Accent,
                    selectedTextColor = ApexColors.Accent,
                    indicatorColor = ApexColors.AccentDim,
                    unselectedIconColor = ApexColors.TextDim,
                    unselectedTextColor = ApexColors.TextDim,
                ),
            )
        }
    }
}
