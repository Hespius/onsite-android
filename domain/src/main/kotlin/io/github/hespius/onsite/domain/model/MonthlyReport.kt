package io.github.hespius.onsite.domain.model

import java.time.LocalDate
import java.time.YearMonth

/**
 * One goal period line of a [MonthlyReport]: a month, or a whole week that touches the report month.
 * Every figure covers the whole [period], also days outside the report month or after today.
 */
data class ReportPeriod(
    val period: Period,
    /** Every attended day of [period], automatic or manual, ascending. */
    val visitedDays: List<LocalDate>,
    /** The target of the rule in force, before the vacation adjustment. */
    val baseTarget: Int,
    /** The target after the vacation adjustment. */
    val target: Int,
    /** Monday-to-Friday vacation days of [period]. */
    val vacationWorkdays: Int,
) {
    val visits: Int get() = visitedDays.size
}

/** Summary of one calendar month. It holds no times, sessions, office location or visits removed by hand. */
data class MonthlyReport(
    val month: YearMonth,
    val generatedOn: LocalDate,
    val inProgress: Boolean,
    /** Empty when no goal rule governs the month. */
    val periods: List<ReportPeriod>,
    /** Days of [month] only, ascending. */
    val detectedDays: List<LocalDate>,
    val manualDays: List<LocalDate>,
    val vacationDays: List<LocalDate>,
    val daysOff: List<LocalDate>,
    /** National holidays of [month]; empty when the holiday setting is off. */
    val holidays: List<Holiday>,
)

/** What the monthly report shows: nothing without the plan's [ProFeature.MONTHLY_REPORT], else the report. */
sealed interface MonthlyReportResult {
    /** The plan does not include the report. It carries no data at all. */
    data object Locked : MonthlyReportResult

    data class Available(
        val report: MonthlyReport,
    ) : MonthlyReportResult
}
