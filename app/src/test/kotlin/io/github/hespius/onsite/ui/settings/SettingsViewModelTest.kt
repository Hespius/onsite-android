package io.github.hespius.onsite.ui.settings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.ui.fake.FakeCheckDetection
import io.github.hespius.onsite.ui.fake.FakeConfigureOffice
import io.github.hespius.onsite.ui.fake.FakeManageGoalRules
import io.github.hespius.onsite.ui.fake.FakeManagePreferences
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings:
 *  - `data class SettingsUiState(office: OfficeLocation? = null, goal: GoalRule? = null,
 *    preferences: NotificationPreferences = NotificationPreferences(), health: DetectionHealth? = null)`;
 *    `goal` is the rule in force today (GoalSchedule.ruleFor(LocalDate.now(clock))), health is null until loaded.
 *  - `class SettingsViewModel(configureOffice: ConfigureOffice, manageGoalRules: ManageGoalRules,
 *    managePreferences: ManagePreferences, checkDetection: CheckDetection, clock: Clock) : ViewModel()`
 *    with `val state: StateFlow<SettingsUiState>` and `fun check()` (launches CheckDetection.check()).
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

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SettingsViewModel(offices, goals, prefs, detection, clock)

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

            SettingsViewModel(offices, goals, prefs, silent, clock).state.test {
                val loaded = awaitMatching { it.office != null && it.goal != null && it.preferences == stored }

                assertEquals(office, loaded.office)
                assertEquals(second, loaded.goal)
                assertNull(loaded.health)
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
