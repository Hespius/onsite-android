package io.github.hespius.onsite.ui.settings.appearance

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Contract of the Appearance screen (package io.github.hespius.onsite.ui.settings.appearance):
 *  - `@Composable fun AppearanceScreen(state: AppearanceUiState, callbacks: AppearanceCallbacks, onBack: () -> Unit,
 *    wallpaperSupported: Boolean)` stateless, inside SubScreenScaffold (the Route passes `Build.VERSION.SDK_INT >= 31`).
 *  - `data class AppearanceCallbacks(onThemeMode, onWallpaper, onPreset, onHexChange, onSave, onOpenPro)`, all
 *    defaulting to no-ops. `AppearanceRoute(onBack: () -> Unit, onOpenPro: () -> Unit)` uses hiltViewModel (not tested here).
 *  - `AppearanceUiState.companyColorLocked`: the hex field is replaced by the item tagged "appearance_company_locked".
 *  - Test tags: "appearance_mode_dark" / "_light" / "_system" (selectable), "appearance_color_wallpaper" (selectable;
 *    absent when !wallpaperSupported), "appearance_preset_<RRGGBB upper case>" (one per `ColorSource.PRESETS` entry),
 *    "appearance_hex_field", "appearance_hex_error" (only when state.hexInvalid), "appearance_save" (enabled only when
 *    state.canSave), "appearance_preview_own", "appearance_preview_result".
 *  - Back arrow has contentDescription "Back" (SubScreenScaffold).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class AppearanceScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        state: AppearanceUiState = AppearanceUiState(),
        callbacks: AppearanceCallbacks = AppearanceCallbacks(),
        wallpaperSupported: Boolean = true,
        onBack: () -> Unit = {},
    ) = composeRule.setContent {
        OnsiteTheme { AppearanceScreen(state, callbacks, onBack, wallpaperSupported) }
    }

    @Test
    fun showsTheThreeThemeModesWithTheCurrentOneSelected() {
        show(AppearanceUiState(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFFB8F28B.toInt()))))

        composeRule.onNodeWithTag("appearance_mode_dark").assertIsDisplayed().assertIsNotSelected()
        composeRule.onNodeWithTag("appearance_mode_light").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("appearance_mode_system").assertIsDisplayed().assertIsNotSelected()
    }

    @Test
    fun tappingAThemeModeCallsBack() {
        val modes = mutableListOf<ThemeMode>()
        show(callbacks = AppearanceCallbacks(onThemeMode = { modes += it }))

        composeRule.onNodeWithTag("appearance_mode_system").performClick()

        assertEquals(listOf(ThemeMode.SYSTEM), modes)
    }

    @Test
    fun offersTheWallpaperColourOnAndroid12AndAbove() {
        show(wallpaperSupported = true)

        composeRule.onNodeWithTag("appearance_color_wallpaper").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun hidesTheWallpaperColourBelowAndroid12() {
        show(wallpaperSupported = false)

        composeRule.onNodeWithTag("appearance_color_wallpaper").assertDoesNotExist()
    }

    @Test
    fun tappingTheWallpaperOptionCallsBack() {
        var taps = 0
        show(callbacks = AppearanceCallbacks(onWallpaper = { taps++ }))

        composeRule.onNodeWithTag("appearance_color_wallpaper").performScrollTo().performClick()

        assertEquals(1, taps)
    }

    @Test
    fun showsAllEightPresetsAndMarksTheSelectedSeed() {
        show(AppearanceUiState(Appearance(ThemeMode.DARK, ColorSource.Seed(0xFF7CC7FF.toInt()))))

        for (seed in ColorSource.PRESETS.map { it.argb }) {
            val tag = "appearance_preset_%06X".format(seed and 0xFFFFFF)
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithTag("appearance_preset_7CC7FF").assertIsSelected()
        composeRule.onNodeWithTag("appearance_preset_B8F28B").assertIsNotSelected()
    }

    @Test
    fun tappingAPresetCallsBackWithItsSeed() {
        val picked = mutableListOf<Int>()
        show(callbacks = AppearanceCallbacks(onPreset = { picked += it }))

        composeRule.onNodeWithTag("appearance_preset_FFB86B").performScrollTo().performClick()

        assertEquals(listOf(0xFFFFB86B.toInt()), picked)
    }

    @Test
    fun typingInTheHexFieldReportsTheText() {
        val typed = mutableListOf<String>()
        show(callbacks = AppearanceCallbacks(onHexChange = { typed += it }))

        composeRule.onNodeWithTag("appearance_hex_field").performScrollTo().performTextReplacement("E30613")

        assertEquals("E30613", typed.last())
    }

    @Test
    fun validHexShowsNoErrorAndSaveIsEnabled() {
        show(AppearanceUiState(hexInvalid = false))

        composeRule.onNodeWithTag("appearance_hex_error").assertDoesNotExist()
        composeRule.onNodeWithTag("appearance_save").performScrollTo().assertIsEnabled()
    }

    @Test
    fun invalidHexShowsTheErrorAndDisablesSaving() {
        show(AppearanceUiState(hex = "#E3", hexInvalid = true))

        composeRule.onNodeWithTag("appearance_hex_error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_save").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun saveButtonCallsBack() {
        var saves = 0
        show(callbacks = AppearanceCallbacks(onSave = { saves++ }))

        composeRule.onNodeWithTag("appearance_save").performScrollTo().performClick()

        assertEquals(1, saves)
    }

    @Test
    fun showsThePreviewOfTheChosenColour() {
        show(AppearanceUiState(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFFE30613.toInt())), hex = "#E30613"))

        composeRule.onNodeWithTag("appearance_preview_own").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_preview_result").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun backArrowCallsOnBack() {
        var backs = 0
        show(onBack = { backs++ })

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    // ---- Pro plan (T7): the company color locked on the standard plan ----

    private val locked = AppearanceUiState(companyColorLocked = true)

    @Test
    fun whenLockedTheItemReplacesTheHexField() {
        show(locked)

        composeRule.onNodeWithTag("appearance_company_locked").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_hex_field").assertDoesNotExist()
        composeRule.onNodeWithTag("appearance_hex_error").assertDoesNotExist()
    }

    @Test
    fun whenNotLockedTheHexFieldShowsAndTheLockedItemDoesNot() {
        show(AppearanceUiState(companyColorLocked = false))

        composeRule.onNodeWithTag("appearance_hex_field").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("appearance_company_locked").assertDoesNotExist()
    }

    @Test
    fun theLockedItemIsAButtonOfAtLeast48dpThatOpensPro() {
        var opened = 0
        show(locked, AppearanceCallbacks(onOpenPro = { opened++ }))

        val item = composeRule.onNodeWithTag("appearance_company_locked").performScrollTo()
        item.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        item.assertHasClickAction().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        item.performClick()

        assertEquals(1, opened)
    }

    @Test
    fun theLockedItemShowsTheCompanyColorTitleAndThatItIsPartOfOnsitePro() {
        show(locked)

        val item = composeRule.onNodeWithTag("appearance_company_locked").performScrollTo()
        item.assert(hasText(string("appearance_company"), substring = true))
        item.assert(hasText("Onsite Pro", substring = true))
        item.assert(hasText(string("appearance_company_locked_hint"), substring = true))
    }

    @Test
    fun theLockedItemDoesNotReportAHexChange() {
        val typed = mutableListOf<String>()
        show(locked, AppearanceCallbacks(onHexChange = { typed += it }))

        composeRule.onNodeWithTag("appearance_company_locked").performScrollTo().performClick()

        assertTrue(typed.isEmpty())
    }

    @Test
    fun whenLockedThemePresetsAndWallpaperStillWork() {
        val modes = mutableListOf<ThemeMode>()
        val presets = mutableListOf<Int>()
        var wallpapers = 0
        var saves = 0
        show(
            locked,
            AppearanceCallbacks(
                onThemeMode = { modes += it },
                onWallpaper = { wallpapers++ },
                onPreset = { presets += it },
                onSave = { saves++ },
            ),
        )

        composeRule.onNodeWithTag("appearance_mode_light").performClick()
        composeRule.onNodeWithTag("appearance_color_wallpaper").performScrollTo().performClick()
        composeRule.onNodeWithTag("appearance_preset_7CC7FF").performScrollTo().performClick()
        composeRule.onNodeWithTag("appearance_save").performScrollTo().assertIsEnabled().performClick()

        assertEquals(listOf(ThemeMode.LIGHT), modes)
        assertEquals(1, wallpapers)
        assertEquals(listOf(0xFF7CC7FF.toInt()), presets)
        assertEquals(1, saves)
    }

    @Test
    fun whenLockedAndPreviewingTheSelectedPresetIsMarked() {
        show(AppearanceUiState(Appearance(ThemeMode.DARK, ColorSource.Seed(0xFF7CC7FF.toInt())), hex = "#7CC7FF", companyColorLocked = true))

        composeRule.onNodeWithTag("appearance_preset_7CC7FF").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("appearance_preview_own").performScrollTo().assertIsDisplayed()
    }

    private fun string(key: String): String {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val id = context.resources.getIdentifier(key, "string", context.packageName)
        assertTrue("missing string $key", id != 0)
        return context.getString(id)
    }
}
