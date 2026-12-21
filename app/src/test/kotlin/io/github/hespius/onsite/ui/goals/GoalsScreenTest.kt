package io.github.hespius.onsite.ui.goals

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * Target API (implementer creates):
 *  - `@Composable fun GoalsScreen(state: GoalsUiState, callbacks: GoalsCallbacks, onBack: () -> Unit)` stateless.
 *  - `data class GoalsCallbacks(onAdd, onCadence: (Cadence), onIncrement, onDecrement, onStartChange: (LocalDate),
 *    onConfirmAdd, onDismissAdd, onRequestRemove: (Long), onConfirmRemove, onCancelRemove)`, every lambda
 *    defaulting to a no-op.
 *  - `@Composable fun AddGoalSheet(draft: GoalDraft, callbacks: GoalsCallbacks)`, shown by GoalsScreen when
 *    state.draft != null.
 *  - Each rule row has testTag "goal_rule_<id>"; the rule in force also shows the text "In force"/"Em vigor"
 *    (inside that row) and a testTag "goal_in_force". Delete button contentDescription "Delete goal"/"Excluir meta"
 *    (existing goals_delete). Stepper buttons: contentDescription containing "Decrease"/"Diminuir" and
 *    "Increase"/"Aumentar" (never the raw "-"/"+"). The removal dialog has testTag "confirm_remove_dialog" with a
 *    confirm button testTag "confirm_remove" and a cancel button testTag "cancel_remove".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GoalsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val first = GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY)
    private val second = GoalRule(2, LocalDate.of(2026, 6, 1), 3, Cadence.WEEKLY)

    private fun state(
        draft: GoalDraft? = null,
        pending: GoalRule? = null,
    ) = GoalsUiState(
        rules = listOf(second, first),
        inForceId = 2L,
        draft = draft,
        pendingRemoval = pending,
    )

    private fun show(
        state: GoalsUiState,
        callbacks: GoalsCallbacks = GoalsCallbacks(),
        onBack: () -> Unit = {},
    ) = composeRule.setContent { OnsiteTheme { GoalsScreen(state, callbacks, onBack) } }

    @Test
    fun marksOnlyTheRuleInForce() {
        show(state())

        composeRule.onAllNodesWithTag("goal_in_force", useUnmergedTree = true).assertCountEquals(1)
        composeRule
            .onNode(
                hasText("In force", ignoreCase = true).and(hasAnyAncestor(hasTestTag("goal_rule_2"))),
                useUnmergedTree = true,
            ).assertIsDisplayed()
        composeRule
            .onAllNodes(
                hasText("In force", ignoreCase = true).and(hasAnyAncestor(hasTestTag("goal_rule_1"))),
                useUnmergedTree = true,
            ).assertCountEquals(0)
    }

    @Test
    fun backArrowCallsOnBack() {
        var backs = 0
        show(state(), onBack = { backs++ })

        composeRule.onNodeWithContentDescription("Back").performClick()

        assertEquals(1, backs)
    }

    @Test
    fun stepperButtonsHaveTranslatedContentDescriptions() {
        show(state(draft = GoalDraft(Cadence.MONTHLY, 8, LocalDate.of(2026, 12, 1), GoalRule.MAX_PER_MONTH)))

        composeRule.onNode(hasContentDescription("Decrease", substring = true, ignoreCase = true)).assertIsDisplayed()
        composeRule.onNode(hasContentDescription("Increase", substring = true, ignoreCase = true)).assertIsDisplayed()
    }

    @Test
    fun stepperButtonsCallTheirCallbacks() {
        var up = 0
        var down = 0
        show(
            state(draft = GoalDraft(Cadence.MONTHLY, 8, LocalDate.of(2026, 12, 1), GoalRule.MAX_PER_MONTH)),
            GoalsCallbacks(onIncrement = { up++ }, onDecrement = { down++ }),
        )

        composeRule.onNode(hasContentDescription("Increase", substring = true, ignoreCase = true)).performClick()
        composeRule.onNode(hasContentDescription("Decrease", substring = true, ignoreCase = true)).performClick()

        assertEquals(1, up)
        assertEquals(1, down)
    }

    @Test
    fun deleteAsksForConfirmationInsteadOfRemoving() {
        var requested: Long? = null
        show(state(), GoalsCallbacks(onRequestRemove = { requested = it }))

        composeRule
            .onNode(
                hasContentDescription("Delete goal", ignoreCase = true).and(hasAnyAncestor(hasTestTag("goal_rule_1"))),
                useUnmergedTree = true,
            ).performClick()

        assertEquals(1L, requested)
    }

    @Test
    fun showsConfirmationDialogWhenARemovalIsPending() {
        var confirmed = 0
        var cancelled = 0
        show(state(pending = first), GoalsCallbacks(onConfirmRemove = { confirmed++ }, onCancelRemove = { cancelled++ }))

        composeRule.onNodeWithTag("confirm_remove_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_remove").performClick()
        assertEquals(1, cancelled)
        assertEquals(0, confirmed)
        composeRule.onNodeWithTag("confirm_remove").performClick()
        assertEquals(1, confirmed)
    }

    @Test
    fun showsNoConfirmationDialogWhenNothingIsPending() {
        show(state())

        composeRule.onAllNodesWithTag("confirm_remove_dialog").assertCountEquals(0)
    }
}
