package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.Month
import java.util.Locale

/**
 * The month row of the Calendar and of the report: the [previous] and [next] arrows with the [label] between them.
 * The label gets the modifier it must use. When the longest month name of the language would not fit on one line between the
 * arrows, the label takes the whole width above the arrows, so no month name is broken over two lines.
 */
@Composable
fun MonthRow(
    previous: @Composable () -> Unit,
    next: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        if (monthNamesFit(maxWidth - OnsiteSizes.touchTarget * 2 - OnsiteSpacing.sm * 2)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                previous()
                label(Modifier.weight(1f).padding(horizontal = OnsiteSpacing.sm))
                next()
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
                label(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    previous()
                    next()
                }
            }
        }
    }
}

/** True when the longest month name of the language, on one line, fits [available]: then no name is broken over two lines. */
@Composable
private fun monthNamesFit(available: Dp): Boolean {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleLarge
    val density = LocalDensity.current
    val locale = LocalLocale.current.platformLocale
    val widest = remember(measurer, style, density, locale) { widestMonthName(measurer, style, locale) }
    // A little room over the measured width: a name that fits to the pixel can still wrap.
    return widest + with(density) { OnsiteSpacing.xs.roundToPx() } <= with(density) { available.roundToPx() }
}

private fun widestMonthName(
    measurer: TextMeasurer,
    style: TextStyle,
    locale: Locale,
): Int =
    Month.entries.maxOf { month ->
        val name = month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, locale)
        measurer.measure(name, style, softWrap = false, maxLines = 1).size.width
    }
