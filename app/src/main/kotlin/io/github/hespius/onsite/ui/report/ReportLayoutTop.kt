@file:Suppress("MagicNumber") // geometry of a sheet of paper, in points

package io.github.hespius.onsite.ui.report

import android.graphics.RectF
import io.github.hespius.onsite.R

private const val BADGE_HEIGHT = 18f

/** Wordmark, date, report name, month and, for a month still running, its badge. Returns the bottom. */
internal fun LayoutKit.header(): Float {
    val wordmarkBaseline = b.baseline(wordmark, MARGIN, 20f)
    b.text(texts.string(R.string.report_wordmark), CONTENT_LEFT, wordmarkBaseline, wordmark)
    b.text(texts.string(R.string.report_generated_on, texts.date(report.generatedOn)), CONTENT_RIGHT, wordmarkBaseline, small, Align.RIGHT)

    val eyebrowTop = MARGIN + 20f + 22f
    b.text(texts.string(R.string.report_title_label), CONTENT_LEFT, b.baseline(eyebrow, eyebrowTop, 11f), eyebrow)
    val titleTop = eyebrowTop + 11f
    val titleBounds = b.text(texts.monthTitle(report.month), CONTENT_LEFT, b.baseline(title, titleTop, 38f), title)
    val titleBottom = titleTop + 38f
    if (!report.inProgress) return titleBottom

    val badge = texts.string(R.string.report_in_progress_badge, texts.date(report.generatedOn))
    val badgePaint = paint(Face.INTER, 9.5f, 700, Paper.green)
    val badgeWidth = 6f + ICON_SIZE + 5f + badgePaint.measureText(badge) + 8f
    val sideBySide = titleBounds.right + 14f + badgeWidth <= CONTENT_RIGHT
    val left = if (sideBySide) titleBounds.right + 14f else CONTENT_LEFT
    val top = if (sideBySide) titleTop + (38f - BADGE_HEIGHT) / 2f else titleBottom + 2f
    b.roundRect(RectF(left, top, left + badgeWidth, top + BADGE_HEIGHT), 4f, null, Paper.green, 1.2f)
    b.icon(Icon.CLOCK, left + 6f, top + (BADGE_HEIGHT - ICON_SIZE) / 2f, ICON_SIZE, Paper.green)
    b.text(badge, left + 6f + ICON_SIZE + 5f, b.baseline(badgePaint, top, BADGE_HEIGHT), badgePaint)
    return if (sideBySide) titleBottom else top + BADGE_HEIGHT
}

private const val ICON_SIZE = 11f
private const val STATUS_ICON = 13f

internal fun Tone.paperColor() =
    when (this) {
        Tone.OK -> Paper.green
        Tone.BAD -> Paper.error
        Tone.PROGRESS -> Paper.ink
        Tone.NEUTRAL -> Paper.inkSoft
    }

internal fun Tone.icon() =
    when (this) {
        Tone.OK -> Icon.CHECK
        Tone.BAD -> Icon.CROSS
        Tone.PROGRESS -> Icon.CLOCK
        Tone.NEUTRAL -> Icon.DASH
    }

/**
 * The summary between two rules: the number on the left, status, bar and note on the right. Without status and bar
 * the note is one sentence set beside the number, on its baseline. Returns the bottom.
 */
internal fun LayoutKit.hero(
    top: Float,
    summary: Summary,
): Float {
    val label = paint(Face.INTER, 8.5f, 700, Paper.inkSoft, spacing = 0.6f)
    val big = paint(Face.SPACE_GROTESK, 46f, 700, Paper.ink)
    val unit = paint(Face.SPACE_GROTESK, 15f, 600, Paper.ink)

    val digits = b.digitHeight(big)
    val bigWidth = big.measureText(summary.big)
    val smallWidth = summary.small?.let { 8f + unit.measureText(it) } ?: 0f
    val besideNumber = summary.status == null && summary.bar == null
    val leftWidth = if (besideNumber) bigWidth else maxOf(label.measureText(summary.label), bigWidth + smallWidth)
    val leftHeight = 11f + 7f + digits
    val rightX = CONTENT_LEFT + leftWidth + if (besideNumber) 14f else 22f
    val rightWidth = CONTENT_RIGHT - rightX
    val noteLines = b.wrap(summary.note, note, rightWidth)
    var rightHeight = noteLines.size * 12f
    if (summary.status != null) rightHeight += 14f + 6f
    if (summary.bar != null) rightHeight += 10f + 6f
    // Beside the number the note hangs from the number's baseline: its first line is the lowest point of the number.
    val contentHeight = if (besideNumber) maxOf(leftHeight, leftHeight + (noteLines.size - 1) * 12f + 3f) else maxOf(leftHeight, rightHeight)

    b.hLine(CONTENT_LEFT, CONTENT_RIGHT, top + 0.6f, 1.2f, Paper.ink)
    val contentTop = top + 1.2f + 12f

    val leftTop = if (besideNumber) contentTop else contentTop + (contentHeight - leftHeight) / 2f
    b.text(summary.label, CONTENT_LEFT, b.baseline(label, leftTop, 11f), label)
    val bigBaseline = leftTop + 11f + 7f + digits
    b.text(summary.big, CONTENT_LEFT, bigBaseline, big)
    summary.small?.let { b.text(it, CONTENT_LEFT + bigWidth + 8f, bigBaseline, unit) }

    if (besideNumber) {
        noteLines.forEachIndexed { i, line -> b.text(line, rightX, bigBaseline + i * 12f, note) }
    } else {
        var y = contentTop + (contentHeight - rightHeight) / 2f
        summary.status?.let { s ->
            val color = s.tone.paperColor()
            b.icon(s.tone.icon(), rightX, y + (14f - STATUS_ICON) / 2f, STATUS_ICON, color)
            val statusPaint = paint(Face.INTER, 11f, 600, color)
            b.text(s.text, rightX + STATUS_ICON + 5f, b.baseline(statusPaint, y, 14f), statusPaint)
            y += 14f + 6f
        }
        summary.bar?.let {
            segmentBar(rightX, y, rightWidth, it)
            y += 10f + 6f
        }
        b.paragraph(summary.note, rightX, y, rightWidth, note, 12f)
    }

    val bottom = contentTop + contentHeight + 12f
    b.hLine(CONTENT_LEFT, CONTENT_RIGHT, bottom, 0.6f, Paper.line)
    return bottom
}
