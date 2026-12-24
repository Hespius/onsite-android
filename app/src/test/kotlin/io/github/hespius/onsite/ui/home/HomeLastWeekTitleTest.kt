package io.github.hespius.onsite.ui.home

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

private const val PT = "pt-rBR-w411dp-h891dp"

/**
 * The title over the last week names the range of the five days shown, Monday to Friday, both ends included. TalkBack reads the
 * same text. The format of the range is free; its day numbers and months are not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en-rUS-w411dp-h891dp")
class HomeLastWeekTitleTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun title(monday: LocalDate): String {
        val snapshot =
            ProgressSnapshot(
                today = LocalDate.of(2026, 12, 24),
                current = PeriodProgress(Period.Month(YearMonth.of(2026, 12)), 5, 8, 8, 0),
                attendedThisMonth = 5,
                lastWeek = (0L..4L).map { DayVisit(monday.plusDays(it), visited = false) },
            )
        composeRule.setContent { OnsiteTheme { HomeContent(HomeUiState(snapshot), HomeCallbacks()) } }
        val config = composeRule.onNodeWithTag("home_last_week_title").fetchSemanticsNode().config
        assertNull("the title is read as it is written", config.getOrNull(SemanticsProperties.ContentDescription))
        return config[SemanticsProperties.Text].single().text
    }

    private fun assertRange(
        title: String,
        days: List<Int>,
        months: List<String>,
    ) {
        val range = title.substringAfter('·').lowercase()
        val shownDays = Regex("\\d+").findAll(range).map { it.value.toInt() }.filter { it <= 31 }.toList()
        assertEquals("days of the range in '$title'", days, shownDays)
        months.forEach { assertTrue("'$title' does not name $it", it in range) }
    }

    @Test
    fun aWeekInOneMonthRunsFromMondayToFriday() {
        assertRange(title(LocalDate.of(2026, 12, 14)), listOf(14, 18), listOf("dec"))
    }

    @Test
    @Config(qualifiers = PT)
    fun aWeekInOneMonthRunsFromMondayToFridayInPortuguese() {
        assertRange(title(LocalDate.of(2026, 12, 14)), listOf(14, 18), listOf("dez"))
    }

    @Test
    fun aWeekAcrossTwoMonthsEndsOnItsFriday() {
        assertRange(title(LocalDate.of(2026, 11, 30)), listOf(30, 4), listOf("nov", "dec"))
    }

    @Test
    @Config(qualifiers = PT)
    fun aWeekAcrossTwoMonthsEndsOnItsFridayInPortuguese() {
        assertRange(title(LocalDate.of(2026, 11, 30)), listOf(30, 4), listOf("nov", "dez"))
    }

    @Test
    fun aWeekAcrossTwoYearsReachesTheFirstOfJanuary() {
        assertRange(title(LocalDate.of(2026, 12, 28)), listOf(28, 1), listOf("dec", "jan"))
    }

    @Test
    @Config(qualifiers = PT)
    fun aWeekAcrossTwoYearsReachesTheFirstOfJanuaryInPortuguese() {
        assertRange(title(LocalDate.of(2026, 12, 28)), listOf(28, 1), listOf("dez", "jan"))
    }
}
