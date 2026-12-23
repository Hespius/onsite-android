package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.ui.report.ReportFixtures.day
import io.github.hespius.onsite.ui.report.ReportFixtures.days
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/** R7: the texts of the page, as literal strings in Portuguese and in English. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal class ReportPdfTextTest : ReportPdfTestBase() {
    // ---------------------------------------------------------------------------------------------- header

    @Test
    fun theHeaderNamesTheAppTheDayItWasMadeTheReportAndTheMonth() {
        check(
            ReportFixtures.monthlyReached,
            pt = Expect(exact = listOf("onsite", "Gerado em 22 de dez. de 2026", "RELATÓRIO DO MÊS", "Novembro de 2026")),
            en = Expect(exact = listOf("onsite", "Generated on Dec 22, 2026", "MONTHLY REPORT", "November 2026")),
        )
    }

    @Test
    fun aFinishedMonthHasNoMonthInProgressLine() {
        check(
            ReportFixtures.monthlyReached,
            pt = Expect(absent = listOf("Mês em andamento")),
            en = Expect(absent = listOf("Month in progress")),
        )
    }

    @Test
    fun aMonthInProgressSaysSoWithTheDayTheReportCovers() {
        check(
            ReportFixtures.monthlyInProgress,
            pt = Expect(exact = listOf("Mês em andamento · até 22 de dez. de 2026", "Dezembro de 2026")),
            en = Expect(exact = listOf("Month in progress · up to Dec 22, 2026", "December 2026")),
        )
    }

    // ---------------------------------------------------------------------------------------------- summary a) one month period

    @Test
    fun monthlySummaryShowsTheVisitsAgainstTheAdjustedTargetAndTheGoalNote() {
        check(
            ReportFixtures.monthlyReached,
            pt =
                Expect(
                    exact = listOf("IDAS NO MÊS", "7", "de 7 idas", "Meta atingida"),
                    joined = listOf("Meta mensal: 8 idas, ajustada para 7 por 3 dias úteis de férias."),
                ),
            en =
                Expect(
                    exact = listOf("VISITS THIS MONTH", "7", "of 7 visits", "Goal reached"),
                    joined = listOf("Monthly goal: 8 visits, adjusted to 7 for 3 vacation workdays."),
                ),
        )
    }

    @Test
    fun aTargetOfOneIsWrittenInTheSingular() {
        val november = YearMonth.of(2026, 11)
        val report =
            ReportFixtures.report(
                november,
                periods = listOf(ReportFixtures.monthPeriod(november, days(11, 3), base = 1)),
                detected = days(11, 3),
            )
        check(report, pt = Expect(exact = listOf("de 1 ida")), en = Expect(exact = listOf("of 1 visit")))
    }

    @Test
    fun theNoteLeavesTheAdjustmentOutWhenThereIsNoVacationWorkday() {
        val november = YearMonth.of(2026, 11)
        val report =
            ReportFixtures.report(
                november,
                periods = listOf(ReportFixtures.monthPeriod(november, days(11, 3, 4, 10, 11, 17, 18, 26, 27), base = 8)),
                detected = days(11, 3, 4, 10, 11, 17, 18, 26, 27),
            )
        check(
            report,
            pt = Expect(joined = listOf("Meta mensal: 8 idas."), absent = listOf("ajustada")),
            en = Expect(joined = listOf("Monthly goal: 8 visits."), absent = listOf("adjusted")),
        )
    }

    @Test
    fun theNoteLeavesTheAdjustmentOutWhenVacationDidNotChangeTheTarget() {
        val november = YearMonth.of(2026, 11)
        val report =
            ReportFixtures.report(
                november,
                periods = listOf(ReportFixtures.monthPeriod(november, days(11, 3), base = 8, target = 8, vacationWorkdays = 2)),
                detected = days(11, 3),
                vacation = days(11, 23, 24),
            )
        check(
            report,
            pt = Expect(joined = listOf("Meta mensal: 8 idas."), absent = listOf("ajustada")),
            en = Expect(joined = listOf("Monthly goal: 8 visits."), absent = listOf("adjusted")),
        )
    }

    @Test
    fun aMonthInProgressSaysHowManyVisitsAreStillMissing() {
        check(
            ReportFixtures.monthlyInProgress,
            pt = Expect(exact = listOf("6", "de 7 idas", "Em andamento · falta 1")),
            en = Expect(exact = listOf("6", "of 7 visits", "In progress · 1 to go")),
        )
        val threeMissing =
            ReportFixtures.monthlyInProgress.let {
                it.copy(periods = listOf(ReportFixtures.monthPeriod(it.month, days(12, 1, 2, 3, 7), base = 8, target = 7, vacationWorkdays = 4)))
            }
        check(
            threeMissing,
            pt = Expect(exact = listOf("Em andamento · faltam 3")),
            en = Expect(exact = listOf("In progress · 3 to go")),
        )
    }

    @Test
    fun aMissedMonthSaysByHowManyVisits() {
        check(
            ReportFixtures.noRecords,
            pt = Expect(exact = listOf("0", "de 8 idas", "Faltaram 8")),
            en = Expect(exact = listOf("0", "of 8 visits", "Missed by 8")),
        )
    }

    @Test
    fun aMonthMissedByOneVisitIsWrittenInTheSingular() {
        val november = YearMonth.of(2026, 11)
        val report =
            ReportFixtures.report(
                november,
                periods = listOf(ReportFixtures.monthPeriod(november, days(11, 3, 4, 10, 11, 17, 18, 26), base = 8)),
                detected = days(11, 3, 4, 10, 11, 17, 18, 26),
            )
        check(
            report,
            pt = Expect(exact = listOf("7", "de 8 idas", "Faltou 1"), absent = listOf("Faltaram")),
            en = Expect(exact = listOf("7", "of 8 visits", "Missed by 1")),
        )
    }

    @Test
    fun aMonthNotYetStartedSaysSo() {
        val notStarted = ReportFixtures.monthlyInProgress.copy(generatedOn = day(11, 20), inProgress = false)
        check(
            notStarted,
            pt = Expect(exact = listOf("Não começou")),
            en = Expect(exact = listOf("Not started")),
        )
    }

    @Test
    fun aMonthCoveredByVacationSaysThereIsNoGoal() {
        val december = YearMonth.of(2026, 12)
        val report =
            ReportFixtures.report(
                december,
                periods = listOf(ReportFixtures.monthPeriod(december, emptyList(), base = 8, target = 0, vacationWorkdays = 23)),
                vacation = (1..31).map { day(12, it) },
            )
        check(
            report,
            pt = Expect(exact = listOf("Férias, sem meta")),
            en = Expect(exact = listOf("Vacation, no goal")),
        )
    }

    // ---------------------------------------------------------------------------------------------- summary b) week periods

    @Test
    fun weeklySummaryCountsTheWeeksWithTheGoalReachedAndLeavesVacationWeeksOut() {
        check(
            ReportFixtures.weeklyMixedResults,
            pt =
                Expect(
                    exact = listOf("SEMANAS COM META ATINGIDA", "3", "de 5 semanas", "Meta não atingida em 2 semanas", "Agosto de 2026"),
                    joined = listOf("10 idas no mês. Meta semanal: 3 idas por semana. 1 semana de férias fica de fora."),
                ),
            en =
                Expect(
                    exact = listOf("WEEKS WITH GOAL REACHED", "3", "of 5 weeks", "Goal missed in 2 weeks", "August 2026"),
                    joined = listOf("1 vacation week is left out."),
                ),
        )
    }

    @Test
    fun oneMissedWeekIsWrittenInTheSingular() {
        check(
            ReportFixtures.weeklyOneMissed,
            pt = Expect(exact = listOf("4", "de 5 semanas", "Meta não atingida em 1 semana")),
            en = Expect(exact = listOf("4", "of 5 weeks", "Goal missed in 1 week")),
        )
    }

    @Test
    fun everyWeekReachedSaysSo() {
        check(
            ReportFixtures.weeklyAllReached,
            pt = Expect(exact = listOf("5", "de 5 semanas", "Meta atingida em todas as semanas")),
            en = Expect(exact = listOf("5", "of 5 weeks", "Goal reached every week")),
        )
    }

    @Test
    fun whenNoWeekIsMissedAndSomeIsStillRunningTheSummaryIsInProgress() {
        check(
            ReportFixtures.weeklyInProgress(days(12, 21, 22)),
            pt =
                Expect(
                    exact = listOf("3", "de 5 semanas", "Em andamento", "Em andamento · falta 1", "Não começou"),
                    absent = listOf("Meta atingida em todas as semanas", "Meta não atingida"),
                ),
            en =
                Expect(
                    exact = listOf("3", "of 5 weeks", "In progress", "In progress · 1 to go", "Not started"),
                    absent = listOf("Goal reached every week", "Goal missed"),
                ),
        )
        check(
            ReportFixtures.weeklyInProgress(emptyList()),
            pt = Expect(exact = listOf("Em andamento · faltam 3")),
            en = Expect(exact = listOf("In progress · 3 to go")),
        )
    }

    @Test
    fun weeksCoveredByVacationAreNotCountedAndTheNoteCountsThemAll() {
        check(
            ReportFixtures.weeklyTwoVacationWeeks,
            pt =
                Expect(
                    exact = listOf("3", "de 3 semanas", "Meta atingida em todas as semanas"),
                    joined = listOf("2 semanas de férias ficam de fora."),
                ),
            en =
                Expect(
                    exact = listOf("3", "of 3 weeks", "Goal reached every week"),
                    joined = listOf("2 vacation weeks are left out."),
                ),
        )
    }

    @Test
    fun theWeeklyNoteLeavesTheVacationSentenceOutWhenNoWeekIsCoveredByVacation() {
        check(
            ReportFixtures.weeklyAllReached,
            pt = Expect(absent = listOf("de férias fica", "de férias ficam")),
            en = Expect(absent = listOf("is left out", "are left out")),
        )
    }

    // ---------------------------------------------------------------------------------------------- summary c) and d)

    @Test
    fun whenTheGoalChangedInTheMonthTheSummaryCountsVisitsAndPointsAtThePeriods() {
        check(
            ReportFixtures.goalChangedMidMonth,
            pt =
                Expect(
                    exact = listOf("IDAS NO MÊS", "9"),
                    joined = listOf("A meta mudou neste mês. Veja os períodos abaixo."),
                    absent = listOf("SEMANAS COM META ATINGIDA", "Meta mensal:"),
                ),
            en =
                Expect(
                    exact = listOf("VISITS THIS MONTH", "9"),
                    joined = listOf("The goal changed this month. See the periods below."),
                    absent = listOf("WEEKS WITH GOAL REACHED", "Monthly goal:"),
                ),
        )
    }

    @Test
    fun whenNoGoalGovernsTheMonthTheSummaryCountsVisitsAndSaysThereIsNoGoal() {
        check(
            ReportFixtures.noGoal,
            pt =
                Expect(
                    exact = listOf("IDAS NO MÊS", "3", "Sem meta neste mês."),
                    absent = listOf("Meta atingida", "Meta mensal:", "Faltou", "Faltaram"),
                ),
            en =
                Expect(
                    exact = listOf("VISITS THIS MONTH", "3", "No goal this month."),
                    absent = listOf("Goal reached", "Monthly goal:", "Missed by"),
                ),
        )
    }

    // ---------------------------------------------------------------------------------------------- days of the month

    @Test
    fun theDaysOfTheMonthListEveryGroupWithItsCountAndItsDays() {
        check(
            ReportFixtures.monthlyReached,
            pt =
                Expect(
                    exact =
                        listOf(
                            "Calendário do mês",
                            "Dias do mês",
                            "Idas detectadas (5)",
                            "Idas marcadas à mão (2)",
                            "Férias (3 dias)",
                            "Folgas (1 dia)",
                            "Feriados nacionais (3)",
                        ),
                    joined =
                        listOf(
                            "ter 3, qua 4, ter 10, qua 11, ter 17",
                            "qua 18, qui 26",
                            "seg 23 a qua 25",
                            "sex 6",
                        ),
                ),
            en =
                Expect(
                    exact =
                        listOf(
                            "Days of the month",
                            "Detected visits (5)",
                            "Visits marked by hand (2)",
                            "Vacation (3 days)",
                            "Days off (1 day)",
                            "National holidays (3)",
                        ),
                    joined =
                        listOf(
                            "Tue 3, Wed 4, Tue 10, Wed 11, Tue 17",
                            "Wed 18, Thu 26",
                            "Mon 23 to Wed 25",
                            "Fri 6",
                        ),
                ),
        )
    }

    @Test
    fun eachNationalHolidayHasItsWeekdayDayAndName() {
        check(
            ReportFixtures.monthlyReached,
            pt = Expect(exact = listOf("seg 2 · Finados", "dom 15 · Proclamação da República", "sex 20 · Consciência Negra")),
            en = Expect(exact = listOf("Mon 2 · All Souls' Day", "Sun 15 · Republic Day", "Fri 20 · Black Awareness Day")),
        )
    }

    @Test
    fun aGroupWithoutDaysSaysSoAndKeepsItsHeadingWithZero() {
        val empty = ReportFixtures.report(YearMonth.of(2026, 11))
        check(
            empty,
            pt =
                Expect(
                    exact =
                        listOf(
                            "Idas detectadas (0)",
                            "Idas marcadas à mão (0)",
                            "Férias (0 dias)",
                            "Folgas (0 dias)",
                            "Feriados nacionais (0)",
                        ),
                ),
            en =
                Expect(
                    exact =
                        listOf(
                            "Detected visits (0)",
                            "Visits marked by hand (0)",
                            "Vacation (0 days)",
                            "Days off (0 days)",
                            "National holidays (0)",
                        ),
                ),
        )
        assertEquals(5, page(empty, Lang.PT).lines().count { it == "nenhum no mês" })
        assertEquals(5, page(empty, Lang.EN).lines().count { it == "none this month" })
    }

    @Test
    fun onlyTheEmptyGroupsSayNone() {
        // A holiday is the only mark of this month: the other four groups are empty.
        assertEquals(4, page(ReportFixtures.noRecords, Lang.PT).lines().count { it == "nenhum no mês" })
        assertEquals(4, page(ReportFixtures.noRecords, Lang.EN).lines().count { it == "none this month" })
    }

    @Test
    fun twoConsecutiveVacationDaysAreListedOneByOne() {
        val report = ReportFixtures.report(YearMonth.of(2026, 11), vacation = days(11, 9, 10))
        check(
            report,
            pt = Expect(exact = listOf("Férias (2 dias)"), joined = listOf("seg 9, ter 10"), absent = listOf("seg 9 a ter 10")),
            en = Expect(exact = listOf("Vacation (2 days)"), joined = listOf("Mon 9, Tue 10"), absent = listOf("Mon 9 to Tue 10")),
        )
    }

    @Test
    fun threeConsecutiveDaysOffAreOneRange() {
        val report = ReportFixtures.report(YearMonth.of(2026, 11), off = days(11, 16, 17, 18))
        check(
            report,
            pt = Expect(exact = listOf("Folgas (3 dias)"), joined = listOf("seg 16 a qua 18")),
            en = Expect(exact = listOf("Days off (3 days)"), joined = listOf("Mon 16 to Wed 18")),
        )
    }

    @Test
    fun aRangeOfConsecutiveDaysContinuesOverTheWeekend() {
        val report = ReportFixtures.report(YearMonth.of(2026, 11), vacation = days(11, 6, 7, 8, 9))
        check(
            report,
            pt = Expect(exact = listOf("Férias (4 dias)"), joined = listOf("sex 6 a seg 9")),
            en = Expect(exact = listOf("Vacation (4 days)"), joined = listOf("Fri 6 to Mon 9")),
        )
    }

    @Test
    fun theDaysOfAMonthWithWeeklyGoalsAreListedLikeThoseOfAMonthlyGoal() {
        check(
            ReportFixtures.weeklyMixedResults,
            pt =
                Expect(
                    exact = listOf("Idas detectadas (7)", "Idas marcadas à mão (3)", "Férias (5 dias)", "Folgas (1 dia)", "Feriados nacionais (0)"),
                    joined =
                        listOf(
                            "ter 4, qua 5, ter 18, qua 19, ter 25, qua 26, seg 31",
                            "sáb 1, qui 6, qui 27",
                            "seg 10 a sex 14",
                            "qui 20",
                        ),
                ),
            en =
                Expect(
                    exact = listOf("Detected visits (7)", "Visits marked by hand (3)", "Vacation (5 days)", "Days off (1 day)", "National holidays (0)"),
                    joined =
                        listOf(
                            "Tue 4, Wed 5, Tue 18, Wed 19, Tue 25, Wed 26, Mon 31",
                            "Sat 1, Thu 6, Thu 27",
                            "Mon 10 to Fri 14",
                            "Thu 20",
                        ),
                ),
        )
    }

    // ---------------------------------------------------------------------------------------------- table of periods

    @Test
    fun theTableListsEveryWeekWithItsPeriodVisitedDaysAndOutcome() {
        val pt = page(ReportFixtures.weeklyMixedResults, Lang.PT)
        val joined = pt.joined()
        for (text in listOf("27 jul. – 2 ago.", "3 – 9 ago.", "10 – 16 ago.", "17 – 23 ago.", "24 – 30 ago.", "31 ago. – 6 set.")) {
            assertTrue("no period '$text' in\n${pt.dump()}", text in joined)
        }
        for (text in listOf("ter 28, qui 30, sáb 1", "ter 4, qua 5, qui 6", "nenhuma ida", "ter 18, qua 19", "ter 25, qua 26, qui 27", "seg 31")) {
            assertTrue("no visited days '$text' in\n${pt.dump()}", text in joined)
        }
        val lines = pt.lines()
        assertEquals(3, lines.count { it == "3 de 3" })
        assertEquals(1, lines.count { it == "2 de 3" })
        assertEquals(1, lines.count { it == "1 de 3" })
        assertEquals(1, lines.count { it == "sem meta (base 3)" })
        assertEquals(3, lines.count { it == "Atingida" })
        assertEquals(1, lines.count { it == "Faltou 1" })
        assertEquals(1, lines.count { it == "Faltaram 2" })
        assertEquals(1, lines.count { it == "Férias, sem meta" })
        assertTrue(
            "the footnote on whole weeks is missing in\n${pt.dump()}",
            "Semanas inteiras, de segunda a domingo: podem incluir dias dos meses vizinhos. " +
                "Férias reduzem a meta da semana; folgas e feriados não." in joined,
        )
    }

    @Test
    fun theEnglishTableSpeaksEnglish() {
        val en = page(ReportFixtures.weeklyMixedResults, Lang.EN)
        val lines = en.lines()
        assertEquals(3, lines.count { it == "3 of 3" })
        assertEquals(1, lines.count { it == "2 of 3" })
        assertEquals(1, lines.count { it == "1 of 3" })
        assertEquals(1, lines.count { it == "no goal (base 3)" })
        assertEquals(1, lines.count { it == "no visits" })
        assertEquals(3, lines.count { it == "Reached" })
        assertEquals(1, lines.count { it == "Missed by 1" })
        assertEquals(1, lines.count { it == "Missed by 2" })
        assertEquals(1, lines.count { it == "Vacation, no goal" })
        assertTrue("the table is not in English in\n${en.dump()}", "Tue 28, Thu 30, Sat 1" in en.joined())
        assertTrue(
            "the weekly footnote is missing, or not in American spelling, in\n${en.dump()}",
            "Whole weeks, Monday to Sunday: they can include days of the neighboring months. " +
                "Vacation lowers the goal of the week; days off and holidays do not." in en.joined(),
        )
    }

    @Test
    fun theWeeklyFootnoteNeverSaysNeighbouringInEnglish() {
        assertFalse(page(ReportFixtures.weeklyMixedResults, Lang.EN).joined().contains("neighbouring"))
        assertFalse(page(ReportFixtures.goalChangedMidMonth, Lang.EN).joined().contains("neighbouring"))
    }

    @Test
    fun theTableOfAMixedMonthListsTheMonthThenTheWeeksUnderTheNewGoal() {
        // The month (9 visits of 4) counts every visit; the weeks of 14, 21 and 28 Sep have 2, 3 and 0 of 3.
        val pt = page(ReportFixtures.goalChangedMidMonth, Lang.PT)
        val lines = pt.lines()
        for (text in listOf("14 – 20 set.", "21 – 27 set.", "28 set. – 4 out.")) {
            assertTrue("no period '$text' in\n${pt.dump()}", text in pt.joined())
        }
        assertEquals(1, lines.count { it == "9 de 4" })
        assertEquals(1, lines.count { it == "2 de 3" })
        assertEquals(1, lines.count { it == "3 de 3" })
        assertEquals(1, lines.count { it == "0 de 3" })
        assertEquals(2, lines.count { it == "Atingida" })
        assertEquals(1, lines.count { it == "Faltou 1" })
        assertEquals(1, lines.count { it == "Faltaram 3" })
        assertEquals(1, lines.count { it == "nenhuma ida" })
        val en = page(ReportFixtures.goalChangedMidMonth, Lang.EN)
        for (text in listOf("Sep 14 – 20", "Sep 21 – 27", "Sep 28 – Oct 4")) {
            assertTrue("no period '$text' in\n${en.dump()}", text in en.joined())
        }
        assertEquals(1, en.lines().count { it == "Missed by 1" })
        assertEquals(1, en.lines().count { it == "Missed by 3" })
    }

    @Test
    fun theMonthRowOfAMixedMonthSaysItIsTheWholeMonthAndPointsAtTheDaysOfTheMonth() {
        val pt = page(ReportFixtures.goalChangedMidMonth, Lang.PT)
        assertEquals(pt.dump(), 1, Regex("Mês inteiro").findAll(pt.joined()).count())
        assertEquals(pt.dump(), 1, Regex("veja Dias do mês").findAll(pt.joined()).count())
        val en = page(ReportFixtures.goalChangedMidMonth, Lang.EN)
        assertEquals(en.dump(), 1, Regex("Whole month").findAll(en.joined()).count())
        assertEquals(en.dump(), 1, Regex("see Days of the month").findAll(en.joined()).count())
    }

    @Test
    fun theMonthRowOfAMixedMonthDoesNotRepeatTheDaysAndEveryWeekRowStillListsItsOwn() {
        val pt = page(ReportFixtures.goalChangedMidMonth, Lang.PT)
        assertFalse(pt.dump(), "ter 1, qua 2, qui 3, ter 8, ter 15, qua 16, ter 22, qua 23, qui 24" in pt.joined())
        assertEquals(pt.dump(), 1, pt.lines().count { it == "ter 15, qua 16" })
        assertEquals(pt.dump(), 1, pt.lines().count { it == "ter 22, qua 23, qui 24" })
        val en = page(ReportFixtures.goalChangedMidMonth, Lang.EN)
        assertFalse(en.dump(), "Tue 1, Wed 2, Thu 3, Tue 8, Tue 15, Wed 16, Tue 22, Wed 23, Thu 24" in en.joined())
        assertEquals(en.dump(), 1, en.lines().count { it == "Tue 15, Wed 16" })
        assertEquals(en.dump(), 1, en.lines().count { it == "Tue 22, Wed 23, Thu 24" })
    }

    @Test
    fun theFootnoteOfAMixedTableExplainsTheOverlapAndReplacesTheWeeklyOne() {
        val pt = page(ReportFixtures.goalChangedMidMonth, Lang.PT)
        assertTrue(
            pt.dump(),
            "Cada linha usa a meta em vigor no seu período. A mesma ida pode contar na semana e no mês. " +
                "Férias reduzem a meta; folgas e feriados não." in pt.joined(),
        )
        assertFalse(pt.dump(), "Semanas inteiras, de segunda a domingo" in pt.joined())
        val en = page(ReportFixtures.goalChangedMidMonth, Lang.EN)
        assertTrue(
            en.dump(),
            "Each line uses the goal in force for its period. The same visit can count for the week and for the month. " +
                "Vacation lowers the goal; days off and holidays do not." in en.joined(),
        )
        assertFalse(en.dump(), "Whole weeks, Monday to Sunday" in en.joined())
    }

    @Test
    fun theWeeklyOnlyTableKeepsItsFootnoteAndHasNeitherWholeMonthNorSeeDays() {
        val pt = page(ReportFixtures.weeklyMixedResults, Lang.PT)
        assertFalse(pt.dump(), "A mesma ida pode contar" in pt.joined())
        assertFalse(pt.dump(), "Mês inteiro" in pt.joined())
        assertFalse(pt.dump(), "veja Dias do mês" in pt.joined())
        val en = page(ReportFixtures.weeklyMixedResults, Lang.EN)
        assertFalse(en.dump(), "The same visit can count" in en.joined())
        assertFalse(en.dump(), "Whole month" in en.joined())
        assertFalse(en.dump(), "see Days of the month" in en.joined())
    }

    @Test
    fun theMixedMonthsOfAugustHaveOneMonthRowAndAWeekRowForEveryWeek() {
        // Visits on every day: each week has 7 of 3 and the month 31 of 12, all reached.
        for ((report, weeks) in listOf(ReportFixtures.monthlyThenWeeklyEveryDay to 5, ReportFixtures.monthlyThenWeeklyFromTheTwelfthEveryDay to 4)) {
            for (lang in Lang.entries) {
                val page = page(report, lang)
                val lines = page.lines()
                val whole = if (lang == Lang.PT) "Mês inteiro" else "Whole month"
                val of = if (lang == Lang.PT) "de" else "of"
                val reached = if (lang == Lang.PT) "Atingida" else "Reached"
                assertEquals("[$lang] whole month rows in\n${page.dump()}", 1, Regex(whole).findAll(page.joined()).count())
                assertEquals("[$lang] week rows in\n${page.dump()}", weeks, lines.count { it == "7 $of 3" })
                assertEquals("[$lang] month row in\n${page.dump()}", 1, lines.count { it == "31 $of 12" })
                assertEquals("[$lang] reached rows in\n${page.dump()}", weeks + 1, lines.count { it == reached })
            }
        }
    }

    @Test
    fun aMonthWithOnePeriodHasNoTableOfPeriods() {
        val lines = page(ReportFixtures.monthlyReached, Lang.PT).lines()
        assertFalse(lines.any { it == "Atingida" })
        assertFalse(lines.any { it.startsWith("Semanas") })
    }

    // ---------------------------------------------------------------------------------------------- footer

    @Test
    fun theFooterSaysWhereTheDataComesFromAndThatItHasNoTimesOrLocations() {
        check(
            ReportFixtures.monthlyReached,
            pt =
                Expect(
                    joined = listOf("Gerado pelo Onsite com as idas detectadas pelo celular e as marcadas à mão. Não traz horários nem locais."),
                ),
            en =
                Expect(
                    joined =
                        listOf("Generated by Onsite from the visits the phone detected and those marked by hand. It has no times or locations."),
                ),
        )
    }

    @Test
    fun theFooterIsOnTheLastLineOfEveryPage() {
        for (report in listOf(ReportFixtures.monthlyReached, ReportFixtures.worstCase, ReportFixtures.noGoal)) {
            val page = page(report, Lang.PT)
            val footer = page.texts.filter { it.text.contains("Gerado pelo Onsite") || it.text.contains("Não traz horários") }
            assertTrue(page.dump(), footer.isNotEmpty())
            assertEquals("nothing is below the footer", page.texts.maxOf { it.bounds.bottom }, footer.maxOf { it.bounds.bottom }, 0.5f)
        }
    }
}
