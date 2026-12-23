@file:Suppress("MagicNumber") // geometry of a sheet of paper, in points

package io.github.hespius.onsite.ui.report

import android.content.Context
import android.graphics.Paint
import android.graphics.RectF
import io.github.hespius.onsite.domain.model.MonthlyReport

internal const val PAGE_WIDTH = 595
internal const val PAGE_HEIGHT = 842
internal const val MARGIN = 40f
internal const val CONTENT_LEFT = MARGIN
internal const val CONTENT_RIGHT = PAGE_WIDTH - MARGIN
internal const val CONTENT_WIDTH = CONTENT_RIGHT - CONTENT_LEFT
internal const val SECTION_GAP = 16f

/** What the sections of the page share: the report, its words, the fonts and the page being built. */
internal class LayoutKit(
    context: Context,
    val report: MonthlyReport,
) {
    val b = PageBuilder()
    val texts = ReportTexts(context)
    private val fonts = PaperFonts(context)

    val wordmark = fonts.paint(Face.SPACE_GROTESK, 15f, 700, Paper.ink)
    val small = fonts.paint(Face.INTER, 9f, 400, Paper.inkSoft)
    val eyebrow = fonts.paint(Face.INTER, 9f, 700, Paper.inkSoft, spacing = 1f)
    val title = fonts.paint(Face.SPACE_GROTESK, 30f, 700, Paper.ink)
    val heading = fonts.paint(Face.SPACE_GROTESK, 11f, 700, Paper.ink, spacing = 0.2f)
    val body = fonts.paint(Face.INTER, 9.5f, 400, Paper.ink)
    val bodyBold = fonts.paint(Face.INTER, 9.5f, 700, Paper.ink)
    val note = fonts.paint(Face.INTER, 9f, 400, Paper.inkSoft)
    val footnote = fonts.paint(Face.INTER, 8f, 400, Paper.inkSoft)
    val columnTitle = fonts.paint(Face.INTER, 8f, 700, Paper.inkSoft, spacing = 0.6f)

    fun paint(
        face: Face,
        size: Float,
        weight: Int,
        color: Int,
        spacing: Float = 0f,
    ): Paint = fonts.paint(face, size, weight, color, spacing)

    /** A section heading on a line of 14 pt starting at [top]; returns the bottom. */
    fun heading(
        text: String,
        x: Float,
        top: Float,
    ): Float {
        b.text(text, x, b.baseline(heading, top, 14f), heading)
        return top + 14f
    }

    /** The row of segments of the summary: one per visit or week; a continuous bar when there are too many to read. */
    fun segmentBar(
        left: Float,
        top: Float,
        width: Float,
        bar: SummaryBar,
    ) {
        val height = 10f
        val n = bar.segments
        if (n > CONTINUOUS_BAR_FROM) {
            b.roundRect(RectF(left, top, left + width, top + height), 3f, Paper.white, Paper.green, 1.5f)
            val filledWidth = (width - 3f) * bar.filled / n
            if (filledWidth > 0f) b.roundRect(RectF(left + 1.5f, top + 1.5f, left + 1.5f + filledWidth, top + height - 1.5f), 1.5f, Paper.green, null, 0f)
            return
        }
        val dense = n > THIN_BAR_FROM
        val gap = if (dense) 1.5f else 3f
        val stroke = if (dense) 1f else 1.5f
        val segmentWidth = (width - gap * (n - 1)) / n
        for (i in 0 until n) {
            val x = left + i * (segmentWidth + gap)
            val box = RectF(x, top, x + segmentWidth, top + height)
            if (i < bar.filled) b.roundRect(box, 2f, Paper.green, null, 0f) else b.roundRect(box, 2f, Paper.white, Paper.green, stroke)
        }
    }

    private companion object {
        const val THIN_BAR_FROM = 20
        const val CONTINUOUS_BAR_FROM = 45
    }
}
