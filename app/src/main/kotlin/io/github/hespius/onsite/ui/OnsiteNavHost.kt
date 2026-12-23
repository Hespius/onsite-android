package io.github.hespius.onsite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.navArgument
import io.github.hespius.onsite.ui.report.ReportViewModel
import java.time.YearMonth

/**
 * Every screen the host can show, as slots, so the navigation can be tested without Hilt (ADR 0007).
 * [OnsiteApp] fills them with the real routes.
 */
class OnsiteScreens(
    val setup: @Composable (onFinish: () -> Unit) -> Unit,
    val home: @Composable (onOpenGoals: () -> Unit, onOpenSettings: () -> Unit, onOpenDetection: () -> Unit, onOpenOffice: () -> Unit) -> Unit,
    val calendar: @Composable (onOpenReport: (YearMonth) -> Unit, onOpenPro: () -> Unit, modifier: Modifier) -> Unit,
    val settings: @Composable (
        onOpenOffice: () -> Unit,
        onOpenGoals: () -> Unit,
        onOpenNotifications: () -> Unit,
        onOpenAppearance: () -> Unit,
        onOpenPrivacy: () -> Unit,
        onOpenDetection: () -> Unit,
        onOpenPro: () -> Unit,
        modifier: Modifier,
    ) -> Unit,
    val goals: @Composable (onBack: () -> Unit) -> Unit,
    val office: @Composable (onBack: () -> Unit) -> Unit,
    val notifications: @Composable (onBack: () -> Unit) -> Unit,
    val privacy: @Composable (onBack: () -> Unit) -> Unit,
    val appearance: @Composable (onBack: () -> Unit, onOpenPro: () -> Unit) -> Unit,
    val detection: @Composable (onBack: () -> Unit) -> Unit,
    val pro: @Composable (onBack: () -> Unit) -> Unit,
    val report: @Composable (month: String, onBack: () -> Unit, onOpenPro: () -> Unit) -> Unit,
)

private val TabRoutes = NavTab.entries.map { it.route }.toSet()

/**
 * The graph of the app and its floating navigation pill.
 *
 * Home, Calendar and Settings are tabs, switched with their state saved. Sub-screens are pushed over the tab that
 * opened them, so back always returns there. Every push and pop is tied to the screen that asked for it, so a double
 * tap (or a second call in the same frame) cannot push twice or pop past the tab.
 */
@Composable
fun OnsiteNavHost(
    navController: NavHostController,
    showSetup: Boolean,
    detectionAtRisk: Boolean,
    screens: OnsiteScreens,
    modifier: Modifier = Modifier,
) {
    val current by navController.currentBackStackEntryAsState()
    val route = current?.destination?.route
    val density = LocalDensity.current
    var clearance by remember { mutableStateOf(NavPillClearance) }
    // Nothing above the screens sets the content colour, so a Text without colour would be black. The root gives every tab and the
    // setup the colour that reads on the background; surfaces, cards, buttons and scaffolds set their own.
    CompositionLocalProvider(
        LocalNavPillClearance provides clearance,
        LocalContentColor provides MaterialTheme.colorScheme.onBackground,
    ) {
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            NavHost(
                navController = navController,
                startDestination = if (showSetup) Routes.SETUP else Routes.HOME,
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(Routes.SETUP) { entry ->
                    screens.setup { navController.finishSetup(entry) }
                }
                composable(Routes.HOME) { entry ->
                    TabFrame {
                        screens.home(
                            { navController.push(entry, Routes.GOALS) },
                            { navController.selectTab(NavTab.SETTINGS) },
                            { navController.push(entry, Routes.DETECTION) },
                            { navController.push(entry, Routes.OFFICE) },
                        )
                    }
                }
                composable(Routes.CALENDAR) { entry ->
                    TabFrame {
                        screens.calendar(
                            { month -> navController.push(entry, Routes.report(month)) },
                            { navController.push(entry, Routes.PRO) },
                            Modifier.padding(bottom = LocalNavPillClearance.current),
                        )
                    }
                }
                composable(Routes.REPORT, arguments = listOf(navArgument(ReportViewModel.MONTH_ARG) { type = NavType.StringType })) { entry ->
                    screens.report(
                        entry.arguments?.getString(ReportViewModel.MONTH_ARG).orEmpty(),
                        { navController.popFrom(entry) },
                        { navController.push(entry, Routes.PRO) },
                    )
                }
                composable(Routes.SETTINGS) { entry ->
                    TabFrame {
                        screens.settings(
                            { navController.push(entry, Routes.OFFICE) },
                            { navController.push(entry, Routes.GOALS) },
                            { navController.push(entry, Routes.NOTIFICATIONS) },
                            { navController.push(entry, Routes.APPEARANCE) },
                            { navController.push(entry, Routes.PRIVACY) },
                            { navController.push(entry, Routes.DETECTION) },
                            { navController.push(entry, Routes.PRO) },
                            Modifier,
                        )
                    }
                }
                subScreen(Routes.GOALS, navController, screens.goals)
                subScreen(Routes.OFFICE, navController, screens.office)
                subScreen(Routes.NOTIFICATIONS, navController, screens.notifications)
                subScreen(Routes.PRIVACY, navController, screens.privacy)
                composable(Routes.APPEARANCE) { entry ->
                    screens.appearance({ navController.popFrom(entry) }, { navController.push(entry, Routes.PRO) })
                }
                subScreen(Routes.DETECTION, navController, screens.detection)
                subScreen(Routes.PRO, navController, screens.pro)
            }
            if (route in TabRoutes) {
                FloatingNavPill(
                    selectedRoute = route,
                    settingsBadge = detectionAtRisk,
                    onSelect = navController::selectTab,
                    modifier =
                        Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(
                                WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                            ).padding(start = NavPillMargin, end = NavPillMargin, bottom = NavPillMargin)
                            .onSizeChanged { clearance = with(density) { it.height.toDp() } + NavPillMargin },
                )
            }
        }
    }
}

/** Opens [route] over the Settings tab, which is selected first, so back lands on Settings. Ignored while Setup is open. */
fun NavHostController.openDeepLink(route: String) {
    val here = currentDestination?.route ?: return
    if (here == Routes.SETUP) return
    if (here != Routes.SETTINGS) {
        navigate(Routes.SETTINGS) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
        }
    }
    navigate(route) { launchSingleTop = true }
}

private fun NavGraphBuilder.subScreen(
    route: String,
    navController: NavHostController,
    screen: @Composable (onBack: () -> Unit) -> Unit,
) {
    composable(route) { entry -> screen { navController.popFrom(entry) } }
}

/** Insets of a tab: the pill is an overlay, so the tab only leaves room for system bars; its content adds the pill's room. */
@Composable
private fun TabFrame(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { content() }
}

private fun NavHostController.selectTab(tab: NavTab) {
    navigate(tab.route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.push(
    from: NavBackStackEntry,
    route: String,
) {
    if (currentBackStackEntry == from) navigate(route) { launchSingleTop = true }
}

private fun NavHostController.popFrom(entry: NavBackStackEntry) {
    if (currentBackStackEntry == entry) popBackStack()
}

private fun NavHostController.finishSetup(entry: NavBackStackEntry) {
    if (currentBackStackEntry != entry) return
    navigate(Routes.HOME) {
        popUpTo(Routes.SETUP) { inclusive = true }
        launchSingleTop = true
    }
}
