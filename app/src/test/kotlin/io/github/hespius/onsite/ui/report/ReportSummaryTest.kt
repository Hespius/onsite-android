package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.ReportPeriod
import io.github.hespius.onsite.ui.report.ReportFixtures.day
import io.github.hespius.onsite.ui.report.ReportFixtures.days
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** R7: what a goal period of the report amounts to on the day the report is made, and which days count. */
class ReportSummaryTest {
    private val november = YearMonth.of(2026, 11)
    private val monthStart = day(11, 1)
    private val monthEnd = day(11, 30)

    private fun month(
        visits: Int,
        target: Int,
    ) = ReportPeriod(
        Period.Month(november),
        (1..visits).map { monthStart.plusDays(it.toLong()) },
        baseTarget = maxOf(target, 1),
        target = target,
        vacationWorkdays = 0,
    )

    private fun week(
        monday: LocalDate,
        visits: Int,
        target: Int,
    ) = ReportPeriod(Period.Week(monday), (0 until visits).map { monday.plusDays(it.toLong()) }, 3, target, 0)

    @Test
    fun visitsAtTheTargetReachTheGoalWhateverTheDay() {
        val period = month(visits = 7, target = 7)
        assertEquals(ReportOutcome.Reached, period.outcome(day(11, 10)))
        assertEquals(ReportOutcome.Reached, period.outcome(monthEnd))
        assertEquals(ReportOutcome.Reached, period.outcome(day(12, 22)))
    }

    @Test
    fun visitsAboveTheTargetReachTheGoalEvenBeforeTheMonthEnds() {
        assertEquals(ReportOutcome.Reached, month(visits = 9, target = 7).outcome(day(11, 10)))
    }

    @Test
    fun reachedComesBeforeNotStarted() {
        assertEquals(ReportOutcome.Reached, month(visits = 7, target = 7).outcome(day(10, 20)))
    }

    @Test
    fun aTargetOfZeroIsNoTargetEvenWithoutVisits() {
        assertEquals(ReportOutcome.NoTarget, month(visits = 0, target = 0).outcome(day(12, 22)))
    }

    @Test
    fun aTargetOfZeroIsNoTargetBeforeStartDuringAndWithVisits() {
        assertEquals(ReportOutcome.NoTarget, month(visits = 0, target = 0).outcome(day(10, 20)))
        assertEquals(ReportOutcome.NoTarget, month(visits = 0, target = 0).outcome(day(11, 10)))
        assertEquals(ReportOutcome.NoTarget, month(visits = 3, target = 0).outcome(day(12, 22)))
    }

    @Test
    fun theDayBeforeTheStartIsNotStarted() {
        assertEquals(ReportOutcome.NotStarted, month(visits = 0, target = 7).outcome(day(10, 31)))
        assertEquals(ReportOutcome.NotStarted, month(visits = 0, target = 7).outcome(day(9, 1)))
    }

    @Test
    fun theStartDayIsInProgressWithEveryVisitStillMissing() {
        assertEquals(ReportOutcome.InProgress(7), month(visits = 0, target = 7).outcome(monthStart))
    }

    @Test
    fun theLastDayIsStillInProgressWithTheVisitsMissing() {
        assertEquals(ReportOutcome.InProgress(3), month(visits = 4, target = 7).outcome(monthEnd))
    }

    @Test
    fun theDayAfterTheEndMissedTheGoalByTheVisitsMissing() {
        assertEquals(ReportOutcome.Missed(3), month(visits = 4, target = 7).outcome(day(12, 1)))
        assertEquals(ReportOutcome.Missed(7), month(visits = 0, target = 7).outcome(day(12, 22)))
    }

    @Test
    fun inTheMiddleOfThePeriodTheVisitsMissingAreTheTargetMinusTheVisits() {
        assertEquals(ReportOutcome.InProgress(1), month(visits = 6, target = 7).outcome(day(11, 20)))
    }

    @Test
    fun theLastWeekOfAFinishedMonthIsComparedWithItsOwnEndNotWithTheMonth() {
        // 30 Nov to 6 Dec: the month ended on 30 Nov, the week goes on until Sunday 6 Dec.
        val lastWeek = week(day(11, 30), visits = 1, target = 3)
        assertEquals(ReportOutcome.InProgress(2), lastWeek.outcome(day(12, 2)))
        assertEquals(ReportOutcome.InProgress(2), lastWeek.outcome(day(12, 6)))
        assertEquals(ReportOutcome.Missed(2), lastWeek.outcome(day(12, 7)))
        assertEquals(ReportOutcome.NotStarted, lastWeek.outcome(day(11, 29)))
    }

    @Test
    fun aWeekReachedBeforeItsEndIsReached() {
        assertEquals(ReportOutcome.Reached, week(day(12, 21), visits = 3, target = 3).outcome(day(12, 22)))
    }

    @Test
    fun visitsInTheMonthAreTheDetectedPlusTheManualDays() {
        assertEquals(5, ReportFixtures.report(november, detected = days(11, 3, 4, 10), manual = days(11, 18, 26)).visitsInMonth)
        assertEquals(7, ReportFixtures.monthlyReached.visitsInMonth)
        assertEquals(10, ReportFixtures.weeklyMixedResults.visitsInMonth)
    }

    @Test
    fun vacationDaysOffAndHolidaysAreNotVisitsInTheMonth() {
        val report =
            ReportFixtures.report(
                november,
                vacation = days(11, 23, 24),
                off = days(11, 6),
                holidays = listOf(Holiday(day(11, 2), NationalHoliday.ALL_SOULS)),
            )
        assertEquals(0, report.visitsInMonth)
    }

    @Test
    fun aMonthWithNoRecordsHasNoVisits() {
        assertEquals(0, ReportFixtures.report(november).visitsInMonth)
    }

    @Test
    fun aMonthWithOnlyHolidaysHasNoRecords() {
        val report = ReportFixtures.report(november, holidays = listOf(Holiday(day(11, 2), NationalHoliday.ALL_SOULS)))
        assertFalse(report.hasRecords)
        assertFalse(ReportFixtures.noRecords.hasRecords)
    }

    @Test
    fun aMonthWithNothingHasNoRecords() {
        assertFalse(ReportFixtures.report(november).hasRecords)
    }

    @Test
    fun eachKindOfDayMarkAloneIsARecord() {
        assertTrue(ReportFixtures.report(november, detected = days(11, 3)).hasRecords)
        assertTrue(ReportFixtures.report(november, manual = days(11, 3)).hasRecords)
        assertTrue(ReportFixtures.report(november, vacation = days(11, 3)).hasRecords)
        assertTrue(ReportFixtures.report(november, off = days(11, 3)).hasRecords)
    }
}
