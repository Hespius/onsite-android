package io.github.hespius.onsite.ui.report

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.calendar.nameRes
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.YearMonth

internal const val SHEET = "report_sheet"
internal const val SHARE = "report_share"
internal const val SHARE_ERROR = "report_share_error"
internal const val SHARE_ERROR_DISMISS = "report_share_error_dismiss"
internal const val PREVIOUS = "report_previous"
internal const val NEXT = "report_next"
internal const val MONTH = "report_month"
internal const val PERIODS = "report_periods"
internal const val CALENDAR = "report_calendar"
internal const val OPEN_PRO = "report_open_pro"
internal const val RETRY = "report_retry"

/**
 * R9 criteria 7 to 13, the stateless screen. Target API (package io.github.hespius.onsite.ui.report):
 *
 *  @Composable fun ReportScreen(state: ReportUiState, callbacks: ReportCallbacks, modifier: Modifier = Modifier)
 *  data class ReportCallbacks(onBack, onPreviousMonth, onNextMonth, onShare, onDismissError, onOpenPro, onRetry)  // all () -> Unit; the tests name every one
 *
 * Test tags the implementer must use (all on the node that is described; texts are plain Text nodes, one text per node):
 *  report_previous, report_next      the month buttons (>= 48 dp, content description, report_next disabled when !canGoNext)
 *  report_month                      the month label, YearMonth.formatLong() as the calendar header
 *  report_loading                    the progress indicator of ReportContent.Loading
 *  report_sheet                      the paper; everything of the PDF's content is inside it
 *  report_summary_number             the big number of the summary; report_summary_bar the bar (absent without a bar)
 *  report_calendar                   the calendar grid, hidden from TalkBack with Modifier.semantics { invisibleToUser() }
 *  report_group_detected | _manual | _vacation | _off | _holidays   the title and the list of each group of days,
 *                                    exposed to TalkBack (no invisibleToUser on them or an ancestor); the list is ONE Text equal to
 *                                    ReportTexts.dayList(days[, ranges = true for vacation and off]); holidays: one Text per
 *                                    holiday, report_holiday_line with dayShort and the holiday name
 *  report_periods                    the period list (weekly or mixed goal only); report_period_<index in report.periods> each row,
 *                                    with the texts of the row below it ("Semana 1 · 27 jul. – 2 ago.", days, goal, result)
 *  report_share                      the share button (>= 48 dp), report_share_error and report_share_error_dismiss
 *  report_open_pro                   the button of Locked; report_retry the button of Failed; report_failed its message
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal abstract class ReportScreenTestBase(
    private val words: ReportScreenWords,
) {
    @get:Rule
    val composeRule = createComposeRule()

    protected val context: Context = ApplicationProvider.getApplicationContext()
    private val texts = ReportTexts(context)
    private val shown = mutableStateOf(ready(ReportFixtures.monthlyReached))
    private val appearance = mutableStateOf(Appearance.DEFAULT)
    protected val calls = mutableListOf<String>()

    protected val november: YearMonth = YearMonth.of(2026, 11)

    protected fun ready(
        report: MonthlyReport,
        canGoNext: Boolean = true,
        sharing: Boolean = false,
        shareFailed: Boolean = false,
    ) = ReportUiState(report.month, ReportContent.Ready(report), canGoNext, sharing, shareFailed)

    protected fun other(
        content: ReportContent,
        month: YearMonth = november,
        shareFailed: Boolean = false,
    ) = ReportUiState(month, content, canGoNext = true, shareFailed = shareFailed)

    protected fun callbacks() =
        ReportCallbacks(
            onBack = { calls += "back" },
            onPreviousMonth = { calls += "previous" },
            onNextMonth = { calls += "next" },
            onShare = { calls += "share" },
            onDismissError = { calls += "dismissError" },
            onOpenPro = { calls += "openPro" },
            onRetry = { calls += "retry" },
        )

    protected fun show(state: ReportUiState) {
        shown.value = state
        composeRule.setContent { OnsiteTheme(appearance.value) { ReportScreen(shown.value, callbacks()) } }
    }

    protected fun update(state: ReportUiState) {
        composeRule.runOnIdle { shown.value = state }
        composeRule.waitForIdle()
    }

    // ------------------------------------------------------------------------------------------ helpers

    private val invisibleToUser = SemanticsMatcher.keyIsDefined(SemanticsProperties.InvisibleToUser)

    private fun textsOf(node: SemanticsNode): List<String> = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    private fun textsUnder(tag: String): List<String> =
        composeRule
            .onAllNodes(hasTestTag(tag).or(hasAnyAncestor(hasTestTag(tag))), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .flatMap { textsOf(it) }

    private fun sheetTexts(): List<String> = textsUnder(SHEET)

    private fun assertSheetShows(vararg expected: String) {
        val all = sheetTexts()
        for (text in expected) assertTrue("the sheet shows no '$text' in\n${all.joinToString("\n") { "  '$it'" }}", text in all)
    }

    private fun assertSheetLacks(vararg unwanted: String) {
        val all = sheetTexts()
        for (text in unwanted) assertFalse("the sheet must not show '$text'", all.any { it.contains(text) })
    }

    private fun assertUnder(
        tag: String,
        vararg expected: String,
    ) {
        val all = textsUnder(tag)
        for (text in expected) assertTrue("'$tag' shows no '$text' in\n${all.joinToString("\n") { "  '$it'" }}", text in all)
    }

    private fun assertExposedToTalkBack(tag: String) {
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).assert(
            SemanticsMatcher("is not hidden from TalkBack, nor are its ancestors") { node ->
                generateSequence(node) { it.parent }.none { SemanticsProperties.InvisibleToUser in it.config }
            },
        )
    }

    private fun hasNoNode(tag: String) = composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).assertCountEquals(0)

    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    // ------------------------------------------------------------------------------------------ criterion 7: title and month

    @Test
    fun theTitleIsAHeadingAndTheBackArrowGoesBack() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNode(hasText(words.title).and(isHeading)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(context.getString(R.string.back)).performClick()
        assertEquals(listOf("back"), calls)
    }

    @Test
    fun theMonthRowShowsTheMonthAsTheCalendarHeaderDoes() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNodeWithTag(MONTH).assertIsDisplayed()
        assertEquals(listOf(words.november), textsOf(composeRule.onNodeWithTag(MONTH, useUnmergedTree = true).fetchSemanticsNode()))
        update(other(ReportContent.Loading, month = YearMonth.of(2026, 10)))
        assertEquals(listOf(words.october), textsOf(composeRule.onNodeWithTag(MONTH, useUnmergedTree = true).fetchSemanticsNode()))
    }

    @Test
    fun theMonthButtonsAreAtLeast48dpWithDifferentContentDescriptions() {
        show(ready(ReportFixtures.monthlyReached))

        val descriptions =
            listOf(PREVIOUS, NEXT).map { tag ->
                composeRule.onNodeWithTag(tag).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).assertIsDisplayed()
                composeRule
                    .onNodeWithTag(tag)
                    .fetchSemanticsNode()
                    .config
                    .getOrNull(SemanticsProperties.ContentDescription)
                    ?.joinToString(" ")
            }
        assertTrue("both month buttons need a content description: $descriptions", descriptions.all { !it.isNullOrBlank() })
        assertEquals("the two descriptions must differ", 2, descriptions.toSet().size)
    }

    @Test
    fun theMonthButtonsCallTheirCallbacks() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNodeWithTag(PREVIOUS).performClick()
        composeRule.onNodeWithTag(NEXT).performClick()

        assertEquals(listOf("previous", "next"), calls)
    }

    @Test
    fun nextIsDisabledWhenThereIsNoNextMonthAndPreviousStaysEnabled() {
        show(ready(ReportFixtures.monthlyReached, canGoNext = false))

        composeRule.onNodeWithTag(NEXT).assertIsNotEnabled().performClick()
        composeRule.onNodeWithTag(PREVIOUS).assertIsEnabled()
        assertTrue("a disabled next must not call back: $calls", calls.isEmpty())

        update(ready(ReportFixtures.monthlyReached, canGoNext = true))
        composeRule.onNodeWithTag(NEXT).assertIsEnabled()
    }

    // ------------------------------------------------------------------------------------------ criterion 8: the sheet

    @Test
    fun theSheetShowsTheHeaderTheTitleAndTheSummaryOfAMonthlyGoal() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNodeWithTag(SHEET).assertIsDisplayed()
        assertSheetShows(
            texts.string(R.string.report_wordmark),
            words.generatedOn,
            words.novemberSheetTitle,
            words.summaryLabel,
            words.summaryOf,
            words.summaryOutcome,
            words.summaryNote,
        )
        assertEquals(listOf("7"), textsUnder("report_summary_number").distinct())
        composeRule.onNodeWithTag("report_summary_bar", useUnmergedTree = true).assertExists()
        composeRule.onNode(hasText(words.novemberSheetTitle).and(hasAnyAncestor(hasTestTag(SHEET))).and(isHeading), useUnmergedTree = true).assertExists()
    }

    @Test
    fun theSheetShowsTheFootnoteAndTheFooterOfThePage() {
        show(ready(ReportFixtures.monthlyReached))

        assertSheetShows(texts.string(R.string.report_footer))
        composeRule.onNodeWithText(texts.string(R.string.report_footer)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theBadgeOfAMonthInProgressIsOnlyShownWhileTheMonthRuns() {
        show(ready(ReportFixtures.monthlyInProgress))
        assertSheetShows(words.inProgressBadge)

        update(ready(ReportFixtures.monthlyReached))
        assertSheetLacks(words.inProgressBadge.substringBefore(" · "))
    }

    @Test
    fun theDaysOfTheMonthAreListedByGroupWithTheTextsOfThePdf() {
        val report = ReportFixtures.monthlyReached
        show(ready(report))

        assertUnder("report_group_detected", words.detectedTitle, texts.dayList(report.detectedDays))
        assertUnder("report_group_manual", words.manualTitle, texts.dayList(report.manualDays))
        assertUnder("report_group_vacation", words.vacationTitle, texts.dayList(report.vacationDays, ranges = true))
        assertUnder("report_group_off", words.offTitle, texts.dayList(report.daysOff, ranges = true))
        val holidayLines =
            report.holidays.sortedBy { it.date }.map {
                texts.string(R.string.report_holiday_line, texts.dayShort(it.date), context.getString(it.name.nameRes()))
            }
        assertUnder("report_group_holidays", words.holidaysTitle, *holidayLines.toTypedArray())
        assertTrue(NationalHoliday.ALL_SOULS in report.holidays.map { it.name })
    }

    @Test
    fun aGroupWithoutDaysSaysNoneThisMonth() {
        show(ready(ReportFixtures.noGoal))

        assertUnder("report_group_vacation", words.noneThisMonth)
    }

    @Test
    fun aMonthlyGoalHasNoPeriodListAndAWeeklyGoalHasTheWeekRows() {
        show(ready(ReportFixtures.monthlyReached))
        hasNoNode(PERIODS)

        update(ready(ReportFixtures.weeklyMixedResults))
        composeRule.onNodeWithTag(PERIODS, useUnmergedTree = true).assertExists()
        composeRule.onNode(hasText(words.weeksTitle).and(isHeading), useUnmergedTree = true).assertExists()
        assertUnder("report_period_0", words.week1, texts.dayList(ReportFixtures.weeklyMixedResults.periods[0].visitedDays), words.week1Goal, words.week1Result)
        assertUnder("report_period_2", words.week3, words.week3NoVisits, words.week3Goal, words.week3Result)
        assertUnder("report_period_3", words.week4, texts.dayList(ReportFixtures.weeklyMixedResults.periods[3].visitedDays), words.week4Goal, words.week4Result)
        assertEquals(
            "one row per week",
            6,
            (0..9).count {
                composeRule.onAllNodesWithTag("report_period_$it", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            },
        )
    }

    @Test
    fun aMixedGoalListsTheWholeMonthRowAndThenTheWeeks() {
        show(ready(ReportFixtures.goalChangedMidMonth))

        composeRule.onNode(hasText(words.periodsTitle).and(isHeading), useUnmergedTree = true).assertExists()
        assertUnder("report_period_0", words.wholeMonth, words.wholeMonthGoal, words.wholeMonthResult)
        assertUnder("report_period_1", words.mixedWeek1, words.mixedWeek1Goal, words.mixedWeek1Result)
    }

    @Test
    fun theCalendarOfTheMonthIsDrawnForAMonthWithRecords() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNodeWithTag(CALENDAR, useUnmergedTree = true).assertExists()
    }

    @Test
    fun theSheetScrollsSoEveryLineOfALongReportCanBeReached() {
        show(ready(ReportFixtures.worstCase))

        composeRule.onNodeWithText(texts.string(R.string.report_footer)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("report_period_5").performScrollTo().assertIsDisplayed()
    }

    // The paper is light whatever the theme. Pixels: the median of the sheet is light, and light and dark give the same sheet.

    private fun pixelsOfTheSheet(): IntArray {
        val density = context.resources.displayMetrics.density
        val sheet = composeRule.onNodeWithTag(SHEET).getBoundsInRoot()
        val shareTop = composeRule.onNodeWithTag(SHARE).getBoundsInRoot().top
        val inset = 12.dp
        val left = ((sheet.left + inset).value * density).toInt()
        val right = ((sheet.right - inset).value * density).toInt()
        val top = (maxOf(sheet.top, 0.dp) + inset).value * density
        val bottom = (minOf(sheet.bottom, shareTop - 40.dp) - inset).value * density
        val image = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val out = ArrayList<Int>()
        for (y in top.toInt() until bottom.toInt() step PIXEL_STEP) for (x in left until right step PIXEL_STEP) out += image.getPixel(x, y)
        return out.toIntArray()
    }

    @Test
    fun theSheetIsLightPaperAlsoInTheDarkTheme() {
        appearance.value = Appearance(ThemeMode.DARK, ColorSource.PRESETS.first())
        show(ready(ReportFixtures.monthlyReached))

        val luminance = pixelsOfTheSheet().map { android.graphics.Color.luminance(it) }.sorted()
        assertTrue("the median of the sheet is dark: ${luminance[luminance.size / 2]}", luminance[luminance.size / 2] > LIGHT_PAPER)
    }

    @Test
    fun theSheetLooksTheSameInTheLightAndInTheDarkTheme() {
        appearance.value = Appearance(ThemeMode.LIGHT, ColorSource.PRESETS.first())
        show(ready(ReportFixtures.monthlyReached))
        val light = pixelsOfTheSheet()

        appearance.value = Appearance(ThemeMode.DARK, ColorSource.PRESETS.first())
        composeRule.waitForIdle()
        val dark = pixelsOfTheSheet()

        assertTrue("the sample is too small", light.size > MIN_SAMPLE)
        assertTrue("the sheet changes with the theme", light.contentEquals(dark))
    }

    // ------------------------------------------------------------------------------------------ criterion 9: month without records

    @Test
    fun aMonthWithoutRecordsSaysSoAndHasNoCalendarOrPeriodList() {
        val weeklyEmpty =
            ReportFixtures.report(
                YearMonth.of(2026, 9),
                periods = listOf(ReportFixtures.week(ReportFixtures.day(8, 31), emptyList()), ReportFixtures.week(ReportFixtures.day(9, 7), emptyList())),
                holidays = ReportFixtures.noRecords.holidays,
            )
        show(ready(ReportFixtures.noRecords))

        assertSheetShows(words.nothingRecorded, words.nothingMarkedInSeptember)
        hasNoNode(CALENDAR)
        hasNoNode(PERIODS)
        update(ready(weeklyEmpty))
        assertSheetShows(words.nothingRecorded, words.nothingMarkedInSeptember)
        hasNoNode(CALENDAR)
        hasNoNode(PERIODS)
        hasNoNode("report_period_0")
    }

    @Test
    fun aMonthWithoutRecordsStillListsItsHolidays() {
        show(ready(ReportFixtures.noRecords))

        assertUnder("report_group_holidays", texts.string(R.string.report_group_holidays, 1))
    }

    @Test
    fun aMonthWithoutRecordsDisablesShareAndSaysWhy() {
        show(ready(ReportFixtures.noRecords))

        composeRule.onNodeWithTag(SHARE).assertIsNotEnabled()
        composeRule.onNodeWithText(words.chooseMonthHint).assertIsDisplayed()
        composeRule.onNodeWithTag(SHARE).performClick()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun aMonthWithRecordsDoesNotSayThereIsNothing() {
        show(ready(ReportFixtures.monthlyReached))

        assertSheetLacks(words.nothingRecorded)
        composeRule.onAllNodes(hasText(words.chooseMonthHint), useUnmergedTree = true).assertCountEquals(0)
    }

    // ------------------------------------------------------------------------------------------ criterion 10: the share bar

    @Test
    fun theShareBarShowsTheButtonAndTheHintWithoutScrolling() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNodeWithTag(SHARE).assertIsDisplayed().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        composeRule.onNode(hasText(words.share).and(hasAnyAncestor(hasTestTag(SHARE)).or(hasTestTag(SHARE))), useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText(words.shareHint).assertIsDisplayed()
    }

    @Test
    fun theShareButtonCallsOnShare() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNodeWithTag(SHARE).performClick()

        assertEquals(listOf("share"), calls)
    }

    @Test
    fun theShareBarStaysAtTheBottomWhileTheSheetScrolls() {
        show(ready(ReportFixtures.worstCase))
        val rootBounds = composeRule.onRoot().getBoundsInRoot()
        val rootHeight = rootBounds.bottom - rootBounds.top
        val before = composeRule.onNodeWithTag(SHARE).getBoundsInRoot()
        assertTrue("the share button is not in the lower half of the screen: $before of $rootHeight", before.top > rootHeight / 2)
        assertTrue("the share button leaves the screen: $before of $rootHeight", before.bottom <= rootHeight)

        composeRule.onNodeWithTag(SHEET).performTouchInput { swipeUp() }
        composeRule.onNodeWithText(texts.string(R.string.report_footer)).performScrollTo()
        composeRule.waitForIdle()

        assertEquals(before, composeRule.onNodeWithTag(SHARE).getBoundsInRoot())
        composeRule.onNodeWithTag(SHARE).assertIsDisplayed()
    }

    @Test
    fun whileSharingTheButtonIsDisabledAndSaysThePdfIsBeingCreated() {
        show(ready(ReportFixtures.monthlyReached, sharing = true))

        composeRule.onNodeWithTag(SHARE).assertIsNotEnabled()
        composeRule.onNode(hasText(words.sharing).and(hasAnyAncestor(hasTestTag(SHARE)).or(hasTestTag(SHARE))), useUnmergedTree = true).assertExists()
        composeRule.onAllNodes(hasText(words.share), useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithTag(SHARE).performClick()
        assertTrue(calls.isEmpty())
    }

    // ------------------------------------------------------------------------------------------ criterion 11: share failed

    @Test
    fun aFailedShareShowsAMessageAboveTheShareBarThatTalkBackAnnounces() {
        show(ready(ReportFixtures.monthlyReached, shareFailed = true))

        composeRule.onNodeWithTag(SHARE_ERROR).assertIsDisplayed()
        composeRule.onNode(hasText(words.shareFailed), useUnmergedTree = true).assertExists()
        val error = composeRule.onNodeWithTag(SHARE_ERROR)
        assertTrue("the message is not a live region", error.fetchSemanticsNode().config.contains(SemanticsProperties.LiveRegion))
        assertTrue(error.getBoundsInRoot().bottom <= composeRule.onNodeWithTag(SHARE).getBoundsInRoot().top)
        composeRule.onNodeWithTag(SHARE).assertIsEnabled()
    }

    @Test
    fun theFailedShareMessageCanBeDismissedAndIsAbsentOtherwise() {
        show(ready(ReportFixtures.monthlyReached, shareFailed = true))

        composeRule.onNodeWithTag(SHARE_ERROR_DISMISS).assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("dismissError"), calls)

        update(ready(ReportFixtures.monthlyReached, shareFailed = false))
        hasNoNode(SHARE_ERROR)
        hasNoNode(SHARE_ERROR_DISMISS)
        composeRule.onAllNodes(hasText(words.shareFailed), useUnmergedTree = true).assertCountEquals(0)
    }

    // ------------------------------------------------------------------------------------------ criterion 12: locked

    @Test
    fun aLockedReportSaysItIsPartOfProAndOffersToSeeIt() {
        show(other(ReportContent.Locked))

        composeRule.onNode(hasText(words.locked), useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(OPEN_PRO).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNode(hasText(words.openPro).and(hasAnyAncestor(hasTestTag(OPEN_PRO)).or(hasTestTag(OPEN_PRO))), useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(OPEN_PRO).performClick()
        assertEquals(listOf("openPro"), calls)
    }

    @Test
    fun aLockedReportHasNoSheetAndNoShareBar() {
        show(other(ReportContent.Locked))

        hasNoNode(SHEET)
        hasNoNode(SHARE)
        composeRule.onAllNodes(hasText(words.shareHint), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun theProButtonIsOnlyThereWhenLocked() {
        show(ready(ReportFixtures.monthlyReached))

        hasNoNode(OPEN_PRO)
        composeRule.onAllNodes(hasText(words.locked), useUnmergedTree = true).assertCountEquals(0)
    }

    // ------------------------------------------------------------------------------------------ loading and failed (criterion 6)

    @Test
    fun whileLoadingThereIsAnIndicatorAndNoSheet() {
        show(other(ReportContent.Loading))

        composeRule.onNodeWithTag("report_loading").assertExists()
        hasNoNode(SHEET)
        for (node in composeRule.onAllNodesWithTag(SHARE).fetchSemanticsNodes()) {
            assertTrue("share must be disabled while loading", SemanticsProperties.Disabled in node.config)
        }
    }

    @Test
    fun aFailedLoadShowsAMessageAndATryAgainButton() {
        show(other(ReportContent.Failed))

        composeRule.onNodeWithTag("report_failed").assertIsDisplayed()
        composeRule.onNodeWithTag(RETRY).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNode(hasText(words.retry).and(hasAnyAncestor(hasTestTag(RETRY)).or(hasTestTag(RETRY))), useUnmergedTree = true).assertExists()
        hasNoNode(SHEET)
        composeRule.onNodeWithTag(RETRY).performClick()
        assertEquals(listOf("retry"), calls)
    }

    // ------------------------------------------------------------------------------------------ criterion 13: accessibility

    @Test
    fun theCalendarGridIsHiddenFromTalkBackAndTheDayListsSaySeeTheSame() {
        show(ready(ReportFixtures.monthlyReached))

        composeRule.onNodeWithTag(CALENDAR, useUnmergedTree = true).assert(invisibleToUser)
        for (tag in listOf("report_group_detected", "report_group_manual", "report_group_vacation", "report_group_off", "report_group_holidays")) {
            assertExposedToTalkBack(tag)
        }
    }

    @Test
    fun theSectionTitlesOfTheSheetAreHeadings() {
        show(ready(ReportFixtures.weeklyMixedResults))

        for (title in listOf(texts.string(R.string.report_days_title), words.weeksTitle)) {
            composeRule
                .onNode(hasText(title).and(hasAnyAncestor(hasTestTag(SHEET))).and(isHeading), useUnmergedTree = true)
                .assertExists("'$title' is not marked as a heading")
        }
    }

    private companion object {
        const val PIXEL_STEP = 6
        const val MIN_SAMPLE = 500
        const val LIGHT_PAPER = 0.85f
    }
}

@Config(sdk = [34], qualifiers = "pt-w411dp-h891dp-xxhdpi")
internal class ReportScreenPtTest : ReportScreenTestBase(PT_WORDS)

@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
internal class ReportScreenEnTest : ReportScreenTestBase(EN_WORDS)
