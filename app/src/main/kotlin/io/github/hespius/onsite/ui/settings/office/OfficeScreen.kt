package io.github.hespius.onsite.ui.settings.office

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.adapter.location.LocationPermissions
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import kotlin.math.roundToInt

private const val RADIUS_STEP = 10
private val IndicatorSize = 20.dp

/** Hilt-backed entry point of the Office sub-screen. */
@Composable
fun OfficeRoute(
    onBack: () -> Unit,
    viewModel: OfficeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OfficeScreen(state, rememberOfficeCallbacks(viewModel), onBack)
}

/** Callbacks of [viewModel], with "use current location" asking for the location permission first. Reused by first-run setup. */
@Composable
fun rememberOfficeCallbacks(viewModel: OfficeViewModel): OfficeCallbacks {
    val requestLocation = rememberRequestCurrentLocation(viewModel::useCurrentLocation)
    return OfficeCallbacks(
        onUseCurrentLocation = requestLocation,
        onRadiusChange = viewModel::setRadius,
        onSaveRadius = viewModel::saveRadius,
        onRequestRemove = viewModel::requestRemove,
        onConfirmRemove = viewModel::confirmRemove,
        onCancelRemove = viewModel::cancelRemove,
    )
}

/**
 * Returns an action that asks for the foreground location permission when it is missing, then calls [onReady].
 * A refusal still calls [onReady]: the fix fails and the form shows its error state.
 */
@Composable
fun rememberRequestCurrentLocation(onReady: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val ready by rememberUpdatedState(onReady)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { ready() }
    return {
        if (LocationPermissions.hasForeground(context)) {
            ready()
        } else {
            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }
}

@Composable
fun OfficeScreen(
    state: OfficeUiState,
    callbacks: OfficeCallbacks,
    onBack: () -> Unit,
) {
    SubScreenScaffold(title = stringResource(R.string.settings_office), onBack = onBack) {
        OfficeForm(state, callbacks)
    }
}

/** Office location and radius controls, with the removal confirmation. Stateless so first-run setup can reuse it. */
@Composable
fun OfficeForm(
    state: OfficeUiState,
    callbacks: OfficeCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
        LocationCard(state, callbacks)
        RadiusCard(state, callbacks)
        if (state.office != null) RemoveButton(callbacks.onRequestRemove)
    }
    if (state.confirmingRemoval) RemoveDialog(callbacks)
}

@Composable
private fun LocationCard(
    state: OfficeUiState,
    callbacks: OfficeCallbacks,
) {
    val colors = MaterialTheme.colorScheme
    OnsiteCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = colors.primary)
                Text(
                    text =
                        state.office?.let { stringResource(R.string.settings_office_set, it.latitude, it.longitude) }
                            ?: stringResource(R.string.settings_office_not_set),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurface,
                )
            }
            Button(
                onClick = callbacks.onUseCurrentLocation,
                enabled = state.locating != LocatingStatus.LOCATING,
                shape = RoundedCornerShape(OnsiteRadius.chip),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = OnsiteSizes.touchTarget)
                        .testTag("office_use_location"),
            ) {
                Text(stringResource(R.string.settings_use_current_location))
            }
            when (state.locating) {
                LocatingStatus.LOCATING -> LocatingIndicator()
                LocatingStatus.FAILED -> LocationError()
                LocatingStatus.IDLE -> Unit
            }
        }
    }
}

@Composable
private fun LocatingIndicator() {
    Row(
        Modifier
            .testTag("office_locating")
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm),
    ) {
        CircularProgressIndicator(Modifier.size(IndicatorSize), strokeWidth = 2.dp)
        Text(stringResource(R.string.settings_locating), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LocationError() {
    Row(
        Modifier
            .testTag("office_location_error")
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm),
    ) {
        Icon(Icons.Filled.ErrorOutline, contentDescription = null, modifier = Modifier.size(IndicatorSize), tint = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.settings_location_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun RadiusCard(
    state: OfficeUiState,
    callbacks: OfficeCallbacks,
) {
    val colors = MaterialTheme.colorScheme
    val range = OfficeLocation.RADIUS_RANGE
    val label = stringResource(R.string.settings_radius, state.radius)
    val value = stringResource(R.string.office_radius_value, state.radius)
    OnsiteCard(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        Slider(
            value = state.radius.toFloat(),
            onValueChange = { callbacks.onRadiusChange((it / RADIUS_STEP).roundToInt() * RADIUS_STEP) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = (range.last - range.first) / RADIUS_STEP - 1,
            modifier =
                Modifier
                    .heightIn(min = OnsiteSizes.touchTarget)
                    .semantics {
                        contentDescription = label
                        stateDescription = value
                    }.testTag("office_radius_slider"),
        )
        Text(
            stringResource(R.string.office_radius_hint),
            modifier = Modifier.padding(bottom = OnsiteSpacing.md),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        FilledTonalButton(
            onClick = callbacks.onSaveRadius,
            enabled = state.office != null && state.radius != state.office.radiusMeters,
            shape = RoundedCornerShape(OnsiteRadius.chip),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = OnsiteSizes.touchTarget)
                    .testTag("office_save_radius"),
        ) {
            Text(stringResource(R.string.settings_save_radius))
        }
    }
}

@Composable
private fun RemoveButton(onRequestRemove: () -> Unit) {
    val error = MaterialTheme.colorScheme.error
    OutlinedButton(
        onClick = onRequestRemove,
        shape = RoundedCornerShape(OnsiteRadius.chip),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = error),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = OnsiteSizes.touchTarget)
                .testTag("office_remove"),
    ) {
        Text(stringResource(R.string.settings_clear_office))
    }
}

@Composable
private fun RemoveDialog(callbacks: OfficeCallbacks) {
    AlertDialog(
        onDismissRequest = callbacks.onCancelRemove,
        modifier = Modifier.testTag("confirm_remove_office_dialog"),
        title = { Text(stringResource(R.string.office_remove_title)) },
        text = { Text(stringResource(R.string.office_remove_message)) },
        confirmButton = {
            TextButton(onClick = callbacks.onConfirmRemove, modifier = Modifier.testTag("confirm_remove")) {
                Text(stringResource(R.string.office_remove_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = callbacks.onCancelRemove, modifier = Modifier.testTag("cancel_remove")) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

private val previewOffice = OfficeLocation(-23.55052, -46.63331, 150)

@OnsitePreviews
@Composable
private fun OfficeScreenEmptyPreview() {
    OnsitePreview { OfficeScreen(OfficeUiState(), OfficeCallbacks(), onBack = {}) }
}

@OnsitePreviews
@Composable
private fun OfficeScreenSetPreview() {
    OnsitePreview { OfficeScreen(OfficeUiState(office = previewOffice, radius = 250), OfficeCallbacks(), onBack = {}) }
}

@OnsitePreviews
@Composable
private fun OfficeScreenLocatingPreview() {
    OnsitePreview { OfficeScreen(OfficeUiState(locating = LocatingStatus.LOCATING), OfficeCallbacks(), onBack = {}) }
}

@OnsitePreviews
@Composable
private fun OfficeScreenErrorPreview() {
    OnsitePreview { OfficeScreen(OfficeUiState(locating = LocatingStatus.FAILED), OfficeCallbacks(), onBack = {}) }
}

@OnsitePreviews
@Composable
private fun OfficeFormConfirmingPreview() {
    OnsitePreview { OfficeForm(OfficeUiState(office = previewOffice, confirmingRemoval = true), OfficeCallbacks()) }
}
