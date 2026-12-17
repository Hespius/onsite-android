package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Period
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class VacationAdjustmentTest {
    private val adjustment = ProportionalVacationAdjustment

    // January 2027 has 21 workdays.
    private val january = Period.Month(YearMonth.of(2027, 1))

    private fun days(
        from: LocalDate,
        to: LocalDate,
    ) = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toSet()

    @Test
    fun `without vacation the target is unchanged`() {
        adjustment.adjust(target = 8, period = january, vacationDays = emptySet()) shouldBe 8
    }

    @Test
    fun `vacation reduces the target proportionally, rounding up`() {
        // 10 vacation workdays out of 21: ceil(8 * 11 / 21) = ceil(4.19) = 5
        val vacation = days(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 15))

        adjustment.adjust(target = 8, period = january, vacationDays = vacation) shouldBe 5
    }

    @Test
    fun `vacation on weekends does not count`() {
        val weekend = setOf(LocalDate.of(2027, 1, 9), LocalDate.of(2027, 1, 10))

        adjustment.adjust(target = 8, period = january, vacationDays = weekend) shouldBe 8
    }

    @Test
    fun `a full week of vacation clears a weekly target`() {
        val week = Period.Week(LocalDate.of(2027, 1, 4))

        adjustment.adjust(target = 3, period = week, vacationDays = days(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 8))) shouldBe 0
    }

    @Test
    fun `a partial week of vacation scales a weekly target`() {
        // 2 vacation days: ceil(3 * 3 / 5) = 2
        val week = Period.Week(LocalDate.of(2027, 1, 4))

        adjustment.adjust(target = 3, period = week, vacationDays = days(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 5))) shouldBe 2
    }

    @Test
    fun `vacation outside the period is ignored`() {
        adjustment.adjust(target = 8, period = january, vacationDays = setOf(LocalDate.of(2027, 2, 1))) shouldBe 8
    }
}
