package io.github.hespius.onsite.ui.report

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.down
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

/**
 * R9 rework 1, items 5, 8 and 9: what TalkBack reaches, and the look of the Share button while the PDF is made.
 *
 *  5. The calendar grid is hidden from TalkBack in fact: no digit or letter of the grid is a node of the MERGED tree that is not
 *     flagged invisibleToUser (a flag on the parent only leaves the children exposed). The day lists are exposed.
 *  8. The sharing button keeps a readable label (4.5:1 against its container, measured from the pixels) in light and dark, does
 *     not react to taps, and TalkBack is told: a live region or a state description on the button.
 *  9. The loading and the failed-load bodies are announced: a polite live region on report_loading and on report_failed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal abstract class ReportScreenAccessibilityTestBase(
    private val words: ReportScreenWords,
) {
    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val texts = ReportTexts(context)
    private val shown = mutableStateOf(ready(ReportFixtures.monthlyReached))
    private val appearance = mutableStateOf(Appearance.DEFAULT)
    private val calls = mutableListOf<String>()
    private val november = YearMonth.of(2026, 11)

    private fun ready(
        report: MonthlyReport,
        sharing: Boolean = false,
    ) = ReportUiState(report.month, ReportContent.Ready(report), canGoNext = true, sharing = sharing)

    private fun other(content: ReportContent) = ReportUiState(november, content, canGoNext = true)

    private fun show(state: ReportUiState) {
        shown.value = state
        composeRule.setContent {
            OnsiteTheme(appearance.value) {
                ReportScreen(shown.value, ReportCallbacks(onShare = { calls += "share" }, onRetry = { calls += "retry" }))
            }
        }
    }

    // ------------------------------------------------------------------------------------------ item 5: the calendar grid

    private fun SemanticsNode.isReachableText() =
        SemanticsProperties.Text in config && SemanticsProperties.InvisibleToUser !in config

    private fun SemanticsNode.inTheGrid() = generateSequence(this) { it.parent }.any { it.config.getOrNull(SemanticsProperties.TestTag) == CALENDAR }

    private fun textOf(node: SemanticsNode) = node.config[SemanticsProperties.Text].joinToString("") { it.text }

    /** Texts of the grid that are nodes of the merged tree (what an accessibility service walks) and not flagged invisibleToUser. */
    private fun reachableTextsInTheGrid(): List<String> =
        composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
            .fetchSemanticsNodes()
            .filter { it.isReachableText() && it.inTheGrid() }
            .map(::textOf)

    /** The grid does draw its digits and initials: without them an empty answer above would mean nothing. */
    private fun textsDrawnInTheGrid(): List<String> =
        composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .filter { it.inTheGrid() }
            .map(::textOf)

    @Test
    fun noDayNumberWeekdayInitialOrWeekNumberOfTheGridIsReachableByTalkBack() {
        show(ready(ReportFixtures.monthlyReached))

        val drawn = textsDrawnInTheGrid()
        assertTrue("the grid draws no digits: $drawn", drawn.containsAll((1..30).map { it.toString() }))
        assertTrue("the grid draws no weekday initials: $drawn", drawn.containsAll(texts.weekdayInitials()))
        assertEquals("TalkBack reaches texts of the grid", emptyList<String>(), reachableTextsInTheGrid())
    }

    @Test
    fun theWeekNumbersOfAWeeklyGoalGridAreNotReachableByTalkBackEither() {
        show(ready(ReportFixtures.weeklyMixedResults))

        assertTrue("the grid draws no week numbers", textsDrawnInTheGrid().containsAll((1..4).map { it.toString() }))
        assertEquals("TalkBack reaches texts of the grid", emptyList<String>(), reachableTextsInTheGrid())
    }

    @Test
    fun theDayListsAreReachableByTalkBackWhileTheGridIsNot() {
        val report = ReportFixtures.monthlyReached
        show(ready(report))

        val reachable =
            composeRule
                .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
                .fetchSemanticsNodes()
                .filter { it.isReachableText() }
                .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
        for (list in listOf(texts.dayList(report.detectedDays), texts.dayList(report.manualDays), texts.dayList(report.vacationDays, ranges = true))) {
            assertTrue("TalkBack does not reach '$list' in\n${reachable.joinToString("\n") { "  '$it'" }}", list in reachable)
        }
        assertEquals(emptyList<String>(), reachableTextsInTheGrid())
    }

    // ------------------------------------------------------------------------------------------ item 8: the sharing button

    private fun share() = composeRule.onNodeWithTag(SHARE)

    private fun contrast(
        first: Int,
        second: Int,
    ): Double {
        val a = android.graphics.Color.luminance(first).toDouble()
        val b = android.graphics.Color.luminance(second).toDouble()
        return (maxOf(a, b) + LUMINANCE_OFFSET) / (minOf(a, b) + LUMINANCE_OFFSET)
    }

    /**
     * Contrast of the label of the button against its container, from the pixels of the label's box: the container is the most
     * common colour, the label's is the pixel that differs most from it (a text this large has fully covered pixels).
     */
    private fun labelContrast(label: String): Double {
        val image =
            composeRule
                .onNode(hasText(label).and(hasAnyAncestor(hasTestTag(SHARE)).or(hasTestTag(SHARE))), useUnmergedTree = true)
                .captureToImage()
                .asAndroidBitmap()
        val pixels = IntArray(image.width * image.height).also { image.getPixels(it, 0, image.width, 0, 0, image.width, image.height) }
        val container = pixels.groupBy { it }.maxByOrNull { it.value.size }!!.key
        val ink = pixels.maxByOrNull { contrast(it, container) }!!
        return contrast(ink, container)
    }

    private fun assertReadable(
        mode: ThemeMode,
        state: ReportUiState,
        label: String,
    ) {
        appearance.value = Appearance(mode, ColorSource.PRESETS.first())
        show(state)
        val ratio = labelContrast(label)
        assertTrue("'$label' in the $mode theme has contrast $ratio, under $MIN_CONTRAST", ratio >= MIN_CONTRAST)
    }

    @Test
    fun theEnabledShareButtonIsReadableInTheLightTheme() {
        // Proves the measurement: a button that is fine passes it.
        assertReadable(ThemeMode.LIGHT, ready(ReportFixtures.monthlyReached), words.share)
    }

    @Test
    fun theEnabledShareButtonIsReadableInTheDarkTheme() = assertReadable(ThemeMode.DARK, ready(ReportFixtures.monthlyReached), words.share)

    @Test
    fun theSharingButtonKeepsAReadableLabelInTheLightTheme() =
        assertReadable(
            ThemeMode.LIGHT,
            ready(ReportFixtures.monthlyReached, sharing = true),
            words.sharing,
        )

    @Test
    fun theSharingButtonKeepsAReadableLabelInTheDarkTheme() =
        assertReadable(
            ThemeMode.DARK,
            ready(ReportFixtures.monthlyReached, sharing = true),
            words.sharing,
        )

    @Test
    fun theSharingButtonDoesNotReactToTaps() {
        show(ready(ReportFixtures.monthlyReached, sharing = true))

        share().performClick()
        share().performTouchInput { click(center) }
        share().performTouchInput { down(center) }
        share().performTouchInput { up() }

        assertTrue("a tap on the sharing button called back: $calls", calls.isEmpty())
    }

    @Test
    fun talkBackIsToldThatThePdfIsBeingCreated() {
        show(ready(ReportFixtures.monthlyReached))
        val before = share().fetchSemanticsNode().config
        assertTrue("the idle button must not announce a state", SemanticsProperties.StateDescription !in before)

        composeRule.runOnIdle { shown.value = ready(ReportFixtures.monthlyReached, sharing = true) }
        composeRule.waitForIdle()

        val config = share().fetchSemanticsNode().config
        val live = config.getOrNull(SemanticsProperties.LiveRegion) != null
        val state = !config.getOrNull(SemanticsProperties.StateDescription).isNullOrBlank()
        assertTrue("the sharing button has neither a live region nor a state description", live || state)
    }

    // ------------------------------------------------------------------------------------------ item 9: loading and failed are announced

    private fun assertPoliteLiveRegion(tag: String) {
        val config = composeRule.onNodeWithTag(tag).fetchSemanticsNode().config
        assertEquals("'$tag' is not announced politely", LiveRegionMode.Polite, config.getOrNull(SemanticsProperties.LiveRegion))
    }

    @Test
    fun theLoadingIndicatorIsAnnouncedPolitelyAndHasADescription() {
        show(other(ReportContent.Loading))

        assertPoliteLiveRegion("report_loading")
        val description = composeRule.onNodeWithTag("report_loading").fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)
        assertTrue("the loading indicator says nothing: $description", !description.isNullOrEmpty() && description.all { it.isNotBlank() })
    }

    @Test
    fun theFailedLoadMessageIsAnnouncedPolitelyWhenItAppears() {
        show(ready(ReportFixtures.monthlyReached))
        composeRule.runOnIdle { shown.value = other(ReportContent.Loading) }
        composeRule.runOnIdle { shown.value = other(ReportContent.Failed) }
        composeRule.waitForIdle()

        assertPoliteLiveRegion("report_failed")
        composeRule.onNode(hasText(words.retry), useUnmergedTree = true).assertExists()
    }

    private companion object {
        const val MIN_CONTRAST = 4.5
        const val LUMINANCE_OFFSET = 0.05
    }
}

@Config(sdk = [34], qualifiers = "pt-w411dp-h891dp-xxhdpi")
internal class ReportScreenAccessibilityPtTest : ReportScreenAccessibilityTestBase(PT_WORDS)

@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
internal class ReportScreenAccessibilityEnTest : ReportScreenAccessibilityTestBase(EN_WORDS)
