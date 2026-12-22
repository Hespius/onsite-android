package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import java.time.LocalDate

/**
 * "You are behind" = the visits still needed leave at most one spare workday in the period.
 *
 * The remaining workdays leave out weekends, days marked vacation or absence and, when the
 * setting is on, Brazilian national holidays. That count is the remaining workdays shown in the
 * snapshot (Home and widget) and used by the behind-schedule check. The target itself is lowered
 * by vacation alone (see ADR 0004).
 */
object BehindSchedulePolicy {
    private const val SPARE_WORKDAYS = 1

    /** Workdays from [today] (inclusive) to the end of [period], minus the [excludedDays]. */
    private fun remainingWorkdays(
        today: LocalDate,
        period: Period,
        excludedDays: Set<LocalDate>,
    ): Int = period.workdays().count { !it.isBefore(today) && it !in excludedDays }

    /**
     * Workdays still available in [period]: from today only while today has no visit, otherwise
     * from tomorrow, minus vacation and absence days and, when [holidaysEnabled], national
     * holidays. A day is subtracted once however many reasons it has. Single source for the
     * snapshot and the behind-schedule check.
     */
    fun remainingWorkdays(
        today: LocalDate,
        period: Period,
        records: List<DayRecord>,
        holidaysEnabled: Boolean,
    ): Int {
        val off =
            records
                .filter { (it.mark == DayMark.VACATION || it.mark == DayMark.ABSENCE) && period.contains(it.date) }
                .map { it.date }
                .toSet()
        val holidays = if (holidaysEnabled) period.days().filter { BrazilianHolidays.on(it) != null }.toSet() else emptySet()
        val todayVisited = records.any { it.date == today && it.mark.isAttended }
        return remainingWorkdays(if (todayVisited) today.plusDays(1) else today, period, off + holidays)
    }

    fun isBehind(
        progress: PeriodProgress,
        remainingWorkdays: Int,
    ): Boolean {
        val needed = progress.remaining ?: return false
        return needed > 0 && needed >= remainingWorkdays - SPARE_WORKDAYS
    }
}
