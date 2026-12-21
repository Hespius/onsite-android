package io.github.hespius.onsite.ui.settings.detection

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.settings.detection:
 *  - `@Composable fun DetectionScreen(health: DetectionHealth, onFix: (DetectionItem) -> Unit,
 *    onOpenExplainer: () -> Unit, onBack: () -> Unit)` stateless, inside SubScreenScaffold; shows a
 *    DetectionStatusBlock (no onClick) and one row per item (titles = existing health_* strings, "Location",
 *    "Location all the time", "Notifications", "Unrestricted battery" and a new "Not paused" / "Não pausado"
 *    for NOT_PAUSED), each row testTag "detection_item_<DetectionItem.name>".
 *  - A failing row has a button "Fix" / "Corrigir" with testTag "fix_<DetectionItem.name>"; ok rows have none.
 *  - A link with testTag "open_explainer" (text e.g. "Why all the time?") calls onOpenExplainer.
 *  - `@Composable fun DetectionRoute(onBack: () -> Unit, ...)` (hiltViewModel, starts fixIntent, check() on
 *    ON_RESUME) is not covered here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class DetectionScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val perfect = DetectionHealth(true, true, true, true, true)

    private fun show(
        health: DetectionHealth,
        onFix: (DetectionItem) -> Unit = {},
        onOpenExplainer: () -> Unit = {},
        onBack: () -> Unit = {},
    ) = composeRule.setContent { OnsiteTheme { DetectionScreen(health, onFix, onOpenExplainer, onBack) } }

    @Test
    fun listsAllFiveItems() {
        show(perfect)

        DetectionItem.entries.forEach { composeRule.onNodeWithTag("detection_item_${it.name}").performScrollTo().assertIsDisplayed() }
    }

    @Test
    fun allOkShowsNoFixButton() {
        show(perfect)

        composeRule.onAllNodesWithText("Fix").assertCountEquals(0)
        DetectionItem.entries.forEach { composeRule.onNodeWithTag("fix_${it.name}").assertDoesNotExist() }
    }

    @Test
    fun onlyFailingItemsOfferFix() {
        show(perfect.copy(notifications = false, notPaused = false))

        composeRule.onNodeWithTag("fix_NOTIFICATIONS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("fix_NOT_PAUSED").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("fix_LOCATION").assertDoesNotExist()
        composeRule.onNodeWithTag("fix_BACKGROUND_LOCATION").assertDoesNotExist()
        composeRule.onNodeWithTag("fix_UNRESTRICTED_BATTERY").assertDoesNotExist()
        composeRule.onAllNodesWithText("Fix").assertCountEquals(2)
    }

    @Test
    fun fixCallsOnFixWithThatItem() {
        val fixed = mutableListOf<DetectionItem>()
        show(perfect.copy(unrestrictedBattery = false), onFix = { fixed += it })

        composeRule.onNodeWithTag("fix_UNRESTRICTED_BATTERY").performScrollTo().performClick()

        assertEquals(listOf(DetectionItem.UNRESTRICTED_BATTERY), fixed)
    }

    @Test
    fun showsTheStatusBlockForTheHealth() {
        show(perfect.copy(location = false))

        composeRule.onNodeWithText("Detection stopped").assertIsDisplayed()
        composeRule.onNode(hasText("4 of 5 items ok")).assertIsDisplayed()
    }

    @Test
    fun explainerLinkCallsOnOpenExplainer() {
        var opened = 0
        show(perfect.copy(backgroundLocation = false), onOpenExplainer = { opened++ })

        composeRule.onNodeWithTag("open_explainer").performScrollTo().performClick()

        assertEquals(1, opened)
    }

    @Test
    fun eachFixButtonIsItsOwnClickableNodeInTheMergedTree() {
        show(perfect.copy(backgroundLocation = false, notPaused = false))

        composeRule.onNodeWithTag("fix_BACKGROUND_LOCATION").performScrollTo().assertHasClickAction()
        composeRule.onNodeWithTag("fix_NOT_PAUSED").performScrollTo().assertHasClickAction()
    }

    @Test
    fun fixButtonDescriptionNamesTheItemItFixes() {
        show(perfect.copy(backgroundLocation = false))

        composeRule
            .onNodeWithTag("fix_BACKGROUND_LOCATION")
            .performScrollTo()
            .assert(
                SemanticsMatcher("contentDescription names the item") { node ->
                    node.config.getOrNull(SemanticsProperties.ContentDescription)
                        ?.any { it.contains("Location all the time", ignoreCase = true) } == true
                },
            )
    }

    @Test
    fun failingItemHintIsVisibleWithoutAnyTap() {
        show(perfect.copy(backgroundLocation = false))

        composeRule
            .onNodeWithText("Choose “Allow all the time” so detection works with the app closed.")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun hasNoShowDetailsToggle() {
        show(perfect.copy(backgroundLocation = false))

        composeRule.onAllNodesWithText("Show details", ignoreCase = true).assertCountEquals(0)
    }

    @Test
    fun backArrowCallsOnBack() {
        var backs = 0
        show(perfect, onBack = { backs++ })

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }
}
