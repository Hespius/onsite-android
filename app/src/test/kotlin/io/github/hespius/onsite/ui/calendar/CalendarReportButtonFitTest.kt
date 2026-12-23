package io.github.hespius.onsite.ui.calendar

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.ui.cutProblem
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import io.github.hespius.onsite.ui.wordSplitProblem
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

/**
 * R10 criterion 6: the report button is whole on the narrowest screen at the largest font: 320 dp wide, font scale 2.0, 3x density,
 * in Portuguese and English, in every state (Included, Locked with the badge, Unknown, Included in a future month: disabled).
 * Every text under the button is checked with cutProblem and wordSplitProblem and must lie inside the width of the screen; the
 * button is at least 48 dp high.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal abstract class CalendarReportButtonFitTestBase {
    @get:Rule
    val composeRule = createComposeRule()

    private fun state(
        report: ReportEntry,
        month: YearMonth = YearMonth.of(2026, 12),
    ) = CalendarUiState(month = month, today = LocalDate.of(2026, 12, 16), visits = 5, target = 8, report = report)

    private fun begin(state: CalendarUiState) {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, FONT_SCALE)) {
                OnsiteTheme { CalendarScreen(state, CalendarCallbacks()) }
            }
        }
    }

    private fun underButton(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap { underButton(it) }

    private fun check(report: ReportEntry, month: YearMonth = YearMonth.of(2026, 12)) {
        begin(state(report, month))
        val button = composeRule.onNodeWithTag(BUTTON).performScrollTo().assertHeightIsAtLeast(48.dp)
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().size.width
        val bounds = button.getBoundsInRoot()
        assertTrue("the button leaves the screen: $bounds", bounds.left >= 0.dp && bounds.right <= composeRule.onRoot().getBoundsInRoot().right)
        val texts =
            composeRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
                .fetchSemanticsNodes()
                .filter { node -> underButton(composeRule.onNodeWithTag(BUTTON, useUnmergedTree = true).fetchSemanticsNode()).any { it.id == node.id } }
        assertTrue("no text under the report button", texts.isNotEmpty())
        val problems = mutableListOf<String>()
        for (node in texts) {
            val shown = node.config[SemanticsProperties.Text].joinToString("") { it.text }
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val layout = layouts.firstOrNull()
            if (layout == null) {
                problems += "'$shown' was not measured"
                continue
            }
            cutProblem(shown, layout)?.let { problems += it }
            wordSplitProblem(layout)?.let { problems += it }
            if (node.boundsInRoot.left < -1f || node.boundsInRoot.right > rootWidth + 1f) problems += "'$shown' leaves the screen width"
        }
        assertTrue("texts of the report button are cut:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    @Test
    fun theButtonOnProIsWholeAtTheLargestFont() = check(ReportEntry.Included)

    @Test
    fun theButtonWithTheProBadgeIsWholeAtTheLargestFont() = check(ReportEntry.Locked)

    @Test
    fun theDisabledButtonWithAnUnknownPlanIsWholeAtTheLargestFont() = check(ReportEntry.Unknown)

    @Test
    fun theDisabledButtonOfAFutureMonthIsWholeAtTheLargestFont() = check(ReportEntry.Included, YearMonth.of(2027, 1))

    @Test
    fun theBadgeOfAFutureMonthIsWholeAtTheLargestFont() = check(ReportEntry.Locked, YearMonth.of(2027, 1))

    private companion object {
        const val FONT_SCALE = 2f
        const val BUTTON = "calendar_report_button"
    }
}

@Config(sdk = [34], qualifiers = "pt-w320dp-h640dp-xxhdpi")
internal class CalendarReportButtonFitPtTest : CalendarReportButtonFitTestBase()

@Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xxhdpi")
internal class CalendarReportButtonFitEnTest : CalendarReportButtonFitTestBase()
