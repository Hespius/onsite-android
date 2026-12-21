package io.github.hespius.onsite.ui.settings.notifications

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Hilt-backed entry point of the Notifications sub-screen. */
@Composable
fun NotificationsRoute(
    onBack: () -> Unit,
    viewModel: NotificationsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val callbacks =
        NotificationsCallbacks(
            onNotifyPresence = viewModel::setNotifyPresence,
            onNotifyBehindSchedule = viewModel::setNotifyBehindSchedule,
            onBehindScheduleTime = viewModel::setBehindScheduleTime,
        )
    NotificationsScreen(state, callbacks, onBack)
}

@Composable
fun NotificationsScreen(
    state: NotificationsUiState,
    callbacks: NotificationsCallbacks,
    onBack: () -> Unit,
) {
    val preferences = state.preferences
    var pickingTime by remember { mutableStateOf(false) }
    val time = preferences.behindScheduleTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    SubScreenScaffold(title = stringResource(R.string.settings_notifications), onBack = onBack) {
        OnsiteCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            SwitchRow(
                text = stringResource(R.string.settings_notify_presence),
                checked = preferences.notifyPresence,
                onCheckedChange = callbacks.onNotifyPresence,
                modifier = Modifier.testTag("notify_presence_switch"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                text = stringResource(R.string.settings_notify_behind),
                checked = preferences.notifyBehindSchedule,
                onCheckedChange = callbacks.onNotifyBehindSchedule,
                modifier = Modifier.testTag("notify_behind_switch"),
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            TimeRow(
                text = stringResource(R.string.settings_behind_time, time),
                enabled = preferences.notifyBehindSchedule,
                onClick = { pickingTime = true },
                modifier = Modifier.testTag("behind_time_row"),
            )
        }
    }
    if (pickingTime) {
        TimeDialog(
            initial = preferences.behindScheduleTime,
            onConfirm = {
                callbacks.onBehindScheduleTime(it)
                pickingTime = false
            },
            onDismiss = { pickingTime = false },
        )
    }
}

@Composable
private fun SwitchRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = OnsiteSizes.touchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = OnsiteSpacing.lg, vertical = OnsiteSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun TimeRow(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val contentColor = if (enabled) colors.onSurface else colors.onSurfaceVariant
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = OnsiteSizes.touchTarget)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = OnsiteSpacing.lg, vertical = OnsiteSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = contentColor)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(
    initial: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onDismiss: () -> Unit,
) {
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val picker = rememberTimePickerState(initial.hour, initial.minute, is24Hour = is24Hour)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.notifications_time_dialog_title)) },
        text = { TimePicker(state = picker) },
        confirmButton = {
            TextButton(onClick = { onConfirm(LocalTime.of(picker.hour, picker.minute)) }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OnsitePreviews
@Composable
private fun NotificationsScreenPreview() {
    OnsitePreview {
        NotificationsScreen(NotificationsUiState(NotificationPreferences(behindScheduleTime = LocalTime.of(16, 0))), NotificationsCallbacks(), onBack = {})
    }
}

@OnsitePreviews
@Composable
private fun NotificationsScreenBehindOffPreview() {
    OnsitePreview {
        NotificationsScreen(NotificationsUiState(NotificationPreferences(notifyBehindSchedule = false)), NotificationsCallbacks(), onBack = {})
    }
}
