package io.github.hespius.onsite.ui.settings.appearance

import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.fake.FailingManageAppearance
import io.github.hespius.onsite.ui.fake.FakeManageAppearance
import io.github.hespius.onsite.ui.fake.GatedManageAppearance
import kotlinx.coroutines.CompletableDeferred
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.appearance:
 *  - `val AppearancePresets: List<Int>`: the 8 preset seeds (opaque ARGB), in this order: B8F28B, 7CC7FF, FFB86B,
 *    F5A3D0, C4B5FD, 5EEAD4, FDE047, FCA5A5.
 *  - `data class AppearanceUiState(appearance: Appearance = Appearance.DEFAULT, hex: String = "#B8F28B",
 *    hexInvalid: Boolean = false)` with `val canSave: Boolean` = !hexInvalid. `appearance` is the draft (not saved yet);
 *    `hex` is the text of the hex field ("#RRGGBB" of the seed when the source is a seed, else kept as typed).
 *  - `class AppearanceViewModel(manageAppearance: ManageAppearance) : ViewModel()` with
 *    `val state: StateFlow<AppearanceUiState>` (starts from the stored appearance) and functions
 *    setThemeMode(ThemeMode), selectWallpaper(), selectPreset(Int), setHex(String), save().
 *    setHex with an invalid text keeps the last valid colour source in the draft and sets hexInvalid;
 *    save() does nothing while hexInvalid.
 *  - Save outcome: `AppearanceUiState.saving: Boolean` is true while the write runs and false afterwards (also on
 *    failure); `val saved: SharedFlow<Unit>` (replay = 0) emits once per successful save and never on failure;
 *    a throwing `ManageAppearance.save` must be caught (no crash). `save()` keeps returning a Job. The Route
 *    collects `saved` and calls onBack.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceViewModelTest {
    private lateinit var manage: FakeManageAppearance

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(initial: Appearance = Appearance.DEFAULT): AppearanceViewModel {
        manage = FakeManageAppearance(initial)
        val vm = AppearanceViewModel(manage)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    @Test
    fun hasEightDistinctPresetsIncludingTheDefaultSeed() {
        assertEquals(8, AppearancePresets.size)
        assertEquals(8, AppearancePresets.toSet().size)
        assertTrue(AppearancePresets.contains(0xFFB8F28B.toInt()))
        assertTrue(AppearancePresets.all { (it ushr 24) == 0xFF })
    }

    @Test
    fun startsFromTheStoredAppearance() =
        runTest {
            val stored = Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF7CC7FF.toInt()))
            val vm = viewModel(stored)

            vm.state.test {
                val state = awaitItem()
                assertEquals(stored, state.appearance)
                assertEquals("#7CC7FF", state.hex)
                assertFalse(state.hexInvalid)
                assertTrue(state.canSave)
            }
        }

    @Test
    fun changingTheThemeModeUpdatesTheDraftWithoutSaving() =
        runTest {
            val vm = viewModel()

            vm.setThemeMode(ThemeMode.SYSTEM)

            assertEquals(ThemeMode.SYSTEM, vm.state.value.appearance.themeMode)
            assertTrue(manage.saved.isEmpty())
        }

    @Test
    fun selectingAPresetSetsTheSeedAndTheHexText() =
        runTest {
            val vm = viewModel()

            vm.selectPreset(0xFFF5A3D0.toInt())

            assertEquals(ColorSource.Seed(0xFFF5A3D0.toInt()), vm.state.value.appearance.colorSource)
            assertEquals("#F5A3D0", vm.state.value.hex)
            assertFalse(vm.state.value.hexInvalid)
        }

    @Test
    fun selectingTheWallpaperSwitchesTheColourSource() =
        runTest {
            val vm = viewModel()

            vm.selectWallpaper()

            assertEquals(ColorSource.Wallpaper, vm.state.value.appearance.colorSource)
        }

    @Test
    fun aValidHexWithOrWithoutHashSetsTheSeed() =
        runTest {
            val vm = viewModel()

            vm.setHex("#e30613")
            assertEquals(ColorSource.Seed(0xFFE30613.toInt()), vm.state.value.appearance.colorSource)

            vm.setHex("0B2A5B")
            assertEquals(ColorSource.Seed(0xFF0B2A5B.toInt()), vm.state.value.appearance.colorSource)
            assertEquals("0B2A5B", vm.state.value.hex)
            assertFalse(vm.state.value.hexInvalid)
        }

    @Test
    fun anInvalidHexFlagsTheErrorKeepsTheLastColourAndBlocksSaving() =
        runTest {
            val vm = viewModel()
            vm.setHex("#E30613")

            vm.setHex("#E306")

            val state = vm.state.value
            assertTrue(state.hexInvalid)
            assertFalse(state.canSave)
            assertEquals("#E306", state.hex)
            assertEquals(ColorSource.Seed(0xFFE30613.toInt()), state.appearance.colorSource)
        }

    @Test
    fun saveIgnoredWhileTheHexIsInvalid() =
        runTest {
            val vm = viewModel()
            vm.setHex("zzz")

            vm.save()

            assertTrue(manage.saved.isEmpty())
        }

    @Test
    fun fixingTheHexClearsTheErrorAndAllowsSaving() =
        runTest {
            val vm = viewModel()
            vm.setHex("zzz")

            vm.setHex("#7CC7FF")

            assertFalse(vm.state.value.hexInvalid)
            assertTrue(vm.state.value.canSave)
        }

    @Test
    fun saveCallsManageAppearanceWithTheChosenAppearance() =
        runTest {
            val vm = viewModel()
            vm.setThemeMode(ThemeMode.LIGHT)
            vm.selectPreset(0xFF5EEAD4.toInt())

            vm.save()

            assertEquals(
                listOf(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF5EEAD4.toInt()))),
                manage.saved,
            )
        }

    @Test
    fun saveStoresTheWallpaperChoice() =
        runTest {
            val vm = viewModel()
            vm.selectWallpaper()

            vm.save()

            assertEquals(listOf(Appearance(ThemeMode.DARK, ColorSource.Wallpaper)), manage.saved)
        }

    @Test
    fun savingIsTrueWhileTheWriteRunsAndFalseAfterwards() =
        runTest {
            val gated = GatedManageAppearance()
            val vm = AppearanceViewModel(gated)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
            assertFalse(vm.state.value.saving)

            val job = vm.save()
            assertTrue(vm.state.value.saving)

            gated.gate.complete(Unit)
            job.join()
            assertFalse(vm.state.value.saving)
        }

    @Test
    fun successfulSaveEmitsTheSavedSignalOnce() =
        runTest {
            val vm = viewModel()

            vm.saved.test {
                vm.save().join()

                awaitItem()
                expectNoEvents()
            }
        }

    @Test
    fun noSavedSignalIsEmittedBeforeTheWriteFinishes() =
        runTest {
            val gated = GatedManageAppearance()
            val vm = AppearanceViewModel(gated)

            vm.saved.test {
                val job = vm.save()
                expectNoEvents()

                gated.gate.complete(Unit)
                job.join()
                awaitItem()
            }
        }

    @Test
    fun failingSaveDoesNotCrashResetsSavingAndEmitsNoSavedSignal() =
        runTest {
            val failing = FailingManageAppearance()
            val vm = AppearanceViewModel(failing)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            vm.saved.test {
                vm.save().join()

                assertEquals(1, failing.saveCalls)
                assertFalse(vm.state.value.saving)
                expectNoEvents()
            }
        }

    @Test
    fun savingStaysTrueUntilAFailingWriteEnds() =
        runTest {
            val failing = FailingManageAppearance(gate = CompletableDeferred())
            val vm = AppearanceViewModel(failing)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            val job = vm.save()
            assertTrue(vm.state.value.saving)

            failing.gate.complete(Unit)
            job.join()
            assertFalse(vm.state.value.saving)
        }

    @Test
    fun canSaveAgainAfterAFailedSave() =
        runTest {
            val failing = FailingManageAppearance()
            val vm = AppearanceViewModel(failing)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            vm.save().join()
            vm.save().join()

            assertEquals(2, failing.saveCalls)
        }
}
