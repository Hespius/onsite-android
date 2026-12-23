@file:Suppress("MagicNumber") // geometry of a sheet of paper, in points

package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.ReportPeriod
import java.time.LocalDate

private const val NUMBER_WIDTH = 26f
private const val PERIOD_WIDTH = 88f
private const val GOAL_WIDTH = 96f
private const val RESULT_WIDTH = 148f
private const val CELL_PADDING = 6f
private const val ROW_PADDING = 4f
private const val ROW_LINE = 13f
private const val RESULT_ICON = 11f

private class Columns {
    val number = CONTENT_LEFT
    val period = number + NUMBER_WIDTH
    val days = period + PERIOD_WIDTH
    val goal = CONTENT_RIGHT - RESULT_WIDTH - GOAL_WIDTH
    val result = CONTENT_RIGHT - RESULT_WIDTH
    val daysWidth = goal - days
}

internal data class TableRow(
    val number: String,
    val period: String,
    val days: String,
    val goal: String,
    val result: SummaryStatus,
)

/**
 * The goal periods of the month, one row each, with a footnote under them. A weekly goal has the footnote on whole weeks;
 * a mixed month has another one, on the goal in force for each period. Returns the bottom.
 */
internal fun LayoutKit.periodTable(top: Float): Float {
    val weekPeriods = report.periods.map { it.period }.filterIsInstance<Period.Week>()
    val titleRes = if (report.goalKind == GoalKind.WEEKLY) R.string.report_weeks_title else R.string.report_periods_title
    var y = heading(texts.string(titleRes), CONTENT_LEFT, top) + 6f
    val cols = Columns()

    val headerTexts =
        listOf(
            cols.number to R.string.report_col_number,
            cols.period to R.string.report_col_period,
            cols.days to R.string.report_col_days,
            cols.goal to R.string.report_col_goal,
            cols.result to R.string.report_col_result,
        )
    for ((x, res) in headerTexts) b.text(texts.string(res), x + CELL_PADDING, b.baseline(columnTitle, y, 11f), columnTitle)
    y += 11f + 3f
    b.hLine(CONTENT_LEFT, CONTENT_RIGHT, y, 1.2f, Paper.ink)

    for (period in report.periods) {
        val number = weekPeriods.indexOf(period.period).takeIf { it >= 0 }?.let { (it + 1).toString() } ?: "–"
        y = tableRow(y, cols, rowOf(period, number))
    }
    val footnoteText = if (report.goalKind == GoalKind.MIXED) R.string.report_periods_footnote else R.string.report_weeks_footnote
    return b.paragraph(texts.string(footnoteText), CONTENT_LEFT, y + 5f, CONTENT_WIDTH, footnote, 11f)
}

private fun LayoutKit.rowOf(
    period: ReportPeriod,
    number: String,
): TableRow = periodRow(period, number, report.generatedOn, texts)

/** The words of one line of the table of periods; the screen writes the same ones. [number] is the week's, or a dash. */
internal fun periodRow(
    period: ReportPeriod,
    number: String,
    generatedOn: LocalDate,
    texts: ReportTexts,
): TableRow {
    val outcome = period.outcome(generatedOn)
    val resultText = if (outcome == ReportOutcome.Reached) texts.string(R.string.report_row_reached) else texts.outcome(outcome)
    val goal =
        when {
            period.target <= 0 -> texts.string(R.string.report_row_no_goal_base, period.baseTarget)
            period.baseTarget != period.target -> texts.string(R.string.report_row_goal_base, period.visits, period.target, period.baseTarget)
            else -> texts.string(R.string.report_row_goal, period.visits, period.target)
        }
    // The month line of a mixed report does not repeat the days: they are in the days section.
    val wholeMonth = period.period !is Period.Week
    val days =
        when {
            wholeMonth -> texts.string(R.string.report_row_see_days, texts.string(R.string.report_days_title))
            period.visitedDays.isEmpty() -> texts.string(R.string.report_row_no_visits)
            else -> texts.dayList(period.visitedDays)
        }
    val periodText = if (wholeMonth) texts.string(R.string.report_row_whole_month) else texts.period(period.period)
    return TableRow(number, periodText, days, goal, SummaryStatus(resultText, outcome.tone()))
}

/** Draws one row below [top]; returns its bottom, with the line under it. */
private fun LayoutKit.tableRow(
    top: Float,
    cols: Columns,
    row: TableRow,
): Float {
    val numberPaint = paint(Face.INTER, 9.5f, 700, Paper.ink)
    val goalPaint = paint(Face.SPACE_GROTESK, 9.5f, 700, Paper.ink)
    val tailPaint = paint(Face.INTER, 8.5f, 400, Paper.inkSoft)
    val resultPaint = paint(Face.INTER, 9.5f, 600, row.result.tone.paperColor())
    val textTop = top + ROW_PADDING
    val textWidth = { width: Float -> width - 2 * CELL_PADDING }

    b.text(row.number, cols.number + CELL_PADDING, b.baseline(numberPaint, textTop, ROW_LINE), numberPaint)
    val periodBottom = b.paragraph(row.period, cols.period + CELL_PADDING, textTop, textWidth(PERIOD_WIDTH), body, ROW_LINE)
    val daysBottom = b.paragraph(row.days, cols.days + CELL_PADDING, textTop, cols.daysWidth - 2 * CELL_PADDING, body, ROW_LINE)

    val goalX = cols.goal + CELL_PADDING
    val goalBaseline = b.baseline(goalPaint, textTop, ROW_LINE)
    val tailFrom = row.goal.lastIndexOf(" (")
    if (tailFrom > 0) b.textWithTail(row.goal, tailFrom, goalX, goalBaseline, goalPaint, tailPaint) else b.text(row.goal, goalX, goalBaseline, goalPaint)

    b.icon(row.result.tone.icon(), cols.result + CELL_PADDING, textTop + (ROW_LINE - RESULT_ICON) / 2f, RESULT_ICON, row.result.tone.paperColor())
    val resultX = cols.result + CELL_PADDING + RESULT_ICON + 4f
    val resultBottom = b.paragraph(row.result.text, resultX, textTop, CONTENT_RIGHT - CELL_PADDING - resultX, resultPaint, ROW_LINE)

    val bottom = maxOf(periodBottom, daysBottom, resultBottom, textTop + ROW_LINE) + ROW_PADDING
    b.hLine(CONTENT_LEFT, CONTENT_RIGHT, bottom, 0.6f, Paper.line)
    return bottom
}
