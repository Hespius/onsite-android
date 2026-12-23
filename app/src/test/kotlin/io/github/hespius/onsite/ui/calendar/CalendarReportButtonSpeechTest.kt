package io.github.hespius.onsite.ui.calendar

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * R10 rework, item 1: TalkBack must speak the title of the report button once. A contentDescription on a node that merges its
 * descendants, while the child Text keeps its text, is read as an extra item next to the text.
 *
 * What a node says on its own: its ContentDescription when it has one (it replaces its text), otherwise its Text.
 * In the unmerged tree of the button exactly one node says the title; the tagged button node has no ContentDescription of its own;
 * and the merged node speaks exactly the title, plus ", part of Onsite Pro" when locked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp")
class CalendarReportButtonSpeechTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun show(report: ReportEntry) {
        val state = CalendarUiState(month = YearMonth.of(2026, 12), today = LocalDate.of(2026, 12, 16), report = report)
        composeRule.setContent { OnsiteTheme { CalendarScreen(state, CalendarCallbacks()) } }
        composeRule.onNodeWithTag(BUTTON).performScrollTo()
    }

    private fun own(node: SemanticsNode): String {
        val description = node.config.getOrNull(SemanticsProperties.ContentDescription)
        return if (description != null) {
            description.joinToString(", ")
        } else {
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(", ") { it.text }
        }
    }

    private fun subtree(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap { subtree(it) }

    private fun mergedSpeech(): String {
        val config = composeRule.onNodeWithTag(BUTTON).fetchSemanticsNode().config
        return (
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
        ).joinToString(", ")
    }

    private fun check(
        report: ReportEntry,
        title: String,
        spoken: String,
    ) {
        show(report)

        val unmerged = composeRule.onNodeWithTag(BUTTON, useUnmergedTree = true).fetchSemanticsNode()
        val sayingTheTitle = subtree(unmerged).filter { own(it).contains(title) }.map { own(it) }
        assertEquals("nodes that speak the title for $report: $sayingTheTitle", 1, sayingTheTitle.size)
        assertNull("the button has its own description", unmerged.config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(spoken, mergedSpeech())
    }

    @Test
    fun onProTalkBackHearsTheTitleOnce() = check(ReportEntry.Included, "Monthly report", "Monthly report")

    @Test
    fun onTheStandardPlanTalkBackHearsTheTitleOnceAndThatItIsPartOfOnsitePro() =
        check(ReportEntry.Locked, "Monthly report", "Monthly report, part of Onsite Pro")

    @Test
    fun withAnUnknownPlanTalkBackHearsTheTitleOnce() = check(ReportEntry.Unknown, "Monthly report", "Monthly report")

    @Test
    @Config(qualifiers = "pt-w411dp-h891dp")
    fun naPlanoProTalkBackLeORelatorioUmaVez() = check(ReportEntry.Included, "Relatório do mês", "Relatório do mês")

    @Test
    @Config(qualifiers = "pt-w411dp-h891dp")
    fun noPlanoPadraoTalkBackLeORelatorioUmaVezEQueFazParteDoOnsitePro() =
        check(ReportEntry.Locked, "Relatório do mês", "Relatório do mês, faz parte do Onsite Pro")

    @Test
    @Config(qualifiers = "pt-w411dp-h891dp")
    fun comPlanoDesconhecidoTalkBackLeORelatorioUmaVez() = check(ReportEntry.Unknown, "Relatório do mês", "Relatório do mês")

    private companion object {
        const val BUTTON = "calendar_report_button"
    }
}
