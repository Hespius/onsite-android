package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Period
import java.time.LocalDate

/** How vacation changes the target of a period. An interface because the company rule is still to be confirmed. */
fun interface VacationAdjustment {
    fun adjust(
        target: Int,
        period: Period,
        vacationDays: Set<LocalDate>,
    ): Int
}

/**
 * `ceil(target × (workdays − vacation workdays) / workdays)`.
 *
 * Only Monday–Friday vacation days count; holidays and other days off never lower the target.
 */
object ProportionalVacationAdjustment : VacationAdjustment {
    override fun adjust(
        target: Int,
        period: Period,
        vacationDays: Set<LocalDate>,
    ): Int {
        val workdays = period.workdays()
        if (workdays.isEmpty()) return target
        val available = workdays.count { it !in vacationDays }
        // Integer ceiling of target * available / workdays
        return (target * available + workdays.size - 1) / workdays.size
    }
}
