package io.github.hespius.onsite.ui.settings.detection

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.detection:
 *  - `@Composable fun DetectionStatusBlock(health: DetectionHealth, modifier: Modifier = Modifier,
 *    onClick: (() -> Unit)? = null)`, stateless, root testTag "detection_status_block"; it is clickable only
 *    when onClick != null.
 *  - Strings (en / pt): "N of 5 items ok" / "N de 5 itens ok" (plural-free, N = 5 - failing.size);
 *    "Detection stopped" / "Detecção parada" only when !canDetect; "Detection at risk" / "Detecção em risco"
 *    when canDetect but any item fails; the calm state (all ok) shows neither title (its own calm title must
 *    differ from both).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DetectionStatusBlockTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val perfect = DetectionHealth(true, true, true, true, true)

    private fun show(
        health: DetectionHealth,
        onClick: (() -> Unit)? = null,
    ) = composeRule.setContent { OnsiteTheme { DetectionStatusBlock(health, onClick = onClick) } }

    @Test
    fun allOkIsCalmAndCountsFiveOfFive() {
        show(perfect)

        composeRule.onNodeWithText("5 of 5 items ok").assertIsDisplayed()
        composeRule.onNodeWithText("Detection stopped").assertDoesNotExist()
        composeRule.onNodeWithText("Detection at risk").assertDoesNotExist()
    }

    @Test
    fun onlyBackgroundLocationFailingIsStoppedBecauseVisitsCannotBeDetected() {
        show(perfect.copy(backgroundLocation = false))

        composeRule.onNodeWithText("Detection stopped").assertIsDisplayed()
        composeRule.onNodeWithText("4 of 5 items ok").assertIsDisplayed()
    }

    @Test
    fun onlyLocationFailingIsStopped() {
        show(perfect.copy(location = false))

        composeRule.onNodeWithText("Detection stopped").assertIsDisplayed()
        composeRule.onNodeWithText("4 of 5 items ok").assertIsDisplayed()
    }

    @Test
    fun onlyNotPausedFailingIsAtRiskNotStopped() {
        show(perfect.copy(notPaused = false))

        composeRule.onNodeWithText("Detection at risk").assertIsDisplayed()
        composeRule.onNodeWithText("Detection stopped").assertDoesNotExist()
        composeRule.onNodeWithText("4 of 5 items ok").assertIsDisplayed()
    }

    @Test
    fun notificationsAndBatteryFailingIsAtRiskWithThreeOfFive() {
        show(perfect.copy(notifications = false, unrestrictedBattery = false))

        composeRule.onNodeWithText("Detection at risk").assertIsDisplayed()
        composeRule.onNodeWithText("3 of 5 items ok").assertIsDisplayed()
    }

    @Test
    fun everythingFailingIsStoppedWithZeroOfFive() {
        show(DetectionHealth(false, false, false, false, false))

        composeRule.onNodeWithText("Detection stopped").assertIsDisplayed()
        composeRule.onNodeWithText("0 of 5 items ok").assertIsDisplayed()
    }

    @Test
    fun tappingTheBlockCallsOnClick() {
        var clicks = 0
        show(perfect.copy(notPaused = false)) { clicks++ }

        composeRule.onNodeWithTag("detection_status_block").performClick()

        assertEquals(1, clicks)
    }
}
