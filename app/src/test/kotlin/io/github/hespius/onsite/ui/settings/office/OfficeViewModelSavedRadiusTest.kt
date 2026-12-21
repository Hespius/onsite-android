package io.github.hespius.onsite.ui.settings.office

import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.fake.FakeConfigureOffice
import io.github.hespius.onsite.ui.fake.FakeCurrentLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/**
 * First-run carry-over: OfficeViewModel must take the radius from `draftRadius ?: saved office radius`, not from
 * `state.value.radius`, which is stale (default radius) while nobody collects [OfficeViewModel.state].
 */
@OptIn(ExperimentalCoroutinesApi::class)
class OfficeViewModelSavedRadiusTest {
    private val saved = OfficeLocation(-23.5, -46.6, 300)
    private val location = FakeCurrentLocation()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun movingTheOfficeKeepsTheSavedRadiusWhenNobodyCollectsTheState() =
        runTest {
            val office = FakeConfigureOffice(saved)
            val vm = OfficeViewModel(office, location)

            vm.useCurrentLocation()
            location.complete(Coordinates(-23.55, -46.63))

            assertEquals(OfficeLocation(-23.55, -46.63, 300), office.office.value)
        }

    @Test
    fun savingTheRadiusUsesTheDraftWhenNobodyCollectsTheState() =
        runTest {
            val office = FakeConfigureOffice(saved)
            val vm = OfficeViewModel(office, location)

            vm.setRadius(400)
            vm.useCurrentLocation()
            location.complete(Coordinates(-23.55, -46.63))

            assertEquals(OfficeLocation(-23.55, -46.63, 400), office.office.value)
        }
}
