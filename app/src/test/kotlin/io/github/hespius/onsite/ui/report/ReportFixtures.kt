package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.ReportPeriod
import io.github.hespius.onsite.domain.model.isWorkday
import io.github.hespius.onsite.domain.policy.MonthlyReportCalculator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** R7: the reports the summary and PDF tests draw. Every date is a real 2026 date. */
internal object ReportFixtures {
    fun day(
        month: Int,
        day: Int,
    ): LocalDate = LocalDate.of(2026, month, day)

    fun days(
        month: Int,
        vararg days: Int,
    ): List<LocalDate> = days.map { day(month, it) }

    private val generatedDec22: LocalDate = day(12, 22)

    fun week(
        monday: LocalDate,
        visited: List<LocalDate>,
        base: Int = 3,
        target: Int = base,
        vacationWorkdays: Int = 0,
    ) = ReportPeriod(Period.Week(monday), visited, base, target, vacationWorkdays)

    fun monthPeriod(
        month: YearMonth,
        visited: List<LocalDate>,
        base: Int,
        target: Int = base,
        vacationWorkdays: Int = 0,
    ) = ReportPeriod(Period.Month(month), visited, base, target, vacationWorkdays)

    fun report(
        month: YearMonth,
        periods: List<ReportPeriod> = emptyList(),
        detected: List<LocalDate> = emptyList(),
        manual: List<LocalDate> = emptyList(),
        vacation: List<LocalDate> = emptyList(),
        off: List<LocalDate> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        generatedOn: LocalDate = generatedDec22,
        inProgress: Boolean = false,
    ) = MonthlyReport(month, generatedOn, inProgress, periods, detected, manual, vacation, off, holidays)

    private val november = YearMonth.of(2026, 11)

    /** Goal of 8 a month, 3 vacation workdays (23 to 25): target 7, reached with 5 detected and 2 by hand visits. */
    val monthlyReached =
        report(
            november,
            periods = listOf(monthPeriod(november, days(11, 3, 4, 10, 11, 17, 18, 26), base = 8, target = 7, vacationWorkdays = 3)),
            detected = days(11, 3, 4, 10, 11, 17),
            manual = days(11, 18, 26),
            vacation = days(11, 23, 24, 25),
            off = days(11, 6),
            holidays =
                listOf(
                    Holiday(day(11, 2), NationalHoliday.ALL_SOULS),
                    Holiday(day(11, 15), NationalHoliday.REPUBLIC_DAY),
                    Holiday(day(11, 20), NationalHoliday.BLACK_AWARENESS_DAY),
                ),
        )

    private val august = YearMonth.of(2026, 8)

    /** Weekly goal of 3 over 6 weeks (27 Jul to 6 Sep): week 3 is vacation, weeks 4 and 6 are missed. */
    val weeklyMixedResults =
        report(
            august,
            periods =
                listOf(
                    week(day(7, 27), listOf(day(7, 28), day(7, 30), day(8, 1))),
                    week(day(8, 3), days(8, 4, 5, 6)),
                    week(day(8, 10), emptyList(), base = 3, target = 0, vacationWorkdays = 5),
                    week(day(8, 17), days(8, 18, 19)),
                    week(day(8, 24), days(8, 25, 26, 27)),
                    week(day(8, 31), days(8, 31)),
                ),
            detected = days(8, 4, 5, 18, 19, 25, 26, 31),
            manual = days(8, 1, 6, 27),
            vacation = days(8, 10, 11, 12, 13, 14),
            off = days(8, 20),
        )

    private val september = YearMonth.of(2026, 9)

    private val calculator = MonthlyReportCalculator()

    private fun rule(
        from: LocalDate,
        target: Int,
        cadence: Cadence,
    ) = GoalRule(effectiveFrom = from, target = target, cadence = cadence)

    private fun attended(
        dates: List<LocalDate>,
        manualEvery: Int = 2,
    ) = dates.mapIndexed { i, d -> DayRecord(d, if (i % manualEvery == 1) DayMark.ATTENDED_MANUAL else DayMark.ATTENDED_AUTOMATIC) }

