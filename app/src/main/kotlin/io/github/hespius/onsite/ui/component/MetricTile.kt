package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import io.github.hespius.onsite.ui.theme.MetricNumberStyle
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

/** Compact card with a big number and a short label, e.g. "3" "visits to go". */
@Composable
fun MetricTile(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    OnsiteCard(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MetricNumberStyle, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OnsitePreviews
@Composable
private fun MetricTilePreview() {
    OnsitePreview {
        Row {
            MetricTile("3", "visits to go", Modifier.weight(1f))
            Spacer(Modifier.width(OnsiteSpacing.md))
            MetricTile("8", "workdays left", Modifier.weight(1f))
        }
    }
}
