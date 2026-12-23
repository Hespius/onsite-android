package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.domain.model.MonthlyReport
import java.time.YearMonth

/** What the body of the report screen shows. */
sealed interface ReportContent {
    data object Loading : ReportContent

    /** The plan does not include the report. */
    data object Locked : ReportContent

    /** Reading the report failed; the person can try again. */
    data object Failed : ReportContent

    data class Ready(
        val report: MonthlyReport,
    ) : ReportContent
}

data class ReportUiState(
    val month: YearMonth,
    val content: ReportContent,
    /** False on the current month: the report of a future month does not exist. */
    val canGoNext: Boolean,
    /** The PDF is being made. */
    val sharing: Boolean = false,
    /** The last try to make the PDF failed. */
    val shareFailed: Boolean = false,
) {
    /** A report with records, and no export running. A month with only holidays has nothing to share. */
    val canShare: Boolean
        get() = !sharing && content is ReportContent.Ready && content.report.hasRecords
}
