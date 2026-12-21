package io.github.hespius.onsite.ui.home

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * In pt the plural category "one" covers 0, so a zero must never use the singular wording.
 * Expected: tile remaining label "idas faltando", workdays label "dias úteis restantes", count_of "de 0 idas".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "pt-rBR")
class HomeScreenPtTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun snapshot(
        attended: Int,
        target: Int,
        workdays: Int,
    ) = ProgressSnapshot(
        today = LocalDate.of(2026, 12, 16),
        current = PeriodProgress(Period.Month(YearMonth.of(2026, 12)), attended, target, target, 0),
        attendedThisMonth = attended,
        remainingWorkdays = workdays,
    )

    private fun show(snapshot: ProgressSnapshot) = composeRule.setContent { OnsiteTheme { HomeContent(HomeUiState(snapshot), HomeCallbacks()) } }

    @Test
    fun goalMetNeverSaysZeroIdaFaltando() {
        show(snapshot(attended = 8, target = 8, workdays = 5))

        composeRule.onAllNodesWithTextSub("ida faltando").assertCountEquals(0)
        composeRule.onNodeWithTag("home_tile_remaining").assert(hasAnyDescendant(hasText("idas faltando", substring = true)))
    }

    @Test
    fun zeroRemainingWorkdaysNeverSaysZeroDiaUtilRestante() {
        show(snapshot(attended = 5, target = 8, workdays = 0))

        composeRule.onAllNodesWithTextSub("dia útil restante").assertCountEquals(0)
        composeRule.onNodeWithTag("home_tile_workdays").assert(hasAnyDescendant(hasText("dias úteis restantes", substring = true)))
    }

    @Test
    fun aTargetOfZeroSaysDeZeroIdas() {
        show(snapshot(attended = 0, target = 0, workdays = 3))

        composeRule.onNodeWithTag("home_count_of", useUnmergedTree = true).assertTextEquals("de 0 idas")
    }

    @Test
    fun oneRemainingStillUsesTheSingular() {
        show(snapshot(attended = 7, target = 8, workdays = 1))

        composeRule.onNodeWithTag("home_tile_remaining").assert(hasAnyDescendant(hasText("ida faltando", substring = true)))
        composeRule.onNodeWithTag("home_tile_workdays").assert(hasAnyDescendant(hasText("dia útil restante", substring = true)))
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextSub(text: String) =
        onAllNodes(hasText(text, substring = true), useUnmergedTree = true)
}
