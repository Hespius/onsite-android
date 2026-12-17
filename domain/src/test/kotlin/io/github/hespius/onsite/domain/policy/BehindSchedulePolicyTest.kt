package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class BehindSchedulePolicyTest {
    private val december = Period.Month(YearMonth.of(2026, 12))

    private fun progress(attended: Int) =
        PeriodProgress(period = december, attendedDays = attended, baseTarget = 8, target = 8, vacationWorkdays = 0)

    @Test
    fun `remaining workdays include today and exclude weekends and vacation`() {
        // Mon 2026-12-28 .. Thu 2026-12-31 = 4 workdays; the 30th is vacation.
        BehindSchedulePolicy.remainingWorkdays(
            today = LocalDate.of(2026, 12, 28),
            period = december,
            vacationDays = setOf(LocalDate.of(2026, 12, 30)),
        ) shouldBe 3
    }

    @Test
    fun `behind when the visits still needed leave at most one spare workday`() {
        // 3 still needed, 4 workdays left -> only one spare day: alert
        BehindSchedulePolicy.isBehind(progress(attended = 5), remainingWorkdays = 4) shouldBe true
    }

    @Test
    fun `not behind with two or more spare workdays`() {
        BehindSchedulePolicy.isBehind(progress(attended = 5), remainingWorkdays = 5) shouldBe false
    }

    @Test
    fun `never behind once the goal is met`() {
        BehindSchedulePolicy.isBehind(progress(attended = 8), remainingWorkdays = 0) shouldBe false
    }

    @Test
    fun `never behind without a target`() {
        val noTarget = PeriodProgress(period = december, attendedDays = 0, baseTarget = null, target = null, vacationWorkdays = 0)

        BehindSchedulePolicy.isBehind(noTarget, remainingWorkdays = 1) shouldBe false
    }
}
