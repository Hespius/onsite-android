package io.github.hespius.onsite.ui.calendar

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * R10: the way into the monthly report, from the Calendar. Target API in package io.github.hespius.onsite.ui.calendar:
 *
 *  - `enum class ReportEntry { Unknown, Included, Locked }`; `CalendarUiState.report: ReportEntry = Unknown`;
 *    `CalendarUiState.canOpenReport` (report != Unknown and (Locked or the month is not after the month of `today`)).
 *  - `CalendarCallbacks.onOpenReport: (YearMonth) -> Unit = {}` and `onOpenPro: () -> Unit = {}`.
 *  - In CalendarScreen: a full-width tonal button tagged "calendar_report_button" right under "marks_card" and above
 *    "holidays_card" (and above "mark_vacation_button"), text "Monthly report" / "Relatório do mês", height >= 48 dp, role Button.
 *    Enabled exactly when canOpenReport. Click: Included -> onOpenReport(state.month); Locked -> onOpenPro().
 *    Only when Locked it carries a badge tagged "calendar_report_badge" (text "Pro" and a lock icon); Included and Unknown have none.
 *    TalkBack: the button is one node whose spoken text (Text and ContentDescription) holds the title and "Onsite Pro" when Locked
 *    ("Monthly report, part of Onsite Pro" / "Relatório do mês, faz parte do Onsite Pro"), and no "Onsite Pro" otherwise.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class CalendarReportButtonTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 16)
    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)
    private val christmas = LocalDate.of(2026, 12, 25)

    private var openedReport = mutableListOf<YearMonth>()
    private var openedPro = 0

    private val callbacks =
        CalendarCallbacks(onOpenReport = { openedReport += it }, onOpenPro = { openedPro++ })

    private fun state(
        report: ReportEntry,
        month: YearMonth = december,
        holidays: Boolean = false,
    ) = CalendarUiState(
        month = month,
        today = today,
        visits = 5,
        target = 8,
        counts = MarkCounts(detected = 4, manual = 1),
        report = report,
        holidays = if (holidays) mapOf(christmas to NationalHoliday.CHRISTMAS) else emptyMap(),
    )

    private fun show(state: CalendarUiState) {
        composeRule.setContent { OnsiteTheme { CalendarScreen(state, callbacks) } }
    }

    private fun button() = composeRule.onNodeWithTag(BUTTON).performScrollTo()

    private fun spoken(node: SemanticsNode): String =
        (
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        ).joinToString(", ")

    private fun spokenOfButton(): String = spoken(composeRule.onNodeWithTag(BUTTON).fetchSemanticsNode())

    // ---- criterion 1: Pro opens the report of the month shown; standard opens Pro, with the badge ----

    @Test
    fun onProTheButtonOpensTheReportOfTheMonthShown() {
        show(state(ReportEntry.Included, month = YearMonth.of(2026, 11)))

        button().assertIsEnabled().performClick()

        assertEquals(listOf(YearMonth.of(2026, 11)), openedReport)
        assertEquals(0, openedPro)
    }

    @Test
    fun onProTheButtonIsAButtonWithTheTitleAndNoBadge() {
        show(state(ReportEntry.Included))

        button()

        assertEquals(Role.Button, composeRule.onNodeWithTag(BUTTON).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
        assertTrue(spokenOfButton(), spokenOfButton().contains("Monthly report"))
        assertTrue(spokenOfButton(), !spokenOfButton().contains("Onsite Pro"))
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = "pt-w411dp-h891dp")
    fun onProTheButtonReadsRelatorioDoMesInPortuguese() {
        show(state(ReportEntry.Included))

        button()

        assertTrue(spokenOfButton(), spokenOfButton().contains("Relatório do mês"))
        assertTrue(spokenOfButton(), !spokenOfButton().contains("Onsite Pro"))
    }

    @Test
    fun onTheStandardPlanTheButtonCarriesTheProBadgeAndOpensThePro() {
        show(state(ReportEntry.Locked))

        button().assertIsEnabled()
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(BUTTON).performClick()

        assertEquals(1, openedPro)
        assertTrue("the report must not open on the standard plan", openedReport.isEmpty())
    }

    @Test
    fun onTheStandardPlanTalkBackHearsOneNodeThatIsPartOfOnsitePro() {
        show(state(ReportEntry.Locked))

        button()

        val spokenText = spokenOfButton()
        assertTrue(spokenText, spokenText.contains("Monthly report"))
        assertTrue(spokenText, spokenText.contains("Onsite Pro"))
        val withPro = SemanticsMatcher("is spoken as part of Onsite Pro") { spoken(it).contains("Onsite Pro") }
        assertEquals("the badge must not be a second node for TalkBack", 1, composeRule.onAllNodes(withPro).fetchSemanticsNodes().size)
        val clickable = composeRule.onAllNodes(hasClickAction() and SemanticsMatcher("is the report") { spoken(it).contains("Monthly report") })
        assertEquals(1, clickable.fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "pt-w411dp-h891dp")
    fun onTheStandardPlanTalkBackHearsFazParteDoOnsitePro() {
        show(state(ReportEntry.Locked))

        button()

        val spokenText = spokenOfButton()
        assertTrue(spokenText, spokenText.contains("Relatório do mês"))
        assertTrue(spokenText, spokenText.contains("Onsite Pro"))
        assertTrue(spokenText, spokenText.contains("faz parte"))
    }

    // ---- criterion 2: future month ----

    @Test
    fun onProAFutureMonthDisablesTheButton() {
        show(state(ReportEntry.Included, month = january))

        button().assertIsNotEnabled().performClick()

        assertTrue(openedReport.isEmpty())
        assertEquals(0, openedPro)
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun onTheStandardPlanAFutureMonthStillOpensThePro() {
        show(state(ReportEntry.Locked, month = january))

        button().assertIsEnabled().performClick()

        assertEquals(1, openedPro)
        assertTrue(openedReport.isEmpty())
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertExists()
    }

    @Test
    fun onProThePastMonthStillOpensItsReport() {
        show(state(ReportEntry.Included, month = YearMonth.of(2025, 3)))

        button().assertIsEnabled().performClick()

        assertEquals(listOf(YearMonth.of(2025, 3)), openedReport)
    }

    // ---- criterion 3: unknown plan ----

    @Test
    fun withAnUnknownPlanTheButtonIsShownDisabledWithoutTheBadge() {
        show(state(ReportEntry.Unknown))

        button().assertIsNotEnabled().performClick()

        assertTrue(spokenOfButton(), spokenOfButton().contains("Monthly report"))
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertDoesNotExist()
        assertTrue(openedReport.isEmpty())
        assertEquals(0, openedPro)
    }

    // ---- criterion 4: a plan change switches the button ----

    @Test
    fun aPlanChangeWhileOnScreenSwitchesTheButton() {
        val shown = mutableStateOf(state(ReportEntry.Unknown))
        composeRule.setContent { OnsiteTheme { CalendarScreen(shown.value, callbacks) } }
        button().assertIsNotEnabled()

        composeRule.runOnIdle { shown.value = state(ReportEntry.Included) }
        button().assertIsEnabled().performClick()
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertDoesNotExist()
        assertEquals(listOf(december), openedReport)

        composeRule.runOnIdle { shown.value = state(ReportEntry.Locked) }
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertExists()
        assertTrue(spokenOfButton().contains("Onsite Pro"))
        button().performClick()
        assertEquals(1, openedPro)
        assertEquals("the second click must not open the report", 1, openedReport.size)

        composeRule.runOnIdle { shown.value = state(ReportEntry.Included) }
        composeRule.onNodeWithTag(BADGE, useUnmergedTree = true).assertDoesNotExist()
        assertTrue(!spokenOfButton().contains("Onsite Pro"))
    }

    // ---- criterion 6: place and size ----

    @Test
    fun theButtonSitsRightUnderTheCountsCardAndAboveTheHolidaysCardAndTheVacationButton() {
        show(state(ReportEntry.Included, holidays = true))
        val marks = composeRule.onNodeWithTag("marks_card", useUnmergedTree = true).performScrollTo().getBoundsInRoot()
        val report = button().getBoundsInRoot()
        val holidays = composeRule.onNodeWithTag("holidays_card", useUnmergedTree = true).performScrollTo().getBoundsInRoot()
        val vacation = composeRule.onNodeWithTag("mark_vacation_button").performScrollTo().getBoundsInRoot()

        assertTrue("under the counts card: $marks vs $report", report.top >= marks.bottom)
        assertTrue("above the holidays card: $report vs $holidays", report.bottom <= holidays.top)
        assertTrue("above the vacation button: $report vs $vacation", report.bottom <= vacation.top)
    }

    @Test
    fun theButtonHasTheWidthOfTheCountsCardAndAtLeast48dpOfHeight() {
        show(state(ReportEntry.Included))
        val marks = composeRule.onNodeWithTag("marks_card", useUnmergedTree = true).performScrollTo().getBoundsInRoot()

        val node = button().assertHeightIsAtLeast(48.dp)

        val bounds = node.getBoundsInRoot()
        assertEquals(marks.left.value, bounds.left.value, 0.5f)
        assertEquals(marks.right.value, bounds.right.value, 0.5f)
    }

    @Test
    fun withoutHolidaysTheButtonStillSitsAboveTheVacationButton() {
        show(state(ReportEntry.Locked))
        val report = button().getBoundsInRoot()
        val vacation = composeRule.onNodeWithTag("mark_vacation_button").performScrollTo().getBoundsInRoot()

        assertTrue(report.bottom <= vacation.top)
    }

    private companion object {
        const val BUTTON = "calendar_report_button"
        const val BADGE = "calendar_report_badge"
    }
}
