package io.github.hespius.onsite.ui.home

import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui.home:
 *  - `data class HomeUiState(snapshot: ProgressSnapshot? = null, officeSet: Boolean = true,
 *    canDetect: Boolean = true, hasGoal: Boolean = true)` (same as in HomeViewModelTest).
 *  - `data class HomeCallbacks(onOpenGoals: () -> Unit = {}, onOpenDetection: () -> Unit = {},
 *    onOpenOffice: () -> Unit = {})`.
 *  - `@Composable fun HomeContent(state: HomeUiState, callbacks: HomeCallbacks)` stateless.
 *  - `@Composable fun HomeScreen(onOpenGoals, onOpenSettings, onOpenDetection = onOpenSettings,
 *    onOpenOffice = onOpenSettings, viewModel = hiltViewModel())` is the Route (OnsiteApp keeps compiling);
 *    it calls viewModel.onResume() through OnResumeEffect.
 *  - Test tags (English locale texts in brackets):
 *    home_symbol, home_wordmark, home_goal_chip ["Monthly goal" / "Weekly goal"], home_count ["5"],
 *    home_count_of ["of 8 visits"], segment_bar (SegmentBar), home_tile_remaining [text "3" and "visits to go"],
 *    home_tile_workdays [text "11" and "workdays left"], home_last_week_title [starts with "Last week"],
 *    home_last_week (WeekStrip container, 5 squares), home_previous_periods (list), home_period_<n> (n = index),
 *    home_period_met (check inside a met row), home_no_goal_cta (button, only when !hasGoal),
 *    home_detection_banner + home_detection_action (clickable, only when !canDetect),
 *    home_office_banner + home_office_action (clickable, only when !officeSet).
 *  - With !hasGoal (or target null) the count, segment bar and both tiles are not shown.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HomeScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val december = Period.Month(YearMonth.of(2026, 12))
    private val week = Period.Week(LocalDate.of(2026, 12, 14))

    private fun monthly(attended: Int = 5) = PeriodProgress(december, attended, 8, 8, 0)

    private fun weekly(attended: Int = 2) = PeriodProgress(week, attended, 3, 3, 0)

    private fun snapshot(
        current: PeriodProgress = monthly(),
        previous: List<PeriodProgress> = emptyList(),
    ) = ProgressSnapshot(
        today = LocalDate.of(2026, 12, 16),
        current = current,
        attendedThisMonth = current.attendedDays,
        lastVisit = LocalDate.of(2026, 12, 15),
        remainingWorkdays = 11,
        lastWeek =
            listOf(7, 8, 9, 10, 11).map { DayVisit(LocalDate.of(2026, 12, it), it != 9 && it != 11) },
        previousPeriods = previous,
    )

    private fun show(
        state: HomeUiState,
        callbacks: HomeCallbacks = HomeCallbacks(),
    ) = composeRule.setContent { OnsiteTheme { HomeContent(state, callbacks) } }

    private fun tagText(tag: String) = composeRule.onNodeWithTag(tag, useUnmergedTree = true)

    @Test
    fun headerShowsSymbolWordmarkAndMonthlyChip() {
        show(HomeUiState(snapshot()))

        tagText("home_symbol").assertIsDisplayed()
        tagText("home_wordmark").assertIsDisplayed()
        tagText("home_goal_chip").assertTextEquals("Monthly goal")
    }

    @Test
    fun headerChipSaysWeeklyForAWeeklyGoal() {
        show(HomeUiState(snapshot(current = weekly())))

        tagText("home_goal_chip").assertTextEquals("Weekly goal")
        tagText("home_count").assertTextEquals("2")
        tagText("home_count_of").assertTextEquals("of 3 visits")
    }

    @Test
    fun showsTheBigCountTheTargetAndOneSegmentPerVisit() {
        show(HomeUiState(snapshot()))

        tagText("home_count").assertTextEquals("5")
        tagText("home_count_of").assertTextEquals("of 8 visits")
        composeRule.onAllNodesWithTag("segment", useUnmergedTree = true).assertCountEquals(8)
    }

    @Test
    fun goalMetShowsTheFullCountAndNoRemainingVisits() {
        show(HomeUiState(snapshot(current = monthly(attended = 8))))

        tagText("home_count").assertTextEquals("8")
        composeRule.onNodeWithTag("home_tile_remaining").assertIsDisplayed()
        composeRule
            .onNode(hasTestTag("home_tile_remaining"))
            .assert(hasAnyDescendant(hasText("0")))
    }

    @Test
    fun tilesShowVisitsLeftAndWorkdaysLeft() {
        show(HomeUiState(snapshot()))

        composeRule.onNodeWithTag("home_tile_remaining").assertIsDisplayed()
        composeRule
            .onNode(hasTestTag("home_tile_remaining"))
            .assert(hasAnyDescendant(hasText("3")))
        composeRule.onNodeWithTag("home_tile_workdays").performScrollTo().assertIsDisplayed()
        composeRule
            .onNode(hasTestTag("home_tile_workdays"))
            .assert(hasAnyDescendant(hasText("11")))
    }

    @Test
    fun lastWeekStripShowsTheDomainWeekWithOneSquarePerWorkday() {
        show(HomeUiState(snapshot()))

        composeRule.onNodeWithTag("home_last_week_title").performScrollTo().assertIsDisplayed()
        composeRule
            .onAllNodes(hasContentDescription("visited", substring = true) and hasAnyAncestor(hasTestTag("home_last_week")))
            .assertCountEquals(3)
        composeRule
            .onAllNodes(hasContentDescription("no visit", substring = true) and hasAnyAncestor(hasTestTag("home_last_week")))
            .assertCountEquals(2)
    }

    @Test
    fun previousPeriodsListShowsACheckOnlyWhenTheGoalWasMet() {
        val met = PeriodProgress(Period.Month(YearMonth.of(2026, 11)), 9, 8, 8, 0)
        val missed = PeriodProgress(Period.Month(YearMonth.of(2026, 10)), 4, 8, 8, 0)
        show(HomeUiState(snapshot(previous = listOf(met, missed))))

        composeRule.onNodeWithTag("home_period_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_period_1").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithTag("home_period_met", useUnmergedTree = true).assertCountEquals(1)
        composeRule
            .onNode(hasTestTag("home_period_met") and hasAnyAncestor(hasTestTag("home_period_0")), useUnmergedTree = true)
            .assertExists()
    }

    @Test
    fun withoutPreviousPeriodsTheListIsHidden() {
        show(HomeUiState(snapshot(previous = emptyList())))

        composeRule.onAllNodesWithTag("home_previous_periods").assertCountEquals(0)
    }

    @Test
    fun noGoalShowsTheCallToActionInsteadOfTheCount() {
        var opened = 0
        show(
            HomeUiState(snapshot(current = PeriodProgress(december, 5, null, null, 0)), hasGoal = false),
            HomeCallbacks(onOpenGoals = { opened++ }),
        )

        composeRule.onAllNodesWithTag("segment_bar").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home_tile_remaining").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home_tile_workdays").assertCountEquals(0)
        composeRule.onNodeWithTag("home_no_goal_cta").performClick()
        assertEquals(1, opened)
    }

    @Test
    fun withAGoalThereIsNoCallToAction() {
        show(HomeUiState(snapshot()))

        composeRule.onAllNodesWithTag("home_no_goal_cta").assertCountEquals(0)
    }

    @Test
    fun detectionStoppedShowsTheBannerAndOpensTheDetectionScreen() {
        var detection = 0
        var office = 0
        show(HomeUiState(snapshot(), canDetect = false), HomeCallbacks(onOpenDetection = { detection++ }, onOpenOffice = { office++ }))

        composeRule.onNodeWithTag("home_detection_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("home_detection_action").performClick()
        assertEquals(1, detection)
        assertEquals(0, office)
    }

    @Test
    fun noDetectionBannerWhileDetectionWorks() {
        show(HomeUiState(snapshot()))

        composeRule.onAllNodesWithTag("home_detection_banner").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home_office_banner").assertCountEquals(0)
    }

    @Test
    fun officeNotSetShowsTheSetupBannerAndOpensTheOfficeScreen() {
        var office = 0
        show(HomeUiState(snapshot(), officeSet = false), HomeCallbacks(onOpenOffice = { office++ }))

        composeRule.onNodeWithTag("home_office_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_office_action").performClick()
        assertEquals(1, office)
    }

    @Test
    fun bothBannersCanShowTogether() {
        show(HomeUiState(snapshot(), officeSet = false, canDetect = false))

        composeRule.onNodeWithTag("home_office_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("home_detection_banner").performScrollTo().assertIsDisplayed()
    }
}
