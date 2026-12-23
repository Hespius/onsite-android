@file:Suppress("MagicNumber") // geometry of a sheet of paper, in points

package io.github.hespius.onsite.ui.report

import io.github.hespius.onsite.R

/** The line under the page, its text ending on the bottom margin. */
internal fun LayoutKit.footer() {
    val lines = b.wrap(texts.string(R.string.report_footer), footnote, CONTENT_WIDTH)
    val top = PAGE_HEIGHT - MARGIN - lines.size * 11f
    b.hLine(CONTENT_LEFT, CONTENT_RIGHT, top - 6f, 0.6f, Paper.line)
    b.paragraph(texts.string(R.string.report_footer), CONTENT_LEFT, top, CONTENT_WIDTH, footnote, 11f)
}