    private fun everyDay(
        from: LocalDate,
        to: LocalDate,
    ): List<LocalDate> = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }.toList()

    /**
     * The goal changed mid-month, as the domain builds it: a monthly goal of 4, then a weekly goal of 3 from Monday 14 September
     * (it governs that week and the next ones). Visits: 1, 2, 3 (detected), 8, 15, 16, 22, 23, 24 (by hand). Lines: the month
     * (9 of 4, reached; it counts every visit of the month), the week of 14 Sep (2 of 3, missed by 1), the week of 21 Sep
     * (3 of 3, reached) and the week of 28 Sep to 4 Oct (0 of 3, missed by 3). A visit counts for its week and for the month.
     */
    val goalChangedMidMonth: MonthlyReport =
        calculator.report(
            september,
            generatedDec22,
            listOf(rule(day(1, 1), 4, Cadence.MONTHLY), rule(day(9, 14), 3, Cadence.WEEKLY)),
            days(9, 1, 2, 3).map { DayRecord(it, DayMark.ATTENDED_AUTOMATIC) } +
                days(9, 8, 15, 16, 22, 23, 24).map { DayRecord(it, DayMark.ATTENDED_MANUAL) },
            holidaysEnabled = true,
        )

    private val endOfAugust = day(9, 30)
    private val everyDayOfSixWeeks = everyDay(day(7, 27), day(9, 6))

    /**
     * November, a weekly goal of 3, report made on the 30th (the month is still in progress that day): a visit on every day
     * from Monday 26 October to the 30th, none after it. Six weeks (26 Oct to 6 Dec), the last with 1 visit, and the 3 holidays.
     */
    val weeklyNovemberInProgressEveryDay: MonthlyReport =
        calculator.report(
            YearMonth.of(2026, 11),
            day(11, 30),
            listOf(rule(day(1, 5), 3, Cadence.WEEKLY)),
            attended(everyDay(day(10, 26), day(11, 30))),
            holidaysEnabled = true,
        )

    /** August: a monthly goal of 12, then a weekly goal of 3 from Monday 3 August. The month line and 5 weeks, a visit every day. */
    val monthlyThenWeeklyEveryDay: MonthlyReport =
        calculator.report(
            august,
            endOfAugust,
            listOf(rule(day(1, 1), 12, Cadence.MONTHLY), rule(day(8, 3), 3, Cadence.WEEKLY)),
            attended(everyDayOfSixWeeks),
            holidaysEnabled = true,
        )

    /** August: a monthly goal of 12, then a weekly goal of 3 from Wednesday 12 August. The month line and 4 weeks (10, 17, 24, 31), a visit every day. */
    val monthlyThenWeeklyFromTheTwelfthEveryDay: MonthlyReport =
        calculator.report(
            august,
            endOfAugust,
            listOf(rule(day(1, 1), 12, Cadence.MONTHLY), rule(day(8, 12), 3, Cadence.WEEKLY)),
            attended(everyDayOfSixWeeks),
            holidaysEnabled = true,
        )

    /** August, a weekly goal of 3 all along: 6 weeks (27 Jul to 6 Sep), a visit on every day, every week lists 7 days. */
    val weeklySixWeeksEveryDay: MonthlyReport =
        calculator.report(
            august,
            endOfAugust,
            listOf(rule(day(1, 5), 3, Cadence.WEEKLY)),
            attended(everyDayOfSixWeeks),
            holidaysEnabled = true,
        )

    /**
     * August as above (the month line, then 5 weeks), with vacation on every 4th day, a day off two days after it and
     * visits in between, so that every list of days is long. Its holiday list is filled by hand with the 10 national holidays.
     */
    val mixedWithVacationDaysOffAndManyHolidays: MonthlyReport =
        calculator
            .report(
                august,
                endOfAugust,
                listOf(rule(day(1, 1), 12, Cadence.MONTHLY), rule(day(8, 3), 3, Cadence.WEEKLY)),
                everyDayOfSixWeeks.let { all ->
                    val visits = attended(all.filterIndexed { i, _ -> i % 4 == 1 || i % 4 == 3 })
                    visits +
                        all.filterIndexed { i, _ -> i % 4 == 0 }.map { DayRecord(it, DayMark.VACATION) } +
                        all.filterIndexed { i, _ -> i % 4 == 2 }.map { DayRecord(it, DayMark.ABSENCE) }
                },
                holidaysEnabled = true,
            ).let { report ->
                report.copy(holidays = NationalHoliday.entries.mapIndexed { i, name -> Holiday(day(8, 2 + 3 * i), name) })
            }

    private val july = YearMonth.of(2026, 7)

    /** No goal rule governs the month: it has visits and no period. */
    val noGoal =
        report(
            july,
            detected = days(7, 6, 7),
            manual = days(7, 9),
            off = days(7, 10),
        )

    /** A goal and no day mark at all; only a holiday. */
    val noRecords =
        report(
            september,
            periods = listOf(monthPeriod(september, emptyList(), base = 8)),
            holidays = listOf(Holiday(day(9, 7), NationalHoliday.INDEPENDENCE_DAY)),
        )

    private val december = YearMonth.of(2026, 12)

    /** 22 December: the month goes on. 6 of 7 visits, vacation 21 to 24. */
    val monthlyInProgress =
        report(
            december,
            periods = listOf(monthPeriod(december, days(12, 1, 2, 3, 7, 8, 9), base = 8, target = 7, vacationWorkdays = 4)),
            detected = days(12, 1, 2, 3, 7, 8),
            manual = days(12, 9),
            vacation = days(12, 21, 22, 23, 24),
            holidays = listOf(Holiday(day(12, 25), NationalHoliday.CHRISTMAS)),
            inProgress = true,
        )

    /** 22 December, weekly goal of 3: three weeks reached, the current one with [currentWeekVisits] of 3, one not started. */
    fun weeklyInProgress(currentWeekVisits: List<LocalDate>) =
        report(
            december,
            periods =
                listOf(
                    week(day(11, 30), days(12, 1, 2, 3)),
                    week(day(12, 7), days(12, 8, 9, 10)),
                    week(day(12, 14), days(12, 15, 16, 17)),
                    week(day(12, 21), currentWeekVisits),
                    week(day(12, 28), emptyList()),
                ),
            detected = days(12, 1, 2, 3, 8, 9, 10, 15, 16, 17) + currentWeekVisits.filter { it.month == december.month },
            inProgress = true,
        )

    private val october = YearMonth.of(2026, 10)

    /** Weekly goal of 3, five weeks (28 Sep to 1 Nov), every one reached. */
    val weeklyAllReached =
        report(
            october,
            periods =
                listOf(
                    week(day(9, 28), listOf(day(9, 29), day(9, 30), day(10, 1))),
                    week(day(10, 5), days(10, 6, 7, 8)),
                    week(day(10, 12), days(10, 13, 14, 15)),
                    week(day(10, 19), days(10, 20, 21, 22)),
                    week(day(10, 26), days(10, 27, 28, 29)),
                ),
            detected = days(10, 6, 7, 8, 13, 14, 15, 20, 21, 22, 27, 28, 29),
        )

    /** As [weeklyAllReached], with the week of 12 October one short. */
    val weeklyOneMissed =
        report(
            october,
            periods =
                listOf(
                    week(day(9, 28), listOf(day(9, 29), day(9, 30), day(10, 1))),
                    week(day(10, 5), days(10, 6, 7, 8)),
                    week(day(10, 12), days(10, 13, 14)),
                    week(day(10, 19), days(10, 20, 21, 22)),
                    week(day(10, 26), days(10, 27, 28, 29)),
                ),
            detected = days(10, 1, 6, 7, 8, 13, 14, 20, 21, 22, 27, 28, 29),
        )

    /** A weekly goal with 2 vacation weeks left out. */
    val weeklyTwoVacationWeeks =
        report(
            october,
            periods =
                listOf(
                    week(day(9, 28), listOf(day(9, 29), day(9, 30), day(10, 1))),
                    week(day(10, 5), emptyList(), target = 0, vacationWorkdays = 5),
                    week(day(10, 12), emptyList(), target = 0, vacationWorkdays = 5),
                    week(day(10, 19), days(10, 20, 21, 22)),
                    week(day(10, 26), days(10, 27, 28, 29)),
                ),
            detected = days(10, 1, 20, 21, 22, 27, 28, 29),
            vacation = days(10, 5, 6, 7, 8, 9, 12, 13, 14, 15, 16),
        )

    /** 31 days, 6 weeks, a visit on every workday, vacation on Saturdays and days off on Sundays, 3 long holiday names. */
    val worstCase: MonthlyReport =
        run {
            val monthDays = (1..31).map { day(8, it) }
            val workdays = monthDays.filter { it.isWorkday }
            val detected = workdays.filterIndexed { i, _ -> i % 2 == 0 }
            val manual = workdays.filterIndexed { i, _ -> i % 2 == 1 }
            val weeks =
                generateSequence(day(7, 27)) { it.plusDays(7) }.take(6).map { monday ->
                    val visited = (0..4).map { monday.plusDays(it.toLong()) }
                    week(monday, visited, base = 3)
                }
            report(
                august,
                periods = weeks.toList(),
                detected = detected,
                manual = manual,
                vacation = monthDays.filter { it.dayOfWeek == DayOfWeek.SATURDAY },
                off = monthDays.filter { it.dayOfWeek == DayOfWeek.SUNDAY },
                holidays =
                    listOf(
                        Holiday(day(8, 3), NationalHoliday.REPUBLIC_DAY),
                        Holiday(day(8, 12), NationalHoliday.OUR_LADY_APARECIDA),
                        Holiday(day(8, 20), NationalHoliday.BLACK_AWARENESS_DAY),
                    ),
                generatedOn = day(9, 30),
            )
        }

    /** The same in the monthly cadence, with the vacation note. */
    val worstCaseMonthly: MonthlyReport =
        worstCase.copy(
            periods = listOf(monthPeriod(august, worstCase.detectedDays + worstCase.manualDays, base = 22, target = 21, vacationWorkdays = 3)),
        )
}
