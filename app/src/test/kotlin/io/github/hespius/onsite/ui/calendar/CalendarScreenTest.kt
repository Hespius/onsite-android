package io.github.hespius.onsite.ui.calendar

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.ui.formatMedium
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * Target API (stateless, in package io.github.hespius.onsite.ui.calendar):
 *
 *  @Composable fun CalendarScreen(state: CalendarUiState, callbacks: CalendarCallbacks, modifier: Modifier = Modifier)
 *  data class CalendarCallbacks(   // every member defaults to a no-op
 *    onPreviousMonth: () -> Unit, onNextMonth: () -> Unit, onDayClick: (LocalDate) -> Unit,
 *    onDismissSheet: () -> Unit, onChoice: (EditDay.Choice) -> Unit,
 *    onMarkVacationClick: () -> Unit, onVacationDismiss: () -> Unit, onVacationConfirm: (LocalDate, LocalDate) -> Unit)
 *  @Composable fun DaySheet(sheet: DaySheetState, onChoice: (EditDay.Choice) -> Unit, modifier: Modifier = Modifier)
 *  @Composable fun VacationRangeDialog(onDismiss: () -> Unit, onConfirm: (LocalDate, LocalDate) -> Unit)
 *  OnsiteTheme(...) with all-default params must be usable (see ui/theme/Theme.kt); adjust the wrapper below if its signature differs.
 *
 * Test tags: day cell "day_<yyyy-MM-dd>" (46dp x 46dp, clickable, carries a stateDescription that differs per style:
 * auto, manual, vacation, absence, today, weekend, plain); "calendar_previous", "calendar_next" (>= 44dp);
 * "calendar_header_count" (text "5 de 8 idas" / "5 of 8 visits"); "marks_card" with "mark_count_detected",
 * "mark_count_manual", "mark_count_dayoff", "mark_count_vacation" (Text = the number); "mark_vacation_button";
 * "day_sheet" with options "sheet_option_visit", "sheet_option_not_attended", "sheet_option_vacation",
 * "sheet_option_absence", "sheet_option_clear"; "vacation_range_dialog" (on the dialog content).
 * Calendar needs a wide viewport: 7 x 46dp cells.
 *
 * Holidays (T4): CalendarUiState.holidays: Map<LocalDate, NationalHoliday> (default empty); DaySheetState.holiday: NationalHoliday? = null.
 * Card "holidays_card" (only when holidays is non-empty) with the title "Holidays this month" / "Feriados do mês" and one row per
 * holiday tagged "holiday_<yyyy-MM-dd>" (merged semantics, text holds the localized name and date.formatMedium()).
 * A holiday cell's stateDescription holds the holiday name instead of "Nothing recorded" and always the mark status when there is one.
 * Sheet: text node tagged "day_sheet_holiday" with the holiday name, only when sheet.holiday != null.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class CalendarScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 16)
    private val december = YearMonth.of(2026, 12)

    private fun d(day: Int) = LocalDate.of(2026, 12, day)

    private fun state(
        marks: Map<LocalDate, DayMark> =
            mapOf(
                d(1) to DayMark.ATTENDED_AUTOMATIC,
                d(2) to DayMark.ATTENDED_MANUAL,
                d(3) to DayMark.VACATION,
                d(4) to DayMark.ABSENCE,
            ),
        visits: Int = 5,
        target: Int? = 8,
        counts: MarkCounts = MarkCounts(detected = 4, manual = 1, dayOff = 1, vacation = 3),
        sheet: DaySheetState? = null,
        vacationDialogOpen: Boolean = false,
        month: YearMonth = december,
        holidays: Map<LocalDate, NationalHoliday> = emptyMap(),
    ) = CalendarUiState(
        month = month,
        holidays = holidays,
        today = today,
        marks = marks,
        visits = visits,
        target = target,
        counts = counts,
        sheet = sheet,
        vacationDialogOpen = vacationDialogOpen,
    )

    private fun show(
        state: CalendarUiState = state(),
        callbacks: CalendarCallbacks = CalendarCallbacks(),
    ) = composeRule.setContent { OnsiteTheme { CalendarScreen(state, callbacks) } }

    private fun description(tag: String): String? =
        composeRule
            .onNodeWithTag(tag)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.StateDescription)

    @Test
    fun dayCellsAre46dpSquares() {
        show()

        composeRule.onNodeWithTag("day_2026-12-02").assertWidthIsEqualTo(46.dp).assertHeightIsEqualTo(46.dp)
        composeRule.onNodeWithTag("day_2026-12-30").assertWidthIsEqualTo(46.dp).assertHeightIsEqualTo(46.dp)
    }

    @Test
    fun everyDayOfTheMonthHasACell() {
        show()

        (1..31).forEach { composeRule.onNodeWithTag("day_2026-12-%02d".format(it)).assertExists() }
    }

    @Test
    fun markStylesAreDistinguishableBySemantics() {
        show()

        val styles =
            mapOf(
                "auto" to description("day_2026-12-01"),
                "manual" to description("day_2026-12-02"),
                "vacation" to description("day_2026-12-03"),
                "absence" to description("day_2026-12-04"),
                "plain" to description("day_2026-12-09"),
                "weekend" to description("day_2026-12-12"),
                "today" to description("day_2026-12-16"),
            )
        styles.forEach { (name, value) -> assertTrue("$name has no state description", !value.isNullOrBlank()) }
        assertEquals("styles must differ: $styles", styles.size, styles.values.toSet().size)
    }

    @Test
    fun todayKeepsItsHighlightWhenItHasAMark() {
        show(state(marks = mapOf(d(1) to DayMark.ATTENDED_AUTOMATIC, today to DayMark.ATTENDED_AUTOMATIC)))

        val todayWithMark = description("day_2026-12-16")
        val otherDayWithSameMark = description("day_2026-12-01")
        assertTrue(todayWithMark != null && todayWithMark != otherDayWithSameMark)
    }

    @Test
    fun clickingADayReportsItsDate() {
        var clicked: LocalDate? = null
        show(callbacks = CalendarCallbacks(onDayClick = { clicked = it }))

        composeRule.onNodeWithTag("day_2026-12-09").performClick()

        assertEquals(d(9), clicked)
    }

    @Test
    fun headerShowsVisitsOfTargetInEnglish() {
        show()

        composeRule.onNodeWithTag("calendar_header_count").assertTextEquals("5 of 8 visits")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp")
    fun headerShowsVisitsOfTargetInPortuguese() {
        show()

        composeRule.onNodeWithTag("calendar_header_count").assertTextEquals("5 de 8 idas")
    }

    @Test
    fun headerShowsOnlyVisitsWhenThereIsNoGoal() {
        show(state(target = null, visits = 3))

        composeRule.onNodeWithTag("calendar_header_count").assertExists()
        val text = composeRule.onNodeWithTag("calendar_header_count").fetchSemanticsNode().config
        val shown = text.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
        assertTrue("was '$shown'", shown.contains("3") && !shown.contains(" de 8") && !shown.contains(" of 8"))
    }

    @Test
    fun monthNavigationButtonsAreAtLeast44dpAndReportClicks() {
        var previous = 0
        var next = 0
        show(callbacks = CalendarCallbacks(onPreviousMonth = { previous++ }, onNextMonth = { next++ }))

        composeRule.onNodeWithTag("calendar_previous").assertWidthIsAtLeast(44.dp).assertHeightIsAtLeast(44.dp).performClick()
        composeRule.onNodeWithTag("calendar_next").assertWidthIsAtLeast(44.dp).assertHeightIsAtLeast(44.dp).performClick()

        assertEquals(1, previous)
        assertEquals(1, next)
    }

    @Test
    fun marksCardShowsTheCountOfEachMarkKind() {
        show()

        composeRule.onNodeWithTag("marks_card").assertExists()
        composeRule.onNodeWithTag("mark_count_detected", useUnmergedTree = true).assertTextEquals("4")
        composeRule.onNodeWithTag("mark_count_manual", useUnmergedTree = true).assertTextEquals("1")
        composeRule.onNodeWithTag("mark_count_dayoff", useUnmergedTree = true).assertTextEquals("1")
        composeRule.onNodeWithTag("mark_count_vacation", useUnmergedTree = true).assertTextEquals("3")
    }

    @Test
    fun markVacationButtonAsksToOpenTheDialog() {
        var clicks = 0
        show(callbacks = CalendarCallbacks(onMarkVacationClick = { clicks++ }))

        composeRule.onNodeWithTag("mark_vacation_button").performClick()

        assertEquals(1, clicks)
    }

    @Test
    fun vacationDialogShowsOnlyWhenTheStateAsksForIt() {
        show(state(vacationDialogOpen = true))

        composeRule.onNodeWithTag("vacation_range_dialog").assertExists()
    }

    @Test
    fun vacationDialogIsAbsentByDefault() {
        show()

        composeRule.onNodeWithTag("vacation_range_dialog").assertDoesNotExist()
    }

    @Test
    fun daySheetAppearsWhenTheStateHasASelectedDay() {
        show(state(sheet = DaySheetState(d(9), mark = null, canMarkVisit = true, canClear = false)))

        composeRule.onNodeWithTag("day_sheet").assertExists()
    }

    private fun showSheet(
        sheet: DaySheetState,
        onChoice: (Choice) -> Unit = {},
    ) = composeRule.setContent { OnsiteTheme { DaySheet(sheet, onChoice) } }

    @Test
    fun pastDaySheetOffersVisitNotAttendedVacationAndAbsence() {
        showSheet(DaySheetState(d(9), mark = null, canMarkVisit = true, canClear = false))

        listOf("visit", "not_attended", "vacation", "absence").forEach {
            composeRule.onNodeWithTag("sheet_option_$it").assertIsDisplayed()
        }
    }

    @Test
    fun futureDaySheetHasNoVisitOption() {
        showSheet(DaySheetState(d(17), mark = null, canMarkVisit = false, canClear = false))

        composeRule.onNodeWithTag("sheet_option_visit").assertDoesNotExist()
        composeRule.onNodeWithTag("sheet_option_vacation").assertIsDisplayed()
    }

    @Test
    fun clearOptionIsHiddenWithoutAManualMark() {
        showSheet(DaySheetState(d(1), mark = DayMark.ATTENDED_AUTOMATIC, canMarkVisit = true, canClear = false))

        composeRule.onNodeWithTag("sheet_option_clear").assertDoesNotExist()
    }

    @Test
    fun clearOptionIsShownWithAManualMarkAndReportsClear() {
        val chosen = mutableListOf<Choice>()
        showSheet(DaySheetState(d(3), mark = DayMark.VACATION, canMarkVisit = true, canClear = true), chosen::add)

        composeRule.onNodeWithTag("sheet_option_clear").performClick()

        assertEquals(listOf(Choice.CLEAR), chosen)
    }

    @Test
    fun sheetOptionsReportTheirChoice() {
        val chosen = mutableListOf<Choice>()
        showSheet(DaySheetState(d(9), mark = null, canMarkVisit = true, canClear = false), chosen::add)

        composeRule.onNodeWithTag("sheet_option_visit").performClick()
        composeRule.onNodeWithTag("sheet_option_not_attended").performClick()
        composeRule.onNodeWithTag("sheet_option_vacation").performClick()
        composeRule.onNodeWithTag("sheet_option_absence").performClick()

        assertEquals(listOf(Choice.ATTENDED, Choice.NOT_ATTENDED, Choice.VACATION, Choice.ABSENCE), chosen)
    }

    private val christmas = d(25)
    private val christmasState get() = state(holidays = mapOf(christmas to NationalHoliday.CHRISTMAS))

    private fun showHolidayCard(state: CalendarUiState) {
        show(state)
        composeRule.onNodeWithTag("holidays_card", useUnmergedTree = true).performScrollTo()
    }

    @Test
    fun holidaysCardListsChristmasWithItsDateInEnglish() {
        showHolidayCard(christmasState)

        composeRule.onNodeWithTag("holidays_card", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("holidays_card", useUnmergedTree = true).assertTextContains("Holidays this month", substring = true)
        val row = composeRule.onNodeWithTag("holiday_2026-12-25", useUnmergedTree = true)
        row.assertTextContains("Christmas", substring = true)
        row.assertTextContains(christmas.formatMedium(), substring = true)
    }

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp")
    fun holidaysCardListsNatalWithItsDateInPortuguese() {
        showHolidayCard(christmasState)

        composeRule.onNodeWithTag("holidays_card", useUnmergedTree = true).assertTextContains("Feriados do mês", substring = true)
        val row = composeRule.onNodeWithTag("holiday_2026-12-25", useUnmergedTree = true)
        row.assertTextContains("Natal", substring = true)
        row.assertTextContains(christmas.formatMedium(), substring = true)
    }

    @Test
    fun monthWithoutHolidaysShowsNoHolidaysCard() {
        show(state(month = YearMonth.of(2026, 8), marks = emptyMap(), counts = MarkCounts(), visits = 0))

        composeRule.onNodeWithTag("holidays_card", useUnmergedTree = true).assertDoesNotExist()
    }

    private val allNames =
        mapOf(
            NationalHoliday.NEW_YEAR to ("New Year's Day" to "Confraternização Universal"),
            NationalHoliday.GOOD_FRIDAY to ("Good Friday" to "Sexta-feira Santa"),
            NationalHoliday.TIRADENTES to ("Tiradentes Day" to "Tiradentes"),
            NationalHoliday.LABOUR_DAY to ("Labour Day" to "Dia do Trabalho"),
            NationalHoliday.INDEPENDENCE_DAY to ("Independence Day" to "Independência do Brasil"),
            NationalHoliday.OUR_LADY_APARECIDA to ("Our Lady of Aparecida" to "Nossa Senhora Aparecida"),
            NationalHoliday.ALL_SOULS to ("All Souls' Day" to "Finados"),
            NationalHoliday.REPUBLIC_DAY to ("Republic Day" to "Proclamação da República"),
            NationalHoliday.BLACK_AWARENESS_DAY to ("Black Awareness Day" to "Consciência Negra"),
            NationalHoliday.CHRISTMAS to ("Christmas" to "Natal"),
        )

    private fun allHolidays() = allNames.keys.withIndex().associate { (i, name) -> d(i + 1) to name }

    private fun assertAllNames(pick: (Pair<String, String>) -> String) {
        show(state(holidays = allHolidays()))
        allHolidays().forEach { (date, name) ->
            composeRule
                .onNodeWithTag("holiday_$date", useUnmergedTree = true)
                .performScrollTo()
                .assertTextContains(pick(allNames.getValue(name)), substring = true)
        }
    }

    @Test
    fun everyHolidayHasItsEnglishName() = assertAllNames { it.first }

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp")
    fun everyHolidayHasItsPortugueseName() = assertAllNames { it.second }

    @Test
    fun unmarkedHolidayCellAnnouncesTheHolidayInsteadOfNothingRecorded() {
        show(christmasState)

        val text = description("day_2026-12-25").orEmpty()
        assertTrue("was '$text'", text.contains("Christmas"))
        assertFalse("was '$text'", text.contains("Nothing recorded"))
    }

    @Test
    fun unmarkedHolidayCellDiffersFromPlainDayOffAndWeekendCells() {
        show(christmasState)

        val styles =
            mapOf(
                "holiday" to description("day_2026-12-25"),
                "plain" to description("day_2026-12-09"),
                "dayOff" to description("day_2026-12-04"),
                "weekend" to description("day_2026-12-12"),
            )
        assertEquals("styles must differ: $styles", styles.size, styles.values.toSet().size)
    }

    @Test
    fun holidayWithAVisitAnnouncesBothTheHolidayAndTheVisit() {
        val detected = state(marks = mapOf(christmas to DayMark.ATTENDED_AUTOMATIC), holidays = christmasState.holidays)
        show(detected)

        val text = description("day_2026-12-25").orEmpty()
        assertTrue("was '$text'", text.contains("Christmas") && text.contains("Detected automatically"))
    }

    @Test
    fun holidayWithAManualVisitAnnouncesBothTheHolidayAndTheVisit() {
        show(state(marks = mapOf(christmas to DayMark.ATTENDED_MANUAL), holidays = christmasState.holidays))

        val text = description("day_2026-12-25").orEmpty()
        assertTrue("was '$text'", text.contains("Christmas") && text.contains("Added by hand"))
    }

    @Test
    fun holidayWithAManualMarkStillAnnouncesTheHolidayAndTheMark() {
        show(state(marks = mapOf(christmas to DayMark.VACATION), holidays = christmasState.holidays))

        val text = description("day_2026-12-25").orEmpty()
        assertTrue("was '$text'", text.contains("Christmas") && text.contains("Vacation"))
    }

    @Test
    fun holidayWithAVisitStillDiffersFromTheSameVisitOnAnOrdinaryDay() {
        show(
            state(
                marks = mapOf(christmas to DayMark.ATTENDED_AUTOMATIC, d(1) to DayMark.ATTENDED_AUTOMATIC),
                holidays = christmasState.holidays,
            ),
        )

        assertTrue(description("day_2026-12-25") != description("day_2026-12-01"))
    }

    @Test
    fun holidayOnAWeekendIsAnnounced() {
        val sunday = LocalDate.of(2026, 11, 15)
        show(state(month = YearMonth.of(2026, 11), marks = emptyMap(), holidays = mapOf(sunday to NationalHoliday.REPUBLIC_DAY)))

        val text = description("day_2026-11-15").orEmpty()
        assertTrue("was '$text'", text.contains("Republic Day"))
        assertTrue(text != description("day_2026-11-14"))
    }

    @Test
    fun withoutHolidaysNothingAboutHolidaysAppears() {
        show(state(marks = emptyMap()))

        composeRule.onNodeWithTag("holidays_card", useUnmergedTree = true).assertDoesNotExist()
        val text = description("day_2026-12-25").orEmpty()
        assertTrue("was '$text'", text.contains("Nothing recorded") && !text.contains("Christmas"))
    }

    @Test
    fun daySheetOfAHolidayShowsItsNameAndKeepsEveryEditOption() {
        showSheet(DaySheetState(d(25), mark = null, canMarkVisit = true, canClear = false, holiday = NationalHoliday.CHRISTMAS))

        composeRule.onNodeWithTag("day_sheet_holiday", useUnmergedTree = true).assertTextContains("Christmas", substring = true)
        listOf("visit", "not_attended", "vacation", "absence").forEach {
            composeRule.onNodeWithTag("sheet_option_$it").assertIsDisplayed()
        }
    }

    @Test
    fun daySheetOfABareHolidayOffersNoClear() {
        showSheet(DaySheetState(d(25), mark = null, canMarkVisit = true, canClear = false, holiday = NationalHoliday.CHRISTMAS))

        composeRule.onNodeWithTag("sheet_option_clear").assertDoesNotExist()
    }

    @Test
    fun daySheetOfAHolidayWithAManualMarkOffersClear() {
        showSheet(DaySheetState(d(25), mark = DayMark.ATTENDED_MANUAL, canMarkVisit = true, canClear = true, holiday = NationalHoliday.CHRISTMAS))

        composeRule.onNodeWithTag("sheet_option_clear").assertIsDisplayed()
        composeRule.onNodeWithTag("day_sheet_holiday", useUnmergedTree = true).assertTextContains("Christmas", substring = true)
    }

    @Test
    fun daySheetWithoutAHolidayShowsNoHolidayName() {
        showSheet(DaySheetState(d(9), mark = null, canMarkVisit = true, canClear = false))

        composeRule.onNodeWithTag("day_sheet_holiday", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun absenceOptionReadsDayOffOrLocalHolidayInEnglish() {
        showSheet(DaySheetState(d(9), mark = null, canMarkVisit = true, canClear = false))

        composeRule.onNodeWithTag("sheet_option_absence").assertTextContains("Day off / local holiday")
    }

    @Test
    @Config(qualifiers = "pt-rBR-w411dp-h891dp")
    fun absenceOptionReadsFolgaOuFeriadoLocalInPortuguese() {
        showSheet(DaySheetState(d(9), mark = null, canMarkVisit = true, canClear = false))

        composeRule.onNodeWithTag("sheet_option_absence").assertTextContains("Folga / feriado local")
    }

    @Test
    fun unmarkedHolidayDrawsItsDot() {
        show(christmasState)

        composeRule.onNodeWithTag("holiday_dot_2026-12-25", useUnmergedTree = true).assertExists()
    }

    @Test
    fun holidayWithAVisitDrawsItsDot() {
        show(state(marks = mapOf(christmas to DayMark.ATTENDED_AUTOMATIC), holidays = christmasState.holidays))

        composeRule.onNodeWithTag("holiday_dot_2026-12-25", useUnmergedTree = true).assertExists()
    }

    @Test
    fun ordinaryDayDrawsNoHolidayDot() {
        show(christmasState)

        composeRule.onNodeWithTag("holiday_dot_2026-12-09", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun withoutHolidaysNoDotIsDrawn() {
        show(state(marks = emptyMap()))

        composeRule.onNodeWithTag("holiday_dot_2026-12-25", useUnmergedTree = true).assertDoesNotExist()
    }
}
