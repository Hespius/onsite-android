package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.MonthDay
import io.github.hespius.onsite.domain.model.Period
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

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

    private suspend fun TestEnvironment.mark(
        date: LocalDate,
        mark: DayMark,
    ) = days.upsert(DayRecord(date, mark))

    private suspend fun TestEnvironment.snapshot() = progress.snapshot()

    @Test
    fun `last visit is the most recent automatic or manual visit up to today`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 12, 2), DayMark.ATTENDED_AUTOMATIC)
            env.mark(LocalDate.of(2026, 12, 10), DayMark.ATTENDED_MANUAL)
            env.mark(LocalDate.of(2026, 12, 11), DayMark.NOT_ATTENDED_MANUAL)
            env.mark(LocalDate.of(2026, 12, 14), DayMark.ABSENCE)
            env.mark(LocalDate.of(2026, 12, 22), DayMark.ATTENDED_MANUAL) // future

            env.snapshot().lastVisit shouldBe LocalDate.of(2026, 12, 10)
        }

    @Test
    fun `last visit can be today and can come from an earlier month`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 10, 5), DayMark.ATTENDED_AUTOMATIC)
            env.snapshot().lastVisit shouldBe LocalDate.of(2026, 10, 5)

            env.mark(LocalDate.of(2026, 12, 16), DayMark.ATTENDED_AUTOMATIC)
            env.snapshot().lastVisit shouldBe LocalDate.of(2026, 12, 16)
        }

    @Test
    fun `last visit is null when there is no visit`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 12, 3), DayMark.NOT_ATTENDED_MANUAL)
            env.mark(LocalDate.of(2026, 12, 4), DayMark.VACATION)

            env.snapshot().lastVisit.shouldBeNull()
        }

    @Test
    fun `remaining workdays count today while it has no visit`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }

            // Wed 12/16 to Thu 12/31: 16-18, 21-24, 28-31 (Christmas on the 25th leaves the count)
            env.snapshot().remainingWorkdays shouldBe 11
        }

    @Test
    fun `remaining workdays do not count today once it has a visit`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 12, 16), DayMark.ATTENDED_AUTOMATIC)

            env.snapshot().remainingWorkdays shouldBe 10 // 17-18, 21-24, 28-31
        }

    @Test
    fun `remaining workdays exclude vacation days`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            (21..25).forEach { env.mark(LocalDate.of(2026, 12, it), DayMark.VACATION) }

            env.snapshot().remainingWorkdays shouldBe 7
        }

    @Test
    fun `remaining workdays of a weekly goal stop at the end of the week`() =
        runTest {
            val env = TestEnvironment()
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 3, cadence = Cadence.WEEKLY))

            env.snapshot().remainingWorkdays shouldBe 3 // Wed, Thu, Fri
            env.mark(LocalDate.of(2026, 12, 16), DayMark.ATTENDED_MANUAL)
            env.snapshot().remainingWorkdays shouldBe 2
        }

    @Test
    fun `remaining workdays on a weekend count only the workdays still ahead in the period`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2026, 12, 19)).apply { eightPerMonth() } // Saturday

            env.snapshot().remainingWorkdays shouldBe 8 // 21-24, 28-31
        }

    @Test
    fun `last week of the snapshot covers the previous Monday to Friday with visited flags`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 12, 8), DayMark.ATTENDED_AUTOMATIC)
            env.mark(LocalDate.of(2026, 12, 11), DayMark.ATTENDED_MANUAL)

            env.snapshot().lastWeek shouldBe
                listOf(
                    DayVisit(LocalDate.of(2026, 12, 7), false),
                    DayVisit(LocalDate.of(2026, 12, 8), true),
                    DayVisit(LocalDate.of(2026, 12, 9), false),
                    DayVisit(LocalDate.of(2026, 12, 10), false),
                    DayVisit(LocalDate.of(2026, 12, 11), true),
                )
        }

    @Test
    fun `last week of the snapshot crosses the year boundary`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2027, 1, 5)).apply { eightPerMonth() }

            env.snapshot().lastWeek.map { it.date } shouldBe
                listOf(
                    LocalDate.of(2026, 12, 28),
                    LocalDate.of(2026, 12, 29),
                    LocalDate.of(2026, 12, 30),
                    LocalDate.of(2026, 12, 31),
                    LocalDate.of(2027, 1, 1),
                )
        }

    @Test
    fun `previous periods are the two months before the current one with a monthly goal`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 11, 3), DayMark.ATTENDED_AUTOMATIC)
            env.mark(LocalDate.of(2026, 10, 5), DayMark.ATTENDED_AUTOMATIC)
            env.mark(LocalDate.of(2026, 10, 6), DayMark.ATTENDED_MANUAL)
            env.mark(LocalDate.of(2026, 9, 1), DayMark.ATTENDED_MANUAL)

            val previous = env.snapshot().previousPeriods

            previous.map { it.period } shouldBe
                listOf(Period.Month(YearMonth.of(2026, 11)), Period.Month(YearMonth.of(2026, 10)))
            previous.map { it.attendedDays } shouldBe listOf(1, 2)
            previous.map { it.target } shouldBe listOf(8, 8)
        }

    @Test
    fun `previous periods are the two weeks before the current one with a weekly goal`() =
        runTest {
            val env = TestEnvironment()
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 3, cadence = Cadence.WEEKLY))
            env.mark(LocalDate.of(2026, 12, 8), DayMark.ATTENDED_AUTOMATIC)
            env.mark(LocalDate.of(2026, 12, 1), DayMark.ATTENDED_AUTOMATIC)
            env.mark(LocalDate.of(2026, 12, 2), DayMark.ATTENDED_AUTOMATIC)

            val previous = env.snapshot().previousPeriods

            previous.map { it.period } shouldBe
                listOf(Period.Week(LocalDate.of(2026, 12, 7)), Period.Week(LocalDate.of(2026, 11, 30)))
            previous.map { it.attendedDays } shouldBe listOf(1, 2)
        }

    @Test
    fun `previous periods stop at the first goal or record`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2026, 2, 10)).apply { eightPerMonth() }

            env.snapshot().previousPeriods.map { it.period } shouldBe listOf(Period.Month(YearMonth.of(2026, 1)))
        }

    @Test
    fun `previous periods cross the year boundary`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2027, 1, 15)).apply { eightPerMonth() }

            env.snapshot().previousPeriods.map { it.period } shouldBe
                listOf(Period.Month(YearMonth.of(2026, 12)), Period.Month(YearMonth.of(2026, 11)))
        }

    @Test
    fun `observed snapshots carry the extended fields and update with the days`() =
        runTest {
            val env = TestEnvironment().apply { eightPerMonth() }

            ObserveProgressService(env.progress).current().test {
                awaitItem().lastVisit.shouldBeNull()
                env.mark(LocalDate.of(2026, 12, 15), DayMark.ATTENDED_MANUAL)
                val updated = awaitItem()
                updated.lastVisit shouldBe LocalDate.of(2026, 12, 15)
                updated.remainingWorkdays shouldBe 11
            }
        }

    @Test
    fun `last week of the snapshot on a Sunday is the work week that is ending`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2026, 12, 20)).apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 12, 15), DayMark.ATTENDED_AUTOMATIC)

            val week = env.snapshot().lastWeek

            week.map { it.date } shouldBe (14..18).map { LocalDate.of(2026, 12, it) }
            week.map { it.visited } shouldBe listOf(false, true, false, false, false)
        }

    private val tuesday = LocalDate.of(2026, 12, 22)
    private val christmas = LocalDate.of(2026, 12, 25)

    @Test
    fun `Christmas leaves the remaining workdays and holidays off brings it back`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }

            env.snapshot().remainingWorkdays shouldBe 7
            env.holidaySettings.save(false)
            env.snapshot().remainingWorkdays shouldBe 8
        }

    @Test
    fun `with today visited Christmas still leaves the count`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.mark(tuesday, DayMark.ATTENDED_AUTOMATIC)

            env.snapshot().remainingWorkdays shouldBe 6
        }

    @Test
    fun `holidays off and Christmas marked absence leave seven`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.holidaySettings.save(false)
            env.mark(christmas, DayMark.ABSENCE)

            env.snapshot().remainingWorkdays shouldBe 7
        }

    @Test
    fun `holidays on and Christmas marked absence still leave seven`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.mark(christmas, DayMark.ABSENCE)

            env.snapshot().remainingWorkdays shouldBe 7
        }

    @Test
    fun `absence on the 24th as well leaves six`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.mark(christmas, DayMark.ABSENCE)
            env.mark(LocalDate.of(2026, 12, 24), DayMark.ABSENCE)

            env.snapshot().remainingWorkdays shouldBe 6
        }

    @Test
    fun `remaining workdays of a weekly goal leave the holiday`() =
        runTest {
            val env = TestEnvironment(today = tuesday)
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 3, cadence = Cadence.WEEKLY))

            env.snapshot().remainingWorkdays shouldBe 3 // 22, 23, 24
        }

    @Test
    fun `a weekend holiday changes no count`() =
        runTest {
            // Week of Mon 9 to Sun 15 Nov: Republic Day is that Sunday.
            val env = TestEnvironment(today = LocalDate.of(2026, 11, 9))
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 3, cadence = Cadence.WEEKLY))

            env.snapshot().remainingWorkdays shouldBe 5
            env.holidaySettings.save(false)
            env.snapshot().remainingWorkdays shouldBe 5
        }

    @Test
    fun `holidays and absence leave the target untouched`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 12, 24), DayMark.ABSENCE)

            val current = env.snapshot().current

            current.baseTarget shouldBe 8
            current.target shouldBe 8
            current.vacationWorkdays shouldBe 0
            current.period.workdays().size shouldBe 23
        }

    @Test
    fun `vacation on a holiday still counts as a vacation workday in the target`() =
        runTest {
            val env = TestEnvironment(today = tuesday)
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 23, cadence = Cadence.MONTHLY))
            env.mark(christmas, DayMark.VACATION)

            val current = env.snapshot().current

            current.vacationWorkdays shouldBe 1
            current.target shouldBe 22 // ceil(23 * 22 / 23)
        }

    @Test
    fun `a visit on a holiday adds one to the attended days`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2026, 12, 28)).apply { eightPerMonth() }
            env.mark(christmas, DayMark.ATTENDED_MANUAL)

            env.snapshot().current.attendedDays shouldBe 1
        }

    @Test
    fun `the explicit not attended mark on a holiday keeps the day out of the count`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.mark(christmas, DayMark.NOT_ATTENDED_MANUAL)

            val snapshot = env.snapshot()

            snapshot.current.attendedDays shouldBe 0
            snapshot.remainingWorkdays shouldBe 7
        }

    @Test
    fun `an observed snapshot follows the holiday setting`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }

            ObserveProgressService(env.progress).current().test {
                awaitItem().remainingWorkdays shouldBe 7
                env.holidaySettings.save(false)
                awaitItem().remainingWorkdays shouldBe 8
            }
        }

    @Test
    fun `the snapshot carries the days of December with Christmas flagged`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }
            env.mark(LocalDate.of(2026, 12, 3), DayMark.ATTENDED_AUTOMATIC)

            val month = env.snapshot().month

            month.map { it.date } shouldBe (1..31).map { LocalDate.of(2026, 12, it) }
            month.filter { it.isHoliday }.map { it.date } shouldBe listOf(christmas)
            month.first { it.date.dayOfMonth == 3 } shouldBe MonthDay(LocalDate.of(2026, 12, 3), DayMark.ATTENDED_AUTOMATIC, false)
        }

    @Test
    fun `an observed snapshot carries the month and follows the days`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }

            ObserveProgressService(env.progress).current().test {
                awaitItem().month.size shouldBe 31
                env.mark(LocalDate.of(2026, 12, 4), DayMark.VACATION)
                awaitItem().month.first { it.date.dayOfMonth == 4 }.mark shouldBe DayMark.VACATION
            }
        }

    @Test
    fun `turning the holiday setting off re-emits the month without holiday flags`() =
        runTest {
            val env = TestEnvironment(today = tuesday).apply { eightPerMonth() }

            ObserveProgressService(env.progress).current().test {
                awaitItem().month.first { it.date == christmas }.isHoliday shouldBe true
                env.holidaySettings.save(false)
                awaitItem().month.none { it.isHoliday } shouldBe true
            }
        }

    @Test
    fun `after midnight on the last day of the year the published month is January with the new year holiday`() =
        runTest {
            val env = TestEnvironment(today = LocalDate.of(2026, 12, 31)).apply { eightPerMonth() }
            env.progress.refresh()
            env.publisher.published.last().month.first().date shouldBe LocalDate.of(2026, 12, 1)

            env.clock.set(LocalDate.of(2027, 1, 1), LocalTime.of(0, 5))
            env.progress.refresh()

            val published = env.publisher.published.last()
            published.today shouldBe LocalDate.of(2027, 1, 1)
            published.month.map { it.date } shouldBe (1..31).map { LocalDate.of(2027, 1, it) }
            published.month.first { it.date == published.today }.isHoliday shouldBe true
        }

    @Test
    fun `with a weekly goal the snapshot month is still the whole calendar month`() =
        runTest {
            val env = TestEnvironment()
            env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 3, cadence = Cadence.WEEKLY))

            val snapshot = env.snapshot()

            snapshot.current.period shouldBe Period.Week(LocalDate.of(2026, 12, 14))
            snapshot.month.size shouldBe 31
            snapshot.month.map { it.date } shouldBe (1..31).map { LocalDate.of(2026, 12, it) }
        }
}
