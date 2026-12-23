package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.GatedProgressPublisher
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.PresenceSession
import io.github.hespius.onsite.domain.service.ProgressService
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class RecordOfficeTransitionServiceTest {
    private val today = LocalDate.of(2026, 12, 16)

    private fun service(env: TestEnvironment) =
        RecordOfficeTransitionService(
            env.sessions,
            env.days,
            env.preferences,
            env.notifier,
            env.progress,
            env.presencePolicy,
            env.clock,
        )

    private suspend fun TestEnvironment.stay(
        service: RecordOfficeTransitionService,
        from: LocalTime,
        to: LocalTime,
    ) {
        clock.set(today, from)
        service.entered()
        clock.set(today, to)
        service.exited()
    }

    @Test
    fun `an hour in the office registers the day, notifies and refreshes the widget`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            val service = service(env)

            env.stay(service, LocalTime.of(9, 0), LocalTime.of(10, 0))

            env.days.get(today) shouldBe DayRecord(today, DayMark.ATTENDED_AUTOMATIC)
            env.notifier.registered shouldBe listOf(today)
            env.publisher.published.last().current.attendedDays shouldBe 1
        }

    @Test
    fun `a short visit is not registered`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)

            env.stay(service, LocalTime.of(9, 0), LocalTime.of(9, 30))

            env.days.get(today).shouldBeNull()
            env.notifier.registered.shouldBeEmpty()
        }

    @Test
    fun `the lunch break does not reset the count`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)

            env.stay(service, LocalTime.of(9, 0), LocalTime.of(9, 40))
            env.stay(service, LocalTime.of(13, 0), LocalTime.of(13, 30))

            env.days.get(today)?.mark shouldBe DayMark.ATTENDED_AUTOMATIC
        }

    @Test
    fun `the day is registered once even with several visits`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)

            env.stay(service, LocalTime.of(9, 0), LocalTime.of(11, 0))
            env.stay(service, LocalTime.of(13, 0), LocalTime.of(15, 0))

            env.notifier.registered shouldHaveSize 1
        }

    @Test
    fun `evaluating while still inside registers the day without waiting for the exit`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.clock.set(today, LocalTime.of(9, 0))
            service.entered()

            env.clock.set(today, LocalTime.of(10, 1))
            service.evaluate()

            env.days.get(today)?.mark shouldBe DayMark.ATTENDED_AUTOMATIC
        }

    @Test
    fun `a day the user marked by hand is never overwritten`() =
        runTest {
            val env = TestEnvironment()
            env.days.upsert(DayRecord(today, DayMark.NOT_ATTENDED_MANUAL))
            val service = service(env)

            env.stay(service, LocalTime.of(9, 0), LocalTime.of(12, 0))

            env.days.get(today)?.mark shouldBe DayMark.NOT_ATTENDED_MANUAL
            env.notifier.registered.shouldBeEmpty()
        }

    @Test
    fun `a session left open yesterday is closed at 23h59 before a new one starts`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.clock.set(today.minusDays(1), LocalTime.of(18, 0))
            service.entered()

            env.clock.set(today, LocalTime.of(9, 0))
            service.entered()

            env.sessions.sessions shouldHaveSize 2
            env.sessions.sessions.first().exitedAt shouldBe
                today.minusDays(1).atTime(23, 59).atZone(env.clock.zone).toInstant()
            env.days.get(today.minusDays(1))?.mark shouldBe DayMark.ATTENDED_AUTOMATIC
        }

    @Test
    fun `a repeated enter event does not open a second session`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.clock.set(today, LocalTime.of(9, 0))

            service.entered()
            service.entered()

            env.sessions.sessions shouldHaveSize 1
        }

    @Test
    fun `the day is registered silently when that notification is turned off`() =
        runTest {
            val env = TestEnvironment(preferences = NotificationPreferences(notifyPresence = false))
            val service = service(env)

            env.stay(service, LocalTime.of(9, 0), LocalTime.of(10, 30))

            env.days.get(today)?.mark shouldBe DayMark.ATTENDED_AUTOMATIC
            env.notifier.registered.shouldBeEmpty()
        }

    private val yesterday = today.minusDays(1)

    private fun TestEnvironment.at(
        date: LocalDate,
        time: LocalTime,
    ): Instant = date.atTime(time).atZone(clock.zone).toInstant()

    /** Leaves a session open yesterday at 18:00, which would qualify that day once closed at 23:59. */
    private suspend fun TestEnvironment.openStaleSession(service: RecordOfficeTransitionService) {
        clock.set(yesterday, LocalTime.of(18, 0))
        service.entered()
        clock.set(today, LocalTime.of(9, 0))
    }

    private fun TestEnvironment.newSessions() = sessions.sessions.filter { it.enteredAt == at(today, LocalTime.of(9, 0)) }

    private fun TestEnvironment.staleSession() = sessions.sessions.single { it.enteredAt == at(yesterday, LocalTime.of(18, 0)) }

    @Test
    fun `the new entry is saved even when closing the stale session fails on save`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.openStaleSession(service)
            env.sessions.failSaveWhen = { it.exitedAt != null }

            shouldThrow<IllegalStateException> { service.entered() }

            env.newSessions() shouldHaveSize 1
            env.newSessions().single().exitedAt.shouldBeNull()
            env.staleSession().exitedAt.shouldBeNull()
        }

    @Test
    fun `the new entry is saved even when publishing the stale day fails`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.openStaleSession(service)
            env.publisher.failWith = IllegalStateException("publish failed")

            shouldThrow<IllegalStateException> { service.entered() }

            env.newSessions() shouldHaveSize 1
            env.newSessions().single().exitedAt.shouldBeNull()
        }

    @Test
    fun `the error from closing the stale session reaches the caller unchanged`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.openStaleSession(service)
            val failure = IllegalStateException("publish failed")
            env.publisher.failWith = failure

            val thrown = shouldThrow<IllegalStateException> { service.entered() }

            thrown shouldBeSameInstanceAs failure
        }

    @Test
    fun `an exit closes the new session, not the stale one left open`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.openStaleSession(service)
            env.sessions.failSaveWhen = { it.exitedAt != null }
            shouldThrow<IllegalStateException> { service.entered() }
            env.sessions.failSaveWhen = null
            env.newSessions() shouldHaveSize 1

            env.clock.set(today, LocalTime.of(10, 30))
            service.exited()

            env.newSessions().single().exitedAt shouldBe env.at(today, LocalTime.of(10, 30))
            env.staleSession().exitedAt.shouldBeNull()
        }

    @Test
    fun `a later evaluation closes the stale session after the new one has ended`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.openStaleSession(service)
            env.sessions.failSaveWhen = { it.exitedAt != null }
            shouldThrow<IllegalStateException> { service.entered() }
            env.sessions.failSaveWhen = null
            env.newSessions() shouldHaveSize 1
            env.clock.set(today, LocalTime.of(10, 30))
            service.exited()

            service.evaluate()

            env.staleSession().exitedAt shouldBe env.at(yesterday, LocalTime.of(23, 59))
            env.newSessions().single().exitedAt shouldBe env.at(today, LocalTime.of(10, 30))
            env.days.get(yesterday)?.mark shouldBe DayMark.ATTENDED_AUTOMATIC
        }

    @Test
    fun `a repeated entry after a failed stale close does not create a second new session`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.openStaleSession(service)
            env.sessions.failSaveWhen = { it.exitedAt != null }
            shouldThrow<IllegalStateException> { service.entered() }
            env.sessions.failSaveWhen = null

            service.entered()

            env.newSessions() shouldHaveSize 1
            env.sessions.sessions shouldHaveSize 2
        }

    @Test
    fun `the open session is the one entered last, as the database returns it`() =
        runTest {
            val env = TestEnvironment()
            env.sessions.save(PresenceSession(enteredAt = env.at(today, LocalTime.of(9, 0))))
            env.sessions.save(PresenceSession(enteredAt = env.at(yesterday, LocalTime.of(18, 0))))

            env.sessions.openSession()?.enteredAt shouldBe env.at(today, LocalTime.of(9, 0))
        }

    @Test
    fun `cancelling while the stale session is being closed still saves the new entry`() =
        runTest {
            val env = TestEnvironment()
            val gated = GatedProgressPublisher()
            val progress = ProgressService(env.days, env.rules, env.holidaySettings, env.plans, gated, env.clock)
            val service = RecordOfficeTransitionService(env.sessions, env.days, env.preferences, env.notifier, progress, env.presencePolicy, env.clock)
            env.openStaleSession(service)
            var failure: Throwable? = null

            val job =
                launch {
                    try {
                        service.entered()
                    } catch (e: CancellationException) {
                        failure = e
                        throw e
                    }
                }
            gated.entered.await()
            job.cancel()
            job.join()

            failure.shouldBeInstanceOf<CancellationException>()
            env.newSessions() shouldHaveSize 1
            env.newSessions().single().exitedAt.shouldBeNull()
        }

    @Test
    fun `when closing the stale session and saving the new entry both fail the first error is thrown and the second is suppressed`() =
        runTest {
            val env = TestEnvironment()
            val service = service(env)
            env.openStaleSession(service)
            val closeError = IllegalStateException("close failed")
            val saveError = IllegalArgumentException("new entry failed")
            env.sessions.failSaveWith = { if (it.id == 0L) saveError else closeError }

            val thrown = shouldThrow<IllegalStateException> { service.entered() }

            thrown shouldBeSameInstanceAs closeError
            thrown.suppressed.toList() shouldBe listOf(saveError)
        }
}
