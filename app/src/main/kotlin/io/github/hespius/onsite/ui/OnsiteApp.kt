package io.github.hespius.onsite.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import io.github.hespius.onsite.ui.calendar.CalendarRoute
import io.github.hespius.onsite.ui.goals.GoalsRoute
import io.github.hespius.onsite.ui.home.HomeScreen
import io.github.hespius.onsite.ui.report.ReportRoute
import io.github.hespius.onsite.ui.settings.SettingsRoute
import io.github.hespius.onsite.ui.settings.appearance.AppearanceRoute
import io.github.hespius.onsite.ui.settings.detection.DetectionRoute
import io.github.hespius.onsite.ui.settings.notifications.NotificationsRoute
import io.github.hespius.onsite.ui.settings.office.OfficeRoute
import io.github.hespius.onsite.ui.settings.privacy.PrivacyScreen
import io.github.hespius.onsite.ui.settings.pro.ProScreen
import io.github.hespius.onsite.ui.setup.SetupRoute

/**
 * The app shell: wires the real screens into [OnsiteNavHost]. [pendingLink] is a route from an `onsite://` link,
 * opened over Settings once the graph exists and then reported through [onLinkConsumed].
 */
@Composable
fun OnsiteApp(
    viewModel: ShellViewModel,
    pendingLink: String?,
    onLinkConsumed: () -> Unit,
) {
    val navController = rememberNavController()
    val startWithSetup by viewModel.startWithSetup.collectAsStateWithLifecycle()
    val health by viewModel.health.collectAsStateWithLifecycle()
    val screens =
        remember(viewModel) {
            OnsiteScreens(
                setup = { onFinish ->
                    SetupRoute(
                        onFinish = {
                            viewModel.onSetupFinished()
                            onFinish()
                        },
                    )
                },
                home = { onOpenGoals, _, onOpenDetection, onOpenOffice -> HomeScreen(onOpenGoals, onOpenDetection, onOpenOffice) },
                calendar = { onOpenReport, onOpenPro, modifier -> CalendarRoute(onOpenReport, onOpenPro, modifier) },
                settings = { office, goals, notifications, appearance, privacy, detection, pro, modifier ->
                    SettingsRoute(office, goals, notifications, appearance, privacy, detection, pro, modifier)
                },
                goals = { onBack -> GoalsRoute(onBack) },
                office = { onBack -> OfficeRoute(onBack) },
                notifications = { onBack -> NotificationsRoute(onBack) },
                privacy = { onBack -> PrivacyScreen(onBack) },
                appearance = { onBack, onOpenPro -> AppearanceRoute(onBack, onOpenPro) },
                detection = { onBack -> DetectionRoute(onBack) },
                pro = { onBack -> ProScreen(onBack) },
                report = { _, onBack, onOpenPro -> ReportRoute(onBack, onOpenPro) },
            )
        }

    val showSetup = startWithSetup
    if (showSetup == null) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
    } else {
        OnsiteNavHost(navController, showSetup, detectionAtRisk(health), screens)
        LaunchedEffect(pendingLink) {
            pendingLink?.let {
                navController.openDeepLink(it)
                onLinkConsumed()
            }
        }
    }
}
