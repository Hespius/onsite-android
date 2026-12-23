package io.github.hespius.onsite.domain.service

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.usecase.ObserveProgressService
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ProgressServicePlanTest {
    /** A December with visits, so the snapshot has a non-empty month, a last visit and a last week. */
    private suspend fun environment(plan: Plan): TestEnvironment =
        TestEnvironment().apply {
            eightPerMonth()
            plans.plan = plan
            days.upsert(DayRecord(LocalDate.of(2026, 12, 3), DayMark.ATTENDED_AUTOMATIC))
            days.upsert(DayRecord(LocalDate.of(2026, 12, 9), DayMark.ATTENDED_MANUAL))
            days.upsert(DayRecord(LocalDate.of(2026, 12, 14), DayMark.VACATION))
        }

    @Test
    fun `on pro the published snapshot carries the whole month`() =
        runTest {
            val env = environment(Plan.PRO)

            env.progress.publish()

            val published = env.publisher.published.single()
            published.month.map { it.date } shouldBe (1..31).map { LocalDate.of(2026, 12, it) }
            published shouldBe env.progress.snapshot()
        }

    @Test
    fun `on standard the published snapshot has an empty month and every other field of the pro one`() =
        runTest {
            val pro = environment(Plan.PRO)
            pro.progress.publish()
            val proSnapshot = pro.publisher.published.single()
            proSnapshot.month.shouldNotBeEmpty()

            val standard = environment(Plan.STANDARD)
            standard.progress.publish()

            standard.publisher.published.single() shouldBe proSnapshot.copy(month = emptyList())
        }

    @Test
    fun `refresh publishes the same gated snapshot as publish`() =
        runTest {
            val env = environment(Plan.STANDARD)

            env.progress.refresh()

            env.publisher.published.single().month.shouldBeEmpty()
        }

    @Test
    fun `the snapshot returned by publish is the one published`() =
        runTest {
            val env = environment(Plan.STANDARD)

            val returned = env.progress.publish()

            returned shouldBe env.publisher.published.single()
        }

    @Test
    fun `the month comes back when the plan changes to pro`() =
        runTest {
            val env = environment(Plan.STANDARD)
            env.progress.publish()
            env.plans.plan = Plan.PRO

            env.progress.publish()

            env.publisher.published.first().month.shouldBeEmpty()
            env.publisher.published.last().month.size shouldBe 31
        }

    @Test
    fun `observing progress stays complete on the standard plan`() =
        runTest {
            val pro = environment(Plan.PRO)
            val standard = environment(Plan.STANDARD)
            val expected = ObserveProgressService(pro.progress).current().first()

            ObserveProgressService(standard.progress).current().test {
                val snapshot = awaitItem()
                snapshot.month.shouldNotBeEmpty()
                snapshot shouldBe expected
            }
        }

    @Test
    fun `a failing plan source fails the publish and publishes nothing`() =
        runTest {
            val env = environment(Plan.STANDARD)
            env.plans.failWith = IllegalStateException("no plan")

            shouldThrow<IllegalStateException> { env.progress.publish() }

            env.publisher.published.shouldBeEmpty()
        }
}
