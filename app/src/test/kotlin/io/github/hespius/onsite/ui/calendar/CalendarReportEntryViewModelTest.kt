package io.github.hespius.onsite.ui.calendar

import app.cash.turbine.Event
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.input.ObservePlan
import io.github.hespius.onsite.ui.fake.FakeEditDay
import io.github.hespius.onsite.ui.fake.FakeManageHolidays
import io.github.hespius.onsite.ui.fake.FakeObserveDays
import io.github.hespius.onsite.ui.fake.FakeObserveProgress
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * R10 rework, items 2 and 3, of the report entry of the Calendar: a plan that emits a value and then fails turns the entry Unknown
 * (from PRO and from STANDARD) while the days keep working; and when the state flow restarts after the WhileSubscribed timeout the
 * entry keeps its last shown value instead of blinking to Unknown before the plan arrives (the pattern of SettingsViewModel).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalendarReportEntryViewModelTest {
    private val december = YearMonth.of(2026, 12)
    private val clock = Clock.fixed(Instant.parse("2026-12-16T08:00:00Z"), ZoneOffset.UTC)
    private val days = FakeObserveDays()
    private val progress = FakeObserveProgress()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        days.days.value =
            mapOf(
                december to
                    listOf(
                        DayRecord(LocalDate.of(2026, 12, 1), DayMark.ATTENDED_AUTOMATIC),
                        DayRecord(LocalDate.of(2026, 12, 8), DayMark.ATTENDED_AUTOMATIC),
                    ),
                YearMonth.of(2026, 11) to listOf(DayRecord(LocalDate.of(2026, 11, 30), DayMark.ATTENDED_AUTOMATIC)),
            )
        progress.snapshot.value =
            ProgressSnapshot(
                today = LocalDate.of(2026, 12, 16),
                current = PeriodProgress(Period.Month(december), attendedDays = 2, baseTarget = 8, target = 8, vacationWorkdays = 0),
                attendedThisMonth = 2,
            )
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(planPort: ObservePlan) =
        CalendarViewModel(
            observeDays = days,
            observeProgress = progress,
            editDay = FakeEditDay(),
            manageHolidays = FakeManageHolidays(),
            clock = clock,
            observePlan = planPort,
        )

    private suspend fun ReceiveTurbine<CalendarUiState>.awaitState(predicate: (CalendarUiState) -> Boolean): CalendarUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }

    /**
     * A plan port the test drives by hand. The first collection starts with [first] (nothing when null); [emit] reaches the
     * collectors that are running now; [fail] makes every running collection throw. [collections] counts the collections started.
     */
    private class ScriptedPlan(
        private val first: Plan?,
    ) : ObservePlan {
        var collections = 0
            private set
        private val live = MutableSharedFlow<Plan>()
        private val failure = CompletableDeferred<Throwable>()

        suspend fun emit(plan: Plan) = live.emit(plan)

        fun fail(error: Throwable) {
            failure.complete(error)
        }

        override fun current(): Flow<Plan> =
            flow {
                collections++
                if (collections == 1 && first != null) emit(first)
                emitAll(merge(live, flow<Plan> { throw failure.await() }))
            }
    }

    private fun aPlanThatFailsAfterAValue(
        plan: Plan,
        shown: ReportEntry,
    ) = runTest {
        val scripted = ScriptedPlan(plan)
        val vm = viewModel(planPort = scripted)
        vm.state.test {
            awaitState { it.report == shown && it.marks.isNotEmpty() }

            scripted.fail(IOException("plan store lost"))
            testScheduler.runCurrent()

            val entry = vm.state.value
            assertEquals("the entry after the failure, from $plan", ReportEntry.Unknown, entry.report)
            assertFalse(entry.canOpenReport)
            assertEquals(2, entry.counts.detected)
            assertEquals(8, entry.target)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun aPlanThatFailsAfterAProValueTurnsTheEntryUnknown() = aPlanThatFailsAfterAValue(Plan.PRO, ReportEntry.Included)

    @Test
    fun aPlanThatFailsAfterAStandardValueTurnsTheEntryUnknown() = aPlanThatFailsAfterAValue(Plan.STANDARD, ReportEntry.Locked)

    @Test
    fun theDaysStillWorkAfterThePlanFailedFollowingAValue() =
        runTest {
            val scripted = ScriptedPlan(Plan.PRO)
            val vm = viewModel(planPort = scripted)
            vm.state.test {
                awaitState { it.report == ReportEntry.Included }
                scripted.fail(IOException("plan store lost"))
                testScheduler.runCurrent()

                vm.previousMonth()

                val state = awaitState { it.month == YearMonth.of(2026, 11) && it.marks.isNotEmpty() }
                assertEquals(1, state.visits)
                assertEquals(ReportEntry.Unknown, state.report)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun restartKeepsTheLastEntry(
        plan: Plan,
        shown: ReportEntry,
        later: Plan,
        laterShown: ReportEntry,
    ) = runTest {
        val scripted = ScriptedPlan(plan)
        val vm = viewModel(planPort = scripted)
        vm.state.test {
            awaitState { it.report == shown }
            cancelAndIgnoreRemainingEvents()
        }
        // Past the WhileSubscribed timeout the upstream has stopped, but the last state stays.
        testScheduler.advanceTimeBy(STOP_PAST_TIMEOUT_MS)
        testScheduler.runCurrent()

        vm.state.test {
            val shownByTheRestart = listOf(awaitItem()) + cancelAndConsumeRemainingEvents().filterIsInstance<Event.Item<CalendarUiState>>().map { it.value }
            assertEquals("the flow did not restart", 2, scripted.collections)
            assertEquals(
                "the entry blinked to Unknown while the plan had not arrived, from $plan",
                listOf(shown),
                shownByTheRestart.map { it.report }.distinct(),
            )
        }

        vm.state.test {
            awaitItem()
            scripted.emit(later)
            assertEquals(laterShown, awaitState { it.report == laterShown }.report)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun afterTheStateFlowRestartsTheProEntryDoesNotBlinkToUnknownBeforeThePlanArrives() =
        restartKeepsTheLastEntry(Plan.PRO, ReportEntry.Included, Plan.STANDARD, ReportEntry.Locked)

    @Test
    fun afterTheStateFlowRestartsTheLockedEntryDoesNotBlinkToUnknownBeforeThePlanArrives() =
        restartKeepsTheLastEntry(Plan.STANDARD, ReportEntry.Locked, Plan.PRO, ReportEntry.Included)

    private companion object {
        const val STOP_PAST_TIMEOUT_MS = 6_000L
    }
}
