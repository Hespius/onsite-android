package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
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
}
