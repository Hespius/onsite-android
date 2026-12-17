package io.github.hespius.onsite.domain.policy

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

    fun isBehind(
        progress: PeriodProgress,
        remainingWorkdays: Int,
    ): Boolean {
        val needed = progress.remaining ?: return false
        return needed > 0 && needed >= remainingWorkdays - SPARE_WORKDAYS
    }
}
