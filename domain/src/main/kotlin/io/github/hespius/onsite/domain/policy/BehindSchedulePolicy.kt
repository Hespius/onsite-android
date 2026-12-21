package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import java.time.LocalDate

/** "You are behind" = the visits still needed leave at most one spare workday in the period. */
object BehindSchedulePolicy {
    private const val SPARE_WORKDAYS = 1

    /** Workdays from [today] (inclusive) to the end of [period], minus vacation. */
    fun remainingWorkdays(
        today: LocalDate,
        period: Period,
        vacationDays: Set<LocalDate>,
    ): Int = period.workdays().count { !it.isBefore(today) && it !in vacationDays }

    /**
     * Workdays still available in [period]: from today only while today has no visit, otherwise
     * from tomorrow, minus vacation. Single source for the snapshot and the behind-schedule check.
     */
    fun remainingWorkdays(
        today: LocalDate,
        period: Period,
        records: List<DayRecord>,
    ): Int {
        val vacation = records.filter { it.mark == DayMark.VACATION && period.contains(it.date) }.map { it.date }.toSet()
        val todayVisited = records.any { it.date == today && it.mark.isAttended }
        return remainingWorkdays(if (todayVisited) today.plusDays(1) else today, period, vacation)
    }

    fun isBehind(
        progress: PeriodProgress,
        remainingWorkdays: Int,
    ): Boolean {
        val needed = progress.remaining ?: return false
        return needed > 0 && needed >= remainingWorkdays - SPARE_WORKDAYS
    }
}
