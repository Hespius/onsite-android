package io.github.hespius.onsite.ui.home

import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.ui.fake.FakeCheckDetection
import io.github.hespius.onsite.ui.fake.FakeConfigureOffice
import io.github.hespius.onsite.ui.fake.FakeManageGoalRules
import io.github.hespius.onsite.ui.fake.FakeObserveProgress
import io.github.hespius.onsite.ui.fake.SilentCheckDetection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Target API (implementer creates):
 *  - `class HomeViewModel(observeProgress: ObserveProgress, configureOffice: ConfigureOffice,
 *    checkDetection: CheckDetection, manageGoalRules: ManageGoalRules, clock: Clock) : ViewModel()`, in
 *    package io.github.hespius.onsite.ui.home, with `val state: StateFlow<HomeUiState>` and `fun onResume()`
 *    (launches CheckDetection.check()).
 *  - `data class HomeUiState(snapshot: ProgressSnapshot? = null, officeSet: Boolean = true,
 *    canDetect: Boolean = true, hasGoal: Boolean = true)`.
 *    snapshot is passed through untouched (lastVisit, remainingWorkdays, lastWeek, previousPeriods included);
 *    officeSet = ConfigureOffice.observe() != null; canDetect = CheckDetection.observe().canDetect;
 *    hasGoal = a rule of ManageGoalRules is in force on LocalDate.now(clock) (a rule starting later is not).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-16T11:00:00Z"), ZoneId.of("UTC"))
    private val december = Period.Month(YearMonth.of(2026, 12))
    private lateinit var progress: FakeObserveProgress
    private lateinit var office: FakeConfigureOffice
    private lateinit var detection: FakeCheckDetection
    private lateinit var rules: FakeManageGoalRules

    private val snapshot =
        ProgressSnapshot(
            today = LocalDate.of(2026, 12, 16),
            current = PeriodProgress(december, attendedDays = 5, baseTarget = 8, target = 8, vacationWorkdays = 0),
            attendedThisMonth = 5,
            lastVisit = LocalDate.of(2026, 12, 15),
            remainingWorkdays = 11,
            lastWeek = listOf(DayVisit(LocalDate.of(2026, 12, 7), true)),
            previousPeriods =
                listOf(PeriodProgress(Period.Month(YearMonth.of(2026, 11)), 9, 8, 8, 0)),
        )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        progress = FakeObserveProgress()
        office = FakeConfigureOffice()
        detection = FakeCheckDetection()
        rules = FakeManageGoalRules()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = HomeViewModel(progress, office, detection, rules, clock)

    @Test
    fun startsWithoutSnapshotUntilProgressIsPublished() =
        runTest {
            viewModel().state.test {
                assertNull(expectMostRecentItem().snapshot)
            }
        }

    @Test
    fun passesTheSnapshotThroughWithItsHomeFields() =
        runTest {
            progress.snapshot.value = snapshot
            viewModel().state.test {
                val state = expectMostRecentItem()
                assertEquals(snapshot, state.snapshot)
                assertEquals(11, state.snapshot?.remainingWorkdays)
                assertEquals(LocalDate.of(2026, 12, 15), state.snapshot?.lastVisit)
                assertEquals(1, state.snapshot?.lastWeek?.size)
                assertEquals(1, state.snapshot?.previousPeriods?.size)
            }
        }

    @Test
    fun officeSetFollowsTheConfiguredOffice() =
        runTest {
            progress.snapshot.value = snapshot
            viewModel().state.test {
                assertFalse(expectMostRecentItem().officeSet)
                office.office.value = OfficeLocation(-23.5, -46.6, 150)
                assertTrue(expectMostRecentItem().officeSet)
            }
        }

    @Test
    fun canDetectFollowsDetectionHealth() =
        runTest {
            progress.snapshot.value = snapshot
            viewModel().state.test {
                assertTrue(expectMostRecentItem().canDetect)
                detection.health.value = DetectionHealth(false, true, true, true, true)
                assertFalse(expectMostRecentItem().canDetect)
            }
        }

    @Test
    fun missingNotificationsDoNotStopDetection() =
        runTest {
            progress.snapshot.value = snapshot
            detection.health.value = DetectionHealth(true, true, false, false, false)
            viewModel().state.test {
                assertTrue(expectMostRecentItem().canDetect)
            }
        }

    @Test
    fun hasGoalIsFalseWithoutRules() =
        runTest {
            progress.snapshot.value = snapshot
            viewModel().state.test {
                assertFalse(expectMostRecentItem().hasGoal)
            }
        }

    @Test
    fun hasGoalIsTrueWhenARuleIsInForceToday() =
        runTest {
            progress.snapshot.value = snapshot
            rules.rules.value = listOf(GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY))
            viewModel().state.test {
                assertTrue(expectMostRecentItem().hasGoal)
            }
        }

    @Test
    fun aRuleStartingInTheFutureIsNotAGoalYet() =
        runTest {
            progress.snapshot.value = snapshot
            rules.rules.value = listOf(GoalRule(1, LocalDate.of(2027, 1, 1), 8, Cadence.MONTHLY))
            viewModel().state.test {
                assertFalse(expectMostRecentItem().hasGoal)
            }
        }

    @Test
    fun onResumeChecksDetectionAgain() =
        runTest {
            val viewModel = viewModel()
            assertEquals(0, detection.checkCalls)

            viewModel.onResume()
            viewModel.onResume()

            assertEquals(2, detection.checkCalls)
        }

    @Test
    fun stateCarriesTheSnapshotBeforeDetectionHasEverEmitted() =
        runTest {
            progress.snapshot.value = snapshot
            office.office.value = OfficeLocation(-23.5, -46.6, 150)
            rules.rules.value = listOf(GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY))
            val silent = SilentCheckDetection()
            HomeViewModel(progress, office, silent, rules, clock).state.test {
                val state = expectMostRecentItem()
                assertEquals(snapshot, state.snapshot)
                assertTrue(state.officeSet)
                assertTrue(state.hasGoal)
                assertTrue(state.canDetect)
                assertEquals(0, silent.checkCalls)
            }
        }

    @Test
    fun canDetectTurnsFalseWhenTheFirstCheckReportsItStopped() =
        runTest {
            progress.snapshot.value = snapshot
            val silent = SilentCheckDetection(DetectionHealth(false, false, true, true, true))
            val viewModel = HomeViewModel(progress, office, silent, rules, clock)
            viewModel.state.test {
                assertTrue(expectMostRecentItem().canDetect)
                viewModel.onResume()
                assertFalse(expectMostRecentItem().canDetect)
            }
        }
}
