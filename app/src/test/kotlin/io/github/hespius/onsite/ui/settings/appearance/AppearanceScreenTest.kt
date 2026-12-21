package io.github.hespius.onsite.ui.settings.appearance

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.appearance:
 *  - `@Composable fun AppearanceScreen(state: AppearanceUiState, callbacks: AppearanceCallbacks, onBack: () -> Unit,
 *    wallpaperSupported: Boolean)` stateless, inside SubScreenScaffold (the caller passes
 *    `Build.VERSION.SDK_INT >= 31`; the Route does that).
 *  - `data class AppearanceCallbacks(onThemeMode: (ThemeMode) -> Unit, onWallpaper: () -> Unit, onPreset: (Int) -> Unit,
 *    onHexChange: (String) -> Unit, onSave: () -> Unit)`, all defaulting to no-ops.
 *  - `@Composable fun AppearanceRoute(onBack: () -> Unit)` with hiltViewModel (not tested here).
 *  - Test tags: "appearance_mode_dark" / "appearance_mode_light" / "appearance_mode_system" (selectable, selected
 *    state exposed), "appearance_color_wallpaper" (selectable; absent when !wallpaperSupported),
 *    "appearance_preset_<RRGGBB upper case>" (selectable, one per preset), "appearance_hex_field" (text field
 *    in HexColorField.kt, editable), "appearance_hex_error" (shown only when state.hexInvalid),
 *    "appearance_save" (button, enabled only when state.canSave), "appearance_preview_own" ("Sua cor" swatch),
 *    "appearance_preview_result" ("Como fica" block with accent/background/text swatches, colours from
 *    onsiteColorScheme(state.appearance, ...)).
 *  - Back arrow has contentDescription "Back" (SubScreenScaffold).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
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

        for (seed in AppearancePresets) {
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
}
