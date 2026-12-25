package io.github.hespius.onsite.ui.home

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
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

private const val PT = "pt-rBR-w411dp-h891dp"

/**
 * The line under a target lowered by vacation: "because of N vacation days", in the number of the vacation days. A weekly goal
 * of 5 becomes ceil(5 x 4 / 5) = 4 with one vacation workday and 3 with two.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp")
class HomeVacationTextTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun line(
        vacationDays: Int,
        start: String,
    ): String {
        val target = 5 - vacationDays
        val snapshot =
            ProgressSnapshot(
                today = LocalDate.of(2026, 12, 16),
                current = PeriodProgress(Period.Week(LocalDate.of(2026, 12, 14)), 1, 5, target, vacationDays),
                attendedThisMonth = 1,
                remainingWorkdays = 3,
            )
        composeRule.setContent { OnsiteTheme { HomeContent(HomeUiState(snapshot), HomeCallbacks()) } }
        return composeRule
            .onNode(hasText(start, substring = true))
            .fetchSemanticsNode()
            .config[SemanticsProperties.Text]
            .single()
            .text
    }

    @Test
    fun oneVacationDayIsSingular() {
        assertEquals("Target lowered from 5 because of 1 vacation day", line(1, "Target lowered"))
    }

    @Test
    fun severalVacationDaysArePlural() {
        assertEquals("Target lowered from 5 because of 2 vacation days", line(2, "Target lowered"))
    }

    @Test
    @Config(qualifiers = PT)
    fun oneVacationDayIsSingularInPortuguese() {
        assertEquals("Meta reduzida de 5 por causa de 1 dia de férias", line(1, "Meta reduzida"))
    }

    @Test
    @Config(qualifiers = PT)
    fun severalVacationDaysArePluralInPortuguese() {
        assertEquals("Meta reduzida de 5 por causa de 2 dias de férias", line(2, "Meta reduzida"))
    }
}
