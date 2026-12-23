package io.github.hespius.onsite.ui.report

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.MonthlyReport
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
import java.time.YearMonth

/**
 * R9 criterion 13: no text of the screen is cut, ellipsized or pushed out of the screen, in every state the screen can be in.
 * One composition per test: the state is swapped in place. Run in Portuguese and English, on a phone at its normal font and on a
 * 320 dp wide screen at font scale 2.0, always at 3x density (160 dpi would hide px/dp mistakes).
 *
 * The check reads every Text node of the unmerged tree (so also the calendar digits and the buttons' labels) and calls
 * cutProblem and wordSplitProblem (no word broken over two lines) on its text layout; it also fails when a text lies outside the width of the screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal abstract class ReportScreenFitTestBase(
    private val fontScale: Float,
) {
    @get:Rule
    val composeRule = createComposeRule()

    private val shown = mutableStateOf(state(ReportFixtures.monthlyReached))

    private fun state(
        report: MonthlyReport,
        canGoNext: Boolean = true,
        sharing: Boolean = false,
        shareFailed: Boolean = false,
    ) = ReportUiState(report.month, ReportContent.Ready(report), canGoNext, sharing, shareFailed)

    private fun plain(
        content: ReportContent,
        shareFailed: Boolean = false,
    ) = ReportUiState(YearMonth.of(2026, 9), content, canGoNext = true, shareFailed = shareFailed)

    private fun begin() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                OnsiteTheme(Appearance.DEFAULT) { ReportScreen(shown.value, noCallbacks()) }
            }
        }
    }

    /** Every problem of the nodes on screen; [measured] counts the texts whose layout could be read. */
    private fun problems(
        name: String,
        measured: IntArray,
    ): List<String> {
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().size.width
        val nodes = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        val found = mutableListOf<String>()
        for (node in nodes) {
            val text = node.config[SemanticsProperties.Text].joinToString("") { it.text }
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            layouts.firstOrNull()?.let { layout ->
                measured[0]++
                cutProblem(text, layout)?.let { found += "$name: $it" }
                wordSplitProblem(layout)?.let { found += "$name: $it" }
            }
            val bounds = node.boundsInRoot
            if (text.isNotBlank() && (bounds.left < -1f || bounds.right > rootWidth + 1f)) found += "$name: '$text' $bounds leaves the screen width $rootWidth"
        }
        return found
    }

    private fun check(states: List<Pair<String, ReportUiState>>) {
        shown.value = states.first().second
        begin()
        val found = mutableListOf<String>()
        val measured = intArrayOf(0)
        for ((name, state) in states) {
            composeRule.runOnIdle { shown.value = state }
            composeRule.waitForIdle()
            found += problems(name, measured)
        }
        assertTrue("no text was measured", measured[0] > states.size)
        assertTrue("texts are cut:\n${found.joinToString("\n")}", found.isEmpty())
    }

    @Test
    fun theReportsOfEveryKindOfGoalAreNotCut() =
        check(
            listOf(
                "monthly" to state(ReportFixtures.monthlyReached),
                "monthly, no next month" to state(ReportFixtures.monthlyReached, canGoNext = false),
                "weekly, six weeks" to state(ReportFixtures.worstCase),
                "monthly, longest lists" to state(ReportFixtures.worstCaseMonthly),
                "weekly, mixed results" to state(ReportFixtures.weeklyMixedResults),
                "mixed goal" to state(ReportFixtures.goalChangedMidMonth),
                "mixed, vacation, days off and ten holidays" to state(ReportFixtures.mixedWithVacationDaysOffAndManyHolidays),
                "no goal" to state(ReportFixtures.noGoal),
                "month in progress" to state(ReportFixtures.monthlyInProgress),
                "weekly in progress" to state(ReportFixtures.weeklyInProgress(ReportFixtures.days(12, 21, 22))),
                "weekly, vacation weeks" to state(ReportFixtures.weeklyTwoVacationWeeks),
            ),
        )

    @Test
    fun theMonthWithoutRecordsAndTheShareStatesAreNotCut() =
        check(
            listOf(
                "no records" to state(ReportFixtures.noRecords),
                "sharing" to state(ReportFixtures.monthlyReached, sharing = true),
                "share failed" to state(ReportFixtures.monthlyReached, shareFailed = true),
                "share failed on a month without records" to state(ReportFixtures.noRecords, shareFailed = true),
            ),
        )

    @Test
    fun theLockedLoadingAndFailedStatesAreNotCut() =
        check(
            listOf(
                "locked" to plain(ReportContent.Locked),
                "loading" to plain(ReportContent.Loading),
                "failed" to plain(ReportContent.Failed),
                "failed, share error left over" to plain(ReportContent.Failed, shareFailed = true),
            ),
        )
}

@Config(sdk = [34], qualifiers = "pt-w411dp-h891dp-xxhdpi")
internal class ReportScreenFitPhonePtTest : ReportScreenFitTestBase(fontScale = 1f)

@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
internal class ReportScreenFitPhoneEnTest : ReportScreenFitTestBase(fontScale = 1f)

@Config(sdk = [34], qualifiers = "pt-w320dp-h640dp-xxhdpi")
internal class ReportScreenFitSmallLargeFontPtTest : ReportScreenFitTestBase(fontScale = 2f)

@Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xxhdpi")
internal class ReportScreenFitSmallLargeFontEnTest : ReportScreenFitTestBase(fontScale = 2f)

// R10, item 8: the font scales a phone offers between "large" and "largest", on the narrowest screen.
@Config(sdk = [34], qualifiers = "pt-w320dp-h640dp-xxhdpi")
internal class ReportScreenFitSmall145PtTest : ReportScreenFitTestBase(fontScale = 1.45f)

@Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xxhdpi")
internal class ReportScreenFitSmall145EnTest : ReportScreenFitTestBase(fontScale = 1.45f)

@Config(sdk = [34], qualifiers = "pt-w320dp-h640dp-xxhdpi")
internal class ReportScreenFitSmall150PtTest : ReportScreenFitTestBase(fontScale = 1.5f)

@Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xxhdpi")
internal class ReportScreenFitSmall150EnTest : ReportScreenFitTestBase(fontScale = 1.5f)

private fun noCallbacks() =
    ReportCallbacks(
        onBack = {},
        onPreviousMonth = {},
        onNextMonth = {},
        onShare = {},
        onDismissError = {},
        onOpenPro = {},
        onRetry = {},
    )
