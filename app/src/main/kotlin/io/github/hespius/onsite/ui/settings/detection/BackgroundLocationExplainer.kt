package io.github.hespius.onsite.ui.settings.detection

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

/** Why Onsite asks for location all the time, as its own sub-screen. Stateless. */
@Composable
fun BackgroundLocationExplainer(
    onOpenPermissions: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubScreenScaffold(title = stringResource(R.string.explainer_title), onBack = onBack, modifier = modifier) {
        BackgroundLocationExplainerContent(onOpenPermissions)
    }
}

/** The explanation without a frame, so the first-run setup can embed it as a step. */
@Composable
fun BackgroundLocationExplainerContent(
    onOpenPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.lg)) {
        OnsiteCard(Modifier.fillMaxWidth(), padding = OnsiteSpacing.xs) {
            Point(Icons.Filled.Info, R.string.explainer_reminder)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Point(Icons.Filled.LocationOn, R.string.explainer_fence)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Point(Icons.Filled.Lock, R.string.explainer_private)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Point(Icons.Filled.Warning, R.string.explainer_while_in_use)
        }
        Button(onClick = onOpenPermissions, modifier = Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget)) {
            Text(stringResource(R.string.explainer_open_permissions))
        }
    }
}

@Composable
private fun Point(
    icon: ImageVector,
    text: Int,
) {
    Row(
        Modifier.fillMaxWidth().padding(OnsiteSpacing.md),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OnsitePreviews
@Composable
private fun BackgroundLocationExplainerPreview() {
    OnsitePreview { BackgroundLocationExplainer(onOpenPermissions = {}, onBack = {}) }
}
