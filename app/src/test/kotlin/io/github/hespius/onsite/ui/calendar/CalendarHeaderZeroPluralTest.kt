package io.github.hespius.onsite.ui.calendar

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

private const val PT_BR = "pt-rBR-w411dp-h891dp"
private const val PT_PT = "pt-rPT-w411dp-h891dp"

/**
 * Zero visits read in the plural in Portuguese, in Brazil (whose plural rule puts 0 with 1) and in Portugal (whose rule does not).
 * "0 de 1 ida" agrees with the target. A target of 0 is real: a month of vacation lowers the target to 0.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = PT_BR)
class CalendarHeaderZeroPluralTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun assertHeader(
        visits: Int,
        target: Int?,
        expected: String,
    ) {
        val state = CalendarUiState(month = YearMonth.of(2026, 12), today = LocalDate.of(2026, 12, 16), visits = visits, target = target)
        composeRule.setContent { OnsiteTheme { CalendarScreen(state, CalendarCallbacks()) } }
        composeRule.onNodeWithTag("calendar_header_count").assertTextEquals(expected)
    }

    @Test
    fun zeroVisitsWithoutAGoalReadZeroIdas() = assertHeader(0, null, "0 idas")

    @Test
    @Config(qualifiers = PT_PT)
    fun zeroVisitsWithoutAGoalReadZeroIdasInPortugal() = assertHeader(0, null, "0 idas")

    @Test
    fun oneVisitWithoutAGoalReadsOneIda() = assertHeader(1, null, "1 ida")

    @Test
    fun zeroOfATargetOfZeroReadsZeroDeZeroIdas() = assertHeader(0, 0, "0 de 0 idas")

    @Test
    @Config(qualifiers = PT_PT)
    fun zeroOfATargetOfZeroReadsZeroDeZeroIdasInPortugal() = assertHeader(0, 0, "0 de 0 idas")

    @Test
    fun zeroOfATargetOfOneAgreesWithTheTarget() = assertHeader(0, 1, "0 de 1 ida")

    @Test
    @Config(qualifiers = "en-rUS-w411dp-h891dp")
    fun zeroVisitsStayPluralInEnglish() = assertHeader(0, null, "0 visits")
}
