package com.apexform.app.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.apexform.app.ui.friends.FriendsScreen
import com.apexform.app.ui.plan.ExerciseEditScreen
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
    const val WORKOUT = "workout/{sessionId}"
    const val EXERCISE = "exercise/{exerciseId}"
    const val SESSION = "session/{sessionId}"

    fun planDetail(planId: Long) = "plan/$planId"
    fun workout(sessionId: Long) = "workout/$sessionId"
    fun exercise(exerciseId: Long) = "exercise/$exerciseId"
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
fun ApexApp() {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route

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
                )
            }
            composable(
                Routes.PLAN_DETAIL,
                arguments = listOf(navArgument("planId") { type = NavType.LongType }),
            ) {
                PlanScreen(
                    onBack = { nav.popBackStack() },
                    onEditExercise = { nav.navigate(Routes.exercise(it)) },
                )
            }
            composable(Routes.PROGRESS) {
                ProgressScreen(onOpenSession = { nav.navigate(Routes.session(it)) })
            }
            composable(Routes.FRIENDS) {
                FriendsScreen(onOpenSettings = { nav.navigate(Routes.SETTINGS) })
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
                arguments = listOf(navArgument("exerciseId") { type = NavType.LongType }),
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
