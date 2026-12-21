package io.github.hespius.onsite.ui.settings.detection

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem
import io.github.hespius.onsite.ui.component.OnResumeEffect
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.theme.WarningColors

private val NavPillClearance = 96.dp
private val StatusIconSize = 32.dp
private const val STACKED_FONT_SCALE = 1.3f

/**
 * Hilt-backed entry point of the Detection sub-screen. It also hosts the background-location explainer,
 * so the caller only provides [onBack]. Re-reads the device every time the app comes back from Android settings.
 */
@Composable
fun DetectionRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DetectionViewModel = hiltViewModel(),
) {
    val health by viewModel.health.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var explaining by rememberSaveable { mutableStateOf(false) }
    OnResumeEffect { viewModel.check() }
    BackHandler(enabled = explaining) { explaining = false }

    val current = health
    when {
        explaining ->
            BackgroundLocationExplainer(
                onOpenPermissions = { context.startFix(DetectionItem.BACKGROUND_LOCATION) },
                onBack = { explaining = false },
                modifier = modifier,
            )
        current != null ->
            DetectionScreen(
                health = current,
                onFix = context::startFix,
                onOpenExplainer = { explaining = true },
                onBack = onBack,
                modifier = modifier,
            )
        else -> SubScreenScaffold(title = stringResource(R.string.detection_title), onBack = onBack, modifier = modifier) {}
    }
}

/** The five detection checks with a "Fix" action on each failing one. Stateless. */
@Composable
fun DetectionScreen(
    health: DetectionHealth,
    onFix: (DetectionItem) -> Unit,
    onOpenExplainer: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubScreenScaffold(title = stringResource(R.string.detection_title), onBack = onBack, modifier = modifier) {
        DetectionStatusBlock(health, showFailingNames = false)
        OnsiteCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            DetectionItem.entries.forEachIndexed { index, item ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ItemRow(item, ok = health.isOk(item), onFix = { onFix(item) })
            }
        }
        TextButton(onClick = onOpenExplainer, modifier = Modifier.heightIn(min = OnsiteSizes.touchTarget).testTag("open_explainer")) {
            Text(stringResource(R.string.detection_open_explainer))
        }
        Spacer(Modifier.height(NavPillClearance))
    }
}

@Composable
internal fun ItemRow(
    item: DetectionItem,
    ok: Boolean,
    onFix: () -> Unit,
) {
    val title = stringResource(item.titleRes())
    val state = stringResource(if (ok) R.string.detection_item_ok else R.string.detection_item_failing)
    // At large font scales the button goes under the text instead of beside it.
    val stacked = LocalDensity.current.fontScale > STACKED_FONT_SCALE
    val info: @Composable (Modifier) -> Unit = { modifier ->
        // Icon, title and hint are one node for TalkBack; the Fix button stays a separate, focusable sibling.
        Row(
            modifier.semantics(mergeDescendants = true) { stateDescription = state },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            ItemIcon(ok)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(item.hintRes()), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    val fix: @Composable (Modifier) -> Unit = { modifier ->
        val fixLabel = stringResource(R.string.detection_fix_item, title)
        Button(
            onClick = onFix,
            modifier = modifier.heightIn(min = OnsiteSizes.touchTarget).testTag("fix_${item.name}").semantics { contentDescription = fixLabel },
            colors = ButtonDefaults.buttonColors(containerColor = WarningColors.accent, contentColor = WarningColors.container),
        ) { Text(stringResource(R.string.detection_fix)) }
    }
    val padding = Modifier.fillMaxWidth().testTag("detection_item_${item.name}").padding(horizontal = OnsiteSpacing.lg, vertical = OnsiteSpacing.md)
    if (stacked) {
        Column(padding, verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
            info(Modifier.fillMaxWidth())
            if (!ok) fix(Modifier.align(Alignment.End))
        }
    } else {
        Row(padding, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
            info(Modifier.weight(1f))
            if (!ok) fix(Modifier)
        }
    }
}

/** Tick for ok, warning triangle on a dark chip for failing: shape and colour, so it reads without colour. */
@Composable
private fun ItemIcon(ok: Boolean) {
    if (ok) {
        Icon(
            Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(StatusIconSize).padding(OnsiteSpacing.xs),
        )
    } else {
        Box(
            Modifier.size(StatusIconSize).clip(CircleShape).background(WarningColors.container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = WarningColors.accent, modifier = Modifier.size(OnsiteSpacing.xl - OnsiteSpacing.xs))
        }
    }
}

@OnsitePreviews
@Composable
private fun DetectionScreenAllOkPreview() {
    OnsitePreview { DetectionScreen(DetectionHealth(true, true, true, true, true), onFix = {}, onOpenExplainer = {}, onBack = {}) }
}

@OnsitePreviews
@Composable
private fun DetectionScreenAtRiskPreview() {
    OnsitePreview { DetectionScreen(DetectionHealth(true, true, false, true, false), onFix = {}, onOpenExplainer = {}, onBack = {}) }
}

@OnsitePreviews
@Composable
private fun DetectionScreenStoppedPreview() {
    OnsitePreview { DetectionScreen(DetectionHealth(true, false, true, false, true), onFix = {}, onOpenExplainer = {}, onBack = {}) }
}
