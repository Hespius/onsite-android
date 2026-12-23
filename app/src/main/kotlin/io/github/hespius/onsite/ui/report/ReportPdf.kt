package io.github.hespius.onsite.ui.report

import android.content.Context
import android.graphics.pdf.PdfDocument
import io.github.hespius.onsite.domain.model.MonthlyReport
import java.io.ByteArrayOutputStream
import java.io.OutputStream

private const val SECTION_GAP_TABLE = 14f

/**
 * Draws the monthly report as one A4 page of vector text and shapes. The page is in points, so the font scale, the
 * density and the dark theme of the phone never change it. It holds no times, sessions or office location.
 */
class ReportPdf(
    private val context: Context,
) {
    /**
     * Writes [report] as a PDF to [out]. The document is always closed; [out] is never closed here. The document goes to
     * memory first and is copied from Kotlin: the native stream adaptor of [PdfDocument.writeTo] swallows an exception of
     * [out], so a full disk would look like success.
     */
    fun write(
        report: MonthlyReport,
        out: OutputStream,
    ) {
        val page = page(report)
        val bytes = ByteArrayOutputStream()
        val document = PdfDocument()
        try {
            val sheet = document.startPage(PdfDocument.PageInfo.Builder(page.width, page.height, 1).create())
            try {
                page.draw(sheet.canvas)
            } finally {
                document.finishPage(sheet)
            }
            document.writeTo(bytes)
        } finally {
            document.close()
        }
        out.write(bytes.toByteArray())
        out.flush()
    }

    internal fun page(report: MonthlyReport): ReportPage {
        val kit = LayoutKit(context, report)
        var y = kit.header()
        y = kit.hero(y + SECTION_GAP, report.summary(kit.texts))
        y = kit.daysSection(y + SECTION_GAP)
        if (report.hasPeriodTable) kit.periodTable(y + SECTION_GAP_TABLE)
        kit.footer()
        return kit.b.build(PAGE_WIDTH, PAGE_HEIGHT)
    }
}
