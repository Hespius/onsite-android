@file:Suppress("MagicNumber") // geometry of a sheet of paper, in points

package io.github.hespius.onsite.ui.report

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import io.github.hespius.onsite.R

/** A text the page draws, and the box it takes. Tests read these; the drawing itself is in [ReportPage]. */
internal data class PlacedText(
    val text: String,
    val bounds: RectF,
)

/** One thing the page paints. */
internal fun interface PageItem {
    fun draw(canvas: Canvas)
}

/** An A4 sheet in points: the texts it shows and everything it paints. It never depends on the screen, density, font scale or theme. */
internal class ReportPage(
    val width: Int,
    val height: Int,
    val texts: List<PlacedText>,
    private val items: List<PageItem>,
) {
    fun draw(canvas: Canvas) {
        canvas.drawColor(Color.WHITE)
        items.forEach { it.draw(canvas) }
    }
}

/** Colours of the paper. The PDF is a printed sheet: it has no dark theme, so these do not come from the app theme. */
internal object Paper {
    val ink = Color.parseColor("#1A1C16")
    val inkSoft = Color.parseColor("#454A3E")
    val green = Color.parseColor("#243B17")
    val error = Color.parseColor("#8A2D1A")
    val line = Color.parseColor("#8A8E80")
    val faint = Color.parseColor("#737769")
    val dayOff = Color.parseColor("#E6E8DE")
    val vacation = Color.parseColor("#E9C56B")
    val vacationEdge = Color.parseColor("#7A5C0E")
    val white = Color.WHITE
}

internal enum class Face { INTER, SPACE_GROTESK }

/** The two bundled fonts, loaded once per page. [paint] sets the weight through the font's variation axis. */
internal class PaperFonts(
    context: Context,
) {
    private val inter = ResourcesCompat.getFont(context, R.font.inter_variable) ?: Typeface.DEFAULT
    private val grotesk = ResourcesCompat.getFont(context, R.font.space_grotesk_variable) ?: Typeface.DEFAULT

    fun paint(
        face: Face,
        size: Float,
        weight: Int,
        color: Int,
        spacing: Float = 0f,
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            typeface = if (face == Face.INTER) inter else grotesk
            textSize = size
            this.color = color
            letterSpacing = spacing / size
            if (!setFontVariationSettings("'wght' $weight") && weight >= 600) isFakeBoldText = true
        }
}

/** Kept between a weekday and its number so that a line never breaks there; written as a plain space on the page. */
internal const val NO_BREAK_SPACE = '\u00A0'

internal enum class Align { LEFT, CENTER, RIGHT }

/** Collects the texts and the paint operations of a page, always in points. */
internal class PageBuilder {
    val texts = mutableListOf<PlacedText>()
    val items = mutableListOf<PageItem>()

    /** Baseline that centres the line box of [paint] in a line of [lineHeight] starting at [top]. */
    fun baseline(
        paint: Paint,
        top: Float,
        lineHeight: Float,
    ): Float {
        val fm = paint.fontMetrics
        return top + (lineHeight - (fm.descent - fm.ascent)) / 2f - fm.ascent
    }

    /** Height of the digits of [paint]: what the eye sees of a number. */
    fun digitHeight(paint: Paint): Float {
        val r = Rect()
        paint.getTextBounds("0", 0, 1, r)
        return -r.top.toFloat()
    }

    /** Draws [text] with its baseline at [baseline]; [x] is the left, centre or right edge. Returns the box it takes. */
    fun text(
        raw: String,
        x: Float,
        baseline: Float,
        paint: Paint,
        align: Align = Align.LEFT,
    ): RectF {
        val text = raw.replace(NO_BREAK_SPACE, ' ')
        val width = paint.measureText(text)
        val left =
            when (align) {
                Align.LEFT -> x
                Align.CENTER -> x - width / 2f
                Align.RIGHT -> x - width
            }
        val bounds = inkBounds(text, left, width, baseline, paint)
        texts += PlacedText(text, bounds)
        items += PageItem { it.drawText(text, left, baseline, paint) }
        return bounds
    }

    /** One text that is drawn in two styles: [tail] starts at [tailFrom]. It is a single [PlacedText]. */
    fun textWithTail(
        raw: String,
        tailFrom: Int,
        x: Float,
        baseline: Float,
        paint: Paint,
        tailPaint: Paint,
    ): RectF {
        val text = raw.replace(NO_BREAK_SPACE, ' ')
        val head = text.substring(0, tailFrom)
        val headWidth = paint.measureText(head)
        val width = headWidth + tailPaint.measureText(text.substring(tailFrom))
        val bounds = inkBounds(text, x, width, baseline, paint)
        texts += PlacedText(text, bounds)
        items +=
            PageItem {
                it.drawText(head, x, baseline, paint)
                it.drawText(text.substring(tailFrom), x + headWidth, baseline, tailPaint)
            }
        return bounds
    }

    private fun inkBounds(
        text: String,
        left: Float,
        width: Float,
        baseline: Float,
        paint: Paint,
    ): RectF {
        val r = Rect()
        paint.getTextBounds(text, 0, text.length, r)
        return RectF(left, baseline + r.top, left + width, baseline + r.bottom)
    }

