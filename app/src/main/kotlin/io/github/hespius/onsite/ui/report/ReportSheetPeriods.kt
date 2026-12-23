package io.github.hespius.onsite.ui.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

private val ResultIcon = 16.dp
private const val DASH = "–"

/** The goal periods of the month, a row each: the weeks (or the month) with their days, goal and result. */
@Composable
internal fun PeriodsSection(
    report: MonthlyReport,
    texts: ReportTexts,
) {
    val rows =
        remember(report, texts) {
            val weeks = report.periods.map { it.period }.filterIsInstance<Period.Week>()
            report.periods.map { period ->
                val number = weeks.indexOf(period.period).takeIf { it >= 0 }?.let { (it + 1).toString() } ?: DASH
                periodRow(period, number, report.generatedOn, texts)
            }
        }
    val title = if (report.goalKind == GoalKind.WEEKLY) R.string.report_weeks_title else R.string.report_periods_title
    val footnote = if (report.goalKind == GoalKind.MIXED) R.string.report_periods_footnote else R.string.report_weeks_footnote
    Column(Modifier.testTag(ReportTags.PERIODS).fillMaxWidth()) {
        SectionHeading(texts.string(title))
        rows.forEachIndexed { index, row ->
            PeriodLine(index, row, texts)
            HorizontalDivider(thickness = 1.dp, color = PaperColors.dayOff)
        }
        Text(texts.string(footnote), modifier = Modifier.padding(top = OnsiteSpacing.sm), style = PaperType.footnote)
    }
}

@Composable
private fun PeriodLine(
    index: Int,
    row: TableRow,
    texts: ReportTexts,
) {
    val name = if (row.number == DASH) row.period else texts.string(R.string.report_period_week, row.number.toInt(), row.period)
    val color = row.result.tone.color()
    val rowModifier =
        Modifier
            .testTag(ReportTags.period(index))
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .padding(vertical = OnsiteSpacing.md)
    val whenAndDays: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
            Text(name, style = PaperType.bodyBold)
            Text(row.days, style = PaperType.note)
        }
    }
    val goalAndResult: @Composable (Modifier, Alignment.Horizontal) -> Unit = { modifier, align ->
        Column(modifier, horizontalAlignment = align, verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
            Text(goalText(row.goal), style = PaperType.goal, textAlign = if (align == Alignment.End) TextAlign.End else TextAlign.Start)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(row.result.tone.vector(), contentDescription = null, modifier = Modifier.size(ResultIcon), tint = color)
                Text(row.result.text, modifier = Modifier.padding(start = OnsiteSpacing.xs), style = PaperType.result(color))
            }
        }
    }
    if (LocalDensity.current.fontScale >= STACK_FROM_FONT_SCALE) {
        // With a very large font the two columns leave no room for words: they go one under the other.
        Column(rowModifier, verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
            whenAndDays(Modifier)
            goalAndResult(Modifier, Alignment.Start)
        }
    } else {
        Row(rowModifier, horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
            whenAndDays(Modifier.weight(WEEK_SHARE))
            goalAndResult(Modifier.weight(RESULT_SHARE), Alignment.End)
        }
    }
}

private const val STACK_FROM_FONT_SCALE = 1.3f
private const val WEEK_SHARE = 3f
private const val RESULT_SHARE = 2f

/** "3 of 4 (base 5)": the base is written smaller, as on the PDF. It stays one text. */
private fun goalText(goal: String): AnnotatedString {
    val tailFrom = goal.lastIndexOf(" (")
    if (tailFrom <= 0) return AnnotatedString(goal)
    return buildAnnotatedString {
        append(goal.substring(0, tailFrom))
        withStyle(
            SpanStyle(
                fontFamily = PaperType.goalTail.fontFamily,
                fontSize = PaperType.goalTail.fontSize,
                fontWeight = PaperType.goalTail.fontWeight,
                color = PaperColors.inkSoft,
            ),
        ) {
            append(goal.substring(tailFrom))
        }
    }
}
