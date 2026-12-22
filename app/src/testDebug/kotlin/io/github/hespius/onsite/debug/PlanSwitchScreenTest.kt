package io.github.hespius.onsite.debug

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.hespius.onsite.domain.model.Plan
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Hilt activity (PlanSwitchActivity) cannot be launched here: the project has no hilt-android-testing, so the
 * screen is a stateless composable and the activity only binds it to SwitchablePlanSource.
 *
 * Target API (implementer creates), package io.github.hespius.onsite.debug, in app/src/debug:
 *  - `@Composable fun PlanSwitchScreen(current: Plan, onSelect: (Plan) -> Unit)`: two options with the role of
 *    radio buttons, tags "plan_option_standard" and "plan_option_pro" (selectable; selected state exposed, selected
 *    iff it is [current]); clicking one calls onSelect with its plan. Labels: en "Standard" / "Pro",
 *    pt "Padrão" / "Pro". Strings in res/values and res/values-pt of the debug source set.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class PlanSwitchScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(
        initial: Plan,
        picked: MutableList<Plan> = mutableListOf(),
    ) {
        composeRule.setContent {
            var current by remember { mutableStateOf(initial) }
            PlanSwitchScreen(current = current, onSelect = {
                picked += it
                current = it
            })
        }
    }

    @Test
    fun theCurrentPlanIsShownAsSelected() {
        show(Plan.PRO)
        composeRule.onNodeWithTag("plan_option_pro").assertIsSelected()
        composeRule.onNodeWithTag("plan_option_standard").assertIsNotSelected()
    }

    @Test
    fun aStandardCurrentPlanSelectsTheStandardOption() {
        show(Plan.STANDARD)
        composeRule.onNodeWithTag("plan_option_standard").assertIsSelected()
        composeRule.onNodeWithTag("plan_option_pro").assertIsNotSelected()
    }

    @Test
    fun pickingTheOtherPlanReportsItAndMovesTheSelection() {
        val picked = mutableListOf<Plan>()
        show(Plan.PRO, picked)
        composeRule.onNodeWithTag("plan_option_standard").performClick()
        assertEquals(listOf(Plan.STANDARD), picked)
        composeRule.onNodeWithTag("plan_option_standard").assertIsSelected()
        composeRule.onNodeWithTag("plan_option_pro").assertIsNotSelected()
    }

    @Test
    fun optionsAreLabelledInEnglish() {
        show(Plan.PRO)
        composeRule.onNode(hasText("Standard")).assertIsDisplayed()
        composeRule.onNode(hasText("Pro")).assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "pt-w411dp-h891dp")
class PlanSwitchScreenPtTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun optionsAreLabelledInPortuguese() {
        composeRule.setContent { PlanSwitchScreen(current = Plan.PRO, onSelect = {}) }
        composeRule.onNode(hasText("Padrão")).assertIsDisplayed()
        composeRule.onNode(hasText("Pro")).assertIsDisplayed()
    }
}
