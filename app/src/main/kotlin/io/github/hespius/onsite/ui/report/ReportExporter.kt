package io.github.hespius.onsite.ui.report

import android.content.Intent
import io.github.hespius.onsite.domain.model.MonthlyReport

/** Turns a monthly report into the Intent that shares its PDF. It fails with an exception when the file cannot be made. */
interface ReportExporter {
    suspend fun export(report: MonthlyReport): Intent
}

/**
 * Writes the report PDF in the cache and builds the share sheet for it. [ReportShare.writeReport] switches to the IO dispatcher
 * before anything is drawn, so the page is never laid out on the caller's thread.
 */
class PdfReportExporter(
    private val pdf: ReportPdf,
    private val share: ReportShare,
) : ReportExporter {
    override suspend fun export(report: MonthlyReport): Intent {
        val file = share.writeReport(report.month) { pdf.write(report, it) }
        return share.shareIntent(file)
    }
}
