package io.github.hespius.onsite.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui, file OnsiteNavHost.kt:
 *  - `class OnsiteScreens(` every member a @Composable lambda; production OnsiteApp supplies the real screens:
 *      setup: (onFinish: () -> Unit) -> Unit
 *      home: (onOpenGoals: () -> Unit, onOpenSettings: () -> Unit, onOpenDetection: () -> Unit, onOpenOffice: () -> Unit) -> Unit
 *      calendar: (modifier: Modifier) -> Unit
 *      settings: (onOpenOffice, onOpenGoals, onOpenNotifications, onOpenAppearance, onOpenPrivacy, onOpenDetection: () -> Unit,
 *                 modifier: Modifier) -> Unit
 *      goals, office, notifications, privacy, detection, pro: (onBack: () -> Unit) -> Unit
 *      appearance: (onBack: () -> Unit, onOpenPro: () -> Unit) -> Unit   (T7)
 *    `)` (named constructor parameters with those exact names).
 *  - `@Composable fun OnsiteNavHost(navController: NavHostController, showSetup: Boolean, detectionAtRisk: Boolean,
 *      screens: OnsiteScreens, modifier: Modifier = Modifier)`: graph start = Routes.SETUP if showSetup else Routes.HOME;
 *    draws the floating pill (only on the 3 tab destinations) with tags nav_home, nav_calendar, nav_settings and, when
 *    detectionAtRisk, nav_settings_badge. Setup onFinish navigates Home with popUpTo(Setup){inclusive}, idempotent.
 *    Sub-screen onBack is guarded (a second call before recomposition is a no-op, never pops past the tab).
 *    Home onOpenSettings selects the Settings tab; Home onOpenGoals/Detection/Office push Routes.GOALS/DETECTION/OFFICE
 *    over Home. Settings onOpenX push Routes.X over Settings.
 *  - T6: OnsiteScreens.settings gains `onOpenPro` after onOpenDetection (before modifier) and a new member
 *    `pro: (onBack: () -> Unit) -> Unit`; Routes.PRO = "settings/pro"; Settings onOpenPro pushes Routes.PRO over Settings.
 *  - `fun NavHostController.openDeepLink(route: String)`: Settings tab selected, then route pushed on top of it.
 *  - `fun detectionAtRisk(health: DetectionHealth?): Boolean` (see DeepLinksTest). Routes/DeepLinks in OnsiteRoutes.kt.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class OnsiteNavigationTest {
    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var nav: NavHostController
    private var finishSetup: () -> Unit = {}
    private var goalsBack: () -> Unit = {}
    private var detectionBack: () -> Unit = {}
    private var proBack: () -> Unit = {}

    private fun label(
        tag: String,
        vararg actions: Pair<String, () -> Unit>,
    ): @Composable () -> Unit =
        {
            Column(Modifier.testTag(tag)) {
                Text(tag)
                actions.forEach { (name, run) -> Text(name, Modifier.testTag("$tag.$name").clickable { run() }) }
            }
        }

    private val screens =
        OnsiteScreens(
            setup = { onFinish ->
                finishSetup = onFinish
                label("screen_setup", "finish" to onFinish)()
            },
            home = { goals, settings, detection, office ->
                label("screen_home", "goals" to goals, "settings" to settings, "detection" to detection, "office" to office)()
            },
            calendar = { _ ->
                var counter by rememberSaveable { mutableIntStateOf(0) }
                Column(Modifier.testTag("screen_calendar")) {
                    Text("count=$counter", Modifier.testTag("calendar_counter").clickable { counter++ })
                }
            },
            settings = { office, goals, notifications, appearance, privacy, detection, pro, _ ->
                label(
                    "screen_settings",
                    "office" to office,
                    "goals" to goals,
                    "notifications" to notifications,
                    "appearance" to appearance,
                    "privacy" to privacy,
                    "detection" to detection,
                    "pro" to pro,
                )()
            },
            goals = { onBack ->
                goalsBack = onBack
                label("screen_goals", "back" to onBack)()
            },
            office = { onBack -> label("screen_office", "back" to onBack)() },
            notifications = { onBack -> label("screen_notifications", "back" to onBack)() },
            privacy = { onBack -> label("screen_privacy", "back" to onBack)() },
            appearance = { onBack, onOpenPro ->
                var draft by rememberSaveable { mutableIntStateOf(0) }
                Column(Modifier.testTag("screen_appearance")) {
                    Text("draft=$draft", Modifier.testTag("appearance_draft").clickable { draft++ })
                    Text("back", Modifier.testTag("screen_appearance.back").clickable { onBack() })
                    Text("pro", Modifier.testTag("screen_appearance.pro").clickable { onOpenPro() })
                }
            },
            detection = { onBack ->
                detectionBack = onBack
                label("screen_detection", "back" to onBack)()
            },
            pro = { onBack ->
                proBack = onBack
                label("screen_pro", "back" to onBack)()
            },
        )

    private fun show(
        showSetup: Boolean = false,
        atRisk: Boolean = false,
    ) {
        composeRule.setContent {
            nav = rememberNavController()
            OnsiteTheme { OnsiteNavHost(nav, showSetup, atRisk, screens) }
        }
    }

    private fun currentRoute(): String? {
        var r: String? = null
        composeRule.runOnUiThread { r = nav.currentDestination?.route }
        return r
    }

    private fun backStackRoutes(): List<String?> {
        var l: List<String?> = emptyList()
        composeRule.runOnUiThread { l = nav.currentBackStack.value.map { it.destination.route } }
        return l
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun startsOnSetupWhenNoOfficeIsConfigured() {
        show(showSetup = true)

        composeRule.onNodeWithTag("screen_setup").assertIsDisplayed()
        assertEquals(Routes.SETUP, currentRoute())
    }

    @Test
    fun startsOnHomeWhenSetupIsNotNeeded() {
        show(showSetup = false)

        composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun finishingSetupOpensHomeAndSetupLeavesTheBackStack() {
        show(showSetup = true)

        tap("screen_setup.finish")

        composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
        assertFalse(backStackRoutes().contains(Routes.SETUP))
    }

    @Test
    fun finishingSetupTwiceIsANoOp() {
        show(showSetup = true)

        composeRule.runOnUiThread {
            finishSetup()
            finishSetup()
        }
        composeRule.waitForIdle()

        assertEquals(Routes.HOME, currentRoute())
        assertEquals(1, backStackRoutes().count { it == Routes.HOME })
        assertFalse(backStackRoutes().contains(Routes.SETUP))
    }

    @Test
    fun theThreeTabsSwitchBetweenHomeCalendarAndSettings() {
        show()

        tap("nav_calendar")
        composeRule.onNodeWithTag("screen_calendar").assertIsDisplayed()
        tap("nav_settings")
        composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()
        tap("nav_home")
        composeRule.onNodeWithTag("screen_home").assertIsDisplayed()
    }

    @Test
    fun switchingTabsPreservesTheStateOfTheTabYouLeft() {
        show()
        tap("nav_calendar")
        tap("calendar_counter")
        tap("calendar_counter")

        tap("nav_settings")
        tap("nav_calendar")

        composeRule.onNodeWithTag("calendar_counter").assertIsDisplayed()
        composeRule.onNodeWithTag("calendar_counter").assertTextEquals("count=2")
    }

    @Test
    fun homeSettingsShortcutSelectsTheSettingsTab() {
        show()

        tap("screen_home.settings")

        assertEquals(Routes.SETTINGS, currentRoute())
    }

    @Test
    fun pillIsOnlyShownOnTabDestinations() {
        show()
        composeRule.onNodeWithTag("nav_settings").assertIsDisplayed()

        tap("screen_home.goals")

        composeRule.onNodeWithTag("nav_settings").assertDoesNotExist()
    }

    @Test
    fun goalsDeepLinkOpensGoalsWithSettingsUnderneath() {
        show()

        composeRule.runOnUiThread { nav.openDeepLink(DeepLinks.parse("onsite://settings/goals")!!) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("screen_goals").assertIsDisplayed()
        tap("screen_goals.back")
        assertEquals(Routes.SETTINGS, currentRoute())
    }

    @Test
    fun detectionDeepLinkOpensDetectionWithSettingsUnderneath() {
        show()

        composeRule.runOnUiThread { nav.openDeepLink(Routes.DETECTION) }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("screen_detection").assertIsDisplayed()
        tap("screen_detection.back")
        assertEquals(Routes.SETTINGS, currentRoute())
    }

    @Test
    fun backFromASubScreenOpenedInSettingsReturnsToSettings() {
        show()
        tap("nav_settings")
        tap("screen_settings.appearance")

        tap("screen_appearance.back")

        assertEquals(Routes.SETTINGS, currentRoute())
    }

    @Test
    fun backFromDetectionOpenedFromHomeReturnsToHome() {
        show()
        tap("screen_home.detection")

        tap("screen_detection.back")

        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun backFromOfficeOpenedFromHomeReturnsToHome() {
        show()
        tap("screen_home.office")

        tap("screen_office.back")

        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun backFromGoalsOpenedFromHomeReturnsToHome() {
        show()
        tap("screen_home.goals")

        tap("screen_goals.back")

        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun doubleBackFromASubScreenStaysOnTheTab() {
        show()
        tap("nav_settings")
        tap("screen_settings.goals")

        composeRule.runOnUiThread {
            goalsBack()
            goalsBack()
        }
        composeRule.waitForIdle()

        assertEquals(Routes.SETTINGS, currentRoute())
        composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()
    }

    @Test
    fun doubleBackFromDetectionOpenedFromHomeStaysOnHome() {
        show()
        tap("screen_home.detection")

        composeRule.runOnUiThread {
            detectionBack()
            detectionBack()
        }
        composeRule.waitForIdle()

        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun settingsBadgeShownWhenDetectionIsAtRisk() {
        show(atRisk = true)

        composeRule.onNodeWithTag("nav_settings_badge").assertIsDisplayed()
    }

    @Test
    fun settingsBadgeHiddenWhenDetectionIsHealthy() {
        show(atRisk = false)

        composeRule.onNodeWithTag("nav_settings_badge").assertDoesNotExist()
    }

    // ---- Pro plan (T6) ----

    @Test
    fun theProRouteIsASettingsSubRoute() {
        assertEquals("settings/pro", Routes.PRO)
    }

    @Test
    fun settingsProRowOpensTheProScreen() {
        show()
        tap("nav_settings")

        tap("screen_settings.pro")

        composeRule.onNodeWithTag("screen_pro").assertIsDisplayed()
        assertEquals(Routes.PRO, currentRoute())
    }

    @Test
    fun backFromProOpenedInSettingsReturnsToSettings() {
        show()
        tap("nav_settings")
        tap("screen_settings.pro")

        tap("screen_pro.back")

        assertEquals(Routes.SETTINGS, currentRoute())
        composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()
    }

    @Test
    fun backFromProOpenedFromAnotherScreenReturnsToThatScreen() {
        show()
        composeRule.runOnUiThread { nav.navigate(Routes.PRO) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screen_pro").assertIsDisplayed()

        tap("screen_pro.back")

        assertEquals(Routes.HOME, currentRoute())
    }

    @Test
    fun doubleBackFromProStaysOnSettings() {
        show()
        tap("nav_settings")
        tap("screen_settings.pro")

        composeRule.runOnUiThread {
            proBack()
            proBack()
        }
        composeRule.waitForIdle()

        assertEquals(Routes.SETTINGS, currentRoute())
        composeRule.onNodeWithTag("screen_settings").assertIsDisplayed()
    }

    @Test
    fun pillIsHiddenOnTheProScreen() {
        show()
        tap("nav_settings")

        tap("screen_settings.pro")

        composeRule.onNodeWithTag("nav_settings").assertDoesNotExist()
    }

    // ---- Pro plan (T7): Pro opened from Appearance ----

    private fun openAppearance() {
        show()
        tap("nav_settings")
        tap("screen_settings.appearance")
    }

    @Test
    fun appearanceOpensTheProScreenOverAppearance() {
        openAppearance()

        tap("screen_appearance.pro")

        composeRule.onNodeWithTag("screen_pro").assertIsDisplayed()
        assertEquals(Routes.PRO, currentRoute())
        assertEquals(listOf(Routes.SETTINGS, Routes.APPEARANCE, Routes.PRO), backStackRoutes().filterNotNull().takeLast(3))
    }

    @Test
    fun backFromProOpenedInAppearanceReturnsToAppearanceWithTheDraftKept() {
        openAppearance()
        tap("appearance_draft")
        tap("appearance_draft")

        tap("screen_appearance.pro")
        tap("screen_pro.back")

        assertEquals(Routes.APPEARANCE, currentRoute())
        composeRule.onNodeWithTag("appearance_draft").assertTextEquals("draft=2")
    }

    @Test
    fun doubleBackFromProOpenedInAppearanceStaysOnAppearance() {
        openAppearance()
        tap("screen_appearance.pro")

        composeRule.runOnUiThread {
            proBack()
            proBack()
        }
        composeRule.waitForIdle()

        assertEquals(Routes.APPEARANCE, currentRoute())
        composeRule.onNodeWithTag("screen_appearance").assertIsDisplayed()
    }

    @Test
    fun backFromAppearanceAfterVisitingProReturnsToSettings() {
        openAppearance()
        tap("screen_appearance.pro")
        tap("screen_pro.back")

        tap("screen_appearance.back")

        assertEquals(Routes.SETTINGS, currentRoute())
    }
}
