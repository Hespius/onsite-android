package io.github.hespius.onsite.ui.settings.office

import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.fake.FakeConfigureOffice
import io.github.hespius.onsite.ui.fake.FakeCurrentLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.office:
 *  - `data class Coordinates(val latitude: Double, val longitude: Double)`.
 *  - `interface CurrentLocation { suspend fun current(): Coordinates? }` (null = no fix) plus a delegating impl
 *    over adapter DeviceLocation (e.g. `DeviceCurrentLocation`), bound in AppModule by T20/T11 wiring.
 *  - `enum class LocatingStatus { IDLE, LOCATING, FAILED }`.
 *  - `data class OfficeUiState(office: OfficeLocation? = null, radius: Int = OfficeLocation.DEFAULT_RADIUS,
 *    locating: LocatingStatus = IDLE, confirmingRemoval: Boolean = false)`.
 *    `radius` is the draft shown on the slider; it follows the saved office whenever the office changes.
 *  - `class OfficeViewModel(configureOffice: ConfigureOffice, currentLocation: CurrentLocation) : ViewModel()` with
 *    `val state: StateFlow<OfficeUiState>` and functions useCurrentLocation(), setRadius(Int), saveRadius(),
 *    requestRemove(), confirmRemove(), cancelRemove().
 * Test fake: ui/fake/FakeCurrentLocation.kt.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OfficeViewModelTest {
    private val saved = OfficeLocation(-23.5, -46.6, 200)
    private lateinit var office: FakeConfigureOffice
    private lateinit var location: FakeCurrentLocation

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        location = FakeCurrentLocation()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(initial: OfficeLocation? = null): OfficeViewModel {
        office = FakeConfigureOffice(initial)
        val vm = OfficeViewModel(office, location)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    @Test
    fun startsWithoutOfficeAndDefaultRadius() =
        runTest {
            val vm = viewModel()

            assertNull(vm.state.value.office)
            assertEquals(OfficeLocation.DEFAULT_RADIUS, vm.state.value.radius)
            assertEquals(LocatingStatus.IDLE, vm.state.value.locating)
        }

    @Test
    fun radiusStartsAtTheSavedOffice() =
        runTest {
            val vm = viewModel(saved)

            assertEquals(saved, vm.state.value.office)
            assertEquals(200, vm.state.value.radius)
        }

    @Test
    fun useCurrentLocationShowsLocatingWhileWaitingForTheFix() =
        runTest {
            val vm = viewModel()

            vm.useCurrentLocation()

            assertEquals(LocatingStatus.LOCATING, vm.state.value.locating)
            assertNull(office.office.value)
        }

    @Test
    fun useCurrentLocationSavesTheOfficeWithTheChosenRadius() =
        runTest {
            val vm = viewModel()
            vm.setRadius(300)

            vm.useCurrentLocation()
            location.complete(Coordinates(-23.55, -46.63))

            assertEquals(OfficeLocation(-23.55, -46.63, 300), office.office.value)
            assertEquals(LocatingStatus.IDLE, vm.state.value.locating)
        }

    @Test
    fun useCurrentLocationShowsErrorWhenThereIsNoFix() =
        runTest {
            val vm = viewModel()

            vm.useCurrentLocation()
            location.complete(null)

            assertEquals(LocatingStatus.FAILED, vm.state.value.locating)
            assertNull(office.office.value)
        }

    @Test
    fun tryingAgainAfterAFailureLeavesTheErrorState() =
        runTest {
            val vm = viewModel()
            vm.useCurrentLocation()
            location.complete(null)

            vm.useCurrentLocation()

            assertEquals(LocatingStatus.LOCATING, vm.state.value.locating)
        }

    @Test
    fun radiusIsOnlyAppliedToTheOfficeOnSave() =
        runTest {
            val vm = viewModel(saved)

            vm.setRadius(400)

            assertEquals(400, vm.state.value.radius)
            assertEquals(200, vm.state.value.office?.radiusMeters)

            vm.saveRadius()

            assertEquals(saved.copy(radiusMeters = 400), office.office.value)
        }

    @Test
    fun saveRadiusWithoutAnOfficeDoesNothing() =
        runTest {
            val vm = viewModel()
            vm.setRadius(400)

            vm.saveRadius()

            assertNull(office.office.value)
        }

    @Test
    fun removingTheOfficeAsksForConfirmationFirst() =
        runTest {
            val vm = viewModel(saved)

            vm.requestRemove()

            assertTrue(vm.state.value.confirmingRemoval)
            assertEquals(saved, office.office.value)
        }

    @Test
    fun confirmingRemovalClearsTheOffice() =
        runTest {
            val vm = viewModel(saved)
            vm.requestRemove()

            vm.confirmRemove()

            assertNull(office.office.value)
            assertFalse(vm.state.value.confirmingRemoval)
        }

    @Test
    fun cancellingRemovalKeepsTheOffice() =
        runTest {
            val vm = viewModel(saved)
            vm.requestRemove()

            vm.cancelRemove()

            assertEquals(saved, office.office.value)
            assertFalse(vm.state.value.confirmingRemoval)
        }

    @Test
    fun confirmRemoveWithoutARequestDoesNothing() =
        runTest {
            val vm = viewModel(saved)

            vm.confirmRemove()

            assertEquals(saved, office.office.value)
        }
}
