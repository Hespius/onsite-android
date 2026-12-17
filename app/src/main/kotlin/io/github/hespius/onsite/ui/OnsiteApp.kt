package io.github.hespius.onsite.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.calendar.CalendarScreen
import io.github.hespius.onsite.ui.goals.GoalsScreen
import io.github.hespius.onsite.ui.home.HomeScreen
import io.github.hespius.onsite.ui.settings.SettingsScreen

private enum class Destination(
    val route: String,
    @param:StringRes val label: Int,
    val icon: ImageVector,
) {
    HOME("home", R.string.nav_home, Icons.Filled.Home),
    CALENDAR("calendar", R.string.nav_calendar, Icons.Filled.CalendarMonth),
    GOALS("goals", R.string.nav_goals, Icons.Filled.Flag),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings),
}

@Composable
fun OnsiteApp() {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    fun navigate(destination: Destination) =
        navController.navigate(destination.route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Destination.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = current == destination.route,
                        onClick = { navigate(destination) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.label)) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(navController, startDestination = Destination.HOME.route, modifier = Modifier.padding(padding)) {
            composable(Destination.HOME.route) {
                HomeScreen(onOpenGoals = { navigate(Destination.GOALS) }, onOpenSettings = { navigate(Destination.SETTINGS) })
            }
            composable(Destination.CALENDAR.route) { CalendarScreen() }
            composable(Destination.GOALS.route) { GoalsScreen() }
            composable(Destination.SETTINGS.route) { SettingsScreen() }
        }
    }
}
