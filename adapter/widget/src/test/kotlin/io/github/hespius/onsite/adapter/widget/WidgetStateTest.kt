package io.github.hespius.onsite.adapter.widget

import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

class WidgetStateTest {
    private val week = Period.Week(LocalDate.of(2026, 12, 14))

    private fun snapshot(
        attended: Int,
        target: Int?,
    ) = ProgressSnapshot(
        today = LocalDate.of(2026, 12, 16),
        current = PeriodProgress(week, attended, baseTarget = target, target = target, vacationWorkdays = 0),
        attendedThisMonth = 6,
    )

    @Test
    fun mapsTheSnapshotToWhatTheWidgetShows() {
        val state = WidgetState.from(snapshot(attended = 2, target = 3))

        state.remaining shouldBe 1
        state.isGoalMet shouldBe false
        state.attendedThisMonth shouldBe 6
        state.fraction shouldBe 2f / 3f
    }

    @Test
    fun progressBarNeverOverflowsWhenTheGoalIsExceeded() {
        val state = WidgetState.from(snapshot(attended = 5, target = 3))

        state.isGoalMet shouldBe true
        state.remaining shouldBe 0
        state.fraction shouldBe 1f
    }

    @Test
    fun withoutAGoalThereIsNothingRemaining() {
        WidgetState.from(snapshot(attended = 4, target = null)).remaining shouldBe null
    }
}
