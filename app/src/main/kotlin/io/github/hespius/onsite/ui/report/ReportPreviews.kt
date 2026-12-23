package io.github.hespius.onsite.ui.report

import androidx.compose.runtime.Composable
import io.github.hespius.onsite.domain.model.MonthlyReport
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.ReportPeriod
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import java.time.LocalDate
import java.time.YearMonth

private val sampleMonth = YearMonth.of(2026, 11)

private val sampleReport: MonthlyReport =
    LocalDate.of(2026, 11, 3).let { first ->
        val visits = listOf(first, first.plusDays(1), first.plusDays(7), first.plusDays(8))
        MonthlyReport(
            month = sampleMonth,
            generatedOn = LocalDate.of(2026, 12, 1),
            inProgress = false,
            periods = listOf(ReportPeriod(Period.Month(sampleMonth), visits, baseTarget = 4, target = 4, vacationWorkdays = 0)),
            detectedDays = visits,
            manualDays = emptyList(),
            vacationDays = emptyList(),
            daysOff = emptyList(),
            holidays = emptyList(),
        )
    }

@OnsitePreviews
@Composable
private fun ReportScreenPreview() {
    OnsitePreview {
        ReportScreen(ReportUiState(sampleMonth, ReportContent.Ready(sampleReport), canGoNext = true), ReportCallbacks())
    }
}

@OnsitePreviews
@Composable
private fun ReportScreenLockedPreview() {
    OnsitePreview { ReportScreen(ReportUiState(sampleMonth, ReportContent.Locked, canGoNext = true), ReportCallbacks()) }
}
