package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

/** One workday of the strip: [label] is the short text drawn, [name] the full day for screen readers. */
data class WeekDay(
    val label: String,
    val name: String,
    val visited: Boolean,
)

/** Row of squares, one per workday; a visit is accent coloured. */
@Composable
fun WeekStrip(
    days: List<WeekDay>,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
        days.forEach { day -> DaySquare(day, Modifier.weight(1f)) }
    }
}

@Composable
private fun DaySquare(
    day: WeekDay,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(if (day.visited) R.string.week_day_visited else R.string.week_day_missed, day.name)
    Box(
        modifier =
            modifier
                .aspectRatio(1f)
                .clip(RoundedCornerShape(OnsiteRadius.chip))
                .background(if (day.visited) colors.primary else colors.outlineVariant)
                .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            day.label,
            style = MaterialTheme.typography.labelLarge,
            color = if (day.visited) colors.onPrimary else colors.onSurfaceVariant,
        )
    }
}

@OnsitePreviews
@Composable
private fun WeekStripPreview() {
    OnsitePreview {
        WeekStrip(
            listOf(
                WeekDay("M", "Mon 14", true),
                WeekDay("T", "Tue 15", false),
                WeekDay("W", "Wed 16", true),
                WeekDay("T", "Thu 17", true),
                WeekDay("F", "Fri 18", false),
            ),
        )
    }
}
