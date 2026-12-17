package io.github.hespius.onsite.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.R
import io.github.hespius.onsite.adapter.location.DeviceLocation
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import io.github.hespius.onsite.ui.theme.MarkColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlin.math.roundToInt

enum class LocatingStatus { IDLE, LOCATING, FAILED }

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val configureOffice: ConfigureOffice,
        private val managePreferences: ManagePreferences,
        private val deviceLocation: DeviceLocation,
    ) : ViewModel() {
        val office: StateFlow<OfficeLocation?> = configureOffice.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
        val preferences: StateFlow<NotificationPreferences> =
            managePreferences.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NotificationPreferences())

        private val _locating = MutableStateFlow(LocatingStatus.IDLE)
        val locating: StateFlow<LocatingStatus> = _locating.asStateFlow()

        fun useCurrentLocation(radiusMeters: Int) =
            viewModelScope.launch {
                _locating.value = LocatingStatus.LOCATING
                val fix = runCatching { deviceLocation.current() }.getOrNull()
                if (fix == null) {
                    _locating.value = LocatingStatus.FAILED
                    return@launch
                }
                // Saving always succeeds; registering the geofence may wait for "Allow all the time" (see onHealthChanged).
                runCatching { configureOffice.set(OfficeLocation(fix.latitude, fix.longitude, radiusMeters)) }
                _locating.value = LocatingStatus.IDLE
            }

        fun saveRadius(radiusMeters: Int) =
            viewModelScope.launch {
                val current = office.value ?: return@launch
                runCatching { configureOffice.set(current.copy(radiusMeters = radiusMeters)) }
            }

        fun clearOffice() = viewModelScope.launch { runCatching { configureOffice.clear() } }

        /** Once detection permissions are granted, (re)register the geofence of the saved office. */
        fun onHealthChanged(health: Health) =
            viewModelScope.launch {
                if (health.canDetect) runCatching { configureOffice.restoreMonitoring() }
            }

        fun savePreferences(preferences: NotificationPreferences) = viewModelScope.launch { managePreferences.save(preferences) }
    }

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val office by viewModel.office.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val locating by viewModel.locating.collectAsStateWithLifecycle()
    val health = rememberHealth()
    LaunchedEffect(health) { viewModel.onHealthChanged(health) }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        OfficeCard(office, locating, viewModel::useCurrentLocation, viewModel::saveRadius, viewModel::clearOffice)
        HealthCard(health)
        NotificationsCard(preferences, viewModel::savePreferences)
        Text(stringResource(R.string.settings_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionTitle(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.titleMedium)

@Composable
private fun OfficeCard(
    office: OfficeLocation?,
    locating: LocatingStatus,
    onUseCurrentLocation: (Int) -> Unit,
    onSaveRadius: (Int) -> Unit,
    onClear: () -> Unit,
) {
    var radius by remember(office) { mutableFloatStateOf((office?.radiusMeters ?: OfficeLocation.DEFAULT_RADIUS).toFloat()) }
    val range = OfficeLocation.RADIUS_RANGE
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionTitle(R.string.settings_office)
            Text(
                if (office ==
                    null
                ) {
                    stringResource(R.string.settings_office_not_set)
                } else {
                    stringResource(R.string.settings_office_set, office.latitude, office.longitude)
                },
            )
            Text(stringResource(R.string.settings_radius, radius.roundToInt()))
            Slider(
                value = radius,
                onValueChange = { radius = (it / RADIUS_STEP).roundToInt() * RADIUS_STEP },
                valueRange = range.first.toFloat()..range.last.toFloat(),
            )
            when (locating) {
                LocatingStatus.LOCATING -> Text(stringResource(R.string.settings_locating))
                LocatingStatus.FAILED -> Text(stringResource(R.string.settings_location_failed), color = MaterialTheme.colorScheme.error)
                LocatingStatus.IDLE -> Unit
            }
            Button(onClick = { onUseCurrentLocation(radius.roundToInt()) }, enabled = locating != LocatingStatus.LOCATING) {
                Text(stringResource(R.string.settings_use_current_location))
            }
            if (office != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onSaveRadius(radius.roundToInt()) }, enabled = radius.roundToInt() != office.radiusMeters) {
                        Text(stringResource(R.string.settings_save_radius))
                    }
                    OutlinedButton(onClick = onClear) { Text(stringResource(R.string.settings_clear_office)) }
                }
            }
        }
    }
}

@SuppressLint("BatteryLife") // sideloaded personal app: asking for the exemption directly is the point
@Composable
private fun HealthCard(health: Health) {
    val context = LocalContext.current
    val appSettings = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
    val singleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted) appSettings() }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text(stringResource(R.string.settings_health), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
            if (health.isPerfect) Text(stringResource(R.string.settings_health_ok), Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            HealthRow(R.string.health_location, R.string.health_location_hint, health.location) {
                locationLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            HealthRow(R.string.health_background, R.string.health_background_hint, health.backgroundLocation, enabled = health.location) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) singleLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
            HealthRow(R.string.health_notifications, R.string.health_notifications_hint, health.notifications) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) singleLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else appSettings()
            }
            HealthRow(R.string.health_battery, R.string.health_battery_hint, health.unrestrictedBattery) {
                context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:${context.packageName}".toUri()))
            }
        }
    }
}

@Composable
private fun HealthRow(
    title: Int,
    hint: Int,
    ok: Boolean,
    enabled: Boolean = true,
    onFix: () -> Unit,
) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = {
            if (ok) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MarkColors.goalMet)
            } else {
                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            }
        },
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(stringResource(hint)) },
        trailingContent = {
            if (!ok) TextButton(onClick = onFix, enabled = enabled) { Text(stringResource(R.string.health_grant)) }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationsCard(
    preferences: NotificationPreferences,
    onChange: (NotificationPreferences) -> Unit,
) {
    var pickingTime by remember { mutableStateOf(false) }
    val time = preferences.behindScheduleTime.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 16.dp)) {
            Text(stringResource(R.string.settings_notifications), Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleMedium)
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = { Text(stringResource(R.string.settings_notify_presence)) },
                trailingContent = { Switch(preferences.notifyPresence, { onChange(preferences.copy(notifyPresence = it)) }) },
            )
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = { Text(stringResource(R.string.settings_notify_behind)) },
                supportingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.settings_behind_time, time), Modifier.weight(1f, fill = false))
                        TextButton(onClick = { pickingTime = true }, enabled = preferences.notifyBehindSchedule) { Text(time) }
                    }
                },
                trailingContent = { Switch(preferences.notifyBehindSchedule, { onChange(preferences.copy(notifyBehindSchedule = it)) }) },
            )
        }
    }
    if (pickingTime) {
        val state = rememberTimePickerState(preferences.behindScheduleTime.hour, preferences.behindScheduleTime.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickingTime = false },
            text = { TimePicker(state = state) },
            confirmButton = {
                TextButton(onClick = {
                    onChange(preferences.copy(behindScheduleTime = LocalTime.of(state.hour, state.minute)))
                    pickingTime = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingTime = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private const val RADIUS_STEP = 10f
