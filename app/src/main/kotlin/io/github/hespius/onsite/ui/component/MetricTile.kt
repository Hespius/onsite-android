package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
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

/**
 * Tiles of the same width, side by side while the longest word of each fits its share of the row, stacked at full width
 * otherwise. Measured, so that it follows the screen, the font scale and the language without a word ever being split.
 */
@Composable
fun MetricTiles(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier.fillMaxWidth()) { tiles, constraints ->
        val gap = OnsiteSpacing.md.roundToPx()
        val width = constraints.maxWidth
        val share = (width - gap * (tiles.size - 1)) / tiles.size
        val sideBySide = tiles.all { it.minIntrinsicWidth(Constraints.Infinity) <= share }
        val tileWidth = if (sideBySide) share else width
        val placeables = tiles.map { it.measure(Constraints(minWidth = tileWidth, maxWidth = tileWidth)) }
        val height =
            if (sideBySide) {
                placeables.maxOf { it.height }
            } else {
                placeables.sumOf { it.height } + gap * (tiles.size - 1)
            }
        layout(width, height) {
            var offset = 0
            placeables.forEach {
                it.placeRelative(x = if (sideBySide) offset else 0, y = if (sideBySide) 0 else offset)
                offset += (if (sideBySide) it.width else it.height) + gap
            }
        }
    }
}

@OnsitePreviews
@Composable
private fun MetricTilePreview() {
    OnsitePreview {
        MetricTiles {
            MetricTile("3", "visits to go")
            MetricTile("8", "workdays left")
        }
    }
}
