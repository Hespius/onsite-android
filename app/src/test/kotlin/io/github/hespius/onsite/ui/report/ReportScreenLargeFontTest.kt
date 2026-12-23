package io.github.hespius.onsite.ui.report

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.ui.textLayout
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import io.github.hespius.onsite.ui.wordSplitProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/**
 * R9 rework 1, items 6 and 7, on the smallest screen at the largest font: 320 x 640 dp, font scale 2.0, 3x density, in Portuguese
 * and English.
 *
 *  6. The month label never breaks a word over two lines (cutProblem does not see that), for each of the twelve months, the longest
 *     names among them.
 *  7. The fixed parts (title, month row, share bar) leave at least 40% of the height to the scrolling content, also when the share
 *     error is shown and while sharing; the Share button is visible without scrolling; the hint and the error are reachable (they may
 *     scroll with the content); and an error that appears is on screen without scrolling by hand.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal abstract class ReportScreenLargeFontTestBase(
    private val words: ReportScreenWords,
) {
    @get:Rule
    val composeRule = createComposeRule()

    private val footer = ReportTexts(ApplicationProvider.getApplicationContext()).string(R.string.report_footer)
    private val shown = mutableStateOf(ready(ReportFixtures.monthlyReached))

    private fun ready(
        report: MonthlyReport,
        sharing: Boolean = false,
        shareFailed: Boolean = false,
    ) = ReportUiState(report.month, ReportContent.Ready(report), canGoNext = true, sharing = sharing, shareFailed = shareFailed)

    private fun begin(state: ReportUiState) {
        shown.value = state
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, FONT_SCALE)) {
                OnsiteTheme(Appearance.DEFAULT) { ReportScreen(shown.value, ReportCallbacks()) }
            }
        }
    }

    private fun update(state: ReportUiState) {
        composeRule.runOnIdle { shown.value = state }
        composeRule.waitForIdle()
    }

    // ------------------------------------------------------------------------------------------ item 6: the month label

    @Test
    fun noMonthNameIsBrokenOverTwoLinesInTheMonthLabel() {
        begin(ReportUiState(YearMonth.of(2026, 1), ReportContent.Loading, canGoNext = true))
        val problems = mutableListOf<String>()
        for (month in 1..MONTHS) {
            update(ReportUiState(YearMonth.of(2026, month), ReportContent.Loading, canGoNext = true))
            val layout = composeRule.onNodeWithTag(MONTH).textLayout()
            assertNotNull("the month label of month $month has no text layout", layout)
            wordSplitProblem(layout!!)?.let { problems += it }
        }
        assertTrue("a month name is split:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    // ------------------------------------------------------------------------------------------ item 7: room for the content

    private fun rootHeight() = composeRule.onRoot().getBoundsInRoot().let { it.bottom - it.top }

    /** The node that scrolls the body of the screen. */
    private fun scrollContainer(): SemanticsNode {
        val nodes = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).fetchSemanticsNodes()
        assertTrue("no scrolling container on the screen", nodes.isNotEmpty())
        return nodes.maxByOrNull { it.size.height }!!
    }

    private fun assertContentKeepsAtLeast40Percent(
        name: String,
        state: ReportUiState,
    ) {
        update(state)
        val scrolling = scrollContainer().size.height.toFloat()
        val total = composeRule.onRoot().fetchSemanticsNode().size.height.toFloat()
        assertTrue(
            "$name: the scrolling content has ${(scrolling / total * PERCENT).toInt()}% of the height, under 40%",
            scrolling >= total * MIN_CONTENT_SHARE,
        )
    }

    @Test
    fun theFixedPartsLeaveAtLeast40PercentOfTheHeightToTheScrollingContent() {
        begin(ready(ReportFixtures.monthlyReached))
        assertContentKeepsAtLeast40Percent("ready", ready(ReportFixtures.monthlyReached))
        assertContentKeepsAtLeast40Percent("sharing", ready(ReportFixtures.monthlyReached, sharing = true))
        assertContentKeepsAtLeast40Percent("no records", ready(ReportFixtures.noRecords))
    }

    @Test
    fun theFixedPartsLeaveAtLeast40PercentOfTheHeightWhenTheShareErrorIsShown() {
        begin(ready(ReportFixtures.monthlyReached, shareFailed = true))
        assertContentKeepsAtLeast40Percent("share failed", ready(ReportFixtures.monthlyReached, shareFailed = true))
        assertContentKeepsAtLeast40Percent("share failed, no records", ready(ReportFixtures.noRecords, shareFailed = true))
        assertContentKeepsAtLeast40Percent("share failed, worst case", ready(ReportFixtures.worstCase, shareFailed = true))
    }

    private fun assertWholeOnScreen(tag: String) {
        val bounds = composeRule.onNodeWithTag(tag).getBoundsInRoot()
        val height = rootHeight()
        assertTrue("$tag is not on the screen without scrolling: $bounds of height $height", bounds.top >= 0.dp && bounds.bottom <= height)
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }

    @Test
    fun theShareButtonIsOnTheScreenWithoutScrollingInEveryState() {
        begin(ready(ReportFixtures.monthlyReached))
        for (
        (name, state) in
        listOf(
            "ready" to ready(ReportFixtures.monthlyReached),
            "sharing" to ready(ReportFixtures.monthlyReached, sharing = true),
            "share failed" to ready(ReportFixtures.monthlyReached, shareFailed = true),
            "no records, share failed" to ready(ReportFixtures.noRecords, shareFailed = true),
            "worst case, share failed" to ready(ReportFixtures.worstCase, shareFailed = true),
        )
        ) {
            update(state)
            try {
                assertWholeOnScreen(SHARE)
            } catch (e: AssertionError) {
                throw AssertionError("$name: ${e.message}", e)
            }
        }
    }

    /** Reachable: on the screen, or on the screen after the content scrolls to it. */
    private fun assertReachable(
        matcher: SemanticsMatcher,
    ) {
        val node = composeRule.onNode(matcher)
        if (runCatching { node.assertIsDisplayed() }.isFailure) node.performScrollTo().assertIsDisplayed()
        node.assertIsDisplayed()
    }

    @Test
    fun theHintAndTheShareErrorCanBeReachedAtTheLargestFont() {
        begin(ready(ReportFixtures.monthlyReached))
        assertReachable(hasText(words.shareHint))

        update(ready(ReportFixtures.monthlyReached, shareFailed = true))
        assertReachable(hasText(words.shareHint))
        assertReachable(hasTestTag(SHARE_ERROR))
        assertReachable(hasTestTag(SHARE_ERROR_DISMISS))

        update(ready(ReportFixtures.noRecords, shareFailed = true))
        assertReachable(hasText(words.chooseMonthHint))
        assertReachable(hasTestTag(SHARE_ERROR))
    }

    @Test
    fun aShareErrorThatAppearsIsOnTheScreenWithoutScrollingByHand() {
        begin(ready(ReportFixtures.monthlyReached))
        assertEquals(0, composeRule.onAllNodesWithTag(SHARE_ERROR).fetchSemanticsNodes().size)

        update(ready(ReportFixtures.monthlyReached, shareFailed = true))

        composeRule.onNodeWithTag(SHARE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(SHARE_ERROR_DISMISS).assertIsDisplayed()
        composeRule.onNodeWithTag(SHARE).assertIsDisplayed()
    }

    @Test
    fun aShareErrorThatAppearsIsOnTheScreenEvenWhenTheContentWasScrolledToTheEnd() {
        begin(ready(ReportFixtures.worstCase))
        composeRule.onNode(hasText(footer)).performScrollTo()

        update(ready(ReportFixtures.worstCase, shareFailed = true))

        composeRule.onNodeWithTag(SHARE_ERROR).assertIsDisplayed()
        composeRule.onNodeWithTag(SHARE).assertIsDisplayed()
    }

    private companion object {
        const val FONT_SCALE = 2f
        const val MONTHS = 12
        const val MIN_CONTENT_SHARE = 0.4f
        const val PERCENT = 100
    }
}

@Config(sdk = [34], qualifiers = "pt-w320dp-h640dp-xxhdpi")
internal class ReportScreenLargeFontPtTest : ReportScreenLargeFontTestBase(PT_WORDS)

@Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xxhdpi")
internal class ReportScreenLargeFontEnTest : ReportScreenLargeFontTestBase(EN_WORDS)