    /** Breaks [text] at spaces into lines no wider than [maxWidth]; a word wider than that is broken by letters. */
    fun wrap(
        text: String,
        paint: Paint,
        maxWidth: Float,
    ): List<String> {
        val lines = mutableListOf<String>()
        var line = ""
        for (word in text.split(' ').filter { it.isNotEmpty() }) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(candidate) <= maxWidth) {
                line = candidate
                continue
            }
            if (line.isNotEmpty()) lines += line
            line = ""
            var rest = word
            while (paint.measureText(rest) > maxWidth) {
                val fit = paint.breakText(rest, true, maxWidth, null).coerceAtLeast(1)
                lines += rest.substring(0, fit)
                rest = rest.substring(fit)
            }
            line = rest
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }

    /** Draws a wrapped paragraph from [top]; returns its bottom. */
    fun paragraph(
        text: String,
        x: Float,
        top: Float,
        width: Float,
        paint: Paint,
        lineHeight: Float,
    ): Float {
        val lines = wrap(text, paint, width)
        lines.forEachIndexed { i, line -> text(line, x, baseline(paint, top + i * lineHeight, lineHeight), paint) }
        return top + lines.size * lineHeight
    }

    fun hLine(
        left: Float,
        right: Float,
        y: Float,
        stroke: Float,
        color: Int,
    ) {
        val paint = stroke(stroke, color)
        items += PageItem { it.drawLine(left, y, right, y, paint) }
    }

    fun roundRect(
        rect: RectF,
        radius: Float,
        fill: Int?,
        strokeColor: Int?,
        strokeWidth: Float,
    ) {
        val fillPaint = fill?.let { Paint(Paint.ANTI_ALIAS_FLAG).apply { color = it } }
        val strokePaint = strokeColor?.let { stroke(strokeWidth, it) }
        val outline = RectF(rect).apply { if (strokePaint != null) inset(strokeWidth / 2f, strokeWidth / 2f) }
        items +=
            PageItem {
                fillPaint?.let { p -> it.drawRoundRect(rect, radius, radius, p) }
                strokePaint?.let { p -> it.drawRoundRect(outline, radius, radius, p) }
            }
    }

    /** A rounded box filled with diagonal stripes: the pattern of vacation days. */
    fun hatchedBox(
        rect: RectF,
        radius: Float,
    ) {
        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Paper.white }
        val stripe = stroke(3f, Paper.vacation).apply { strokeCap = Paint.Cap.BUTT }
        val edge = stroke(1f, Paper.vacationEdge)
        val outline = RectF(rect).apply { inset(0.5f, 0.5f) }
        items +=
            PageItem {
                it.save()
                val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
                it.clipPath(clip)
                it.drawRoundRect(rect, radius, radius, base)
                var offset = -rect.height()
                while (offset < rect.width()) {
                    it.drawLine(rect.left + offset, rect.bottom, rect.left + offset + rect.height(), rect.top, stripe)
                    offset += 6f
                }
                it.restore()
                it.drawRoundRect(outline, radius, radius, edge)
            }
    }

    fun dot(
        cx: Float,
        cy: Float,
        radius: Float,
        color: Int,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        items += PageItem { it.drawCircle(cx, cy, radius, paint) }
    }

    /** Icons of an outcome, drawn as strokes in a square of [size] at ([left], [top]). */
    fun icon(
        icon: Icon,
        left: Float,
        top: Float,
        size: Float,
        color: Int,
    ) {
        val paint = stroke(size * 0.13f, color).apply { strokeCap = Paint.Cap.ROUND }
        val path = iconPath(icon, left, top, size)
        items +=
            PageItem {
                it.drawPath(path, paint)
                if (icon == Icon.CLOCK) it.drawCircle(left + size / 2f, top + size / 2f, size * 0.46f, paint)
            }
    }

    private fun iconPath(
        icon: Icon,
        left: Float,
        top: Float,
        size: Float,
    ): Path {
        val path = Path()
        // Each icon is a list of strokes; a stroke is a list of (x, y) points in a unit square.
        for (stroke in iconStrokes(icon)) {
            stroke.forEachIndexed { i, (fx, fy) ->
                if (i == 0) path.moveTo(left + fx * size, top + fy * size) else path.lineTo(left + fx * size, top + fy * size)
            }
        }
        return path
    }

    private fun iconStrokes(icon: Icon): List<List<Pair<Float, Float>>> =
        when (icon) {
            Icon.CHECK -> listOf(listOf(0.12f to 0.55f, 0.4f to 0.82f, 0.9f to 0.2f))
            Icon.CROSS -> listOf(listOf(0.15f to 0.15f, 0.85f to 0.85f), listOf(0.85f to 0.15f, 0.15f to 0.85f))
            Icon.DASH -> listOf(listOf(0.2f to 0.5f, 0.8f to 0.5f))
            Icon.CLOCK -> listOf(listOf(0.5f to 0.25f, 0.5f to 0.5f, 0.7f to 0.62f))
        }

    private fun stroke(
        width: Float,
        color: Int,
    ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        this.color = color
    }

    fun build(
        width: Int,
        height: Int,
    ) = ReportPage(width, height, texts.toList(), items.toList())
}

internal enum class Icon { CHECK, CROSS, DASH, CLOCK }
