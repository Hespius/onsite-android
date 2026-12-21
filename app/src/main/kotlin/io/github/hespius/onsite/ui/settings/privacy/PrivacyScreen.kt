package io.github.hespius.onsite.ui.settings.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

private val IconSize = 24.dp

/** Explains that location stays on the phone: no internet access and no backup. */
@Composable
fun PrivacyScreen(onBack: () -> Unit) {
    SubScreenScaffold(title = stringResource(R.string.privacy_title), onBack = onBack) {
        OnsiteCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            Fact(Icons.Filled.LocationOn, R.string.privacy_fact_fence)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Fact(Icons.Filled.Lock, R.string.privacy_fact_internet)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Fact(Icons.Filled.Cloud, R.string.privacy_fact_backup)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Fact(Icons.Filled.Sync, R.string.privacy_fact_events)
        }
    }
}

@Composable
private fun Fact(
    icon: ImageVector,
    text: Int,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OnsiteSizes.touchTarget)
            .padding(horizontal = OnsiteSpacing.lg, vertical = OnsiteSpacing.md),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(IconSize), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OnsitePreviews
@Composable
private fun PrivacyScreenPreview() {
    OnsitePreview { PrivacyScreen(onBack = {}) }
}
