package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.ui.report.ReportFixtures.day
import io.github.hespius.onsite.ui.report.ReportFixtures.days
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

/** R7: the mixed-month fixtures are what the domain produces: lines, visits and day lists agree with the rules. */
internal class ReportFixturesTest {
    private val august = YearMonth.of(2026, 8)

    private fun weeks(vararg mondays: Int) = mondays.map { Period.Week(day(8, it)) }

    @Test
    fun theGoalChangedMidMonthFixtureHasTheMonthThenTheWeeksUnderTheNewGoalWithTheirVisits() {
        val report = ReportFixtures.goalChangedMidMonth
        // Monthly goal of 4, weekly goal of 3 from Monday 14 September: the month, then the weeks of 14, 21 and 28 September.
        val weeksOfSeptember = listOf(day(9, 14), day(9, 21), day(9, 28)).map { Period.Week(it) }
        assertEquals(listOf<Period>(Period.Month(YearMonth.of(2026, 9))) + weeksOfSeptember, report.periods.map { it.period })
        assertEquals(
            listOf(days(9, 1, 2, 3, 8, 15, 16, 22, 23, 24), days(9, 15, 16), days(9, 22, 23, 24), emptyList()),
            report.periods.map { it.visitedDays },
        )
        assertEquals(listOf(4, 3, 3, 3), report.periods.map { it.baseTarget })
        assertEquals(listOf(4, 3, 3, 3), report.periods.map { it.target })
        assertEquals(days(9, 1, 2, 3), report.detectedDays)
        assertEquals(days(9, 8, 15, 16, 22, 23, 24), report.manualDays)
        assertEquals(listOf(day(9, 7)), report.holidays.map { it.date })
    }

    @Test
    fun theAugustMixedFixturesHaveTheMonthLineThenFiveWeeksAndThenFour() {
        val five = ReportFixtures.monthlyThenWeeklyEveryDay
        assertEquals(listOf<Period>(Period.Month(august)) + weeks(3, 10, 17, 24, 31), five.periods.map { it.period })
        val four = ReportFixtures.monthlyThenWeeklyFromTheTwelfthEveryDay
        assertEquals(listOf<Period>(Period.Month(august)) + weeks(10, 17, 24, 31), four.periods.map { it.period })
        for (report in listOf(five, four)) assertEquals(31, report.detectedDays.size + report.manualDays.size)
    }

    @Test
    fun theWeeklyFixtureHasSixWeeksOfSevenVisitedDays() {
        val report = ReportFixtures.weeklySixWeeksEveryDay
        assertEquals(6, report.periods.size)
        assertTrue(report.periods.all { it.period is Period.Week && it.visits == 7 })
    }

    @Test
    fun theVacationFixtureFillsEveryListOfDays() {
        val report = ReportFixtures.mixedWithVacationDaysOffAndManyHolidays
        assertEquals(6, report.periods.size)
        assertEquals(7, report.vacationDays.size)
        assertEquals(8, report.daysOff.size)
        assertEquals(10, report.holidays.size)
        assertEquals(31, report.detectedDays.size + report.manualDays.size + report.vacationDays.size + report.daysOff.size)
    }
}
