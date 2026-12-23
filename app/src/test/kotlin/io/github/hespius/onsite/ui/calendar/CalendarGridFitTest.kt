package io.github.hespius.onsite.ui.calendar

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.NationalHoliday
import io.github.hespius.onsite.ui.cutProblem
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
import java.time.LocalDate
import java.time.YearMonth

/**
 * R10 rework, item 5: the Calendar stays whole on narrow screens at large fonts. At 320 dp with font scale 2.0 and at 360 dp with 1.5,
 * in Portuguese and English: the month title splits no word in any of the twelve months, and every day number of December 2026 is
 * whole on one line inside its cell, including today's bold two-digit number (today = 22, which showed "2" today) and the bold
 * marked days. At 411 dp with font 1.0 the layout stays as it is: cells of 46 dp, numbers on one line.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal abstract class CalendarGridFitTestBase {
    @get:Rule
    val composeRule = createComposeRule()

    abstract val fontScale: Float

    private val today = LocalDate.of(2026, 12, 22)
    private val december = YearMonth.of(2026, 12)

    private fun d(day: Int) = LocalDate.of(2026, 12, day)

    /** Attended days are never after today (22); vacation may be in the future. */
    private val everyTwoDigitDayMarked: Map<LocalDate, DayMark> =
        (10..22).associate { d(it) to if (it % 2 == 0) DayMark.ATTENDED_AUTOMATIC else DayMark.ATTENDED_MANUAL } +
            (23..31).associate { d(it) to DayMark.VACATION }

    private val mixedMarks: Map<LocalDate, DayMark> =
        mapOf(
            d(1) to DayMark.ATTENDED_AUTOMATIC,
            d(2) to DayMark.ATTENDED_MANUAL,
            d(3) to DayMark.VACATION,
            d(4) to DayMark.ABSENCE,
            d(7) to DayMark.NOT_ATTENDED_MANUAL,
            d(10) to DayMark.ATTENDED_AUTOMATIC,
            d(11) to DayMark.ATTENDED_AUTOMATIC,
            d(12) to DayMark.ATTENDED_MANUAL,
            d(15) to DayMark.ABSENCE,
            d(16) to DayMark.ABSENCE,
            d(17) to DayMark.VACATION,
            d(18) to DayMark.VACATION,
            d(22) to DayMark.ATTENDED_MANUAL,
            d(25) to DayMark.VACATION,
            d(28) to DayMark.VACATION,
        )

    private fun begin(state: CalendarUiState) {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                OnsiteTheme { CalendarScreen(state, CalendarCallbacks()) }
            }
        }
    }

    private fun state(marks: Map<LocalDate, DayMark>) =
        CalendarUiState(
            month = december,
            today = today,
            marks = marks,
            visits = 5,
            target = 8,
            holidays = mapOf(d(25) to NationalHoliday.CHRISTMAS),
        )

    private fun descendants(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap { descendants(it) }

    private fun checkEveryDayNumber(marks: Map<LocalDate, DayMark>) {
        begin(state(marks))
        verifyEveryDayNumber()
    }

    private fun verifyEveryDayNumber() {
        val problems = (1..december.lengthOfMonth()).flatMap { dayNumberProblems(it) }
        assertTrue("day numbers are not whole:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    private fun dayNumberProblems(day: Int): List<String> {
        val label = if (d(day) == today) "today ($day)" else "day $day"
        val cell = composeRule.onNodeWithTag("day_${d(day)}", useUnmergedTree = true).fetchSemanticsNode()
        val number = descendants(cell).firstOrNull { it.config.contains(SemanticsProperties.Text) }
        val layouts = mutableListOf<TextLayoutResult>()
        number?.config?.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.firstOrNull()
        if (number == null || layout == null) return listOf("$label has no measured number")
        val shown = number.config[SemanticsProperties.Text].joinToString("") { it.text }
        val outside = number.boundsInRoot.left < cell.boundsInRoot.left - 1f || number.boundsInRoot.right > cell.boundsInRoot.right + 1f
        return listOfNotNull(
            if (shown != day.toString()) "$label shows '$shown'" else null,
            if (layout.lineCount != 1) "$label is on ${layout.lineCount} lines" else null,
            cutProblem(shown, layout)?.let { "$label: $it" },
            if (outside) "$label leaves its cell: ${number.boundsInRoot} in ${cell.boundsInRoot}" else null,
        )
    }

    @Test
    fun everyDayNumberIsWholeOnOneLineWhenNothingIsMarked() = checkEveryDayNumber(emptyMap())

    @Test
    fun everyDayNumberIsWholeOnOneLineWhenEveryTwoDigitDayIsMarked() = checkEveryDayNumber(everyTwoDigitDayMarked)

    @Test
    fun everyDayNumberIsWholeOnOneLineWithMixedMarksAndAHoliday() = checkEveryDayNumber(mixedMarks)

    @Test
    fun theMonthTitleSplitsNoWordInAnyMonth() {
        val month = mutableStateOf(YearMonth.of(2026, 1))
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                OnsiteTheme { CalendarScreen(CalendarUiState(month = month.value, today = today, visits = 5, target = 8), CalendarCallbacks()) }
            }
        }
        val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)
        val rootWidth = composeRule.onRoot().fetchSemanticsNode().size.width
        val problems = mutableListOf<String>()
        for (number in 1..MONTHS) {
            composeRule.runOnIdle { month.value = YearMonth.of(2026, number) }
            composeRule.waitForIdle()
            val title = composeRule.onNode(heading)
            val layout = title.textLayout()
            assertNotNull("month $number has no text layout", layout)
            val shown = layout!!.layoutInput.text.text
            wordSplitProblem(layout)?.let { problems += "month $number: $it" }
            cutProblem(shown, layout)?.let { problems += "month $number: $it" }
            val bounds = title.fetchSemanticsNode().boundsInRoot
            if (bounds.left < -1f || bounds.right > rootWidth + 1f) problems += "month $number: '$shown' leaves the screen width"
        }
        assertTrue("the month title is broken:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    /** Only meaningful, and only run, where the layout must stay as it is. */
    protected fun checkNormalLayoutIsUnchanged() {
        begin(state(mixedMarks))
        composeRule.onNodeWithTag("day_$today").assertWidthIsEqualTo(46.dp).assertHeightIsEqualTo(46.dp)
        composeRule.onNodeWithTag("day_${d(10)}").assertWidthIsEqualTo(46.dp).assertHeightIsEqualTo(46.dp)
        assertEquals(1f, fontScale, 0f)
        verifyEveryDayNumber()
    }

    private companion object {
        const val MONTHS = 12
    }
}

@Config(sdk = [34], qualifiers = "pt-w320dp-h640dp-xxhdpi")
internal class CalendarGridFit320Font2PtTest : CalendarGridFitTestBase() {
    override val fontScale = 2f
}

@Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xxhdpi")
internal class CalendarGridFit320Font2EnTest : CalendarGridFitTestBase() {
    override val fontScale = 2f
}

@Config(sdk = [34], qualifiers = "pt-w360dp-h740dp-xxhdpi")
internal class CalendarGridFit360Font15PtTest : CalendarGridFitTestBase() {
    override val fontScale = 1.5f
}

@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xxhdpi")
internal class CalendarGridFit360Font15EnTest : CalendarGridFitTestBase() {
    override val fontScale = 1.5f
}

@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
internal class CalendarGridFit411Font1Test : CalendarGridFitTestBase() {
    override val fontScale = 1f

    @Test
    fun theNormalLayoutStaysAsItIs() = checkNormalLayoutIsUnchanged()
}
