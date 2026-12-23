package io.github.hespius.onsite.ui.calendar

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import io.github.hespius.onsite.domain.port.input.ObservePlan
import io.github.hespius.onsite.ui.fake.FakeEditDay
import io.github.hespius.onsite.ui.fake.FakeManageHolidays
import io.github.hespius.onsite.ui.fake.FakeObserveDays
import io.github.hespius.onsite.ui.fake.FakeObservePlan
import io.github.hespius.onsite.ui.fake.FakeObserveProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * Target API (implementer creates, in package io.github.hespius.onsite.ui.calendar):
 *
 *  class CalendarViewModel(observeDays: ObserveDays, observeProgress: ObserveProgress, editDay: EditDay, clock: Clock) : ViewModel()
 *    val state: StateFlow<CalendarUiState>
 *    fun previousMonth(); fun nextMonth(); fun selectDay(date: LocalDate); fun dismissSheet()
 *    fun choose(choice: EditDay.Choice)        // applies to the selected day, then closes the sheet
 *    fun openVacationDialog(); fun dismissVacationDialog()
 *    fun markVacation(from: LocalDate, to: LocalDate)   // EditDay.markRange(.., VACATION), closes the dialog
 *
 *  data class CalendarUiState(
 *    val month: YearMonth, val today: LocalDate, val marks: Map<LocalDate, DayMark>,
 *    val visits: Int,            // attended days (auto + manual) of the shown month
 *    val target: Int?,           // target of the current monthly rule; null without goal or when the shown month is not the current one
 *    val counts: MarkCounts,     // MarkCounts(detected, manual, dayOff, vacation): days per mark in the shown month
 *    val sheet: DaySheetState?, val vacationDialogOpen: Boolean)
 *  data class DaySheetState(val date: LocalDate, val mark: DayMark?, val canMarkVisit: Boolean, val canClear: Boolean)
 *
 * Holidays (T4): the constructor gains `manageHolidays: ManageHolidays` (named argument used below), and
 *  CalendarUiState.holidays: Map<LocalDate, NationalHoliday> = emptyMap()   // holidays of the shown month; empty while the setting is off
 *  DaySheetState.holiday: NationalHoliday? = null   // trailing property with a default
 *  Holidays never enter `marks` or `counts.dayOff`; the state must not wait for the holiday flow.
 *
 * CalendarUiState must have defaults for every property except none (a default `CalendarUiState()` is the initial value).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModelTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val december = YearMonth.of(2026, 12)
    private val clock = Clock.fixed(Instant.parse("2026-12-16T08:00:00Z"), ZoneOffset.UTC)
    private val days = FakeObserveDays()
    private val progress = FakeObserveProgress()
    private val editDay = FakeEditDay()
    private val holidays = FakeManageHolidays()
    private val plans = FakeObservePlan()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        days.days.value =
            mapOf(
                december to
                    listOf(
                        DayRecord(LocalDate.of(2026, 12, 1), DayMark.ATTENDED_AUTOMATIC),
                        DayRecord(LocalDate.of(2026, 12, 2), DayMark.ATTENDED_MANUAL),
                        DayRecord(LocalDate.of(2026, 12, 3), DayMark.VACATION),
                        DayRecord(LocalDate.of(2026, 12, 4), DayMark.ABSENCE),
                        DayRecord(LocalDate.of(2026, 12, 7), DayMark.NOT_ATTENDED_MANUAL),
                        DayRecord(LocalDate.of(2026, 12, 8), DayMark.ATTENDED_AUTOMATIC),
                    ),
                YearMonth.of(2026, 11) to listOf(DayRecord(LocalDate.of(2026, 11, 30), DayMark.ATTENDED_AUTOMATIC)),
            )
        progress.snapshot.value =
            ProgressSnapshot(
                today = today,
                current = PeriodProgress(Period.Month(december), attendedDays = 3, baseTarget = 8, target = 8, vacationWorkdays = 0),
                attendedThisMonth = 3,
            )
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val christmas = LocalDate.of(2026, 12, 25)

    private fun viewModel(
        manageHolidays: ManageHolidays = holidays,
        planPort: ObservePlan = plans,
    ) = CalendarViewModel(
        observeDays = days,
        observeProgress = progress,
        editDay = editDay,
        manageHolidays = manageHolidays,
        clock = clock,
        observePlan = planPort,
    )

    private fun withChristmas() = holidays.setHolidays(december, listOf(Holiday(christmas, NationalHoliday.CHRISTMAS)))

    private suspend fun ReceiveTurbine<CalendarUiState>.awaitState(predicate: (CalendarUiState) -> Boolean): CalendarUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }

    @Test
    fun startsOnTheMonthOfTodayFromTheInjectedClock() =
        runTest {
            viewModel().state.test {
                val state = awaitState { it.marks.isNotEmpty() }
                assertEquals(december, state.month)
                assertEquals(today, state.today)
            }
        }

    @Test
    fun headerCountsVisitsAgainstTheMonthlyTarget() =
        runTest {
            viewModel().state.test {
                val state = awaitState { it.marks.isNotEmpty() && it.target != null }
                assertEquals(3, state.visits)
                assertEquals(8, state.target)
            }
        }

    @Test
    fun headerHasNoTargetWhenThereIsNoGoal() =
        runTest {
            progress.snapshot.value =
                ProgressSnapshot(
                    today = today,
                    current = PeriodProgress(Period.Month(december), attendedDays = 3, baseTarget = null, target = null, vacationWorkdays = 0),
                    attendedThisMonth = 3,
                )
            viewModel().state.test {
                val state = awaitState { it.marks.isNotEmpty() }
                assertNull(state.target)
                assertEquals(3, state.visits)
            }
        }

    @Test
    fun marksCardCountsDetectedManualDayOffAndVacationDays() =
        runTest {
            viewModel().state.test {
                val counts = awaitState { it.marks.isNotEmpty() }.counts
                assertEquals(2, counts.detected)
                assertEquals(1, counts.manual)
                assertEquals(1, counts.dayOff)
                assertEquals(1, counts.vacation)
            }
        }

    @Test
    fun movingToThePreviousMonthShowsItsMarksAndVisits() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.previousMonth()
                val state = awaitState { it.month == YearMonth.of(2026, 11) && it.marks.isNotEmpty() }
                assertEquals(setOf(LocalDate.of(2026, 11, 30)), state.marks.keys)
                assertEquals(1, state.visits)
            }
        }

    @Test
    fun movingForwardAfterBackReturnsToTheCurrentMonth() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.previousMonth()
                awaitState { it.month == YearMonth.of(2026, 11) }
                vm.nextMonth()
                assertEquals(december, awaitState { it.month == december && it.marks.size == 6 }.month)
            }
        }

    @Test
    fun selectingAPastDayOpensTheSheetWithItsMark() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.selectDay(LocalDate.of(2026, 12, 2))
                val sheet = awaitState { it.sheet != null }.sheet!!
                assertEquals(LocalDate.of(2026, 12, 2), sheet.date)
                assertEquals(DayMark.ATTENDED_MANUAL, sheet.mark)
                assertTrue(sheet.canMarkVisit)
            }
        }

    @Test
    fun todayCanBeMarkedAsVisit() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.selectDay(today)
                assertTrue(awaitState { it.sheet != null }.sheet!!.canMarkVisit)
            }
        }

    @Test
    fun futureDaySheetOffersNoVisitAction() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.selectDay(LocalDate.of(2026, 12, 17))
                assertFalse(awaitState { it.sheet != null }.sheet!!.canMarkVisit)
            }
        }

    @Test
    fun clearIsOfferedOnlyWhenTheDayHasAManualMark() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                val expected =
                    mapOf(
                        LocalDate.of(2026, 12, 2) to true, // ATTENDED_MANUAL
                        LocalDate.of(2026, 12, 3) to true, // VACATION
                        LocalDate.of(2026, 12, 4) to true, // ABSENCE
                        LocalDate.of(2026, 12, 7) to true, // NOT_ATTENDED_MANUAL
                        LocalDate.of(2026, 12, 1) to false, // ATTENDED_AUTOMATIC: detection, nothing to clear
                        LocalDate.of(2026, 12, 9) to false, // no mark
                    )
                expected.forEach { (date, canClear) ->
                    vm.selectDay(date)
                    val sheet = awaitState { it.sheet?.date == date }.sheet!!
                    assertEquals("clear on $date", canClear, sheet.canClear)
                    vm.dismissSheet()
                    awaitState { it.sheet == null }
                }
            }
        }

    @Test
    fun dismissingTheSheetClosesItWithoutEditing() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.selectDay(LocalDate.of(2026, 12, 2))
                awaitState { it.sheet != null }
                vm.dismissSheet()
                assertNull(awaitState { it.sheet == null }.sheet)
                assertTrue(editDay.marks.isEmpty())
            }
        }

    @Test
    fun choosingAnOptionEditsTheSelectedDayAndClosesTheSheet() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.selectDay(LocalDate.of(2026, 12, 9))
                awaitState { it.sheet != null }
                vm.choose(Choice.ATTENDED)
                awaitState { it.sheet == null }
                assertEquals(listOf(LocalDate.of(2026, 12, 9) to Choice.ATTENDED), editDay.marks)
            }
        }

    @Test
    fun clearingADayEditsItWithTheClearChoice() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.selectDay(LocalDate.of(2026, 12, 3))
                awaitState { it.sheet != null }
                vm.choose(Choice.CLEAR)
                awaitState { it.sheet == null }
                assertEquals(listOf(LocalDate.of(2026, 12, 3) to Choice.CLEAR), editDay.marks)
            }
        }

    @Test
    fun markingVacationRangeEditsEveryDayOfTheRangeAndClosesTheDialog() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.openVacationDialog()
                assertTrue(awaitState { it.vacationDialogOpen }.vacationDialogOpen)
                vm.markVacation(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 23))
                assertFalse(awaitState { !it.vacationDialogOpen }.vacationDialogOpen)
                assertEquals(
                    listOf(Triple(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 12, 23), Choice.VACATION)),
                    editDay.rangeMarks,
                )
            }
        }

    @Test
    fun dismissingTheVacationDialogEditsNothing() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.openVacationDialog()
                awaitState { it.vacationDialogOpen }
                vm.dismissVacationDialog()
                awaitState { !it.vacationDialogOpen }
                assertTrue(editDay.rangeMarks.isEmpty())
            }
        }

    @Test
    fun shownMonthExposesItsHolidaysByDate() =
        runTest {
            withChristmas()
            viewModel().state.test {
                val state = awaitState { it.marks.isNotEmpty() && it.holidays.isNotEmpty() }
                assertEquals(mapOf(christmas to NationalHoliday.CHRISTMAS), state.holidays)
            }
        }

    @Test
    fun holidaysAreNotMarksAndDoNotCountAsDaysOff() =
        runTest {
            withChristmas()
            viewModel().state.test {
                val state = awaitState { it.marks.isNotEmpty() && it.holidays.isNotEmpty() }
                assertFalse(christmas in state.marks)
                assertEquals(1, state.counts.dayOff)
                assertEquals(3, state.visits)
            }
        }

    @Test
    fun holidayOnTopOfAnAbsenceMarkIsCountedOnceAsDayOff() =
        runTest {
            days.days.value = days.days.value + (december to listOf(DayRecord(christmas, DayMark.ABSENCE)))
            withChristmas()
            viewModel().state.test {
                val state = awaitState { it.marks.isNotEmpty() && it.holidays.isNotEmpty() }
                assertEquals(1, state.counts.dayOff)
            }
        }

    @Test
    fun withTheSettingOffNoHolidayIsExposedNorOnTheSheet() =
        runTest {
            withChristmas()
            holidays.enabled.value = false
            val vm = viewModel()
            vm.state.test {
                assertTrue(awaitState { it.marks.isNotEmpty() }.holidays.isEmpty())
                vm.selectDay(christmas)
                assertNull(awaitState { it.sheet != null }.sheet!!.holiday)
            }
        }

    @Test
    fun turningTheSettingOnLaterShowsTheHolidays() =
        runTest {
            withChristmas()
            holidays.enabled.value = false
            viewModel().state.test {
                awaitState { it.marks.isNotEmpty() && it.holidays.isEmpty() }
                holidays.enabled.value = true
                assertEquals(setOf(christmas), awaitState { it.holidays.isNotEmpty() }.holidays.keys)
            }
        }

    @Test
    fun daysAreShownEvenIfTheHolidayFlowNeverEmits() =
        runTest {
            val silent =
                object : ManageHolidays {
                    override fun enabled(): Flow<Boolean> = flowOf(true)

                    override fun month(month: YearMonth): Flow<List<Holiday>> = flow { awaitCancellation() }

                    override suspend fun setEnabled(enabled: Boolean) = Unit
                }
            viewModel(silent).state.test {
                val state = awaitState { it.marks.isNotEmpty() }
                assertEquals(6, state.marks.size)
                assertTrue(state.holidays.isEmpty())
            }
        }

    @Test
    fun movingToAnotherMonthShowsThatMonthsHolidays() =
        runTest {
            withChristmas()
            val november = YearMonth.of(2026, 11)
            holidays.setHolidays(
                november,
                listOf(
                    Holiday(LocalDate.of(2026, 11, 15), NationalHoliday.REPUBLIC_DAY),
                    Holiday(LocalDate.of(2026, 11, 20), NationalHoliday.BLACK_AWARENESS_DAY),
                ),
            )
            val vm = viewModel()
            vm.state.test {
                awaitState { it.holidays.keys == setOf(christmas) }
                vm.previousMonth()
                val state = awaitState { it.month == november && it.holidays.isNotEmpty() }
                assertEquals(
                    mapOf(
                        LocalDate.of(2026, 11, 15) to NationalHoliday.REPUBLIC_DAY,
                        LocalDate.of(2026, 11, 20) to NationalHoliday.BLACK_AWARENESS_DAY,
                    ),
                    state.holidays,
                )
            }
        }

    @Test
    fun monthWithoutHolidaysHasNoneInTheState() =
        runTest {
            withChristmas()
            val vm = viewModel()
            vm.state.test {
                awaitState { it.holidays.isNotEmpty() }
                vm.previousMonth()
                assertTrue(awaitState { it.month == YearMonth.of(2026, 11) }.holidays.isEmpty())
            }
        }

    @Test
    fun sheetOfAHolidayCarriesItAndOffersNoClearWithoutAManualMark() =
        runTest {
            withChristmas()
            val vm = viewModel()
            vm.state.test {
                awaitState { it.holidays.isNotEmpty() }
                vm.selectDay(christmas)
                val sheet = awaitState { it.sheet != null }.sheet!!
                assertEquals(NationalHoliday.CHRISTMAS, sheet.holiday)
                assertNull(sheet.mark)
                // Christmas is still in the future on the test clock (2026-12-16).
                assertFalse(sheet.canMarkVisit)
                assertFalse(sheet.canClear)
            }
        }

    @Test
    fun sheetOfAPastHolidayOffersAVisitAndNoClear() =
        runTest {
            val november = YearMonth.of(2026, 11)
            val blackAwarenessDay = LocalDate.of(2026, 11, 20)
            holidays.setHolidays(november, listOf(Holiday(blackAwarenessDay, NationalHoliday.BLACK_AWARENESS_DAY)))
            val vm = viewModel()
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }
                vm.previousMonth()
                awaitState { it.month == november && it.holidays.isNotEmpty() }
                vm.selectDay(blackAwarenessDay)
                val sheet = awaitState { it.sheet != null }.sheet!!
                assertEquals(NationalHoliday.BLACK_AWARENESS_DAY, sheet.holiday)
                assertNull(sheet.mark)
                assertTrue(sheet.canMarkVisit)
                assertFalse(sheet.canClear)
            }
        }

    @Test
    fun sheetOfAHolidayWithAManualMarkOffersClear() =
        runTest {
            days.days.value = days.days.value + (december to listOf(DayRecord(christmas, DayMark.ATTENDED_MANUAL)))
            withChristmas()
            val vm = viewModel()
            vm.state.test {
                awaitState { it.holidays.isNotEmpty() && it.marks.isNotEmpty() }
                vm.selectDay(christmas)
                val sheet = awaitState { it.sheet != null }.sheet!!
                assertEquals(NationalHoliday.CHRISTMAS, sheet.holiday)
                assertEquals(DayMark.ATTENDED_MANUAL, sheet.mark)
                assertTrue(sheet.canClear)
            }
        }

    @Test
    fun sheetOfAnOrdinaryDayHasNoHoliday() =
        runTest {
            withChristmas()
            val vm = viewModel()
            vm.state.test {
                awaitState { it.holidays.isNotEmpty() }
                vm.selectDay(LocalDate.of(2026, 12, 9))
                assertNull(awaitState { it.sheet != null }.sheet!!.holiday)
            }
        }

    @Test
    fun initialStateIsUsableBeforeAnyDataArrives() {
        val state = viewModel().state.value
        assertNotNull(state.month)
        assertNull(state.sheet)
    }

    // ---- Monthly report entry (R10): CalendarUiState.report: ReportEntry = Unknown; canOpenReport ----

    @Test
    fun theReportEntryIsUnknownByDefault() {
        assertEquals(ReportEntry.Unknown, CalendarUiState().report)
        assertFalse(CalendarUiState().canOpenReport)
    }

    private fun entry(
        report: ReportEntry,
        month: YearMonth,
    ) = CalendarUiState(month = month, today = today, report = report)

    @Test
    fun theReportOpensOnProForTheCurrentAndThePastMonths() {
        assertTrue(entry(ReportEntry.Included, december).canOpenReport)
        assertTrue(entry(ReportEntry.Included, YearMonth.of(2026, 11)).canOpenReport)
        assertTrue(entry(ReportEntry.Included, YearMonth.of(2020, 1)).canOpenReport)
    }

    @Test
    fun theReportDoesNotOpenOnProForAFutureMonth() {
        assertFalse(entry(ReportEntry.Included, YearMonth.of(2027, 1)).canOpenReport)
        assertFalse(entry(ReportEntry.Included, YearMonth.of(2030, 6)).canOpenReport)
    }

    @Test
    fun theLockedEntryAlwaysOpensEvenForAFutureMonth() {
        assertTrue(entry(ReportEntry.Locked, december).canOpenReport)
        assertTrue(entry(ReportEntry.Locked, YearMonth.of(2027, 1)).canOpenReport)
        assertTrue(entry(ReportEntry.Locked, YearMonth.of(2020, 1)).canOpenReport)
    }

    @Test
    fun anUnknownEntryNeverOpens() {
        listOf(YearMonth.of(2020, 1), december, YearMonth.of(2027, 1)).forEach {
            assertFalse("unknown must not open for $it", entry(ReportEntry.Unknown, it).canOpenReport)
        }
    }

    @Test
    fun theProPlanIncludesTheReport() =
        runTest {
            viewModel(planPort = FakeObservePlan(Plan.PRO)).state.test {
                assertEquals(ReportEntry.Included, awaitState { it.report != ReportEntry.Unknown }.report)
            }
        }

    @Test
    fun theStandardPlanLocksTheReport() =
        runTest {
            viewModel(planPort = FakeObservePlan(Plan.STANDARD)).state.test {
                assertEquals(ReportEntry.Locked, awaitState { it.report != ReportEntry.Unknown }.report)
            }
        }

    @Test
    fun theDaysShowBeforeThePlanIsKnownAndTheReportStaysUnknown() =
        runTest {
            viewModel(planPort = FakeObservePlan(initial = null)).state.test {
                val loaded = awaitState { it.marks.isNotEmpty() && it.target != null }

                assertEquals(ReportEntry.Unknown, loaded.report)
                assertFalse(loaded.canOpenReport)
                assertEquals(3, loaded.visits)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun aLaterPlanValueUpdatesAnUnknownEntry() =
        runTest {
            val unknown = FakeObservePlan(initial = null)
            viewModel(planPort = unknown).state.test {
                awaitState { it.marks.isNotEmpty() && it.report == ReportEntry.Unknown }

                unknown.emit(Plan.STANDARD)

                assertEquals(ReportEntry.Locked, awaitState { it.report != ReportEntry.Unknown }.report)
            }
        }

    @Test
    fun aFailingPlanLeavesTheEntryUnknownAndTheDaysStillShow() =
        runTest {
            val failing = FakeObservePlan(Plan.PRO, failure = IOException("plan store unavailable"))
            viewModel(planPort = failing).state.test {
                val loaded = awaitState { it.marks.isNotEmpty() && it.target != null }

                assertEquals(ReportEntry.Unknown, loaded.report)
                assertFalse(loaded.canOpenReport)
                assertEquals(2, loaded.counts.detected)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun aFailingPlanDoesNotStopTheMonthNavigation() =
        runTest {
            val failing = FakeObservePlan(Plan.PRO, failure = IOException("plan store unavailable"))
            val vm = viewModel(planPort = failing)
            vm.state.test {
                awaitState { it.marks.isNotEmpty() }

                vm.previousMonth()

                val state = awaitState { it.month == YearMonth.of(2026, 11) && it.marks.isNotEmpty() }
                assertEquals(1, state.visits)
                assertEquals(ReportEntry.Unknown, state.report)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun theEntrySwitchesWhenThePlanChangesWhileTheScreenIsOpen() =
        runTest {
            val live = FakeObservePlan(Plan.PRO)
            viewModel(planPort = live).state.test {
                awaitState { it.report == ReportEntry.Included }

                live.emit(Plan.STANDARD)
                assertEquals(ReportEntry.Locked, awaitState { it.report == ReportEntry.Locked }.report)

                live.emit(Plan.PRO)
                assertEquals(ReportEntry.Included, awaitState { it.report == ReportEntry.Included }.report)
            }
        }

    @Test
    fun theEntryKeepsItsValueWhileTheMonthChangesAndTheFutureMonthCannotOpenOnPro() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                val now = awaitState { it.marks.isNotEmpty() && it.report == ReportEntry.Included }
                assertTrue(now.canOpenReport)

                vm.nextMonth()

                val future = awaitState { it.month == YearMonth.of(2027, 1) && it.report == ReportEntry.Included }
                assertFalse(future.canOpenReport)
                vm.previousMonth()
                assertTrue(awaitState { it.month == december && it.report == ReportEntry.Included }.canOpenReport)
            }
        }

    @Test
    fun onTheStandardPlanTheEntryStillOpensForAFutureMonth() =
        runTest {
            val vm = viewModel(planPort = FakeObservePlan(Plan.STANDARD))
            vm.state.test {
                awaitState { it.report == ReportEntry.Locked }

                vm.nextMonth()

                assertTrue(awaitState { it.month == YearMonth.of(2027, 1) && it.report == ReportEntry.Locked }.canOpenReport)
            }
        }
}
