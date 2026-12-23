package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.ReportPeriod
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthlyReportCalculatorTest {
    private val calculator = MonthlyReportCalculator()
    private val december = YearMonth.of(2026, 12)
    private val afterDecember = LocalDate.of(2027, 1, 10)

    private fun d(
        day: Int,
        month: Int = 12,
        year: Int = 2026,
    ) = LocalDate.of(year, month, day)

    private fun rec(
        date: LocalDate,
        mark: DayMark,
    ) = DayRecord(date, mark)

    private fun monthly(
        from: LocalDate,
        target: Int,
    ) = GoalRule(effectiveFrom = from, target = target, cadence = Cadence.MONTHLY)

    private fun weekly(
        from: LocalDate,
        target: Int,
    ) = GoalRule(effectiveFrom = from, target = target, cadence = Cadence.WEEKLY)

    private fun week(monday: LocalDate) = Period.Week(monday)

    private val decMonth = Period.Month(december)

    private fun report(
        rules: List<GoalRule>,
        records: List<DayRecord> = emptyList(),
        today: LocalDate = afterDecember,
        month: YearMonth = december,
        holidays: Boolean = true,
    ) = calculator.report(month, today, rules, records, holidays)

    @Test
    fun `a past month is judged by the rule in force in that month`() {
        val rules = listOf(monthly(d(1, 1), 8), monthly(d(1, 1, 2027), 12))
        val records =
            listOf(
                rec(d(1), DayMark.ATTENDED_AUTOMATIC),
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(5), DayMark.ATTENDED_MANUAL),
            )

        val result = report(rules, records)

        result.month shouldBe december
        result.generatedOn shouldBe afterDecember
        result.inProgress shouldBe false
        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 3, target = 8))
    }

    @Test
    fun `a weekly goal gives one whole line for each week that touches the month, once each`() {
        val records =
            listOf(
                rec(d(30, 11), DayMark.ATTENDED_AUTOMATIC), // Monday before the month
                rec(d(1), DayMark.ATTENDED_AUTOMATIC),
                rec(d(29), DayMark.ATTENDED_AUTOMATIC),
                rec(d(1, 1, 2027), DayMark.ATTENDED_MANUAL), // Friday after the month, same week as Dec 29
            )

        val result = report(listOf(weekly(d(1, 1), 3)), records)

        result.periods shouldBe
            listOf(
                ReportPeriod(week(d(30, 11)), visits = 2, target = 3),
                ReportPeriod(week(d(7)), visits = 0, target = 3),
                ReportPeriod(week(d(14)), visits = 0, target = 3),
                ReportPeriod(week(d(21)), visits = 0, target = 3),
                ReportPeriod(week(d(28)), visits = 2, target = 3),
            )
        result.detectedDays shouldBe listOf(d(1), d(29))
        result.manualDays.shouldBeEmpty()
    }

    @Test
    fun `visited days tell detected from manual and cover only days of the month`() {
        val records =
            listOf(
                rec(d(30, 11), DayMark.ATTENDED_AUTOMATIC),
                rec(d(9), DayMark.ATTENDED_MANUAL),
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(13), DayMark.ATTENDED_AUTOMATIC), // Sunday
                rec(d(1, 1, 2027), DayMark.ATTENDED_MANUAL),
            )

        val result = report(listOf(monthly(d(1, 1), 8)), records)

        result.detectedDays shouldBe listOf(d(2), d(13))
        result.manualDays shouldBe listOf(d(9))
        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 3, target = 8))
    }

    @Test
    fun `a visit removed by hand is in no list and counts for nothing`() {
        val records =
            listOf(
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(3), DayMark.NOT_ATTENDED_MANUAL),
            )

        val result = report(listOf(monthly(d(1, 1), 8)), records)

        result.detectedDays shouldBe listOf(d(2))
        result.manualDays.shouldBeEmpty()
        result.vacationDays.shouldBeEmpty()
        result.daysOff.shouldBeEmpty()
        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 1, target = 8))
    }

    @Test
    fun `vacation lowers the monthly target and is listed`() {
        // December 2026 has 23 workdays; 10 of them on vacation (14-18 and 21-25): ceil(8 * 13 / 23) = 5
        val records = (14..25).map { rec(d(it), DayMark.VACATION) }

        val result = report(listOf(monthly(d(1, 1), 8)), records)

        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 0, target = 5))
        result.vacationDays shouldBe (14..25).map { d(it) }
    }

    @Test
    fun `vacation lowers the target of the whole week even when part of it falls outside the month`() {
        // Week of Nov 30: vacation on Nov 30, Dec 1 and Dec 2 -> 2 workdays of 5 left: ceil(3 * 2 / 5) = 2
        val records = listOf(d(30, 11), d(1), d(2)).map { rec(it, DayMark.VACATION) }

        val result = report(listOf(weekly(d(1, 1), 3)), records)

        result.periods.first() shouldBe ReportPeriod(week(d(30, 11)), visits = 0, target = 2)
        result.periods[1] shouldBe ReportPeriod(week(d(7)), visits = 0, target = 3)
        result.vacationDays shouldBe listOf(d(1), d(2))
    }

    @Test
    fun `days off and national holidays are listed but do not lower the target`() {
        val records = listOf(rec(d(3), DayMark.ABSENCE), rec(d(4), DayMark.ABSENCE))

        val result = report(listOf(monthly(d(1, 1), 8)), records)

        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 0, target = 8))
        result.daysOff shouldBe listOf(d(3), d(4))
        result.holidays shouldBe listOf(d(25))
        result.vacationDays.shouldBeEmpty()
    }

    @Test
    fun `a weekly target is not lowered by a day off or a holiday`() {
        // Dec 25 is a Friday holiday in the week of Dec 21; Dec 22 is a day off
        val result = report(listOf(weekly(d(1, 1), 3)), listOf(rec(d(22), DayMark.ABSENCE)))

        result.periods.single { it.period == week(d(21)) }.target shouldBe 3
    }

    @Test
    fun `holidays list only the national holidays of the month`() {
        // November 2026: 2 (All Souls), 15 (Republic Day, a Sunday) and 20 (Black Awareness Day)
        report(emptyList(), month = YearMonth.of(2026, 11)).holidays shouldBe listOf(d(2, 11), d(15, 11), d(20, 11))
    }

    @Test
    fun `holidays are absent when the holiday setting is off`() {
        report(emptyList(), holidays = false).holidays.shouldBeEmpty()
        report(emptyList(), month = YearMonth.of(2026, 11), holidays = false).holidays.shouldBeEmpty()
    }

    @Test
    fun `a visit on a holiday still counts as a visit`() {
        val result = report(listOf(monthly(d(1, 1), 8)), listOf(rec(d(25), DayMark.ATTENDED_MANUAL)))

        result.holidays shouldBe listOf(d(25))
        result.manualDays shouldBe listOf(d(25))
        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 1, target = 8))
    }

    @Test
    fun `without a goal the report has no periods but still lists the days`() {
        val records =
            listOf(
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(3), DayMark.ATTENDED_MANUAL),
                rec(d(4), DayMark.VACATION),
                rec(d(7), DayMark.ABSENCE),
            )

        val result = report(emptyList(), records)

        result.periods.shouldBeEmpty()
        result.detectedDays shouldBe listOf(d(2))
        result.manualDays shouldBe listOf(d(3))
        result.vacationDays shouldBe listOf(d(4))
        result.daysOff shouldBe listOf(d(7))
        result.holidays shouldBe listOf(d(25))
    }

    @Test
    fun `a month before the first rule has no periods`() {
        report(listOf(monthly(d(1, 1, 2027), 8))).periods.shouldBeEmpty()
    }

    @Test
    fun `a new rule of the same cadence in the middle of the month governs the whole month`() {
        val rules = listOf(monthly(d(1, 1), 8), monthly(d(16), 10))
        val records = listOf(rec(d(2), DayMark.ATTENDED_AUTOMATIC), rec(d(20), DayMark.ATTENDED_AUTOMATIC))

        report(rules, records).periods shouldBe listOf(ReportPeriod(decMonth, visits = 2, target = 10))
    }

    @Test
    fun `a monthly goal that turns weekly in the middle of the month gives a month line then the weeks under the new rule`() {
        // Same as ProgressCalculator: Dec 1-13 are judged by the monthly rule; the weekly rule governs
        // the week of Mon Dec 14 (it starts on Wed Dec 16) and the weeks after it.
        val rules = listOf(monthly(d(1, 1), 8), weekly(d(16), 3))
        val records =
            listOf(
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(15), DayMark.ATTENDED_AUTOMATIC),
                rec(d(29), DayMark.ATTENDED_AUTOMATIC),
            )

        report(rules, records).periods shouldBe
            listOf(
                ReportPeriod(decMonth, visits = 3, target = 8),
                ReportPeriod(week(d(14)), visits = 1, target = 3),
                ReportPeriod(week(d(21)), visits = 0, target = 3),
                ReportPeriod(week(d(28)), visits = 1, target = 3),
            )
    }

    @Test
    fun `a weekly goal that turns monthly in the middle of the month gives one month line`() {
        val rules = listOf(weekly(d(1, 1), 3), monthly(d(16), 8))
        val records = listOf(rec(d(2), DayMark.ATTENDED_AUTOMATIC), rec(d(17), DayMark.ATTENDED_AUTOMATIC))

        report(rules, records).periods shouldBe listOf(ReportPeriod(decMonth, visits = 2, target = 8))
    }

    @Test
    fun `a month in progress is marked as such and reports no visit after today`() {
        val today = d(16)
        val records =
            listOf(
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(16), DayMark.ATTENDED_MANUAL),
                rec(d(20), DayMark.ATTENDED_AUTOMATIC),
                rec(d(22), DayMark.ATTENDED_MANUAL),
            )

        val result = report(listOf(monthly(d(1, 1), 8)), records, today = today)

        result.inProgress shouldBe true
        result.generatedOn shouldBe today
        result.detectedDays shouldBe listOf(d(2))
        result.manualDays shouldBe listOf(d(16))
        // Period visits stay unfiltered, as in ProgressCalculator: the visits after today count too.
        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 4, target = 8))
    }

    @Test
    fun `the first and last days of the month count as in progress, the day after does not`() {
        report(emptyList(), today = d(1)).inProgress shouldBe true
        report(emptyList(), today = d(31)).inProgress shouldBe true
        report(emptyList(), today = d(1, 1, 2027)).inProgress shouldBe false
    }

    @Test
    fun `vacation marked after today in a month in progress lowers the monthly target`() {
        // Today Dec 16. Vacation Dec 21-25 is 5 of 23 workdays: ceil(8 * 18 / 23) = 7
        val records = (21..25).map { rec(d(it), DayMark.VACATION) }

        val result = report(listOf(monthly(d(1, 1), 8)), records, today = d(16))

        result.inProgress shouldBe true
        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 0, target = 7))
        result.vacationDays shouldBe (21..25).map { d(it) }
    }

    @Test
    fun `vacation marked in a later week after today lowers that weeks target only`() {
        // Today Dec 16. Vacation Mon Dec 28 to Wed Dec 30: ceil(3 * 2 / 5) = 2
        val records = (28..30).map { rec(d(it), DayMark.VACATION) }

        val result = report(listOf(weekly(d(1, 1), 3)), records, today = d(16))

        result.periods.map { it.target } shouldBe listOf(3, 3, 3, 3, 2)
        result.periods.last().period shouldBe week(d(28))
        result.vacationDays shouldBe listOf(d(28), d(29), d(30))
    }

    @Test
    fun `a day off marked after today in a month in progress is listed`() {
        val records = listOf(rec(d(22), DayMark.ABSENCE))

        val result = report(listOf(monthly(d(1, 1), 8)), records, today = d(16))

        result.daysOff shouldBe listOf(d(22))
        result.periods shouldBe listOf(ReportPeriod(decMonth, visits = 0, target = 8))
    }
}
