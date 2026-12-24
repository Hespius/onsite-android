package io.github.hespius.onsite.ui.setup

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.component.OnResumeEffect
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.settings.detection.BackgroundLocationExplainerContent
import io.github.hespius.onsite.ui.settings.detection.DetectionStatusBlock
import io.github.hespius.onsite.ui.settings.detection.ItemRow
import io.github.hespius.onsite.ui.settings.detection.appDetailsIntent
import io.github.hespius.onsite.ui.settings.detection.startFix
import io.github.hespius.onsite.ui.settings.office.LocatingStatus
import io.github.hespius.onsite.ui.settings.office.OfficeCallbacks
import io.github.hespius.onsite.ui.settings.office.OfficeForm
import io.github.hespius.onsite.ui.settings.office.OfficeUiState
import io.github.hespius.onsite.ui.settings.office.OfficeViewModel
import io.github.hespius.onsite.ui.settings.office.rememberOfficeCallbacks
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

private val DotSize = 8.dp
private val DotActiveWidth = 24.dp

/**
 * Hilt-backed first-run setup. Calls [onFinish] when the office is set and detection is possible, or when the user
 * skips. Re-reads the device on every return from Android settings and after a failed position fix.
 */
@Composable
fun SetupRoute(
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SetupViewModel = hiltViewModel(),
    officeViewModel: OfficeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val officeState by officeViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentFinish by rememberUpdatedState(onFinish)
    var finished by remember { mutableStateOf(false) }
    val finish = {
        if (!finished) {
            finished = true
            currentFinish()
        }
    }

    OnResumeEffect { viewModel.check() }
    LaunchedEffect(officeState.locating) { if (officeState.locating == LocatingStatus.FAILED) viewModel.check() }
    LaunchedEffect(state.autoFinish) { if (state.autoFinish) finish() }

    val callbacks =
        SetupCallbacks(
            onNext = viewModel::next,
            onSkip = finish,
            onDone = finish,
            onOpenPermissions = { context.startFix(DetectionItem.BACKGROUND_LOCATION) },
            onOpenAppSettings = { context.openAppSettings() },
            onFix = context::startFix,
        )
    SetupScreen(state, officeState, rememberOfficeCallbacks(officeViewModel), callbacks, modifier)
}

private fun Context.openAppSettings() = startActivity(appDetailsIntent(this))

/** One step of the first-run setup. Stateless. The content scrolls; Continue and Skip close it, at the bottom when it is short. */
@Composable
fun SetupScreen(
    state: SetupUiState,
    officeState: OfficeUiState,
    officeCallbacks: OfficeCallbacks,
    callbacks: SetupCallbacks,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier, containerColor = MaterialTheme.colorScheme.background) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val minHeight = maxHeight
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(
                    Modifier.heightIn(min = minHeight).padding(horizontal = OnsiteSpacing.screen, vertical = OnsiteSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.lg),
                ) {
                    StepHeader(state.step)
                    when (state.step) {
                        SetupStep.OFFICE -> OfficeStep(state, officeState, officeCallbacks, callbacks)
                        SetupStep.EXPLAINER -> ExplainerStep(callbacks)
                        SetupStep.PERMISSIONS -> PermissionsStep(state.health, callbacks)
                    }
                    Spacer(Modifier.weight(1f))
                    Actions(state, callbacks)
                }
            }
        }
    }
}

