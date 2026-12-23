package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.ReportPeriod
import java.time.LocalDate
import java.time.YearMonth

/** Pure calculation of the [MonthlyReport] of [month], as seen on [today]. */
class MonthlyReportCalculator(
    private val progress: ProgressCalculator = ProgressCalculator(),
) {
    /**
     * The periods are the distinct goal periods of the days of [month], in order, each under the rule in force
     * for its day: one month line, or every week that touches the month, whole. A month line and later weekly
     * lines may overlap when the rule changes mid-month. Progress uses every record, as Home does, so vacation
     * planned after [today] lowers the target. Each period lists its visited days over the whole period, also
     * outside [month] and after [today]; only [MonthlyReport.detectedDays] and [MonthlyReport.manualDays] stop at [today].
     */
    fun report(
        month: YearMonth,
        today: LocalDate,
        rules: List<GoalRule>,
        records: List<DayRecord>,
        holidaysEnabled: Boolean,
    ): MonthlyReport {
        val monthRecords = records.filter { YearMonth.from(it.date) == month }
        val visited = monthRecords.filter { !it.date.isAfter(today) }
        val periods =
            (1..month.lengthOfMonth())
                .map { progress.progressFor(month.atDay(it), rules, records) }
                .filter { it.target != null }
                .distinctBy { it.period }
                .map {
                    ReportPeriod(
                        period = it.period,
                        visitedDays =
                            records
                                .filter { r -> r.mark.isAttended && it.period.contains(r.date) }
                                .map { r -> r.date }
                                .distinct()
                                .sorted(),
                        baseTarget = checkNotNull(it.baseTarget),
                        target = checkNotNull(it.target),
                        vacationWorkdays = it.vacationWorkdays,
                    )
                }
        val holidays =
            if (holidaysEnabled) {
                BrazilianHolidays.inYear(month.year).filter { YearMonth.from(it.date) == month }
            } else {
                emptyList()
            }
        return MonthlyReport(
            month = month,
            generatedOn = today,
            inProgress = YearMonth.from(today) == month,
            periods = periods,
            detectedDays = daysMarked(visited, DayMark.ATTENDED_AUTOMATIC),
            manualDays = daysMarked(visited, DayMark.ATTENDED_MANUAL),
            vacationDays = daysMarked(monthRecords, DayMark.VACATION),
            daysOff = daysMarked(monthRecords, DayMark.ABSENCE),
            holidays = holidays,
        )
    }

    private fun daysMarked(
        records: List<DayRecord>,
        mark: DayMark,
    ): List<LocalDate> = records.filter { it.mark == mark }.map { it.date }.distinct().sorted()
}
