package io.github.hespius.onsite.ui

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.calendar.CalendarCallbacks
import io.github.hespius.onsite.ui.calendar.CalendarScreen
import io.github.hespius.onsite.ui.calendar.CalendarUiState
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import io.github.hespius.onsite.ui.theme.onsiteColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * R10 rework, item 4: a Text without a colour inside a tab takes LocalContentColor, and nothing set it there, so the Calendar title
 * was black on the near-black dark background. OnsiteNavHost must give every tab slot and the setup slot the theme's onBackground
 * as content colour, in the dark and in the light theme; and the real Calendar draws its month title with at least 4.5:1 contrast.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class OnsiteTabContentColorTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var nav: NavHostController

    /** What each probe slot saw: LocalContentColor, the theme's onBackground, and the colour a Text without colour was drawn with. */
    private class Seen(
        val contentColor: Color,
        val onBackground: Color,
    ) {
        var textColor: Color = Color.Unspecified
    }

    private val seen = mutableMapOf<String, Seen>()

    private val dark = Appearance(ThemeMode.DARK, Appearance.DEFAULT.colorSource)
    private val light = Appearance(ThemeMode.LIGHT, Appearance.DEFAULT.colorSource)

    @Composable
    private fun Probe(slot: String) {
        val record = Seen(LocalContentColor.current, MaterialTheme.colorScheme.onBackground)
        seen[slot] = record
        Text(slot, Modifier, onTextLayout = { record.textColor = it.layoutInput.style.color })
    }

    private fun screens(calendar: @Composable (Modifier) -> Unit = { Probe("calendar") }) =
        OnsiteScreens(
            setup = { Probe("setup") },
            home = { _, _, _, _ -> Probe("home") },
            calendar = { _, _, modifier -> calendar(modifier) },
            settings = { _, _, _, _, _, _, _, _ -> Probe("settings") },
            goals = { Probe("goals") },
            office = { Probe("office") },
            notifications = { Probe("notifications") },
            privacy = { Probe("privacy") },
            appearance = { _, _ -> Probe("appearance") },
            detection = { Probe("detection") },
            pro = { Probe("pro") },
            report = { _, _, _ -> Probe("report") },
        )

    private fun show(
        appearance: Appearance,
        showSetup: Boolean,
        screens: OnsiteScreens = screens(),
    ) {
        composeRule.setContent {
            nav = rememberNavController()
            OnsiteTheme(appearance) { OnsiteNavHost(nav, showSetup, false, screens) }
        }
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    private fun assertOnBackground(slot: String) {
        val record = seen[slot]
        assertNotNull("the $slot slot was never shown", record)
        assertEquals("LocalContentColor in the $slot slot", record!!.onBackground, record.contentColor)
        assertEquals("a Text without colour in the $slot slot", record.onBackground, record.textColor)
    }

    private fun everyTabAndSetupGetTheOnBackgroundColour(appearance: Appearance) {
        show(appearance, showSetup = true)
        composeRule.waitForIdle()
        assertOnBackground("setup")
        composeRule.runOnUiThread { nav.navigate(Routes.HOME) }
        composeRule.waitForIdle()
        assertOnBackground("home")
        tap("nav_calendar")
        assertOnBackground("calendar")
        tap("nav_settings")
        assertOnBackground("settings")
    }

    @Test
    fun inTheDarkThemeEveryTabAndTheSetupGetTheOnBackgroundColour() = everyTabAndSetupGetTheOnBackgroundColour(dark)

    @Test
    fun inTheLightThemeEveryTabAndTheSetupGetTheOnBackgroundColour() = everyTabAndSetupGetTheOnBackgroundColour(light)

    private fun calendarTitleContrast(appearance: Appearance): Pair<Double, String> {
        val state = CalendarUiState(month = YearMonth.of(2026, 12), today = LocalDate.of(2026, 12, 22), visits = 5, target = 8)
        show(appearance, showSetup = false, screens = screens { modifier -> CalendarScreen(state, CalendarCallbacks(), modifier) })
        tap("nav_calendar")
        val title = composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        val layout = requireNotNull(title.textLayout()) { "the month title was not measured" }
        val background = onsiteColorScheme(appearance, isSystemDark = false).background
        val text = layout.layoutInput.style.color
        val (hi, lo) = listOf(text.luminance(), background.luminance()).sortedDescending()
        return (hi + CONTRAST_OFFSET) / (lo + CONTRAST_OFFSET) to layout.layoutInput.text.text
    }

    @Test
    fun theCalendarMonthTitleIsReadableInTheDarkTheme() {
        val (ratio, title) = calendarTitleContrast(dark)

        assertTrue("'$title' has a contrast of $ratio:1 on the dark background", ratio >= MIN_CONTRAST)
    }

    @Test
    fun theCalendarMonthTitleIsReadableInTheLightTheme() {
        val (ratio, title) = calendarTitleContrast(light)

        assertTrue("'$title' has a contrast of $ratio:1 on the light background", ratio >= MIN_CONTRAST)
    }

    private companion object {
        const val MIN_CONTRAST = 4.5
        const val CONTRAST_OFFSET = 0.05
    }
}
