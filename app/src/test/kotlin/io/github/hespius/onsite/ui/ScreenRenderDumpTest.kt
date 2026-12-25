package io.github.hespius.onsite.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.calendar.CalendarCallbacks
import io.github.hespius.onsite.ui.calendar.CalendarScreen
import io.github.hespius.onsite.ui.calendar.CalendarUiState
import io.github.hespius.onsite.ui.home.HomeCallbacks
import io.github.hespius.onsite.ui.home.HomeContent
import io.github.hespius.onsite.ui.home.HomeUiState
import io.github.hespius.onsite.ui.settings.office.OfficeCallbacks
import io.github.hespius.onsite.ui.settings.office.OfficeScreen
import io.github.hespius.onsite.ui.settings.office.OfficeUiState
import io.github.hespius.onsite.ui.setup.SetupCallbacks
import io.github.hespius.onsite.ui.setup.SetupScreen
import io.github.hespius.onsite.ui.setup.SetupUiState
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * Not a check: saves PNGs of the screens, through the app's real root, to `app/build/screen-renders/`, for a review to look at.
 * It does nothing, and is reported as skipped, unless it is asked for:
 *
 *     ONSITE_SCREEN_RENDERS=1 ./gradlew :app:testDebugUnitTest --tests "*ScreenRenderDumpTest" --rerun
 *
 * The files are `<screen>-<language>-<width>dp-font<scale>-<theme>.png`.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenRenderDumpTest(
    private val variant: String,
    private val qualifiers: String,
    private val fontScale: Float,
    private val theme: ThemeMode,
) {
    @get:Rule(order = 0)
    val device =
        object : ExternalResource() {
            override fun before() {
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
            }
        }

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    private lateinit var nav: NavHostController
    private lateinit var view: View

    private val office = OfficeLocation(-23.55052, -46.63331, 150)

    private val home =
        ProgressSnapshot(
            today = LocalDate.of(2026, 12, 24),
            current = PeriodProgress(Period.Month(YearMonth.of(2026, 12)), 5, 8, 8, 0),
            attendedThisMonth = 5,
            remainingWorkdays = 4,
            lastWeek = (14..18).map { DayVisit(LocalDate.of(2026, 12, it), visited = it % 2 == 0) },
        )

    private fun begin(showSetup: Boolean = false) {
        assumeTrue("set ONSITE_SCREEN_RENDERS=1 to save the PNGs", System.getenv("ONSITE_SCREEN_RENDERS") in listOf("1", "true"))
        val officeState = OfficeUiState(office = office, radius = 250)
        composeRule.setContent {
            view = LocalView.current
            nav = rememberNavController()
            OnsiteTheme(Appearance(theme, Appearance.DEFAULT.colorSource)) {
                OnsiteNavHost(
                    nav,
                    showSetup = showSetup,
                    detectionAtRisk = true,
                    screens =
                        blankScreens(
                            setup = { SetupScreen(SetupUiState(office = office), officeState, OfficeCallbacks(), SetupCallbacks()) },
                            home = { HomeContent(HomeUiState(home), HomeCallbacks()) },
                            calendar = {
                                val month = CalendarUiState(month = YearMonth.of(2027, 1), today = home.today, visits = 0)
                                CalendarScreen(month, CalendarCallbacks(), it)
                            },
                            office = { OfficeScreen(officeState, OfficeCallbacks(), onBack = {}) },
                        ),
                )
            }
        }
    }

    private fun go(route: String) {
        composeRule.runOnIdle { nav.navigate(route) }
    }

    private fun save(screen: String) {
        composeRule.waitForIdle()
        composeRule.runOnIdle {
            val root = view.rootView
            val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bitmap))
            val directory = File("build/screen-renders").absoluteFile.also { it.mkdirs() }
            File(directory, "$screen-$variant.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun homeWithTheLastWeek() {
        begin()
        save("home-top")
        composeRule.onNodeWithTag("home_last_week").performScrollTo()
        save("home-last-week")
    }

    @Test
    fun homeTiles() {
        begin()
        // To the top of the screen: performScrollTo stops with the tiles under the bottom pill.
        val top = composeRule.onNodeWithTag("home_tile_remaining").fetchSemanticsNode().positionInRoot.y
        composeRule.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, top - TILES_TOP) }
        save("home-tiles")
    }

    @Test
    fun calendarWithZeroVisits() {
        begin()
        go(Routes.CALENDAR)
        save("calendar-zero")
    }

    @Test
    fun setupOfficeStep() {
        begin(showSetup = true)
        save("setup-office-top")
        composeRule.onNodeWithTag("office_save_radius").performScrollTo()
        save("setup-office-radius")
    }

    @Test
    fun settingsOffice() {
        begin()
        go(Routes.OFFICE)
        save("settings-office-top")
        composeRule.onNodeWithTag("office_save_radius").performScrollTo()
        save("settings-office-radius")
    }

    @Test
    fun bottomPillOnSettings() {
        begin()
        go(Routes.SETTINGS)
        save("pill-settings")
    }

    companion object {
        private const val TILES_TOP = 32f

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun variants(): List<Array<Any>> =
            listOf("en-rUS" to "en", "pt-rBR" to "pt").flatMap { (language, short) ->
                listOf(
                    Triple("w411dp-h891dp-420dpi", "411dp", 1f),
                    Triple("w360dp-h780dp-xxhdpi", "360dp", 1.5f),
                    Triple("w320dp-h640dp-xhdpi", "320dp", 2f),
                ).flatMap { (screen, width, scale) ->
                    listOf(ThemeMode.LIGHT, ThemeMode.DARK).map { theme ->
                        val name = "$short-$width-font${scale.toString().removeSuffix(".0")}-${theme.name.lowercase()}"
                        val night = if (theme == ThemeMode.DARK) "night" else "notnight"
                        arrayOf<Any>(name, "$language-${screen.substringBeforeLast('-')}-$night-${screen.substringAfterLast('-')}", scale, theme)
                    }
                }
            }
    }
}
