package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.kotest.matchers.collections.shouldContain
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
        remaining(
            today = LocalDate.of(2026, 12, 28),
            records = listOf(DayRecord(LocalDate.of(2026, 12, 30), DayMark.VACATION)),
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

    private val tuesday = LocalDate.of(2026, 12, 22)
    private val christmas = LocalDate.of(2026, 12, 25)

    private fun remaining(
        today: LocalDate = tuesday,
        period: Period = december,
        records: List<DayRecord> = emptyList(),
        holidaysEnabled: Boolean = true,
    ) = BehindSchedulePolicy.remainingWorkdays(today, period, records, holidaysEnabled)

    @Test
    fun `a national holiday leaves the remaining workdays`() {
        remaining() shouldBe 7 // 22, 23, 24, 28, 29, 30, 31
    }

    @Test
    fun `with holidays off the national holiday counts again`() {
        remaining(holidaysEnabled = false) shouldBe 8
    }

    @Test
    fun `today does not count once it has a visit and the holiday still leaves`() {
        remaining(records = listOf(DayRecord(tuesday, DayMark.ATTENDED_AUTOMATIC))) shouldBe 6
    }

    @Test
    fun `an absence day leaves the remaining workdays`() {
        remaining(records = listOf(DayRecord(LocalDate.of(2026, 12, 29), DayMark.ABSENCE))) shouldBe 6
    }

    @Test
    fun `absence on a holiday is not subtracted twice`() {
        remaining(records = listOf(DayRecord(christmas, DayMark.ABSENCE))) shouldBe 7
        remaining(records = listOf(DayRecord(christmas, DayMark.ABSENCE)), holidaysEnabled = false) shouldBe 7
    }

    @Test
    fun `absence on another day besides the holiday leaves one more`() {
        remaining(records = listOf(DayRecord(LocalDate.of(2026, 12, 24), DayMark.ABSENCE))) shouldBe 6
    }

    @Test
    fun `vacation on a holiday is not subtracted twice`() {
        remaining(records = listOf(DayRecord(christmas, DayMark.VACATION))) shouldBe 7
    }

    @Test
    fun `a weekend holiday changes no count`() {
        // Week of Mon 9 to Sun 15 Nov: Republic Day is that Sunday.
        val monday = LocalDate.of(2026, 11, 9)
        val week = Period.Week(monday)

        remaining(today = monday, period = week) shouldBe 5
        remaining(today = monday, period = week, holidaysEnabled = false) shouldBe 5
    }

    @Test
    fun `holidays do not shrink the workdays of the period`() {
        december.workdays().size shouldBe 23
        december.workdays() shouldContain christmas
    }

    @Test
    fun `a weekly period stops at the end of the week and leaves the holiday`() {
        remaining(period = Period.Week(LocalDate.of(2026, 12, 21))) shouldBe 3 // 22, 23, 24
    }
}
