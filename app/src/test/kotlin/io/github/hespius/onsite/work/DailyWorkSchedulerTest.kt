package io.github.hespius.onsite.work

import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime

class DailyWorkSchedulerTest {
    @Test
    fun waitsUntilLaterTodayWhenTheTimeIsStillAhead() {
        val now = LocalDateTime.of(2026, 12, 16, 8, 30)

        DailyWorkScheduler.delayUntil(LocalTime.of(9, 0), now) shouldBe Duration.ofMinutes(30).toMillis()
    }

    @Test
    fun waitsUntilTomorrowWhenTheTimeHasPassed() {
        val now = LocalDateTime.of(2026, 12, 16, 9, 0)

        DailyWorkScheduler.delayUntil(LocalTime.of(9, 0), now) shouldBe Duration.ofDays(1).toMillis()
    }
}
