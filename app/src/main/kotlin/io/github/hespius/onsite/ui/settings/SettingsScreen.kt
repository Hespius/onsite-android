package io.github.hespius.onsite.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.LocalNavPillClearance
import io.github.hespius.onsite.ui.component.ListRow
import io.github.hespius.onsite.ui.component.OnResumeEffect
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SwitchRow
import io.github.hespius.onsite.ui.settings.detection.DetectionStatusBlock
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** Hilt-backed entry point of the Settings tab. Re-reads the detection health every time the app resumes. */
@Composable
fun SettingsRoute(
    onOpenOffice: () -> Unit = {},
    onOpenGoals: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenAppearance: () -> Unit = {},
    onOpenPrivacy: () -> Unit = {},
    onOpenDetection: () -> Unit = {},
    onOpenPro: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OnResumeEffect { viewModel.check() }
    SettingsScreen(
        state = state,
        callbacks =
            SettingsCallbacks(
                onOpenOffice = onOpenOffice,
                onOpenGoals = onOpenGoals,
                onOpenNotifications = onOpenNotifications,
                onOpenAppearance = onOpenAppearance,
                onOpenPrivacy = onOpenPrivacy,
                onOpenDetection = onOpenDetection,
                onOpenPro = onOpenPro,
                onHolidaysChange = { viewModel.setHolidaysEnabled(it) },
            ),
        modifier = modifier,
    )
}

/** Detection status on top, then a flat list that opens one sub-screen per row. Stateless. */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    callbacks: SettingsCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = OnsiteSpacing.screen, vertical = OnsiteSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Text(
            stringResource(R.string.nav_settings),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        state.health?.let { DetectionStatusBlock(it, onClick = callbacks.onOpenDetection) }
        OnsiteCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            SettingsRow("office", stringResource(R.string.settings_row_office), state.office.summary(), callbacks.onOpenOffice)
            RowDivider()
            SettingsRow("goals", stringResource(R.string.settings_row_goals), state.goal.summary(), callbacks.onOpenGoals)
            RowDivider()
            SwitchRow(
                text = stringResource(R.string.settings_row_holidays),
                checked = state.holidaysEnabled,
                onCheckedChange = callbacks.onHolidaysChange,
                modifier = Modifier.testTag("settings_row_holidays"),
                summary = stringResource(R.string.settings_summary_holidays),
            )
            RowDivider()
            SettingsRow("notifications", stringResource(R.string.settings_row_notifications), state.preferences.summary(), callbacks.onOpenNotifications)
            RowDivider()
            SettingsRow("appearance", stringResource(R.string.settings_row_appearance), null, callbacks.onOpenAppearance)
            RowDivider()
            SettingsRow("privacy", stringResource(R.string.settings_row_privacy), null, callbacks.onOpenPrivacy)
            RowDivider()
            SettingsRow("detection", stringResource(R.string.settings_row_detection), null, callbacks.onOpenDetection)
            if (state.showPro) {
                RowDivider()
                SettingsRow("pro", stringResource(R.string.settings_row_pro), stringResource(R.string.settings_summary_pro), callbacks.onOpenPro)
            }
        }
        Spacer(Modifier.height(LocalNavPillClearance.current))
    }
}

@Composable
private fun SettingsRow(
    key: String,
    title: String,
    summary: String?,
    onClick: () -> Unit,
) {
    // The tag sits on a wrapper so the row's own merged node (title and summary read together) is its child.
    Box(Modifier.testTag("settings_row_$key")) { ListRow(title = title, summary = summary, onClick = onClick) }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun OfficeLocation?.summary(): String =
    if (this == null) stringResource(R.string.settings_summary_not_set) else stringResource(R.string.settings_summary_radius, radiusMeters)

@Composable
private fun GoalRule?.summary(): String? =
    when (this?.cadence) {
        null -> null
        Cadence.MONTHLY -> stringResource(R.string.settings_summary_goal_month, target)
        Cadence.WEEKLY -> stringResource(R.string.settings_summary_goal_week, target)
    }

@Composable
private fun NotificationPreferences.summary(): String =
    if (notifyBehindSchedule) behindScheduleTime.format(TimeFormat) else stringResource(R.string.settings_summary_off)

private val previewState =
    SettingsUiState(
        office = OfficeLocation(-23.5, -46.6, 150),
        goal = GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY),
        preferences = NotificationPreferences(behindScheduleTime = LocalTime.of(16, 0)),
        health = DetectionHealth(true, true, true, true, true),
    )

@OnsitePreviews
@Composable
private fun SettingsScreenAllOkPreview() {
    OnsitePreview { SettingsScreen(previewState, SettingsCallbacks()) }
}

@OnsitePreviews
@Composable
private fun SettingsScreenStandardPlanPreview() {
    OnsitePreview { SettingsScreen(previewState.copy(showPro = true), SettingsCallbacks()) }
}

@OnsitePreviews
@Composable
private fun SettingsScreenAtRiskPreview() {
    OnsitePreview { SettingsScreen(previewState.copy(health = DetectionHealth(true, true, false, true, false)), SettingsCallbacks()) }
}

@OnsitePreviews
@Composable
private fun SettingsScreenStoppedPreview() {
    OnsitePreview {
        SettingsScreen(previewState.copy(office = null, goal = null, health = DetectionHealth(true, false, true, true, true)), SettingsCallbacks())
    }
}
