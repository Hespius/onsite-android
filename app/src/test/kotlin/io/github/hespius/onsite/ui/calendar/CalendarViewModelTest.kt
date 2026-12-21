package io.github.hespius.onsite.ui.calendar

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.input.EditDay.Choice
import io.github.hespius.onsite.ui.fake.FakeEditDay
import io.github.hespius.onsite.ui.fake.FakeObserveDays
import io.github.hespius.onsite.ui.fake.FakeObserveProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private fun viewModel() = CalendarViewModel(days, progress, editDay, clock)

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
    fun initialStateIsUsableBeforeAnyDataArrives() {
        val state = viewModel().state.value
        assertNotNull(state.month)
        assertNull(state.sheet)
    }
}
