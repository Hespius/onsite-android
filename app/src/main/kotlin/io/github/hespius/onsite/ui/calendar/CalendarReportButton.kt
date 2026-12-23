package io.github.hespius.onsite.ui.calendar

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.LocalDate
import java.time.YearMonth

private val ReportIconSize = 20.dp
private val BadgeIconSize = 14.dp
private val BadgeBorder = 1.dp

/**
 * The way into the monthly report: a full-width tonal button under the counts card. On the standard plan it carries a "Pro"
 * badge and opens the Pro screen instead of the report. TalkBack hears the title once, with "part of Onsite Pro" when locked.
 */
@Composable
internal fun ReportButton(
    state: CalendarUiState,
    onOpenReport: (YearMonth) -> Unit,
    onOpenPro: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val locked = state.report == ReportEntry.Locked
    val title = stringResource(R.string.calendar_report)
    // Only the title speaks: when locked it says "part of Onsite Pro" as well. The button itself has no description of its own,
    // or TalkBack would read the title twice.
    val titleSemantics =
        if (locked) {
            val spoken = stringResource(R.string.calendar_report_locked_description, title)
            Modifier.clearAndSetSemantics { contentDescription = spoken }
        } else {
            Modifier
        }
    FilledTonalButton(
        onClick = { if (locked) onOpenPro() else onOpenReport(state.month) },
        modifier =
            modifier
                .testTag("calendar_report_button")
                .fillMaxWidth()
                .heightIn(min = OnsiteSizes.touchTarget),
        enabled = state.canOpenReport,
        shape = RoundedCornerShape(OnsiteRadius.chip),
        contentPadding = PaddingValues(horizontal = OnsiteSpacing.md, vertical = OnsiteSpacing.sm),
    ) {
        Row(
            Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Description, contentDescription = null, modifier = Modifier.size(ReportIconSize))
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false).then(titleSemantics))
        }
        if (locked) ProBadge(Modifier.padding(start = OnsiteSpacing.sm))
    }
}

/** A small outlined pill with a lock. Silent for TalkBack: the button's own description already says it. */
@Composable
private fun ProBadge(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.testTag("calendar_report_badge").clearAndSetSemantics {},
        shape = RoundedCornerShape(OnsiteRadius.chip),
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(BadgeBorder, colors.outline),
    ) {
        Row(
            Modifier.padding(horizontal = OnsiteSpacing.sm, vertical = OnsiteSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(BadgeIconSize))
            Text(stringResource(R.string.calendar_report_pro_badge), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@OnsitePreviews
@Composable
private fun ReportButtonPreview() {
    OnsitePreview {
        val base = CalendarUiState(month = YearMonth.of(2026, 12), today = LocalDate.of(2026, 12, 16))
        Column(verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.md)) {
            ReportButton(base.copy(report = ReportEntry.Included), {}, {})
            ReportButton(base.copy(report = ReportEntry.Locked), {}, {})
            ReportButton(base.copy(report = ReportEntry.Unknown), {}, {})
        }
    }
}
