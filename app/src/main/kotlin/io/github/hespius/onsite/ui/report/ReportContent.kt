package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.ReportPeriod

/** How the status line of the summary is meant: sets its icon and colour. */
internal enum class Tone { OK, BAD, PROGRESS, NEUTRAL }

internal data class SummaryStatus(
    val text: String,
    val tone: Tone,
)

/** A bar of [segments] parts, [filled] of them reached. */
internal data class SummaryBar(
    val segments: Int,
    val filled: Int,
)

/** What the summary block of the page says, whatever the kind of goal. */
internal data class Summary(
    val label: String,
    val big: String,
    val small: String?,
    val status: SummaryStatus?,
    val bar: SummaryBar?,
    val note: String,
)

/** The goal periods of the report seen by kind: one month, only weeks, both, or none. */
internal enum class GoalKind { MONTHLY, WEEKLY, MIXED, NONE }

internal val MonthlyReport.goalKind: GoalKind
    get() =
        when {
            periods.isEmpty() -> GoalKind.NONE
            periods.all { it.period is Period.Week } -> GoalKind.WEEKLY
            periods.size == 1 -> GoalKind.MONTHLY
            else -> GoalKind.MIXED
        }

/** The table of periods is shown when a goal is measured in weeks. */
internal val MonthlyReport.hasPeriodTable: Boolean get() = goalKind == GoalKind.WEEKLY || goalKind == GoalKind.MIXED

internal fun MonthlyReport.summary(texts: ReportTexts): Summary =
    when (goalKind) {
        GoalKind.MONTHLY -> monthlySummary(texts, periods.single())
        GoalKind.WEEKLY -> weeklySummary(texts)
        GoalKind.MIXED -> visitsOnly(texts, texts.string(R.string.report_note_mixed))
        GoalKind.NONE -> visitsOnly(texts, texts.string(R.string.report_note_no_goal))
    }

private fun MonthlyReport.visitsOnly(
    texts: ReportTexts,
    note: String,
) = Summary(texts.string(R.string.report_label_visits), visitsInMonth.toString(), null, null, null, note)

private fun MonthlyReport.monthlySummary(
    texts: ReportTexts,
    period: ReportPeriod,
): Summary {
    val outcome = period.outcome(generatedOn)
    val hasTarget = period.target > 0
    return Summary(
        label = texts.string(R.string.report_label_visits),
        big = period.visits.toString(),
        small = if (hasTarget) texts.plural(R.plurals.report_of_visits, period.target, period.target) else null,
        status = SummaryStatus(texts.outcome(outcome), outcome.tone()),
        bar = if (hasTarget) SummaryBar(period.target, minOf(period.visits, period.target)) else null,
        note = monthlyNote(texts, period),
    )
}

private fun monthlyNote(
    texts: ReportTexts,
    period: ReportPeriod,
): String =
    when {
        period.target >= period.baseTarget -> texts.plural(R.plurals.report_note_monthly, period.baseTarget, period.baseTarget)
        period.baseTarget == 1 ->
            texts.plural(R.plurals.report_note_monthly_one_adjusted, period.vacationWorkdays, period.vacationWorkdays)
        else ->
            texts.plural(
                R.plurals.report_note_monthly_adjusted,
                period.vacationWorkdays,
                period.baseTarget,
                period.target,
                period.vacationWorkdays,
            )
    }

private fun MonthlyReport.weeklySummary(texts: ReportTexts): Summary {
    val outcomes = periods.map { it.outcome(generatedOn) }
    val counted = outcomes.count { it != ReportOutcome.NoTarget }
    val reached = outcomes.count { it == ReportOutcome.Reached }
    val missed = outcomes.count { it is ReportOutcome.Missed }
    val vacationWeeks = outcomes.count { it == ReportOutcome.NoTarget }
    val status =
        when {
            counted == 0 -> SummaryStatus(texts.string(R.string.report_outcome_no_target), Tone.NEUTRAL)
            missed > 0 -> SummaryStatus(texts.plural(R.plurals.report_outcome_missed_weeks, missed, missed), Tone.BAD)
            reached < counted -> SummaryStatus(texts.string(R.string.report_outcome_in_progress), Tone.PROGRESS)
            else -> SummaryStatus(texts.string(R.string.report_outcome_reached_all_weeks), Tone.OK)
        }
    val sentences =
        buildList {
            add(texts.plural(R.plurals.report_note_weekly_visits, visitsInMonth, visitsInMonth))
            val goals = periods.map { it.baseTarget }.distinct()
            if (goals.size == 1) add(texts.plural(R.plurals.report_note_weekly_goal, goals.single(), goals.single()))
            if (vacationWeeks > 0) add(texts.plural(R.plurals.report_note_weekly_vacation, vacationWeeks, vacationWeeks))
        }
    return Summary(
        label = texts.string(R.string.report_label_weeks),
        big = reached.toString(),
        small = texts.plural(R.plurals.report_of_weeks, counted, counted),
        status = status,
        bar = if (counted > 0) SummaryBar(counted, reached) else null,
        note = sentences.joinToString(" "),
    )
}
