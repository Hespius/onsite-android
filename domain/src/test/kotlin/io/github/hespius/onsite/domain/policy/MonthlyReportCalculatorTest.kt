package io.github.hespius.onsite.domain.policy

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NationalHoliday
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
    private val christmas = Holiday(d(25), NationalHoliday.CHRISTMAS)

    private fun rp(
        period: Period,
        visitedDays: List<LocalDate>,
        base: Int,
        target: Int = base,
        vacation: Int = 0,
    ) = ReportPeriod(period, visitedDays, base, target, vacation)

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
        result.periods shouldBe listOf(rp(decMonth, listOf(d(1), d(2), d(5)), base = 8))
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
                rp(week(d(30, 11)), listOf(d(30, 11), d(1)), base = 3),
                rp(week(d(7)), emptyList(), base = 3),
                rp(week(d(14)), emptyList(), base = 3),
                rp(week(d(21)), emptyList(), base = 3),
                rp(week(d(28)), listOf(d(29), d(1, 1, 2027)), base = 3),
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
        result.periods shouldBe listOf(rp(decMonth, listOf(d(2), d(9), d(13)), base = 8))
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
        result.periods shouldBe listOf(rp(decMonth, listOf(d(2)), base = 8))
    }

    @Test
    fun `vacation lowers the monthly target and is listed`() {
        // December 2026 has 23 workdays; 10 of them on vacation (14-18 and 21-25): ceil(8 * 13 / 23) = 5
        val records = (14..25).map { rec(d(it), DayMark.VACATION) }

        val result = report(listOf(monthly(d(1, 1), 8)), records)

        result.periods shouldBe listOf(rp(decMonth, emptyList(), base = 8, target = 5, vacation = 10))
        result.vacationDays shouldBe (14..25).map { d(it) }
    }

    @Test
    fun `vacation lowers the target of the whole week even when part of it falls outside the month`() {
        // Week of Nov 30: vacation on Nov 30, Dec 1 and Dec 2 -> 2 workdays of 5 left: ceil(3 * 2 / 5) = 2
        val records = listOf(d(30, 11), d(1), d(2)).map { rec(it, DayMark.VACATION) }

        val result = report(listOf(weekly(d(1, 1), 3)), records)

        result.periods.first() shouldBe rp(week(d(30, 11)), emptyList(), base = 3, target = 2, vacation = 3)
        result.periods[1] shouldBe rp(week(d(7)), emptyList(), base = 3)
        result.vacationDays shouldBe listOf(d(1), d(2))
    }

    @Test
    fun `days off and national holidays are listed but do not lower the target`() {
        val records = listOf(rec(d(3), DayMark.ABSENCE), rec(d(4), DayMark.ABSENCE))

        val result = report(listOf(monthly(d(1, 1), 8)), records)

        result.periods shouldBe listOf(rp(decMonth, emptyList(), base = 8))
        result.daysOff shouldBe listOf(d(3), d(4))
        result.holidays shouldBe listOf(christmas)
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
        report(emptyList(), month = YearMonth.of(2026, 11)).holidays shouldBe
            listOf(
                Holiday(d(2, 11), NationalHoliday.ALL_SOULS),
                Holiday(d(15, 11), NationalHoliday.REPUBLIC_DAY),
                Holiday(d(20, 11), NationalHoliday.BLACK_AWARENESS_DAY),
            )
    }

    @Test
    fun `holidays are absent when the holiday setting is off`() {
        report(emptyList(), holidays = false).holidays.shouldBeEmpty()
        report(emptyList(), month = YearMonth.of(2026, 11), holidays = false).holidays.shouldBeEmpty()
    }

    @Test
    fun `a visit on a holiday still counts as a visit`() {
        val result = report(listOf(monthly(d(1, 1), 8)), listOf(rec(d(25), DayMark.ATTENDED_MANUAL)))

        result.holidays shouldBe listOf(christmas)
        result.manualDays shouldBe listOf(d(25))
        result.periods shouldBe listOf(rp(decMonth, listOf(d(25)), base = 8))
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
        result.holidays shouldBe listOf(christmas)
    }

    @Test
    fun `a month before the first rule has no periods`() {
        report(listOf(monthly(d(1, 1, 2027), 8))).periods.shouldBeEmpty()
    }

    @Test
    fun `a new rule of the same cadence in the middle of the month governs the whole month`() {
        val rules = listOf(monthly(d(1, 1), 8), monthly(d(16), 10))
        val records = listOf(rec(d(2), DayMark.ATTENDED_AUTOMATIC), rec(d(20), DayMark.ATTENDED_AUTOMATIC))

        report(rules, records).periods shouldBe listOf(rp(decMonth, listOf(d(2), d(20)), base = 10))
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
                rp(decMonth, listOf(d(2), d(15), d(29)), base = 8),
                rp(week(d(14)), listOf(d(15)), base = 3),
                rp(week(d(21)), emptyList(), base = 3),
                rp(week(d(28)), listOf(d(29)), base = 3),
            )
    }

    @Test
    fun `a weekly goal that turns monthly in the middle of the month gives one month line`() {
        val rules = listOf(weekly(d(1, 1), 3), monthly(d(16), 8))
        val records = listOf(rec(d(2), DayMark.ATTENDED_AUTOMATIC), rec(d(17), DayMark.ATTENDED_AUTOMATIC))

        report(rules, records).periods shouldBe listOf(rp(decMonth, listOf(d(2), d(17)), base = 8))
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
        result.periods shouldBe listOf(rp(decMonth, listOf(d(2), d(16), d(20), d(22)), base = 8))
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
        result.periods shouldBe listOf(rp(decMonth, emptyList(), base = 8, target = 7, vacation = 5))
        result.vacationDays shouldBe (21..25).map { d(it) }
    }

    @Test
    fun `vacation marked in a later week after today lowers that weeks target only`() {
        // Today Dec 16. Vacation Mon Dec 28 to Wed Dec 30: ceil(3 * 2 / 5) = 2
        val records = (28..30).map { rec(d(it), DayMark.VACATION) }

        val result = report(listOf(weekly(d(1, 1), 3)), records, today = d(16))

        result.periods.map { it.target } shouldBe listOf(3, 3, 3, 3, 2)
        result.periods.map { it.baseTarget } shouldBe listOf(3, 3, 3, 3, 3)
        result.periods.map { it.vacationWorkdays } shouldBe listOf(0, 0, 0, 0, 3)
        result.periods.last().period shouldBe week(d(28))
        result.vacationDays shouldBe listOf(d(28), d(29), d(30))
    }

    @Test
    fun `a day off marked after today in a month in progress is listed`() {
        val records = listOf(rec(d(22), DayMark.ABSENCE))

        val result = report(listOf(monthly(d(1, 1), 8)), records, today = d(16))

        result.daysOff shouldBe listOf(d(22))
        result.periods shouldBe listOf(rp(decMonth, emptyList(), base = 8))
    }

    @Test
    fun `visited days of a whole week include the neighbouring months, ascending and distinct, with records after today`() {
        // Today is Dec 16. Dec 20 (Sunday, week of Dec 14) is after today and still counts, as Home does.
        val records =
            listOf(
                rec(d(1, 1, 2027), DayMark.ATTENDED_MANUAL), // Friday of the week of Dec 28
                rec(d(29), DayMark.ATTENDED_AUTOMATIC),
                rec(d(20), DayMark.ATTENDED_AUTOMATIC),
                rec(d(1), DayMark.ATTENDED_AUTOMATIC),
                rec(d(1), DayMark.ATTENDED_MANUAL), // the same day twice
                rec(d(30, 11), DayMark.ATTENDED_MANUAL),
            )

        val result = report(listOf(weekly(d(1, 1), 3)), records, today = d(16))

        result.periods shouldBe
            listOf(
                rp(week(d(30, 11)), listOf(d(30, 11), d(1)), base = 3),
                rp(week(d(7)), emptyList(), base = 3),
                rp(week(d(14)), listOf(d(20)), base = 3),
                rp(week(d(21)), emptyList(), base = 3),
                rp(week(d(28)), listOf(d(29), d(1, 1, 2027)), base = 3),
            )
        result.holidays shouldBe listOf(christmas)
    }

    @Test
    fun `visited days leave out visits removed by hand, vacation and days off`() {
        val records =
            listOf(
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(3), DayMark.NOT_ATTENDED_MANUAL),
                rec(d(4), DayMark.VACATION),
                rec(d(7), DayMark.ABSENCE),
                rec(d(8), DayMark.ATTENDED_MANUAL),
            )

        val result = report(listOf(monthly(d(1, 1), 8)), records)

        result.periods shouldBe listOf(rp(decMonth, listOf(d(2), d(8)), base = 8, vacation = 1))
    }

    @Test
    fun `visits equal the attended days of the progress calculator, even with an attended day after today`() {
        val rules = listOf(monthly(d(1, 1), 8))
        val records =
            listOf(
                rec(d(2), DayMark.ATTENDED_AUTOMATIC),
                rec(d(9), DayMark.ATTENDED_MANUAL),
                rec(d(22), DayMark.ATTENDED_AUTOMATIC), // after today
            )

        val period = report(rules, records, today = d(16)).periods.single()

        period.visits shouldBe 3
        period.visits shouldBe ProgressCalculator().progressFor(d(16), rules, records).attendedDays
    }

    @Test
    fun `the base target is the rule target before vacation and the target is after it`() {
        // Dec 21-25 is 5 of 23 workdays: ceil(8 * 18 / 23) = 7
        val records = (21..25).map { rec(d(it), DayMark.VACATION) }

        val period = report(listOf(monthly(d(1, 1), 8)), records).periods.single()

        period.baseTarget shouldBe 8
        period.target shouldBe 7
        period.vacationWorkdays shouldBe 5
    }

    @Test
    fun `without vacation the base target and the target are equal and no vacation workday is counted`() {
        val period = report(listOf(monthly(d(1, 1), 8))).periods.single()

        period.baseTarget shouldBe 8
        period.target shouldBe 8
        period.vacationWorkdays shouldBe 0
    }

    @Test
    fun `vacation workdays of a week count the days outside the month and after today`() {
        // Today Dec 16. Week of Dec 28: vacation Mon 28 to Fri Jan 1 (Jan 1 is in the next month).
        val records = listOf(d(28), d(29), d(30), d(31), d(1, 1, 2027)).map { rec(it, DayMark.VACATION) }

        val result = report(listOf(weekly(d(1, 1), 3)), records, today = d(16))

        result.periods.last() shouldBe rp(week(d(28)), emptyList(), base = 3, target = 0, vacation = 5)
        result.vacationDays shouldBe listOf(d(28), d(29), d(30), d(31))
    }

    @Test
    fun `weekend vacation does not count as vacation workdays`() {
        // Fri Dec 18 plus Sat 19 and Sun 20: 1 of 5 workdays, ceil(5 * 4 / 5) = 4
        val records = (18..20).map { rec(d(it), DayMark.VACATION) }

        val result = report(listOf(weekly(d(1, 1), 5)), records)

        result.periods.single { it.period == week(d(14)) } shouldBe
            rp(week(d(14)), emptyList(), base = 5, target = 4, vacation = 1)
    }

    @Test
    fun `only weekend vacation leaves the target and counts no vacation workday`() {
        val records = listOf(rec(d(19), DayMark.VACATION), rec(d(20), DayMark.VACATION))

        val result = report(listOf(weekly(d(1, 1), 3)), records)

        result.periods.single { it.period == week(d(14)) } shouldBe rp(week(d(14)), emptyList(), base = 3)
    }

    @Test
    fun `a week fully on vacation has target zero, keeps the base target and counts five vacation workdays`() {
        val records = (7..11).map { rec(d(it), DayMark.VACATION) }

        val result = report(listOf(weekly(d(1, 1), 3)), records)

        result.periods.single { it.period == week(d(7)) } shouldBe
            rp(week(d(7)), emptyList(), base = 3, target = 0, vacation = 5)
    }

    @Test
    fun `a rule change in the middle of the month gives each period the base target of its own rule`() {
        // Monthly 8 until Dec 15, weekly 5 from Dec 16. Vacation Dec 21-23:
        // month line ceil(8 * 20 / 23) = 7; week of Dec 21 ceil(5 * 2 / 5) = 2.
        val rules = listOf(monthly(d(1, 1), 8), weekly(d(16), 5))
        val records = (21..23).map { rec(d(it), DayMark.VACATION) }

        report(rules, records).periods shouldBe
            listOf(
                rp(decMonth, emptyList(), base = 8, target = 7, vacation = 3),
                rp(week(d(14)), emptyList(), base = 5),
                rp(week(d(21)), emptyList(), base = 5, target = 2, vacation = 3),
                rp(week(d(28)), emptyList(), base = 5),
            )
    }
}
