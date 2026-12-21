@file:Suppress("MagicNumber") // sample data for previews

package io.github.hespius.onsite.ui.home

import androidx.compose.runtime.Composable
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import java.time.LocalDate
import java.time.YearMonth

private val december = Period.Month(YearMonth.of(2026, 12))
private val week = Period.Week(LocalDate.of(2026, 12, 14))

private val previousMonths =
    listOf(
        PeriodProgress(Period.Month(YearMonth.of(2026, 11)), 9, 8, 8, 0),
        PeriodProgress(Period.Month(YearMonth.of(2026, 10)), 4, 8, 8, 0),
    )

private fun snapshot(
    current: PeriodProgress,
    previous: List<PeriodProgress> = previousMonths,
) = ProgressSnapshot(
    today = LocalDate.of(2026, 12, 16),
    current = current,
    attendedThisMonth = current.attendedDays,
    lastVisit = LocalDate.of(2026, 12, 15),
    remainingWorkdays = 11,
    lastWeek = listOf(7, 8, 9, 10, 11).map { DayVisit(LocalDate.of(2026, 12, it), it != 9 && it != 11) },
    previousPeriods = previous,
)

@Composable
private fun HomePreview(state: HomeUiState) {
    OnsitePreview { HomeContent(state, HomeCallbacks()) }
}

@OnsitePreviews
@Composable
private fun HomeMonthlyPreview() = HomePreview(HomeUiState(snapshot(PeriodProgress(december, 5, 8, 8, 0))))

@OnsitePreviews
@Composable
private fun HomeGoalMetPreview() = HomePreview(HomeUiState(snapshot(PeriodProgress(december, 8, 8, 8, 0))))

@OnsitePreviews
@Composable
private fun HomeWeeklyPreview() = HomePreview(HomeUiState(snapshot(PeriodProgress(week, 2, 3, 3, 0), emptyList())))

@OnsitePreviews
@Composable
private fun HomeNoGoalPreview() =
    HomePreview(HomeUiState(snapshot(PeriodProgress(december, 5, null, null, 0), emptyList()), hasGoal = false))

@OnsitePreviews
@Composable
private fun HomeDetectionStoppedPreview() = HomePreview(HomeUiState(snapshot(PeriodProgress(december, 5, 8, 8, 0)), canDetect = false))

@OnsitePreviews
@Composable
private fun HomeOfficeNotSetPreview() = HomePreview(HomeUiState(snapshot(PeriodProgress(december, 5, 8, 8, 0)), officeSet = false))
