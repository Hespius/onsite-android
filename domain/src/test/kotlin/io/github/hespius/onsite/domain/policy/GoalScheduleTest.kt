package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate

class GoalScheduleTest {
    private val eightPerMonth = GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 8, cadence = Cadence.MONTHLY)
    private val threePerWeek = GoalRule(effectiveFrom = LocalDate.of(2028, 3, 1), target = 3, cadence = Cadence.WEEKLY)

    @Test
    fun `there is no goal before any rule starts`() {
        GoalSchedule(listOf(eightPerMonth)).ruleFor(LocalDate.of(2025, 11, 10)).shouldBeNull()
    }

    @Test
    fun `the latest rule that already started is in force`() {
        GoalSchedule(listOf(eightPerMonth, threePerWeek)).ruleFor(LocalDate.of(2027, 6, 10)) shouldBe eightPerMonth
        GoalSchedule(listOf(eightPerMonth, threePerWeek)).ruleFor(LocalDate.of(2028, 5, 10)) shouldBe threePerWeek
    }

    @Test
    fun `a new rule already governs the whole period in which it starts`() {
        val tenPerMonth = GoalRule(effectiveFrom = LocalDate.of(2026, 6, 20), target = 10, cadence = Cadence.MONTHLY)

        GoalSchedule(listOf(eightPerMonth, tenPerMonth)).ruleFor(LocalDate.of(2026, 6, 2)) shouldBe tenPerMonth
        GoalSchedule(listOf(eightPerMonth, tenPerMonth)).ruleFor(LocalDate.of(2026, 5, 29)) shouldBe eightPerMonth
    }

    @Test
    fun `a weekly rule starting mid-week governs that whole week`() {
        // 2028-03-01 is a Wednesday; its week starts on Monday 2028-02-28.
        GoalSchedule(listOf(eightPerMonth, threePerWeek)).ruleFor(LocalDate.of(2028, 2, 28)) shouldBe threePerWeek
        GoalSchedule(listOf(eightPerMonth, threePerWeek)).ruleFor(LocalDate.of(2028, 2, 27)) shouldBe eightPerMonth
    }
}
