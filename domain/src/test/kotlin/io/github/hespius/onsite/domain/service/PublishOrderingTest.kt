package io.github.hespius.onsite.domain.service

import io.github.hespius.onsite.domain.fake.GatedProgressPublisher
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Plan
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class PublishOrderingTest {
    private val visit = DayRecord(LocalDate.of(2026, 12, 15), DayMark.ATTENDED_AUTOMATIC)

    private fun gated(plan: Plan = Plan.PRO): Pair<TestEnvironment, GatedProgressPublisher> {
        val env = TestEnvironment().apply { plans.plan = plan }
        val publisher = GatedProgressPublisher()
        return env to publisher
    }

    private fun TestEnvironment.progressWith(publisher: GatedProgressPublisher) =
        ProgressService(days, rules, holidaySettings, plans, publisher, clock)

    @Test
    fun `when two publications overlap the last snapshot published has the latest day record`() =
        runTest {
            val (env, publisher) = gated()
            val progress = env.progressWith(publisher)
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            // The first publication has read the state without the visit and waits to hand it over.
            launch(dispatcher) { progress.publish() }
            publisher.entered.isCompleted shouldBe true
            env.days.upsert(visit)
            launch(dispatcher) { progress.publish() }

            publisher.gate.complete(Unit)
            advanceUntilIdle()

            publisher.landed.last() shouldBe progress.snapshot()
            publisher.landed.last().lastVisit shouldBe visit.date
        }

    @Test
    fun `a publication that read pro cannot overwrite one that read standard afterwards`() =
        runTest {
            val (env, publisher) = gated(Plan.PRO)
            val progress = env.progressWith(publisher)
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            launch(dispatcher) { progress.publish() }
            publisher.entered.isCompleted shouldBe true
            env.plans.plan = Plan.STANDARD
            launch(dispatcher) { progress.publish() }

            publisher.gate.complete(Unit)
            advanceUntilIdle()

            publisher.landed.last().month.shouldBeEmpty()
        }

    @Test
    fun `a publication that fails releases the lock for the next one`() =
        runTest {
            val env = TestEnvironment()
            env.publisher.failWith = IllegalStateException("widget gone")
            shouldThrow<IllegalStateException> { env.progress.publish() }
            env.publisher.failWith = null

            withTimeout(1_000) { env.progress.publish() }

            env.publisher.published.size shouldBe 1
        }

    @Test
    fun `a publication that is cancelled releases the lock for the next one`() =
        runTest {
            val (env, publisher) = gated()
            val progress = env.progressWith(publisher)
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val first = launch(dispatcher) { progress.publish() }
            publisher.entered.isCompleted shouldBe true

            first.cancel()
            first.join()

            withTimeout(1_000) { progress.publish() }
            publisher.landed.size shouldBe 1
        }

    @Test
    fun `a publication that waits for the lock and is cancelled does not block the others`() =
        runTest {
            val (env, publisher) = gated()
            val progress = env.progressWith(publisher)
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            launch(dispatcher) { progress.publish() }
            val waiting = launch(dispatcher) { progress.publish() }
            val done = CompletableDeferred<Unit>()
            launch(dispatcher) {
                progress.publish()
                done.complete(Unit)
            }

            waiting.cancel()
            publisher.gate.complete(Unit)
            advanceUntilIdle()

            done.isCompleted shouldBe true
            publisher.landed.shouldNotBeEmpty()
        }

    @Test
    fun `use cases that publish in sequence finish without a deadlock`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            withTimeout(1_000) {
                env.progress.publish()
                env.progress.refresh()
                env.manageHolidays.setEnabled(false)
                env.manageHolidays.setEnabled(true)
                env.manageAppearance.publish()
            }

            env.publisher.published.size shouldBe 4
        }
}
