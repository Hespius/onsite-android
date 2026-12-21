package io.github.hespius.onsite.ui.setup

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.fake.FakeCheckDetection
import io.github.hespius.onsite.ui.fake.FakeConfigureOffice
import io.github.hespius.onsite.ui.fake.SilentCheckDetection
import io.github.hespius.onsite.ui.settings.office.LocatingStatus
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

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.setup:
 *  - `enum class SetupStep { OFFICE, EXPLAINER, PERMISSIONS }`.
 *  - `data class SetupUiState(step: SetupStep = SetupStep.OFFICE, office: OfficeLocation? = null,
 *    health: DetectionHealth? = null)` with
 *    `val complete: Boolean` (= office != null && health?.canDetect == true) and
 *    `fun isLocationPermissionMissing(locating: LocatingStatus): Boolean`
 *    (= locating == FAILED && health?.location == false; a failed fix with location permission granted is a plain
 *    "location off" failure, not a permission problem; health still unknown -> false).
 *  - `val autoFinish: Boolean` on SetupUiState = complete && (step != PERMISSIONS || health.failing.isEmpty()): the
 *    route finishes on it, so the PERMISSIONS step stays open while a non-critical item (notifications, battery,
 *    not paused) still fails and the user can fix it.
 *  - `class SetupViewModel(configureOffice: ConfigureOffice, checkDetection: CheckDetection) : ViewModel()` with
 *    `val state: StateFlow<SetupUiState>`, `fun next()` (OFFICE -> EXPLAINER -> PERMISSIONS, stays on PERMISSIONS)
 *    and `fun check()` (launches CheckDetection.check()). It never blocks on CheckDetection.observe(), which has no
 *    initial value, and never calls restoreMonitoring (CheckDetectionService does).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SetupViewModelTest {
    private val office = OfficeLocation(-23.5, -46.6, 150)
    private val perfect = DetectionHealth(true, true, true, true, true)

    private val offices = FakeConfigureOffice()
    private val detection = FakeCheckDetection()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = SetupViewModel(offices, detection)

    private suspend fun ReceiveTurbine<SetupUiState>.awaitMatching(predicate: (SetupUiState) -> Boolean): SetupUiState {
        while (true) {
            val item = awaitItem()
            if (predicate(item)) return item
        }
    }

    @Test
    fun startsOnTheOfficeStepWithNothingSet() =
        runTest {
            viewModel().state.test {
                val first = awaitItem()

                assertEquals(SetupStep.OFFICE, first.step)
                assertNull(first.office)
                assertFalse(first.complete)
            }
        }

    @Test
    fun nextWalksOfficeThenExplainerThenPermissions() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                assertEquals(SetupStep.OFFICE, awaitItem().step)

                vm.next()
                assertEquals(SetupStep.EXPLAINER, awaitMatching { it.step != SetupStep.OFFICE }.step)

                vm.next()
                assertEquals(SetupStep.PERMISSIONS, awaitMatching { it.step == SetupStep.PERMISSIONS }.step)
            }
        }

    @Test
    fun nextOnThePermissionsStepStaysThere() =
        runTest {
            val vm = viewModel()
            vm.next()
            vm.next()

            vm.next()

            assertEquals(SetupStep.PERMISSIONS, vm.state.value.step)
        }

    @Test
    fun exposesTheOfficeSavedThroughConfigureOffice() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                assertNull(awaitItem().office)

                offices.set(office)

                assertEquals(office, awaitMatching { it.office != null }.office)
            }
        }

    @Test
    fun exposesTheDetectionHealthAndFollowsChanges() =
        runTest {
            viewModel().state.test {
                assertEquals(perfect, awaitMatching { it.health != null }.health)

                val broken = perfect.copy(backgroundLocation = false)
                detection.health.value = broken

                assertEquals(broken, awaitMatching { it.health == broken }.health)
            }
        }

    @Test
    fun isCompleteOnlyWhenTheOfficeIsSetAndDetectionIsPossible() =
        runTest {
            viewModel().state.test {
                assertFalse(awaitMatching { it.health != null }.complete)

                offices.set(office)
                assertTrue(awaitMatching { it.office != null }.complete)

                detection.health.value = perfect.copy(backgroundLocation = false)
                assertFalse(awaitMatching { it.health?.backgroundLocation == false }.complete)

                detection.health.value = perfect.copy(notifications = false)
                assertTrue(
                    "`complete` still depends only on canDetect (location + all the time), never on the other three items",
                    awaitMatching {
                        it.health?.notifications ==
                            false
                    }.complete,
                )
            }
        }

    @Test
    fun isNotCompleteWithoutAnOfficeEvenWhenDetectionIsPossible() =
        runTest {
            viewModel().state.test {
                assertFalse(awaitMatching { it.health == perfect }.complete)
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
    fun neverRegistersTheGeofenceItself() =
        runTest {
            val vm = viewModel()
            vm.state.test {
                awaitMatching { it.health != null }
                offices.set(office)
                awaitMatching { it.complete }
            }

            vm.check()

            assertEquals(0, offices.restoreCalls)
        }

    @Test
    fun showsTheOfficeStepAndOfficeBeforeDetectionHasEverEmitted() =
        runTest {
            offices.office.value = office
            val silent = SilentCheckDetection()

            SetupViewModel(offices, silent).state.test {
                val loaded = awaitMatching { it.office != null }

                assertEquals(SetupStep.OFFICE, loaded.step)
                assertNull(loaded.health)
                assertFalse(loaded.complete)
            }
        }

    @Test
    fun silentDetectionDoesNotBlockSteppingAndHealthArrivesAfterCheck() =
        runTest {
            val silent = SilentCheckDetection()
            val vm = SetupViewModel(offices, silent)
            vm.state.test {
                assertNull(awaitItem().health)

                vm.next()
                assertEquals(SetupStep.EXPLAINER, awaitMatching { it.step == SetupStep.EXPLAINER }.step)

                vm.check()
                assertEquals(1, silent.checkCalls)
                assertTrue(awaitMatching { it.health != null }.health!!.canDetect)
            }
        }

    @Test
    fun aFailedFixWithoutLocationPermissionIsAPermissionProblem() {
        val state = SetupUiState(health = perfect.copy(location = false))

        assertTrue(state.isLocationPermissionMissing(LocatingStatus.FAILED))
    }

    @Test
    fun aFailedFixWithPermissionGrantedIsNotAPermissionProblem() {
        val state = SetupUiState(health = perfect)

        assertFalse(state.isLocationPermissionMissing(LocatingStatus.FAILED))
    }

    @Test
    fun noPermissionProblemWhileLocatingOrIdle() {
        val state = SetupUiState(health = perfect.copy(location = false))

        assertFalse(state.isLocationPermissionMissing(LocatingStatus.IDLE))
        assertFalse(state.isLocationPermissionMissing(LocatingStatus.LOCATING))
    }

    @Test
    fun noPermissionProblemWhileHealthIsUnknown() {
        assertFalse(SetupUiState(health = null).isLocationPermissionMissing(LocatingStatus.FAILED))
    }

    private fun completeState(
        step: SetupStep,
        health: DetectionHealth?,
        office: OfficeLocation? = this.office,
    ) = SetupUiState(step = step, office = office, health = health)

    @Test
    fun autoFinishesOnTheOfficeAndExplainerStepsWhenComplete() {
        val health = perfect.copy(notifications = false)

        assertTrue(completeState(SetupStep.OFFICE, health).autoFinish)
        assertTrue(completeState(SetupStep.EXPLAINER, health).autoFinish)
    }

    @Test
    fun staysOnThePermissionsStepWhileAnyItemFailsEvenIfDetectionIsPossible() {
        DetectionItem.entries
            .filter { it != DetectionItem.LOCATION && it != DetectionItem.BACKGROUND_LOCATION }
            .forEach { item ->
                val health =
                    when (item) {
                        DetectionItem.NOTIFICATIONS -> perfect.copy(notifications = false)
                        DetectionItem.UNRESTRICTED_BATTERY -> perfect.copy(unrestrictedBattery = false)
                        else -> perfect.copy(notPaused = false)
                    }
                val state = completeState(SetupStep.PERMISSIONS, health)

                assertTrue(state.complete)
                assertFalse("item $item", state.autoFinish)
            }
    }

    @Test
    fun autoFinishesOnThePermissionsStepWhenAllFiveItemsAreOk() {
        assertTrue(completeState(SetupStep.PERMISSIONS, perfect).autoFinish)
    }

    @Test
    fun neverAutoFinishesWhenNotComplete() {
        SetupStep.entries.forEach { step ->
            assertFalse("no office, $step", completeState(step, perfect, office = null).autoFinish)
            assertFalse("cannot detect, $step", completeState(step, perfect.copy(backgroundLocation = false)).autoFinish)
            assertFalse("health unknown, $step", completeState(step, null).autoFinish)
        }
    }
}
