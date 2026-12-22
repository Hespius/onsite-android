package io.github.hespius.onsite.ui.settings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import io.github.hespius.onsite.domain.port.input.ObservePlan
import io.github.hespius.onsite.ui.fake.FakeCheckDetection
import io.github.hespius.onsite.ui.fake.FakeConfigureOffice
import io.github.hespius.onsite.ui.fake.FakeManageGoalRules
import io.github.hespius.onsite.ui.fake.FakeManageHolidays
import io.github.hespius.onsite.ui.fake.FakeManagePreferences
import io.github.hespius.onsite.ui.fake.FakeObservePlan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings:
 *  - `data class SettingsUiState(office: OfficeLocation? = null, goal: GoalRule? = null,
 *    preferences: NotificationPreferences = NotificationPreferences(), health: DetectionHealth? = null)`;
 *    `goal` is the rule in force today (GoalSchedule.ruleFor(LocalDate.now(clock))), health is null until loaded.
 *  - `class SettingsViewModel(configureOffice: ConfigureOffice, manageGoalRules: ManageGoalRules,
 *    managePreferences: ManagePreferences, checkDetection: CheckDetection, clock: Clock) : ViewModel()`
 *    with `val state: StateFlow<SettingsUiState>` and `fun check()` (launches CheckDetection.check()).
 *  - T5: constructor gains `manageHolidays: ManageHolidays` (after managePreferences, before checkDetection).
 *    `SettingsUiState.holidaysEnabled: Boolean = true` (stored value; true until the flow emits).
 *    `fun setHolidaysEnabled(enabled: Boolean): Job` launches ManageHolidays.setEnabled in viewModelScope and
 *    swallows a failure like AppearanceViewModel.save does: state keeps the stored value, no crash;
 *    CancellationException is rethrown.
 *  - The VM never calls ConfigureOffice.restoreMonitoring(): CheckDetectionService (domain) already
 *    re-registers the geofence when canDetect becomes true, so the UI must not do it twice.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2026-12-16T11:00:00Z"), ZoneId.of("UTC"))
    private val office = OfficeLocation(-23.5, -46.6, 150)
    private val first = GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY)
    private val second = GoalRule(2, LocalDate.of(2026, 6, 1), 3, Cadence.WEEKLY)
    private val future = GoalRule(3, LocalDate.of(2027, 3, 1), 10, Cadence.MONTHLY)
    private val perfect = DetectionHealth(true, true, true, true, true)

    private val offices = FakeConfigureOffice()
    private val goals = FakeManageGoalRules()
    private val prefs = FakeManagePreferences()
    private val detection = FakeCheckDetection()
    private val holidays = FakeManageHolidays()
    private val plans = FakeObservePlan()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        holidayPort: ManageHolidays = holidays,
        planPort: ObservePlan = plans,
    ) = SettingsViewModel(
        configureOffice = offices,
        manageGoalRules = goals,
        managePreferences = prefs,
        manageHolidays = holidayPort,
        checkDetection = detection,
        clock = clock,
        observePlan = planPort,
    )

    private suspend fun ReceiveTurbine<SettingsUiState>.awaitMatching(predicate: (SettingsUiState) -> Boolean): SettingsUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }

    @Test
    fun exposesTheSavedOffice() =
        runTest {
            offices.office.value = office

            viewModel().state.test {
                assertEquals(office, awaitMatching { it.office != null }.office)
            }
        }

    @Test
    fun exposesTheGoalRuleInForceToday() =
        runTest {
            goals.rules.value = listOf(first, second, future)

            viewModel().state.test {
                assertEquals(second, awaitMatching { it.goal != null }.goal)
            }
        }

    @Test
    fun hasNoGoalWhenNoRuleIsInForceYet() =
        runTest {
            goals.rules.value = listOf(future)

            viewModel().state.test {
                assertNull(awaitItem().goal)
                expectNoEvents()
            }
        }

    @Test
    fun exposesTheNotificationPreferences() =
        runTest {
            val stored = NotificationPreferences(behindScheduleTime = LocalTime.of(16, 0))
            prefs.preferences.value = stored

            viewModel().state.test {
                assertEquals(stored, awaitMatching { it.preferences == stored }.preferences)
            }
        }

    @Test
    fun exposesTheDetectionHealthAndFollowsChanges() =
        runTest {
            viewModel().state.test {
                assertEquals(perfect, awaitMatching { it.health != null }.health)

                val broken = perfect.copy(notPaused = false)
                detection.health.value = broken

                assertEquals(broken, awaitMatching { it.health == broken }.health)
            }
        }

    @Test
    fun exposesOfficeGoalAndPreferencesWhileHealthHasNotEmittedYet() =
        runTest {
            offices.office.value = office
            goals.rules.value = listOf(first, second, future)
            val stored = NotificationPreferences(behindScheduleTime = LocalTime.of(16, 0))
            prefs.preferences.value = stored
            val silent = SettingsSilentCheckDetection()

            SettingsViewModel(
                configureOffice = offices,
                manageGoalRules = goals,
                managePreferences = prefs,
                manageHolidays = holidays,
                checkDetection = silent,
                clock = clock,
                observePlan = plans,
            ).state.test {
                val loaded = awaitMatching { it.office != null && it.goal != null && it.preferences == stored }

                assertEquals(office, loaded.office)
                assertEquals(second, loaded.goal)
                assertNull(loaded.health)
            }
        }

    @Test
    fun holidaysAreOnByDefault() =
        runTest {
            viewModel().state.test {
                assertTrue(awaitItem().holidaysEnabled)
            }
        }

    @Test
    fun exposesTheStoredHolidaysSetting() =
        runTest {
            holidays.enabled.value = false

            viewModel().state.test {
                assertFalse(awaitMatching { !it.holidaysEnabled }.holidaysEnabled)
            }
        }

    @Test
    fun turningHolidaysOffWritesOnceAndTheStateFollows() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitItem()

                vm.setHolidaysEnabled(false).join()

                assertEquals(listOf(false), holidays.setEnabledCalls)
                assertFalse(awaitMatching { !it.holidaysEnabled }.holidaysEnabled)
            }
        }

    @Test
    fun turningHolidaysBackOnWritesTrue() =
        runTest {
            holidays.enabled.value = false
            val vm = viewModel()
            vm.state.test {
                awaitMatching { !it.holidaysEnabled }

                vm.setHolidaysEnabled(true).join()

                assertEquals(listOf(true), holidays.setEnabledCalls)
                assertTrue(awaitMatching { it.holidaysEnabled }.holidaysEnabled)
            }
        }

    @Test
    fun otherFieldsStillLoadWhileTheHolidaySettingHasNotEmittedYet() =
        runTest {
            offices.office.value = office

            viewModel(StubManageHolidays(neverEmits = true)).state.test {
                val loaded = awaitMatching { it.office != null }

                assertEquals(office, loaded.office)
                assertTrue(loaded.holidaysEnabled)
            }
        }

    @Test
    fun aFailingSaveDoesNotCrashAndKeepsTheStoredValue() =
        runTest {
            val failing = StubManageHolidays(failSave = true)
            val vm = viewModel(failing)
            vm.state.test {
                awaitItem()

                vm.setHolidaysEnabled(false).join()

                assertEquals(1, failing.saveCalls)
                assertTrue(vm.state.value.holidaysEnabled)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun canSaveAgainAfterAFailedSave() =
        runTest {
            val failing = StubManageHolidays(failSave = true)
            val vm = viewModel(failing)
            vm.state.test {
                awaitItem()

                vm.setHolidaysEnabled(false).join()
                vm.setHolidaysEnabled(false).join()

                assertEquals(2, failing.saveCalls)
                cancelAndIgnoreRemainingEvents()
            }
        }

    // ---- Pro plan (T6): SettingsViewModel(..., observePlan: ObservePlan) as a named constructor parameter;
    // SettingsUiState.showPro: Boolean = false, true only once the plan is known and is not PRO. ----

    @Test
    fun showProIsFalseByDefault() {
        assertFalse(SettingsUiState().showPro)
    }

    @Test
    fun showsProOnTheStandardPlan() =
        runTest {
            viewModel(planPort = FakeObservePlan(Plan.STANDARD)).state.test {
                assertTrue(awaitMatching { it.showPro }.showPro)
            }
        }

    @Test
    fun hidesProOnThePro() =
        runTest {
            viewModel(planPort = FakeObservePlan(Plan.PRO)).state.test {
                assertFalse(awaitItem().showPro)
                expectNoEvents()
            }
        }

    @Test
    fun hidesProBeforeThePlanIsKnownAndStillLoadsTheRest() =
        runTest {
            offices.office.value = office

            viewModel(planPort = FakeObservePlan(initial = null)).state.test {
                val loaded = awaitMatching { it.office != null }

                assertEquals(office, loaded.office)
                assertFalse(loaded.showPro)
            }
        }

    @Test
    fun hidesProWhenThePlanBecomesKnownAsPro() =
        runTest {
            val unknown = FakeObservePlan(initial = null)
            viewModel(planPort = unknown).state.test {
                assertFalse(awaitItem().showPro)

                unknown.emit(Plan.PRO)

                expectNoEvents()
            }
        }

    @Test
    fun showsProWhenThePlanFallsToStandardWhileOpen() =
        runTest {
            val live = FakeObservePlan(Plan.PRO)
            viewModel(planPort = live).state.test {
                assertFalse(awaitItem().showPro)

                live.emit(Plan.STANDARD)

                assertTrue(awaitMatching { it.showPro }.showPro)
            }
        }

    @Test
    fun hidesProWhenThePlanRisesToProWhileOpen() =
        runTest {
            val live = FakeObservePlan(Plan.STANDARD)
            viewModel(planPort = live).state.test {
                awaitMatching { it.showPro }

                live.emit(Plan.PRO)

                assertFalse(awaitMatching { !it.showPro }.showPro)
            }
        }

    @Test
    fun aFailingPlanPortDoesNotCrashHidesProAndTheRestStillLoads() =
        runTest {
            offices.office.value = office
            val failing = FakeObservePlan(Plan.STANDARD, failure = IOException("plan store unavailable"))

            viewModel(planPort = failing).state.test {
                val loaded = awaitMatching { it.office != null }

                assertEquals(office, loaded.office)
                assertFalse(loaded.showPro)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun checkAsksTheDetectionPortToReadTheDevice() =
        runTest {
            val vm = viewModel()

            vm.check()

            assertEquals(1, detection.checkCalls)
        }

    @Test
    fun neverRegistersTheGeofenceItselfWhenDetectionBecomesPossible() =
        runTest {
            offices.office.value = office
            detection.health.value = perfect.copy(backgroundLocation = false)

            viewModel().state.test {
                awaitMatching { it.health != null }

                detection.health.value = perfect
                awaitMatching { it.health == perfect }

                assertEquals(0, offices.restoreCalls)
            }
        }
}

/** Like the real CheckDetectionService before its first check(): observe() has not emitted anything yet. */
private class SettingsSilentCheckDetection : CheckDetection {
    override suspend fun check() = Unit

    override fun observe(): Flow<DetectionHealth> = flow { awaitCancellation() }
}

/** Holiday port that reports on (or never emits) and whose write can fail with an [IOException]. */
private class StubManageHolidays(
    private val neverEmits: Boolean = false,
    private val failSave: Boolean = false,
) : ManageHolidays {
    var saveCalls = 0

    override fun enabled(): Flow<Boolean> = if (neverEmits) flow { awaitCancellation() } else flow { emit(true) }

    override fun month(month: YearMonth): Flow<List<Holiday>> = flow { emit(emptyList()) }

    override suspend fun setEnabled(enabled: Boolean) {
        saveCalls++
        if (failSave) throw IOException("disk full")
    }
}
