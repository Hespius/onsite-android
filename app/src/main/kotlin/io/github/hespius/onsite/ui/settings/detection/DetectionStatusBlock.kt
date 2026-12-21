package io.github.hespius.onsite.ui.settings.detection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.theme.WarningColors

/**
 * Summary of the detection health: calm when every item is ok, orange (with a warning icon, so colour is
 * never the only cue) when any item fails. It is "stopped" only when visits cannot be detected at all.
 * Read as one element; a button only when [onClick] is given. [showFailingNames] adds a line naming the failing items
 * (turn it off where the items are listed right below).
 */
@Composable
fun DetectionStatusBlock(
    health: DetectionHealth,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    showFailingNames: Boolean = true,
) {
    val failing = health.failing
    val ok = failing.isEmpty()
    val colors = MaterialTheme.colorScheme
    val container = if (ok) colors.surface else WarningColors.container
    val accent = if (ok) colors.primary else WarningColors.accent
    val onContainer = if (ok) colors.onSurfaceVariant else WarningColors.onContainer
    val title =
        stringResource(
            when {
                ok -> R.string.detection_status_ok
                !health.canDetect -> R.string.detection_status_stopped
                else -> R.string.detection_status_risk
            },
        )
    val names = failing.map { stringResource(it.titleRes()) }.joinToString()

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("detection_status_block")
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier.semantics(mergeDescendants = true) {}),
        shape = RoundedCornerShape(OnsiteRadius.card),
        color = container,
        border = BorderStroke(1.dp, if (ok) colors.outlineVariant else accent),
    ) {
        Row(
            Modifier.heightIn(min = OnsiteSizes.touchTarget).padding(horizontal = OnsiteSpacing.lg, vertical = OnsiteSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, contentDescription = null, tint = accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (ok) colors.onSurface else accent)
                Text(
                    stringResource(R.string.detection_items_ok, DETECTION_ITEM_COUNT - failing.size),
                    style = MaterialTheme.typography.bodyMedium,
                    color = onContainer,
                )
                if (!ok && showFailingNames) {
                    Text(stringResource(R.string.detection_to_fix, names), style = MaterialTheme.typography.bodyMedium, color = onContainer)
                }
            }
            if (onClick != null) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = onContainer)
            }
        }
    }
}

private val previewHealths =
    listOf(
        DetectionHealth(true, true, true, true, true),
        DetectionHealth(true, true, false, true, false),
        DetectionHealth(true, false, true, true, true),
    )

@OnsitePreviews
@Composable
private fun DetectionStatusBlockPreview() {
    OnsitePreview {
        Column(verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
            previewHealths.forEach { DetectionStatusBlock(it, onClick = {}) }
        }
    }
}
