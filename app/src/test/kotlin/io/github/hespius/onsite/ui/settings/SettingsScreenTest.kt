package io.github.hespius.onsite.ui.settings

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.Holiday
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import io.github.hespius.onsite.ui.fake.FakeCheckDetection
import io.github.hespius.onsite.ui.fake.FakeConfigureOffice
import io.github.hespius.onsite.ui.fake.FakeManageGoalRules
import io.github.hespius.onsite.ui.fake.FakeManageHolidays
import io.github.hespius.onsite.ui.fake.FakeManagePreferences
import io.github.hespius.onsite.ui.fake.FakeObservePlan
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings:
 *  - `@Composable fun SettingsScreen(state: SettingsUiState, callbacks: SettingsCallbacks)` stateless
 *    (state type: see SettingsViewModelTest).
 *  - `data class SettingsCallbacks(onOpenOffice, onOpenGoals, onOpenNotifications, onOpenAppearance,
 *    onOpenPrivacy, onOpenDetection: () -> Unit)`, every lambda defaulting to a no-op.
 *  - `@Composable fun SettingsRoute(onOpenOffice, onOpenGoals, onOpenNotifications, onOpenAppearance,
 *    onOpenPrivacy, onOpenDetection: () -> Unit = {}, modifier: Modifier = Modifier)`: hiltViewModel, calls
 *    check() on ON_RESUME. The zero-arg `@Composable fun SettingsScreen()` overload kept for OnsiteApp.kt
 *    until T20 delegates to SettingsRoute().
 *  - Layout: DetectionStatusBlock (null health -> not shown; click -> onOpenDetection) on top, then a flat
 *    list of ListRows with testTags settings_row_office|goals|notifications|appearance|privacy|detection.
 *    Summaries (en): office "150 m" (radius, "Not set" when null), goal "8/month" or "3/week" (new strings
 *    "%1$d/month", "%1$d/week"; pt "/mês", "/semana"; blank when no rule), notifications = behind-schedule
 *    time formatted "HH:mm" e.g. "16:00" (24h in both locales).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class SettingsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val perfect = DetectionHealth(true, true, true, true, true)
    private val full =
        SettingsUiState(
            office = OfficeLocation(-23.5, -46.6, 150),
            goal = GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY),
            preferences = NotificationPreferences(behindScheduleTime = LocalTime.of(16, 0)),
            health = perfect,
        )

    private fun show(
        state: SettingsUiState = full,
        callbacks: SettingsCallbacks = SettingsCallbacks(),
    ) = composeRule.setContent { OnsiteTheme { SettingsScreen(state, callbacks) } }

    @Test
    fun officeRowSummarizesTheRadius() {
        show()

        composeRule.onNode(hasText("150 m").and(hasAnyAncestor(hasTestTag("settings_row_office")))).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun goalRowSummarizesAMonthlyTarget() {
        show()

        composeRule.onNode(hasText("8/month").and(hasAnyAncestor(hasTestTag("settings_row_goals")))).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun goalRowSummarizesAWeeklyTarget() {
        show(full.copy(goal = GoalRule(2, LocalDate.of(2026, 6, 1), 3, Cadence.WEEKLY)))

        composeRule.onNode(hasText("3/week").and(hasAnyAncestor(hasTestTag("settings_row_goals")))).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notificationsRowSummarizesTheBehindScheduleTime() {
        show()

        composeRule.onNode(hasText("16:00").and(hasAnyAncestor(hasTestTag("settings_row_notifications")))).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun officeRowSaysNotSetWithoutAnOffice() {
        show(full.copy(office = null))

        composeRule.onNode(hasText("Not set").and(hasAnyAncestor(hasTestTag("settings_row_office")))).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun allSixRowsAreListed() {
        show()

        listOf("office", "goals", "notifications", "appearance", "privacy", "detection").forEach {
            composeRule.onNodeWithTag("settings_row_$it").performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun eachRowCallsItsOwnCallback() {
        val calls = mutableListOf<String>()
        show(
            callbacks =
                SettingsCallbacks(
                    onOpenOffice = { calls += "office" },
                    onOpenGoals = { calls += "goals" },
                    onOpenNotifications = { calls += "notifications" },
                    onOpenAppearance = { calls += "appearance" },
                    onOpenPrivacy = { calls += "privacy" },
                    onOpenDetection = { calls += "detection" },
                ),
        )

        val order = listOf("office", "goals", "notifications", "appearance", "privacy", "detection")
        order.forEach { composeRule.onNodeWithTag("settings_row_$it").performScrollTo().performClick() }

        assertEquals(order, calls)
    }

    @Test
    fun statusBlockShowsHealthAndOpensDetection() {
        var opened = 0
        show(full.copy(health = perfect.copy(notPaused = false)), SettingsCallbacks(onOpenDetection = { opened++ }))

        composeRule.onNodeWithText("Detection at risk").assertIsDisplayed()
        composeRule.onNodeWithTag("detection_status_block").performClick()

        assertEquals(1, opened)
    }

    @Test
    fun statusBlockIsHiddenUntilHealthIsLoaded() {
        show(full.copy(health = null))

        composeRule.onNodeWithTag("detection_status_block").assertDoesNotExist()
    }

    // ---- T5: national holidays switch ----
    // Assumed API: SettingsUiState.holidaysEnabled: Boolean = true; SettingsCallbacks.onHolidaysChange: (Boolean) -> Unit;
    // SettingsViewModel.setHolidaysEnabled(Boolean); row tag "settings_row_holidays" on the toggleable node itself;
    // strings (en) "National holidays (Brazil)" / "Not counted as remaining workdays".

    private val holidaysTag = "settings_row_holidays"
    private val holidaysTitle = "National holidays (Brazil)"
    private val holidaysSummary = "Not counted as remaining workdays"

    private fun showWithViewModel(holidays: ManageHolidays) {
        val viewModel =
            SettingsViewModel(
                configureOffice = FakeConfigureOffice(),
                manageGoalRules = FakeManageGoalRules(),
                managePreferences = FakeManagePreferences(),
                manageHolidays = holidays,
                checkDetection = FakeCheckDetection(),
                clock = Clock.fixed(Instant.parse("2026-12-16T11:00:00Z"), ZoneId.of("UTC")),
                observePlan = FakeObservePlan(),
            )
        composeRule.setContent {
            OnsiteTheme {
                val state by viewModel.state.collectAsState()
                SettingsScreen(state, SettingsCallbacks(onHolidaysChange = { viewModel.setHolidaysEnabled(it) }))
            }
        }
    }

    @Test
    fun holidaysRowIsOnByDefaultWithTitleAndSummary() {
        show(SettingsUiState())

        composeRule.onNodeWithTag(holidaysTag).performScrollTo().assertIsDisplayed().assertIsOn()
        composeRule.onNodeWithText(holidaysTitle).assertIsDisplayed()
        composeRule.onNodeWithText(holidaysSummary).assertIsDisplayed()
    }

    @Test
    fun holidaysRowSitsRightBelowGoals() {
        show()

        val goals = composeRule.onNodeWithTag("settings_row_goals").getBoundsInRoot()
        val holidays = composeRule.onNodeWithTag(holidaysTag).getBoundsInRoot()
        val notifications = composeRule.onNodeWithTag("settings_row_notifications").getBoundsInRoot()

        assertTrue(goals.bottom <= holidays.top)
        assertTrue(holidays.bottom <= notifications.top)
    }

    @Test
    fun holidaysRowShowsOffWhenTheSettingIsOff() {
        show(full.copy(holidaysEnabled = false))

        composeRule.onNodeWithTag(holidaysTag).performScrollTo().assertIsOff()
    }

    @Test
    fun holidaysRowIsOneSwitchNodeReadingTitleSummaryAndStateTogether() {
        show()

        composeRule
            .onNodeWithTag(holidaysTag)
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assert(
                SemanticsMatcher("text has title and summary") { node ->
                    val texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
                    holidaysTitle in texts && holidaysSummary in texts
                },
            )
            .assertIsOn()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun tappingTheTitleCallsOnHolidaysChangeOnceWithFalse() {
        val calls = mutableListOf<Boolean>()
        show(callbacks = SettingsCallbacks(onHolidaysChange = { calls += it }))

        composeRule.onNodeWithText(holidaysTitle, useUnmergedTree = true).performScrollTo().performClick()

        assertEquals(listOf(false), calls)
    }

    @Test
    fun tappingTheSummaryCallsOnHolidaysChangeOnceWithFalse() {
        val calls = mutableListOf<Boolean>()
        show(callbacks = SettingsCallbacks(onHolidaysChange = { calls += it }))

        composeRule.onNodeWithText(holidaysSummary, useUnmergedTree = true).performScrollTo().performClick()

        assertEquals(listOf(false), calls)
    }

    @Test
    fun tappingAnOffRowAsksForOn() {
        val calls = mutableListOf<Boolean>()
        show(full.copy(holidaysEnabled = false), SettingsCallbacks(onHolidaysChange = { calls += it }))

        composeRule.onNodeWithTag(holidaysTag).performScrollTo().performClick()

        assertEquals(listOf(true), calls)
    }

    @Test
    fun tappingTheRowTurnsItOffAndTappingAgainTurnsItOn() {
        val holidays = FakeManageHolidays()
        showWithViewModel(holidays)

        composeRule.onNodeWithText(holidaysSummary, useUnmergedTree = true).performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(holidaysTag).assertIsOff()
        assertEquals(listOf(false), holidays.setEnabledCalls)

        composeRule.onNodeWithText(holidaysTitle, useUnmergedTree = true).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(holidaysTag).assertIsOn()
        assertEquals(listOf(false, true), holidays.setEnabledCalls)
    }

    @Test
    fun settingsRendersWhileTheHolidayFlowHasNotEmitted() {
        showWithViewModel(SilentManageHolidays())

        composeRule.onNodeWithTag("settings_row_office").assertIsDisplayed()
        composeRule.onNodeWithTag(holidaysTag).performScrollTo().assertIsDisplayed()
    }

    // ---- Pro plan (T6): SettingsUiState.showPro, SettingsCallbacks.onOpenPro, row tag "settings_row_pro", title "Onsite Pro" ----

    private val proTag = "settings_row_pro"

    @Test
    fun proRowIsShownWithItsTitleWhenShowProIsOn() {
        show(full.copy(showPro = true))

        composeRule.onNodeWithTag(proTag).performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText("Onsite Pro").and(hasAnyAncestor(hasTestTag(proTag)))).assertIsDisplayed()
    }

    @Test
    fun proRowDoesNotExistWhenShowProIsOff() {
        show(full.copy(showPro = false))

        composeRule.onNodeWithTag(proTag).assertDoesNotExist()
        composeRule.onNodeWithText("Onsite Pro").assertDoesNotExist()
    }

    @Test
    fun proRowDoesNotExistInTheDefaultState() {
        show(SettingsUiState())

        composeRule.onNodeWithTag(proTag).assertDoesNotExist()
    }

    @Test
    fun tappingTheProRowOpensProOnce() {
        var opened = 0
        show(full.copy(showPro = true), SettingsCallbacks(onOpenPro = { opened++ }))

        composeRule.onNodeWithTag(proTag).performScrollTo().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun tappingTheProTitleOpensPro() {
        var opened = 0
        show(full.copy(showPro = true), SettingsCallbacks(onOpenPro = { opened++ }))

        composeRule.onNodeWithText("Onsite Pro", useUnmergedTree = true).performScrollTo().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun proRowIsAtLeast48dpTall() {
        show(full.copy(showPro = true))

        composeRule.onNodeWithTag(proTag).performScrollTo().assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun theOtherRowsStillCallTheirCallbacksWhenProIsShown() {
        val calls = mutableListOf<String>()
        show(
            full.copy(showPro = true),
            SettingsCallbacks(onOpenOffice = { calls += "office" }, onOpenPro = { calls += "pro" }),
        )

        composeRule.onNodeWithTag("settings_row_office").performScrollTo().performClick()

        assertEquals(listOf("office"), calls)
    }

    @Test
    fun theProRowAppearsAndDisappearsWithThePlanWhileSettingsIsOpen() {
        val plans = FakeObservePlan(Plan.PRO)
        val viewModel =
            SettingsViewModel(
                configureOffice = FakeConfigureOffice(),
                manageGoalRules = FakeManageGoalRules(),
                managePreferences = FakeManagePreferences(),
                manageHolidays = FakeManageHolidays(),
                checkDetection = FakeCheckDetection(),
                clock = Clock.fixed(Instant.parse("2026-12-16T11:00:00Z"), ZoneId.of("UTC")),
                observePlan = plans,
            )
        composeRule.setContent {
            OnsiteTheme {
                val state by viewModel.state.collectAsState()
                SettingsScreen(state, SettingsCallbacks())
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(proTag).assertDoesNotExist()

        plans.emit(Plan.STANDARD)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(proTag).performScrollTo().assertIsDisplayed()

        plans.emit(Plan.PRO)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(proTag).assertDoesNotExist()
    }

    @Test
    fun theProRowNeverShowsWhileThePlanIsNotKnown() {
        val viewModel =
            SettingsViewModel(
                configureOffice = FakeConfigureOffice(),
                manageGoalRules = FakeManageGoalRules(),
                managePreferences = FakeManagePreferences(),
                manageHolidays = FakeManageHolidays(),
                checkDetection = FakeCheckDetection(),
                clock = Clock.fixed(Instant.parse("2026-12-16T11:00:00Z"), ZoneId.of("UTC")),
                observePlan = FakeObservePlan(initial = null),
            )
        composeRule.setContent {
            OnsiteTheme {
                val state by viewModel.state.collectAsState()
                SettingsScreen(state, SettingsCallbacks())
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("settings_row_office").assertIsDisplayed()
        composeRule.onNodeWithTag(proTag).assertDoesNotExist()
    }
}

/** Holiday port whose setting flow never emits, like a database that has not answered yet. */
private class SilentManageHolidays : ManageHolidays {
    override fun enabled(): Flow<Boolean> = flow { awaitCancellation() }

    override fun month(month: YearMonth): Flow<List<Holiday>> = flow { emit(emptyList()) }

    override suspend fun setEnabled(enabled: Boolean) = Unit
}
