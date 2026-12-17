package io.github.hespius.onsite.domain.usecase

import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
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
}
