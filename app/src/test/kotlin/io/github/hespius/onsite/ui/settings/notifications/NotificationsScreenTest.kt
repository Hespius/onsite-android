package io.github.hespius.onsite.ui.settings.notifications

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.notifications:
 *  - `@Composable fun NotificationsScreen(state: NotificationsUiState, callbacks: NotificationsCallbacks, onBack: () -> Unit)`.
 *  - `data class NotificationsCallbacks(onNotifyPresence: (Boolean) -> Unit, onNotifyBehindSchedule: (Boolean) -> Unit,
 *    onBehindScheduleTime: (LocalTime) -> Unit)`, defaulting to no-ops.
 *  - Test tags: "notify_presence_switch", "notify_behind_switch", "behind_time_row" (shows the time, e.g. "4:00" for 16:00
 *    in the default en-US short style, so the test only checks the hour/minute digits "16:00" or "4:00").
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        preferences: NotificationPreferences,
        callbacks: NotificationsCallbacks = NotificationsCallbacks(),
        onBack: () -> Unit = {},
    ) = composeRule.setContent { OnsiteTheme { NotificationsScreen(NotificationsUiState(preferences), callbacks, onBack) } }

    @Test
    fun timeRowShowsTheBehindScheduleTime() {
        show(NotificationPreferences(behindScheduleTime = LocalTime.of(16, 0)))

        composeRule.onNodeWithTag("behind_time_row").assertTextContains("4:00", substring = true)
    }

    @Test
    fun presenceSwitchReportsTheNewValue() {
        var value: Boolean? = null
        show(NotificationPreferences(notifyPresence = true), NotificationsCallbacks(onNotifyPresence = { value = it }))

        composeRule.onNodeWithTag("notify_presence_switch").performClick()

        assertEquals(false, value)
    }

    @Test
    fun backArrowCallsOnBack() {
        var backs = 0
        show(NotificationPreferences(), onBack = { backs++ })

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }
}