@Composable
private fun StepHeader(step: SetupStep) {
    val colors = MaterialTheme.colorScheme
    val number = step.ordinal + 1
    val total = SetupStep.entries.size
    val description = stringResource(R.string.setup_step_indicator_description, number, total)
    Column(verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
        Row(
            Modifier.semantics(mergeDescendants = true) { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
                SetupStep.entries.forEach {
                    val active = it == step
                    Spacer(
                        Modifier
                            .size(width = if (active) DotActiveWidth else DotSize, height = DotSize)
                            .clip(CircleShape)
                            .background(if (it.ordinal <= step.ordinal) colors.primary else colors.outlineVariant),
                    )
                }
            }
            Text(
                stringResource(R.string.setup_step_indicator, number, total),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        Text(
            stringResource(step.titleRes()),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        step.bodyRes()?.let { Text(stringResource(it), style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant) }
    }
}

private fun SetupStep.titleRes(): Int =
    when (this) {
        SetupStep.OFFICE -> R.string.setup_office_title
        SetupStep.EXPLAINER -> R.string.explainer_title
        SetupStep.PERMISSIONS -> R.string.setup_permissions_title
    }

private fun SetupStep.bodyRes(): Int? =
    when (this) {
        SetupStep.OFFICE -> R.string.setup_office_body
        SetupStep.EXPLAINER -> null
        SetupStep.PERMISSIONS -> R.string.setup_permissions_body
    }

@Composable
private fun OfficeStep(
    state: SetupUiState,
    officeState: OfficeUiState,
    officeCallbacks: OfficeCallbacks,
    callbacks: SetupCallbacks,
) {
    val denied = state.isLocationPermissionMissing(officeState.locating)
    Column(Modifier.testTag("setup_step_office"), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
        // The denied block replaces the generic "location off" error, so the two never show together.
        OfficeForm(if (denied) officeState.copy(locating = LocatingStatus.IDLE) else officeState, officeCallbacks)
        if (denied) LocationDenied(callbacks.onOpenAppSettings)
    }
}

@Composable
private fun LocationDenied(onOpenAppSettings: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    OnsiteCard(Modifier.fillMaxWidth().testTag("setup_location_denied")) {
        Row(
            Modifier.padding(bottom = OnsiteSpacing.md).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive },
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = colors.error)
            Text(stringResource(R.string.setup_location_denied), style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }
        OutlinedButton(
            onClick = onOpenAppSettings,
            shape = RoundedCornerShape(OnsiteRadius.chip),
            modifier = Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget).testTag("setup_open_app_settings"),
        ) {
            Text(stringResource(R.string.setup_open_app_settings))
        }
    }
}

@Composable
private fun ExplainerStep(callbacks: SetupCallbacks) {
    BackgroundLocationExplainerContent(callbacks.onOpenPermissions, Modifier.testTag("setup_step_explainer"))
}

@Composable
private fun PermissionsStep(
    health: DetectionHealth?,
    callbacks: SetupCallbacks,
) {
    Column(Modifier.testTag("setup_step_permissions"), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
        if (health != null) {
            DetectionStatusBlock(health, showFailingNames = false)
            OnsiteCard(Modifier.fillMaxWidth(), padding = 0.dp) {
                DetectionItem.entries.forEachIndexed { index, item ->
                    if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ItemRow(item, ok = item !in health.failing, onFix = { callbacks.onFix(item) })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Actions(
    state: SetupUiState,
    callbacks: SetupCallbacks,
) {
    val canDetect = state.health?.canDetect == true
    val showNext = state.step != SetupStep.PERMISSIONS
    val nextEnabled = state.step != SetupStep.OFFICE || state.office != null
    val bringIntoView = remember { BringIntoViewRequester() }
    // Once the office is set, Continue becomes available: make sure it is on screen.
    LaunchedEffect(nextEnabled, state.step) { if (nextEnabled && state.step == SetupStep.OFFICE) bringIntoView.bringIntoView() }
    val disabledReason = stringResource(R.string.setup_next_disabled)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
        if (showNext) {
            Button(
                onClick = callbacks.onNext,
                enabled = nextEnabled,
                shape = RoundedCornerShape(OnsiteRadius.chip),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = OnsiteSizes.touchTarget)
                        .bringIntoViewRequester(bringIntoView)
                        .semantics { if (!nextEnabled) stateDescription = disabledReason }
                        .testTag("setup_next"),
            ) {
                Text(stringResource(R.string.setup_next))
            }
        }
        if (state.step == SetupStep.PERMISSIONS && canDetect) {
            Button(
                onClick = callbacks.onDone,
                shape = RoundedCornerShape(OnsiteRadius.chip),
                modifier = Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget).testTag("setup_done"),
            ) {
                Text(stringResource(R.string.setup_done))
            }
        } else {
            TextButton(
                onClick = callbacks.onSkip,
                modifier = Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget).testTag("setup_skip"),
            ) {
                Text(stringResource(R.string.setup_skip))
            }
        }
    }
}

private val previewOffice = OfficeLocation(-23.55052, -46.63331, 150)
private val previewHealthy = DetectionHealth(true, true, true, true, true)

@OnsitePreviews
@Composable
private fun SetupOfficeStepPreview() {
    OnsitePreview { SetupScreen(SetupUiState(), OfficeUiState(), OfficeCallbacks(), SetupCallbacks()) }
}

@OnsitePreviews
@Composable
private fun SetupOfficeStepSetPreview() {
    OnsitePreview { SetupScreen(SetupUiState(office = previewOffice), OfficeUiState(office = previewOffice), OfficeCallbacks(), SetupCallbacks()) }
}

@OnsitePreviews
@Composable
private fun SetupLocationDeniedPreview() {
    OnsitePreview {
        SetupScreen(
            SetupUiState(health = previewHealthy.copy(location = false)),
            OfficeUiState(locating = LocatingStatus.FAILED),
            OfficeCallbacks(),
            SetupCallbacks(),
        )
    }
}

@OnsitePreviews
@Composable
private fun SetupExplainerStepPreview() {
    OnsitePreview { SetupScreen(SetupUiState(step = SetupStep.EXPLAINER, office = previewOffice), OfficeUiState(), OfficeCallbacks(), SetupCallbacks()) }
}

@OnsitePreviews
@Composable
private fun SetupPermissionsStepPreview() {
    OnsitePreview {
        SetupScreen(
            SetupUiState(SetupStep.PERMISSIONS, previewOffice, previewHealthy.copy(backgroundLocation = false, notPaused = false)),
            OfficeUiState(),
            OfficeCallbacks(),
            SetupCallbacks(),
        )
    }
}
