package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Period
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class ProgressCalculatorTest {
    private val calculator = ProgressCalculator()
    private val rules = listOf(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 8, cadence = Cadence.MONTHLY))
    private val today = LocalDate.of(2026, 12, 16)

    private fun record(
        day: Int,
        mark: DayMark,
    ) = DayRecord(LocalDate.of(2026, 12, day), mark)

    @Test
    fun `counts automatic and manual visits of the current period, weekends included`() {
        val records =
            listOf(
                record(1, DayMark.ATTENDED_AUTOMATIC),
                record(2, DayMark.ATTENDED_MANUAL),
                record(13, DayMark.ATTENDED_AUTOMATIC), // Sunday
                record(3, DayMark.NOT_ATTENDED_MANUAL),
                record(4, DayMark.ABSENCE),
                DayRecord(LocalDate.of(2026, 11, 30), DayMark.ATTENDED_AUTOMATIC),
            )

        val progress = calculator.progressFor(today, rules, records)

        progress.period shouldBe Period.Month(YearMonth.of(2026, 12))
        progress.attendedDays shouldBe 3
        progress.target shouldBe 8
        progress.remaining shouldBe 5
        progress.isGoalMet shouldBe false
    }

    @Test
    fun `vacation lowers the target of the period`() {
        // December 2026 has 23 workdays; 10 of vacation: ceil(8 * 13 / 23) = 5
        val vacation = (14..25).map { record(it, DayMark.VACATION) }

        val progress = calculator.progressFor(today, rules, vacation)

        progress.baseTarget shouldBe 8
        progress.target shouldBe 5
        progress.vacationWorkdays shouldBe 10
    }

    @Test
    fun `without a rule the period is the month and there is no target`() {
        val progress = calculator.progressFor(today, emptyList(), listOf(record(1, DayMark.ATTENDED_MANUAL)))

        progress.period shouldBe Period.Month(YearMonth.of(2026, 12))
        progress.attendedDays shouldBe 1
        progress.target.shouldBeNull()
        progress.remaining.shouldBeNull()
    }

    @Test
    fun `the goal is met once attended days reach the target`() {
        val records = (1..8).map { record(it, DayMark.ATTENDED_AUTOMATIC) }

        calculator.progressFor(today, rules, records).isGoalMet shouldBe true
    }

    @Test
    fun `history walks back period by period`() {
        val records = listOf(DayRecord(LocalDate.of(2026, 6, 1), DayMark.ATTENDED_MANUAL))

        val history = calculator.history(today, rules, records, count = 3)

        history.map { it.period } shouldBe
            listOf(
                Period.Month(YearMonth.of(2026, 11)),
                Period.Month(YearMonth.of(2026, 10)),
                Period.Month(YearMonth.of(2026, 9)),
            )
    }

    @Test
    fun `history stops before the first goal or record`() {
        // Rule starts 2026-01-01; nothing earlier is shown even when more periods are asked for.
        val history = calculator.history(LocalDate.of(2026, 3, 10), rules, emptyList(), count = 6)

        history.map { it.period } shouldBe listOf(Period.Month(YearMonth.of(2026, 2)), Period.Month(YearMonth.of(2026, 1)))
    }

    @Test
    fun `history is empty when there is nothing yet`() {
        calculator.history(today, emptyList(), emptyList(), count = 6) shouldBe emptyList()
    }

    // --- extended snapshot helpers (lastWeek, previousPeriods) ---

    @Test
    fun `last week is Monday to Friday of the previous week with the visited flags`() {
        // today is Wed 2026-12-16: last week is Mon 12/7 .. Fri 12/11
        val records =
            listOf(
                record(7, DayMark.ATTENDED_AUTOMATIC),
                record(9, DayMark.ATTENDED_MANUAL),
                record(10, DayMark.NOT_ATTENDED_MANUAL),
                record(12, DayMark.ATTENDED_AUTOMATIC), // Saturday: outside the strip
                record(14, DayMark.ATTENDED_AUTOMATIC), // this week
            )

        calculator.lastWeek(today, records) shouldBe
            listOf(
                DayVisit(LocalDate.of(2026, 12, 7), true),
                DayVisit(LocalDate.of(2026, 12, 8), false),
                DayVisit(LocalDate.of(2026, 12, 9), true),
                DayVisit(LocalDate.of(2026, 12, 10), false),
                DayVisit(LocalDate.of(2026, 12, 11), false),
            )
    }

    @Test
    fun `last week crosses the year boundary`() {
        // Tue 2027-01-05: last week is Mon 2026-12-28 .. Fri 2027-01-01
        val records =
            listOf(
                DayRecord(LocalDate.of(2026, 12, 31), DayMark.ATTENDED_AUTOMATIC),
                DayRecord(LocalDate.of(2027, 1, 1), DayMark.ATTENDED_MANUAL),
            )

        val week = calculator.lastWeek(LocalDate.of(2027, 1, 5), records)

        week.map { it.date } shouldBe
            listOf(
                LocalDate.of(2026, 12, 28),
                LocalDate.of(2026, 12, 29),
                LocalDate.of(2026, 12, 30),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2027, 1, 1),
            )
        week.map { it.visited } shouldBe listOf(false, false, false, true, true)
    }

    @Test
    fun `last week on a Monday is the week that just ended`() {
        calculator.lastWeek(LocalDate.of(2026, 12, 14), emptyList()).map { it.date } shouldBe
            (7..11).map { LocalDate.of(2026, 12, it) }
    }

    @Test
    fun `last week on a Saturday is the work week that is ending`() {
        calculator.lastWeek(LocalDate.of(2026, 12, 19), emptyList()).map { it.date } shouldBe
            (14..18).map { LocalDate.of(2026, 12, it) }
    }

    @Test
    fun `last week on a Sunday is the work week that is ending, with its visited flags`() {
        val records =
            listOf(
                record(14, DayMark.ATTENDED_AUTOMATIC),
                record(16, DayMark.ATTENDED_MANUAL),
                record(8, DayMark.ATTENDED_AUTOMATIC), // the week before: outside the strip
            )

        val week = calculator.lastWeek(LocalDate.of(2026, 12, 20), records)

        week.map { it.date } shouldBe (14..18).map { LocalDate.of(2026, 12, it) }
        week.map { it.visited } shouldBe listOf(true, false, true, false, false)
    }
}
