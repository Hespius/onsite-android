package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class ManageHolidaysServiceTest {
    private val tuesday = LocalDate.of(2026, 12, 22)
    private val christmas = LocalDate.of(2026, 12, 25)

    @Test
    fun `holidays are on by default`() =
        runTest {
            val env = TestEnvironment()

            env.manageHolidays.enabled().test {
                awaitItem() shouldBe true
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the month lists Christmas while holidays are on`() =
        runTest {
            val env = TestEnvironment()

            env.manageHolidays.month(YearMonth.of(2026, 12)).test {
                awaitItem() shouldContain Holiday(christmas, NationalHoliday.CHRISTMAS)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the month is empty while holidays are off`() =
        runTest {
            val env = TestEnvironment()
            env.holidaySettings.save(false)

            env.manageHolidays.month(YearMonth.of(2026, 12)).test {
                awaitItem().shouldBeEmpty()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the month follows the setting`() =
        runTest {
            val env = TestEnvironment()

            env.manageHolidays.month(YearMonth.of(2026, 12)).test {
                awaitItem().map { it.date } shouldBe listOf(christmas)
                env.manageHolidays.setEnabled(false)
                awaitItem().shouldBeEmpty()
                env.manageHolidays.setEnabled(true)
                awaitItem().map { it.date } shouldBe listOf(christmas)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a month without holidays is empty`() =
        runTest {
            val env = TestEnvironment()

            env.manageHolidays.month(YearMonth.of(2026, 3)).test {
                awaitItem().shouldBeEmpty()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `turning holidays off stores the value and publishes one snapshot with eight workdays left`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }

            env.manageHolidays.setEnabled(false)

            env.holidaySettings.isEnabled() shouldBe false
            env.publisher.published.size shouldBe 1
            env.publisher.published.single().remainingWorkdays shouldBe 8
        }

    @Test
    fun `turning holidays off updates an active progress collector`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }

            ObserveProgressService(env.progress).current().test {
                awaitItem().remainingWorkdays shouldBe 7
                env.manageHolidays.setEnabled(false)
                awaitItem().remainingWorkdays shouldBe 8
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `turning holidays back on publishes seven workdays left`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.holidaySettings.save(false)

            env.manageHolidays.setEnabled(true)

            env.publisher.published.single().remainingWorkdays shouldBe 7
        }

    @Test
    fun `a failing store propagates and publishes nothing`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.holidaySettings.failWith = IOException("disk full")

            shouldThrow<IOException> { env.manageHolidays.setEnabled(false) }

            env.publisher.published.shouldBeEmpty()
        }

    @Test
    fun `a manual visit on a holiday is stored and counts`() =
        runTest {
            val env = TestEnvironment(today = christmas).apply { eightPerMonth() }
            val edit = EditDayService(env.days, env.progress, env.clock)

            edit.mark(christmas, Choice.ATTENDED)

            env.days.get(christmas) shouldBe DayRecord(christmas, DayMark.ATTENDED_MANUAL)
            env.publisher.published.last().current.attendedDays shouldBe 1
        }

    @Test
    fun `detection still registers a visit on a holiday`() =
        runTest {
            val env = TestEnvironment(today = christmas).apply { eightPerMonth() }
            val service =
                RecordOfficeTransitionService(
                    env.sessions,
                    env.days,
                    env.preferences,
                    env.notifier,
                    env.progress,
                    env.presencePolicy,
                    env.clock,
                )

            env.clock.set(christmas, LocalTime.of(9, 0))
            service.entered()
            env.clock.set(christmas, LocalTime.of(10, 0))
            service.exited()

            env.days.get(christmas) shouldBe DayRecord(christmas, DayMark.ATTENDED_AUTOMATIC)
            env.publisher.published.last().current.attendedDays shouldBe 1
        }

    @Test
    fun `no record is stored for a holiday by itself`() =
        runTest {
            val env = TestEnvironment(today = christmas).apply { eightPerMonth() }

            env.manageHolidays.setEnabled(true)
            env.progress.snapshot()

            env.days.all.shouldBeEmpty()
        }
}
