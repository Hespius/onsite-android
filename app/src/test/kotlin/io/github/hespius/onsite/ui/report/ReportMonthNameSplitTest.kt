package io.github.hespius.onsite.ui.report

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.ui.textLayout
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import io.github.hespius.onsite.ui.wordSplitProblem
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
 * R10, item 8: no month name of the month row is broken over two lines, for every font scale from 1.0 to 2.0 in steps of 0.05,
 * for each of the twelve months, at 320, 360 and 411 dp wide, in Portuguese and English, always at 3x density.
 * One composition per class: the month and the font scale are swapped in place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
internal abstract class ReportMonthNameSplitTestBase {
    @get:Rule
    val composeRule = createComposeRule()

    private val month = mutableStateOf(YearMonth.of(2026, 1))
    private val fontScale = mutableStateOf(1f)

    @Test
    fun noMonthNameIsSplitAtAnyFontScaleFromOneToTwo() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale.value)) {
                OnsiteTheme(Appearance.DEFAULT) {
                    ReportScreen(ReportUiState(month.value, ReportContent.Loading, canGoNext = true), noCallbacks())
                }
            }
        }
        val problems = mutableListOf<String>()
        for (step in 0..SCALE_STEPS) {
            val scale = 1f + step * SCALE_STEP
            composeRule.runOnIdle { fontScale.value = scale }
            for (number in 1..MONTHS) {
                composeRule.runOnIdle { month.value = YearMonth.of(2026, number) }
                composeRule.waitForIdle()
                val layout = composeRule.onNodeWithTag(MONTH).textLayout()
                assertNotNull("month $number at font scale $scale has no text layout", layout)
                wordSplitProblem(layout!!)?.let { problems += "font scale $scale: $it" }
            }
        }
        assertTrue("a month name is split:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    private companion object {
        const val MONTHS = 12
        const val SCALE_STEPS = 20
        const val SCALE_STEP = 0.05f
    }
}

@Config(sdk = [34], qualifiers = "pt-w320dp-h640dp-xxhdpi")
internal class ReportMonthNameSplit320PtTest : ReportMonthNameSplitTestBase()

@Config(sdk = [34], qualifiers = "pt-w360dp-h740dp-xxhdpi")
internal class ReportMonthNameSplit360PtTest : ReportMonthNameSplitTestBase()

@Config(sdk = [34], qualifiers = "pt-w411dp-h891dp-xxhdpi")
internal class ReportMonthNameSplit411PtTest : ReportMonthNameSplitTestBase()

@Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xxhdpi")
internal class ReportMonthNameSplit320EnTest : ReportMonthNameSplitTestBase()

@Config(sdk = [34], qualifiers = "en-w360dp-h740dp-xxhdpi")
internal class ReportMonthNameSplit360EnTest : ReportMonthNameSplitTestBase()

@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
internal class ReportMonthNameSplit411EnTest : ReportMonthNameSplitTestBase()

private fun noCallbacks() =
    ReportCallbacks(onBack = {
    }, onPreviousMonth = {}, onNextMonth = {}, onShare = {}, onDismissError = {}, onOpenPro = {}, onRetry = {})
