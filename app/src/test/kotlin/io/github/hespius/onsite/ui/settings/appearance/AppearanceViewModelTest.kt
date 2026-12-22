package io.github.hespius.onsite.ui.settings.appearance

import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.fake.FailingManageAppearance
import io.github.hespius.onsite.ui.fake.FakeManageAppearance
import io.github.hespius.onsite.ui.fake.FakeObservePlan
import io.github.hespius.onsite.ui.fake.GatedManageAppearance
import io.github.hespius.onsite.ui.fake.PlanAwareManageAppearance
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
import java.io.IOException

/**
 * Contract of [AppearanceViewModel] (package io.github.hespius.onsite.ui.settings.appearance):
 *  - `AppearanceViewModel(manageAppearance: ManageAppearance, observePlan: ObservePlan)`; the preset seeds come from
 *    the domain's `ColorSource.PRESETS`.
 *  - `state: StateFlow<AppearanceUiState>`: `appearance` is the draft (not saved yet), `hex` the text of the hex field
 *    ("#RRGGBB" of the seed, or what the user typed), `hexInvalid`, `canSave` = !hexInvalid, `saving`, `saveFailed`,
 *    `companyColorLocked` (true only when the known plan lacks COMPANY_COLOR).
 *  - Actions: setThemeMode, selectWallpaper, selectPreset, setHex, save() (returns a Job; ignored while the hex is
 *    invalid or a save runs). An invalid hex keeps the last valid colour in the draft. A throwing save is caught,
 *    sets saveFailed and emits nothing on `saved: SharedFlow<Unit>`, which emits once per successful write.
 *  - The draft follows `observe()` for everything the user has not chosen (see the T7 tests below).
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
        val vm = AppearanceViewModel(manage, FakeObservePlan())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return vm
    }

    @Test
    fun hasEightDistinctPresetsIncludingTheDefaultSeed() {
        val presets = ColorSource.PRESETS.map { it.argb }
        assertEquals(8, presets.size)
        assertEquals(8, presets.toSet().size)
        assertTrue(presets.contains(0xFFB8F28B.toInt()))
        assertTrue(presets.all { (it ushr 24) == 0xFF })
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
            val vm = AppearanceViewModel(gated, FakeObservePlan())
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
            val vm = AppearanceViewModel(gated, FakeObservePlan())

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
            val vm = AppearanceViewModel(failing, FakeObservePlan())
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
            val vm = AppearanceViewModel(failing, FakeObservePlan())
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
            val vm = AppearanceViewModel(failing, FakeObservePlan())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            vm.save().join()
            vm.save().join()

            assertEquals(2, failing.saveCalls)
        }

    // ---- Pro plan (T7): the company color locked on the standard plan ----

    private val company = 0xFFE30613.toInt()
    private val companyHex = "#E30613"
    private val defaultSeed = 0xFFB8F28B.toInt()
    private val skyBlue = 0xFF7CC7FF.toInt()

    private class Rig(
        val manage: PlanAwareManageAppearance,
        val plans: FakeObservePlan,
        val vm: AppearanceViewModel,
    ) {
        /** The plan changes everywhere; [manageFirst] picks which of the two plan sources reports it first. */
        fun switchTo(
            plan: Plan,
            manageFirst: Boolean = true,
        ) {
            if (manageFirst) {
                manage.plan.value = plan
                plans.emit(plan)
            } else {
                plans.emit(plan)
                manage.plan.value = plan
            }
        }
    }

    private fun TestScope.rig(
        stored: Appearance? = null,
        plan: Plan = Plan.STANDARD,
    ): Rig {
        val manage = PlanAwareManageAppearance(stored, plan)
        val plans = FakeObservePlan(plan)
        val vm = AppearanceViewModel(manage, plans)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        return Rig(manage, plans, vm)
    }

    @Test
    fun theDefaultUiStateIsNotLocked() {
        assertFalse(AppearanceUiState().companyColorLocked)
    }

    @Test
    fun companyColorIsLockedOnTheStandardPlan() =
        runTest {
            val rig = rig(plan = Plan.STANDARD)

            assertTrue(rig.vm.state.value.companyColorLocked)
        }

    @Test
    fun companyColorIsNotLockedOnTheProPlan() =
        runTest {
            val rig = rig(plan = Plan.PRO)

            assertFalse(rig.vm.state.value.companyColorLocked)
        }

    @Test
    fun companyColorIsNotLockedBeforeThePlanIsKnownAndTheRestWorks() =
        runTest {
            val manage = FakeManageAppearance()
            val plans = FakeObservePlan(initial = null)
            val vm = AppearanceViewModel(manage, plans)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
            assertFalse(vm.state.value.companyColorLocked)

            vm.selectPreset(skyBlue)
            vm.save().join()

            assertEquals(listOf(Appearance(ThemeMode.DARK, ColorSource.Seed(skyBlue))), manage.saved)
            plans.emit(Plan.STANDARD)
            assertTrue(vm.state.value.companyColorLocked)
        }

    @Test
    fun aFailingPlanFlowLeavesTheColorUnlockedWithoutCrashingAndTheRestWorks() =
        runTest {
            val manage = FakeManageAppearance()
            val plans = FakeObservePlan(initial = Plan.STANDARD, failure = IOException("plan unavailable"))
            val vm = AppearanceViewModel(manage, plans)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            assertFalse(vm.state.value.companyColorLocked)
            vm.setThemeMode(ThemeMode.LIGHT)
            vm.save().join()

            assertEquals(listOf(Appearance(ThemeMode.LIGHT, ColorSource.Seed(defaultSeed))), manage.saved)
            assertFalse(vm.state.value.saveFailed)
        }

    @Test
    fun onTheStandardPlanThemeAndPresetStillSelectAndSave() =
        runTest {
            val rig = rig(plan = Plan.STANDARD)

            rig.vm.setThemeMode(ThemeMode.LIGHT)
            rig.vm.selectPreset(skyBlue)
            assertEquals(Appearance(ThemeMode.LIGHT, ColorSource.Seed(skyBlue)), rig.vm.state.value.appearance)
            assertEquals("#7CC7FF", rig.vm.state.value.hex)
            rig.vm.save().join()

            assertEquals(listOf(Appearance(ThemeMode.LIGHT, ColorSource.Seed(skyBlue))), rig.manage.saved)
        }

    @Test
    fun onTheStandardPlanTheWallpaperStillSelectsAndSaves() =
        runTest {
            val rig = rig(plan = Plan.STANDARD)

            rig.vm.selectWallpaper()
            assertEquals(ColorSource.Wallpaper, rig.vm.state.value.appearance.colorSource)
            rig.vm.save().join()

            assertEquals(listOf(Appearance(ThemeMode.DARK, ColorSource.Wallpaper)), rig.manage.saved)
        }

    @Test
    fun onTheStandardPlanSavingOnlyTheThemeKeepsTheStoredCompanyColor() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.STANDARD)

            rig.vm.setThemeMode(ThemeMode.LIGHT)
            rig.vm.save().join()

            assertFalse(rig.vm.state.value.saveFailed)
            assertEquals(Appearance(ThemeMode.LIGHT, ColorSource.Seed(company)), rig.manage.storedFlow.value)
        }

    @Test
    fun becomingProUnlocksTheFieldAndKeepsTheDraft() =
        runTest {
            val rig = rig(plan = Plan.STANDARD)
            rig.vm.setThemeMode(ThemeMode.LIGHT)
            rig.vm.selectPreset(skyBlue)

            rig.switchTo(Plan.PRO)

            assertFalse(rig.vm.state.value.companyColorLocked)
            assertEquals(Appearance(ThemeMode.LIGHT, ColorSource.Seed(skyBlue)), rig.vm.state.value.appearance)
            assertEquals("#7CC7FF", rig.vm.state.value.hex)
            rig.vm.setHex(companyHex)
            rig.vm.save().join()
            assertEquals(listOf(Appearance(ThemeMode.LIGHT, ColorSource.Seed(company))), rig.manage.saved)
        }

    @Test
    fun becomingProWithAStoredCompanyColorFillsAnUntouchedDraftWithIt() =
        runTest {
            for (manageFirst in listOf(true, false)) {
                val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.STANDARD)
                assertEquals(ColorSource.Seed(defaultSeed), rig.vm.state.value.appearance.colorSource)

                rig.switchTo(Plan.PRO, manageFirst)

                val state = rig.vm.state.value
                assertEquals("manageFirst=$manageFirst", Appearance(ThemeMode.DARK, ColorSource.Seed(company)), state.appearance)
                assertEquals(companyHex, state.hex)
                assertFalse(state.hexInvalid)
            }
        }

    @Test
    fun becomingProWithAStoredCompanyColorKeepsAnEditedThemeAndTakesTheColor() =
        runTest {
            for (manageFirst in listOf(true, false)) {
                val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.STANDARD)
                rig.vm.setThemeMode(ThemeMode.LIGHT)

                rig.switchTo(Plan.PRO, manageFirst)

                assertEquals("manageFirst=$manageFirst", Appearance(ThemeMode.LIGHT, ColorSource.Seed(company)), rig.vm.state.value.appearance)
                assertEquals(companyHex, rig.vm.state.value.hex)
            }
        }

    @Test
    fun savingAfterBecomingProDoesNotEraseTheStoredCompanyColor() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.STANDARD)
            rig.vm.setThemeMode(ThemeMode.LIGHT)
            rig.switchTo(Plan.PRO)

            rig.vm.save().join()

            assertEquals(listOf(Appearance(ThemeMode.LIGHT, ColorSource.Seed(company))), rig.manage.saved)
            assertEquals(Appearance(ThemeMode.LIGHT, ColorSource.Seed(company)), rig.manage.storedFlow.value)
        }

    @Test
    fun becomingProKeepsAPresetTheUserChoseOverTheStoredCompanyColor() =
        runTest {
            for (manageFirst in listOf(true, false)) {
                val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.STANDARD)
                rig.vm.selectPreset(skyBlue)

                rig.switchTo(Plan.PRO, manageFirst)

                assertEquals("manageFirst=$manageFirst", ColorSource.Seed(skyBlue), rig.vm.state.value.appearance.colorSource)
                assertEquals("#7CC7FF", rig.vm.state.value.hex)
            }
        }

    @Test
    fun becomingProKeepsTheWallpaperTheUserChoseOverTheStoredCompanyColor() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.STANDARD)
            rig.vm.selectWallpaper()

            rig.switchTo(Plan.PRO)

            assertEquals(ColorSource.Wallpaper, rig.vm.state.value.appearance.colorSource)
        }

    @Test
    fun fallingToStandardReturnsACompanyColorDraftToTheEffectiveColorAndKeepsTheTheme() =
        runTest {
            for (manageFirst in listOf(true, false)) {
                val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.PRO)
                rig.vm.setThemeMode(ThemeMode.LIGHT)

                rig.switchTo(Plan.STANDARD, manageFirst)

                val state = rig.vm.state.value
                assertTrue(state.companyColorLocked)
                assertEquals("manageFirst=$manageFirst", Appearance(ThemeMode.LIGHT, ColorSource.Seed(defaultSeed)), state.appearance)
                assertEquals("#B8F28B", state.hex)
                assertFalse(state.hexInvalid)
                assertTrue(state.canSave)
            }
        }

    @Test
    fun afterFallingToStandardSavingWorksAndKeepsTheStoredCompanyColor() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.PRO)
            rig.vm.setThemeMode(ThemeMode.LIGHT)
            rig.switchTo(Plan.STANDARD)

            rig.vm.save().join()

            assertFalse(rig.vm.state.value.saveFailed)
            assertEquals(listOf(Appearance(ThemeMode.LIGHT, ColorSource.Seed(defaultSeed))), rig.manage.saved)
            assertEquals(Appearance(ThemeMode.LIGHT, ColorSource.Seed(company)), rig.manage.storedFlow.value)
        }

    @Test
    fun fallingToStandardWithATypedCompanyColorGoesBackToTheStoredPreset() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(skyBlue)), plan = Plan.PRO)
            rig.vm.setHex(companyHex)

            rig.switchTo(Plan.STANDARD)

            assertEquals(ColorSource.Seed(skyBlue), rig.vm.state.value.appearance.colorSource)
            assertEquals("#7CC7FF", rig.vm.state.value.hex)
        }

    @Test
    fun fallingToStandardWithAnInvalidHexClearsTheErrorAndSavingWorks() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(skyBlue)), plan = Plan.PRO)
            rig.vm.setThemeMode(ThemeMode.SYSTEM)
            rig.vm.setHex(companyHex)
            rig.vm.setHex("#E3")
            assertTrue(rig.vm.state.value.hexInvalid)

            rig.switchTo(Plan.STANDARD)

            val state = rig.vm.state.value
            assertFalse(state.hexInvalid)
            assertTrue(state.canSave)
            assertEquals("#7CC7FF", state.hex)
            assertEquals(Appearance(ThemeMode.SYSTEM, ColorSource.Seed(skyBlue)), state.appearance)
            rig.vm.save().join()
            assertEquals(listOf(Appearance(ThemeMode.SYSTEM, ColorSource.Seed(skyBlue))), rig.manage.saved)
        }

    @Test
    fun aSaveRefusedByTheDomainShowsTheSaveErrorWithoutCrashing() =
        runTest {
            // The screen has not heard of the standard plan yet, so it let a company color through; the domain refuses it.
            val manage = PlanAwareManageAppearance(stored = null, plan = Plan.STANDARD)
            val plans = FakeObservePlan(initial = null)
            val vm = AppearanceViewModel(manage, plans)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
            vm.setHex(companyHex)

            vm.saved.test {
                vm.save().join()

                expectNoEvents()
            }
            assertTrue(vm.state.value.saveFailed)
            assertFalse(vm.state.value.saving)
            assertTrue(manage.saved.isEmpty())
        }

    @Test
    fun aRefusedSaveCanBeRetriedAfterChoosingAPreset() =
        runTest {
            val manage = PlanAwareManageAppearance(stored = null, plan = Plan.STANDARD)
            val vm = AppearanceViewModel(manage, FakeObservePlan(initial = null))
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
            vm.setHex(companyHex)
            vm.save().join()

            vm.selectPreset(skyBlue)
            vm.save().join()

            assertFalse(vm.state.value.saveFailed)
            assertEquals(listOf(Appearance(ThemeMode.DARK, ColorSource.Seed(skyBlue))), manage.saved)
        }

    // ---- Behavior of the screen before T7 that must not change ----

    @Test
    fun selectingTheWallpaperOnProKeepsTheStoredCompanyHexText() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.PRO)

            rig.vm.selectWallpaper()

            val state = rig.vm.state.value
            assertEquals(ColorSource.Wallpaper, state.appearance.colorSource)
            assertEquals(companyHex, state.hex)
            assertFalse(state.hexInvalid)
        }

    @Test
    fun selectingTheWallpaperOnProKeepsTheStoredPresetHexText() =
        runTest {
            val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(skyBlue)), plan = Plan.PRO)

            rig.vm.selectWallpaper()

            val state = rig.vm.state.value
            assertEquals(ColorSource.Wallpaper, state.appearance.colorSource)
            assertEquals("#7CC7FF", state.hex)
            assertFalse(state.hexInvalid)
        }

    @Test
    fun selectingTheWallpaperAfterATypedValidHexKeepsTheTypedText() =
        runTest {
            val vm = viewModel()
            vm.setHex("0b2a5b")

            vm.selectWallpaper()

            assertEquals("0b2a5b", vm.state.value.hex)
            assertFalse(vm.state.value.hexInvalid)
            assertEquals(ColorSource.Wallpaper, vm.state.value.appearance.colorSource)
        }

    @Test
    fun selectingTheWallpaperAfterAnInvalidHexRestoresTheLastValidColorTextAndAllowsSaving() =
        runTest {
            val vm = viewModel()
            vm.setHex("#0B2A5B")
            vm.setHex("#0B2")

            vm.selectWallpaper()

            assertEquals("#0B2A5B", vm.state.value.hex)
            assertFalse(vm.state.value.hexInvalid)
            assertTrue(vm.state.value.canSave)
            vm.save().join()
            assertEquals(listOf(Appearance(ThemeMode.DARK, ColorSource.Wallpaper)), manage.saved)
        }

    @Test
    fun onStandardAWallpaperChoiceSurvivesBecomingProWithAStoredCompanyColorAndTheHexIsValid() =
        runTest {
            for (manageFirst in listOf(true, false)) {
                val rig = rig(stored = Appearance(ThemeMode.DARK, ColorSource.Seed(company)), plan = Plan.STANDARD)
                rig.vm.selectWallpaper()

                rig.switchTo(Plan.PRO, manageFirst)

                val state = rig.vm.state.value
                assertEquals("manageFirst=$manageFirst", ColorSource.Wallpaper, state.appearance.colorSource)
                assertFalse(state.hexInvalid)
                assertTrue("hex '${state.hex}' is not a color", HexColorParser.parse(state.hex) != null)
            }
        }

    @Test
    fun aStoredWallpaperShowsTheDefaultSeedTextWithoutError() =
        runTest {
            val vm = viewModel(Appearance(ThemeMode.SYSTEM, ColorSource.Wallpaper))

            assertEquals(Appearance(ThemeMode.SYSTEM, ColorSource.Wallpaper), vm.state.value.appearance)
            assertEquals("#B8F28B", vm.state.value.hex)
            assertFalse(vm.state.value.hexInvalid)
        }

    @Test
    fun changingTheThemeKeepsTheTypedHexTextAndColor() =
        runTest {
            val vm = viewModel()
            vm.setHex("0B2A5B")

            vm.setThemeMode(ThemeMode.LIGHT)

            assertEquals("0B2A5B", vm.state.value.hex)
            assertEquals(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF0B2A5B.toInt())), vm.state.value.appearance)
        }

    @Test
    fun changingTheThemeKeepsAnInvalidHexFlaggedAndBlocksSaving() =
        runTest {
            val vm = viewModel()
            vm.setHex("#E3")

            vm.setThemeMode(ThemeMode.LIGHT)

            assertTrue(vm.state.value.hexInvalid)
            assertEquals("#E3", vm.state.value.hex)
            assertFalse(vm.state.value.canSave)
        }

    @Test
    fun selectingAPresetAfterAnInvalidHexClearsTheErrorAndReplacesTheText() =
        runTest {
            val vm = viewModel()
            vm.setHex("zzz")

            vm.selectPreset(skyBlue)

            assertEquals("#7CC7FF", vm.state.value.hex)
            assertFalse(vm.state.value.hexInvalid)
            assertTrue(vm.state.value.canSave)
        }

    @Test
    fun selectingAPresetAfterTheWallpaperLeavesTheWallpaper() =
        runTest {
            val vm = viewModel()
            vm.selectWallpaper()

            vm.selectPreset(skyBlue)

            assertEquals(ColorSource.Seed(skyBlue), vm.state.value.appearance.colorSource)
            assertEquals("#7CC7FF", vm.state.value.hex)
        }

    @Test
    fun theDraftStaysAsChosenAfterASuccessfulSave() =
        runTest {
            val vm = viewModel()
            vm.setHex("0B2A5B")
            vm.setThemeMode(ThemeMode.LIGHT)

            vm.save().join()

            assertEquals(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF0B2A5B.toInt())), vm.state.value.appearance)
            assertEquals("0B2A5B", vm.state.value.hex)
        }

    @Test
    fun aSecondSaveWhileOneRunsWritesOnlyOnce() =
        runTest {
            val gated = GatedManageAppearance()
            val vm = AppearanceViewModel(gated, FakeObservePlan())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            val first = vm.save()
            val second = vm.save()
            gated.gate.complete(Unit)
            first.join()
            second.join()

            assertEquals(1, gated.delegate.saved.size)
        }

    @Test
    fun aFailedWriteSetsSaveFailedAndResetsSaving() =
        runTest {
            val failing = FailingManageAppearance()
            val vm = AppearanceViewModel(failing, FakeObservePlan())
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }

            vm.save().join()

            assertTrue(vm.state.value.saveFailed)
            assertFalse(vm.state.value.saving)
        }

    @Test
    fun saveFailedIsClearedWhenTheNextSaveStarts() =
        runTest {
            val manage = PlanAwareManageAppearance(stored = null, plan = Plan.STANDARD)
            val vm = AppearanceViewModel(manage, FakeObservePlan(initial = null))
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
            vm.setHex(companyHex)
            vm.save().join()
            assertTrue(vm.state.value.saveFailed)

            vm.selectPreset(skyBlue)
            vm.save().join()

            assertFalse(vm.state.value.saveFailed)
        }
}
