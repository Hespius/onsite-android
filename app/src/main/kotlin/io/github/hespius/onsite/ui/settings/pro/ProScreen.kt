package io.github.hespius.onsite.ui.settings.pro

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

private val IconSize = 24.dp

/** What Pro adds, one item per [ProFeature]. It only informs: Pro is not on sale yet, so nothing here can be tapped. */
@Composable
fun ProScreen(onBack: () -> Unit) {
    SubScreenScaffold(title = stringResource(R.string.pro_title), onBack = onBack) {
        Text(stringResource(R.string.pro_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(R.string.pro_not_on_sale), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        OnsiteCard(Modifier.fillMaxWidth(), padding = 0.dp) {
            ProFeature.entries.forEachIndexed { index, feature ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                FeatureItem(feature)
            }
        }
    }
}

/** An exhaustive `when`: a new [ProFeature] does not compile until it has its icon and texts. */
private data class FeatureContent(
    val icon: ImageVector,
    val title: Int,
    val description: Int,
)

private fun ProFeature.content(): FeatureContent =
    when (this) {
        ProFeature.MONTH_WIDGET ->
            FeatureContent(Icons.Filled.CalendarMonth, R.string.pro_feature_month_widget_title, R.string.pro_feature_month_widget_description)
        ProFeature.COMPANY_COLOR ->
            FeatureContent(Icons.Filled.Palette, R.string.pro_feature_company_color_title, R.string.pro_feature_company_color_description)
        ProFeature.MONTHLY_REPORT ->
            FeatureContent(Icons.Filled.Description, R.string.pro_feature_monthly_report_title, R.string.pro_feature_monthly_report_description)
    }

@Composable
private fun FeatureItem(feature: ProFeature) {
    val content = feature.content()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = OnsiteSizes.touchTarget)
            .testTag("pro_feature_${feature.name}")
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = OnsiteSpacing.lg, vertical = OnsiteSpacing.md),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Icon(content.icon, contentDescription = null, modifier = Modifier.size(IconSize), tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
            Text(
                stringResource(content.title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(content.description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OnsitePreviews
@Composable
private fun ProScreenPreview() {
    OnsitePreview { ProScreen(onBack = {}) }
}
