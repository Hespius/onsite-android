package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.ReportPeriod
import java.time.LocalDate

/** What one goal period of the report amounts to on the day the report is made. */
internal sealed interface ReportOutcome {
    data object Reached : ReportOutcome

    /** The target is 0: vacation covers the whole period. */
    data object NoTarget : ReportOutcome

    data object NotStarted : ReportOutcome

    data class InProgress(
        val missing: Int,
    ) : ReportOutcome

    data class Missed(
        val missing: Int,
    ) : ReportOutcome
}

/** The outcome of this period on [generatedOn]. Reached comes first: visits above the target count before the period ends. */
internal fun ReportPeriod.outcome(generatedOn: LocalDate): ReportOutcome =
    when {
        target > 0 && visits >= target -> ReportOutcome.Reached
        target <= 0 -> ReportOutcome.NoTarget
        generatedOn.isBefore(period.start) -> ReportOutcome.NotStarted
        !generatedOn.isAfter(period.end) -> ReportOutcome.InProgress(target - visits)
        else -> ReportOutcome.Missed(target - visits)
    }

/** Days of the month the person went to the office, detected or marked by hand. */
internal val MonthlyReport.visitsInMonth: Int get() = detectedDays.size + manualDays.size

/** True when the month has at least one visit, vacation day or day off. Holidays alone are not records. */
internal val MonthlyReport.hasRecords: Boolean
    get() = detectedDays.isNotEmpty() || manualDays.isNotEmpty() || vacationDays.isNotEmpty() || daysOff.isNotEmpty()

/** How an outcome is shown, in the summary and in the table. */
internal fun ReportOutcome.tone(): Tone =
    when (this) {
        ReportOutcome.Reached -> Tone.OK
        is ReportOutcome.Missed -> Tone.BAD
        is ReportOutcome.InProgress -> Tone.PROGRESS
        ReportOutcome.NotStarted, ReportOutcome.NoTarget -> Tone.NEUTRAL
    }
