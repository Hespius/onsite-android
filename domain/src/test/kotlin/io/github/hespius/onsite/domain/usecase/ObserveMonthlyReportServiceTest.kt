package io.github.hespius.onsite.domain.usecase

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.hespius.onsite.domain.fake.RepeatingPlanSource
import io.github.hespius.onsite.domain.fake.TestEnvironment
import io.github.hespius.onsite.domain.fake.WatchedDayRecordRepository
import io.github.hespius.onsite.domain.fake.WatchedGoalRuleRepository
import io.github.hespius.onsite.domain.fake.WatchedHolidaySettingsRepository
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.MonthlyReportResult
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ReportPeriod
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class ObserveMonthlyReportServiceTest {
    // The environment's clock says 2026-12-16.
    private val december = YearMonth.of(2026, 12)
    private val decMonth = Period.Month(december)
    private val christmas = Holiday(LocalDate.of(2026, 12, 25), NationalHoliday.CHRISTMAS)

    private fun d(day: Int) = LocalDate.of(2026, 12, day)

    private fun TestEnvironment.service() = observeMonthlyReport

    private suspend fun TestEnvironment.availableDecember(): MonthlyReport =
        service().observe(december).first().shouldBeInstanceOf<MonthlyReportResult.Available>().report

    @Test
    fun `the standard plan locks the report and carries no data`() =
        runTest {
            val env = TestEnvironment()
            env.plans.plan = Plan.STANDARD
            env.eightPerMonth()
            env.days.upsert(DayRecord(d(2), DayMark.ATTENDED_AUTOMATIC))

            env.service().observe(december).test {
                awaitItem() shouldBe MonthlyReportResult.Locked
                expectNoEvents()
            }
        }

    @Test
    fun `a plan change switches the same flow to available and back to locked`() =
        runTest {
            val env = TestEnvironment()
            env.plans.plan = Plan.STANDARD
            env.eightPerMonth()

            env.service().observe(december).test {
                awaitItem() shouldBe MonthlyReportResult.Locked
                env.plans.plan = Plan.PRO
                awaitItem().shouldBeInstanceOf<MonthlyReportResult.Available>().report.month shouldBe december
                env.plans.plan = Plan.STANDARD
                awaitItem() shouldBe MonthlyReportResult.Locked
                expectNoEvents()
            }
        }

    @Test
    fun `on pro the report reflects the rules, the records and the holiday setting`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()
            env.days.upsert(DayRecord(d(2), DayMark.ATTENDED_AUTOMATIC))
            env.days.upsert(DayRecord(d(3), DayMark.ATTENDED_MANUAL))

            val report = env.availableDecember()

            report.month shouldBe december
            report.generatedOn shouldBe d(16)
            report.inProgress shouldBe true
            report.periods shouldBe listOf(ReportPeriod(decMonth, listOf(d(2), d(3)), baseTarget = 8, target = 8, vacationWorkdays = 0))
            report.detectedDays shouldBe listOf(d(2))
            report.manualDays shouldBe listOf(d(3))
            report.holidays shouldBe listOf(christmas)
        }

    @Test
    fun `on pro a new goal rule updates the report`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            env.service().observe(december).test {
                awaitReport().periods shouldBe listOf(ReportPeriod(decMonth, emptyList(), baseTarget = 8, target = 8, vacationWorkdays = 0))
                env.rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 12, 1), target = 10, cadence = Cadence.MONTHLY))
                awaitReport().periods shouldBe listOf(ReportPeriod(decMonth, emptyList(), baseTarget = 10, target = 10, vacationWorkdays = 0))
            }
        }

    @Test
    fun `on pro a new record updates the report`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            env.service().observe(december).test {
                awaitReport().detectedDays shouldBe emptyList()
                env.days.upsert(DayRecord(d(2), DayMark.ATTENDED_AUTOMATIC))
                val report = awaitReport()
                report.detectedDays shouldBe listOf(d(2))
                report.periods shouldBe listOf(ReportPeriod(decMonth, listOf(d(2)), baseTarget = 8, target = 8, vacationWorkdays = 0))
            }
        }

    @Test
    fun `on pro the holiday setting updates the report`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            env.service().observe(december).test {
                awaitReport().holidays shouldBe listOf(christmas)
                env.holidaySettings.save(false)
                awaitReport().holidays shouldBe emptyList()
                env.holidaySettings.save(true)
                awaitReport().holidays shouldBe listOf(christmas)
            }
        }

    @Test
    fun `on pro a vacation planned after today updates the report and lowers the target`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            env.service().observe(december).test {
                awaitReport().periods shouldBe listOf(ReportPeriod(decMonth, emptyList(), baseTarget = 8, target = 8, vacationWorkdays = 0))
                // Vacation Dec 21-25 is 5 of 23 workdays: ceil(8 * 18 / 23) = 7. One record at a time, so emissions may be intermediate.
                (21..25).forEach { env.days.upsert(DayRecord(d(it), DayMark.VACATION)) }
                var report = awaitReport()
                while (report.vacationDays.size < 5) report = awaitReport()
                report.periods shouldBe listOf(ReportPeriod(decMonth, emptyList(), baseTarget = 8, target = 7, vacationWorkdays = 5))
                report.vacationDays shouldBe (21..25).map { d(it) }
                cancelAndIgnoreRemainingEvents()
            }
        }

    private suspend fun ReceiveTurbine<MonthlyReportResult>.awaitReport(): MonthlyReport =
        awaitItem().shouldBeInstanceOf<MonthlyReportResult.Available>().report

    @Test
    fun `a future month is refused`() =
        runTest {
            val env = TestEnvironment()

            shouldThrow<IllegalArgumentException> { env.service().observe(YearMonth.of(2027, 1)).first() }
        }

    @Test
    fun `a future month is refused even a year ahead`() =
        runTest {
            val env = TestEnvironment()

            shouldThrow<IllegalArgumentException> { env.service().observe(YearMonth.of(2027, 12)).first() }
        }

    @Test
    fun `the current month and past months are accepted`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            env.service().observe(december).first().shouldBeInstanceOf<MonthlyReportResult.Available>().report.inProgress shouldBe true
            val november = env.service().observe(YearMonth.of(2026, 11)).first()
            november.shouldBeInstanceOf<MonthlyReportResult.Available>().report.inProgress shouldBe false
            env.service().observe(YearMonth.of(2020, 1)).first().shouldBeInstanceOf<MonthlyReportResult.Available>()
        }

    @Test
    fun `today comes from the injected clock, so a month becomes acceptable when the clock reaches it`() =
        runTest {
            val env = TestEnvironment()
            val january = YearMonth.of(2027, 1)
            shouldThrow<IllegalArgumentException> { env.service().observe(january).first() }

            env.clock.set(LocalDate.of(2027, 1, 1), LocalTime.of(8, 0))

            env.service().observe(january).first().shouldBeInstanceOf<MonthlyReportResult.Available>().report.inProgress shouldBe true
        }

    @Test
    fun `an equal plan emitted again does not emit the report again`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()
            val source = RepeatingPlanSource(Plan.PRO)
            val service = ObserveMonthlyReportService(env.days, env.rules, env.holidaySettings, source, env.clock)

            service.observe(december).test {
                awaitItem().shouldBeInstanceOf<MonthlyReportResult.Available>()
                source.emit(Plan.PRO)
                source.emit(Plan.PRO)
                expectNoEvents()
            }
        }

    @Test
    fun `a locked result is not emitted twice in a row`() =
        runTest {
            val env = TestEnvironment()
            val source = RepeatingPlanSource(Plan.STANDARD)
            val service = ObserveMonthlyReportService(env.days, env.rules, env.holidaySettings, source, env.clock)

            service.observe(december).test {
                awaitItem() shouldBe MonthlyReportResult.Locked
                source.emit(Plan.STANDARD)
                env.days.upsert(DayRecord(d(2), DayMark.ATTENDED_AUTOMATIC))
                expectNoEvents()
            }
        }

    @Test
    fun `a change in another month does not emit the same report again`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            env.service().observe(december).test {
                awaitItem().shouldBeInstanceOf<MonthlyReportResult.Available>()
                env.days.upsert(DayRecord(LocalDate.of(2026, 11, 10), DayMark.ATTENDED_MANUAL))
                expectNoEvents()
            }
        }

    @Test
    fun `a failing plan source fails the observation`() =
        runTest {
            val env = TestEnvironment()
            env.plans.failWith = IllegalStateException("no plan")

            env.service().observe(december).test {
                awaitError().message shouldBe "no plan"
            }
        }

    @Test
    fun `on the standard plan the days, rules and holiday setting are never collected`() =
        runTest {
            val env = TestEnvironment()
            env.plans.plan = Plan.STANDARD
            val days = WatchedDayRecordRepository(env.days)
            val rules = WatchedGoalRuleRepository(env.rules)
            val holidays = WatchedHolidaySettingsRepository(env.holidaySettings)
            listOf(days.counter, rules.counter, holidays.counter).forEach { it.failWith = IllegalStateException("read while locked") }
            val service = ObserveMonthlyReportService(days, rules, holidays, env.plans, env.clock)

            service.observe(december).test {
                awaitItem() shouldBe MonthlyReportResult.Locked
                expectNoEvents()
            }

            listOf(days.counter, rules.counter, holidays.counter).map { it.collections } shouldBe listOf(0, 0, 0)
        }

    @Test
    fun `a future month is refused on the standard plan too`() =
        runTest {
            val env = TestEnvironment()
            env.plans.plan = Plan.STANDARD

            shouldThrow<IllegalArgumentException> { env.service().observe(YearMonth.of(2027, 1)).first() }
        }

    @Test
    fun `today is read again at each calculation during one collection`() =
        runTest {
            val env = TestEnvironment()
            env.eightPerMonth()

            env.service().observe(december).test {
                awaitReport().generatedOn shouldBe d(16)
                env.clock.set(d(17), LocalTime.of(8, 0))
                env.days.upsert(DayRecord(d(2), DayMark.ATTENDED_AUTOMATIC))
                val report = awaitReport()
                report.generatedOn shouldBe d(17)
                report.detectedDays shouldBe listOf(d(2))
            }
        }
}
