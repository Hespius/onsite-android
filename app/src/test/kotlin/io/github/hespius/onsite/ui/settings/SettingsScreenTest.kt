package io.github.hespius.onsite.ui.settings

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime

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
}
