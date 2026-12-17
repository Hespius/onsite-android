package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ObserveProgressServiceTest {
    @Test
    fun `emits a new snapshot whenever a day changes`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            val service = ObserveProgressService(env.progress)

            service.current().test {
                awaitItem().current.attendedDays shouldBe 0
                env.days.upsert(DayRecord(LocalDate.of(2026, 12, 1), DayMark.ATTENDED_MANUAL))
                awaitItem().current.attendedDays shouldBe 1
            }
        }

    @Test
    fun `with a weekly goal the snapshot also carries the month total`() =
        runTest {
            val env = TestEnvironment()
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 3, cadence = Cadence.WEEKLY))
            // 2026-12-16 is a Wednesday; the 1st and 2nd belong to an earlier week.
            listOf(1, 2, 14, 15).forEach { env.days.upsert(DayRecord(LocalDate.of(2026, 12, it), DayMark.ATTENDED_AUTOMATIC)) }

            ObserveProgressService(env.progress).current().test {
                val snapshot = awaitItem()
                snapshot.current.attendedDays shouldBe 2
                snapshot.current.target shouldBe 3
                snapshot.attendedThisMonth shouldBe 4
            }
        }
}
