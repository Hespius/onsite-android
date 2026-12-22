package io.github.hespius.onsite.adapter.widget

import android.graphics.Paint
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// The texts of the 2x2 and of the left column of the 4x2 at large font scales. A text keeps its size when it fits its line and
// otherwise shrinks only as much as needed, down to MIN_TEXT_SP before scaling. Widths and heights come from the real system
// sans through Paint, not from a guessed width per character. A Paint measures in px (its size is the sp converted with this
// device's metrics); every function here takes and returns dp, so a width is divided by the density, and a width given to
// StaticLayout multiplied.
private const val MIN_TEXT_SP = 9f
private const val MIN_FIT_COUNT = 14f
private const val FIT_MARGIN = 1.5f
private const val RESOLUTION = 0.1f
private const val KEEP_TOLERANCE = 1.5f
private const val WARNING_BADGE_MIN = 18f
private const val WARNING_INSET = 4f
private const val REFERENCE_SIZE = 100f
private const val FALLBACK_LINE = 1.3f
private const val MIN_BAR_GAP = 4f
internal const val ABOVE_BAR_COMPACT = 4f
internal const val ABOVE_BAR_FACTOR = 1.25f
private const val HEIGHT_SAFETY = 3f
private const val WARNING_HINT_LINES = 3
private const val WARNING_TITLE_LINES = 2
internal const val BADGE_FACTOR = 1.9f
private const val MIN_BADGE = 14f
private const val TITLE_GAP = 4f
internal const val WARNING_GAP = 6f
private const val WARNING_COUNT_FACTOR = 0.8f

/** [sp] in px on this device: its font scale is not always a straight multiple (Android 14 scales small texts more). */
private fun px(
    sp: Float,
    metrics: DisplayMetrics,
) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)

private fun paintFor(
    sp: Float,
    bold: Boolean,
    metrics: DisplayMetrics,
) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
    typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    textSize = px(sp, metrics)
}

/** How wide [text] is at [sp] with this device's font scale, in dp. */
internal fun textWidth(
    text: String,
    sp: Float,
    bold: Boolean,
    metrics: DisplayMetrics,
): Float = paintFor(sp, bold, metrics).measureText(text) / metrics.density

/** The height of one line at [sp], in dp, as a TextView lays it out (with the font padding). */
internal fun lineHeight(
    sp: Float,
    metrics: DisplayMetrics,
): Float {
    val reference = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = REFERENCE_SIZE }.fontMetrics
    val factor = (reference.bottom - reference.top) / REFERENCE_SIZE
    return (if (factor > 0f) factor else FALLBACK_LINE) * px(sp, metrics) / metrics.density
}

/** How many lines [text] takes when it wraps in [available] dp. */
private fun wrappedLines(
    text: String,
    sp: Float,
    bold: Boolean,
    metrics: DisplayMetrics,
    available: Float,
): Int {
    val paint = paintFor(sp, bold, metrics)
    // A word wider than the line would be broken in two: that is as bad as one line too many.
    // A line is as wide as its words and the space that ends it.
    val words = text.split(' ')
    if (words.withIndex().any { (index, word) -> paint.measureText(if (index < words.lastIndex) "$word " else word) / metrics.density > available }) {
        return Int.MAX_VALUE
    }
    val widthPx = (available * metrics.density).toInt().coerceAtLeast(1)
    val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx).build()
    // The width of a line counts the space that ends it, which the layout lets hang over the edge.
    return if ((0 until layout.lineCount).any { layout.getLineWidth(it) > widthPx }) Int.MAX_VALUE else layout.lineCount
}

/**
 * The largest size from [base] down to [floor] for which [fits] holds: [base] itself when it fits, else the largest step of
 * [RESOLUTION] above [floor] found by halving (a size at [floor] is taken as fitting). The candidates are a grid anchored at
 * [floor], so the answer does not depend on [base] and a bigger step never gets a smaller size. Measuring each candidate, and
 * not scaling the size by a ratio once, matters: text widths jump with the hinting, so a ratio can leave a text 2 to 4 dp too
 * wide at the sizes of a small widget.
 */
internal fun largestFit(
    base: Float,
    floor: Float,
    fits: (Float) -> Boolean,
): Float {
    if (base <= floor || fits(base)) return base
    var low = 0
    var high = ((base - floor) / RESOLUTION).toInt() + 1
    while (high - low > 1) {
        val middle = (low + high) / 2
        if (fits(floor + middle * RESOLUTION)) low = middle else high = middle
    }
    return floor + low * RESOLUTION
}

/** [base], or the largest size at which [text] fits [available] dp with [reserved] dp of other things on its line, never under [MIN_TEXT_SP]. */
internal fun fitSp(
    text: String,
    base: TextUnit,
    bold: Boolean,
    available: Float,
    metrics: DisplayMetrics,
    reserved: Float = 0f,
): TextUnit = largestFit(base.value, MIN_TEXT_SP) { textWidth(text, it, bold, metrics) <= available - reserved - FIT_MARGIN }.sp

/** The declared height of the Square and Large layouts at [step] (they are the same). */
internal fun declaredHeight(step: WidgetStep): Float =
    when (step) {
        WidgetStep.Compact -> WidgetSizes.SquareCompact.height.value
        WidgetStep.Medium -> WidgetSizes.SquareMedium.height.value
        WidgetStep.Regular -> WidgetSizes.Square.height.value
        WidgetStep.Tall -> WidgetSizes.SquareTall.height.value
    }

/** The title row of a body: the text size, the badge (0 when it is dropped) and the "!" size of the warning badge. */
internal class TitleFit(
    val size: TextUnit,
    val badge: Float,
    val mark: TextUnit,
    val height: Float,
)

/** The period title and, with [withBadge], the symbol badge: the badge shrinks, or goes, before the title does. */
private fun periodTitle(
    title: String,
    bold: Boolean,
    withBadge: Boolean,
    step: WidgetStep,
    width: Float,
    metrics: DisplayMetrics,
): TitleFit {
    val m = metricsFor(step)
    val size = fitSp(title, m.title, bold, width, metrics)
    val line = lineHeight(size.value, metrics)
    // At Medium the badge may not be taller than the title line: the height there is what the count and footer need.
    val wanted =
        when {
            !withBadge || step == WidgetStep.Compact -> 0f
            step == WidgetStep.Medium -> minOf(m.title.value * BADGE_FACTOR, line)
            else -> m.title.value * BADGE_FACTOR
        }
    val room = width - textWidth(title, size.value, bold, metrics) - TITLE_GAP
    val badge = minOf(wanted, room).takeIf { it >= MIN_BADGE } ?: 0f
    return TitleFit(size, badge, m.title, maxOf(line, badge))
}

/** "Detection stopped" may take two lines beside the warning badge, and the badge may shrink to leave it room. */
private fun warningTitle(
    title: String,
    step: WidgetStep,
    width: Float,
    metrics: DisplayMetrics,
): TitleFit {
    val m = metricsFor(step)

    fun lines(
        size: Float,
        badge: Float,
    ) = wrappedLines(title, size, true, metrics, width - badge - WARNING_GAP - FIT_MARGIN)

    val wanted = m.title.value * BADGE_FACTOR
    val badge = if (lines(m.title.value, wanted) > WARNING_TITLE_LINES) WARNING_BADGE_MIN else wanted
    val size = largestFit(m.title.value, MIN_TEXT_SP) { lines(it, badge) <= WARNING_TITLE_LINES }
    val height = maxOf(lines(size, badge).coerceAtMost(WARNING_TITLE_LINES) * lineHeight(size, metrics), badge)
    return TitleFit(size.sp, badge, maxOf(badge / BADGE_FACTOR, MIN_TEXT_SP).sp, height)
}

/** What a body shows and at which sizes: the one place that decides which lines stay and the room left for the count. */
internal class BodyPlan(
    val title: TitleFit,
    val count: TextUnit,
    val barGap: Float,
    val secondary: String?,
    val longHint: Boolean,
    val hintSize: TextUnit,
    val width: Float,
)

/** The count at [base] sp, or smaller when it and its "of N" do not fit [width] (both measured). */
private fun countByWidth(
    texts: WidgetTexts,
    base: Float,
    step: WidgetStep,
    width: Float,
    metrics: DisplayMetrics,
): Float {
    val ofWidth = texts.ofTarget?.let { COUNT_GAP + textWidth(it, ofTargetSize(step).value, false, metrics) } ?: 0f
    return largestFit(base, MIN_FIT_COUNT) { textWidth(texts.attended, it, true, metrics) <= width - ofWidth - FIT_MARGIN }
}

/** Regular and Tall have the room for the long detection hint. */
internal fun hasRoomForHint(step: WidgetStep) = step == WidgetStep.Regular || step == WidgetStep.Tall

/** The long hint's size (shrunk until it takes at most three lines) and height, or a null height when it cannot be whole. */
private class Hint(
    val size: Float,
    val height: Float?,
)

private fun hintFor(
    texts: WidgetTexts,
    step: WidgetStep,
    width: Float,
    metrics: DisplayMetrics,
): Hint {
    val footer = metricsFor(step).footer.value
    if (!hasRoomForHint(step)) return Hint(footer, null)
    val size = largestFit(footer, MIN_TEXT_SP) { hintLines(texts, it, metrics, width) <= WARNING_HINT_LINES }
    val lines = hintLines(texts, size, metrics, width)
    return Hint(size, if (lines <= WARNING_HINT_LINES) lines * lineHeight(size, metrics) else null)
}

/** The height of the footer's main line or lines, without the secondary line. */
private fun mainFooterHeight(
    state: WidgetState,
    step: WidgetStep,
    metrics: DisplayMetrics,
): Float {
    val footer = metricsFor(step).footer.value
    return when {
        state.canDetect && state.target == null -> 2 * lineHeight(footer, metrics)
        state.canDetect && state.isGoalMet -> lineHeight(footer * MET_FOOTER_FACTOR, metrics)
        else -> lineHeight(footer, metrics)
    }
}

private fun titleFor(
    state: WidgetState,
    texts: WidgetTexts,
    withBadge: Boolean,
    step: WidgetStep,
    width: Float,
    metrics: DisplayMetrics,
) = if (state.canDetect) {
    periodTitle(texts.periodTitle, state.isGoalMet, withBadge, step, width, metrics)
} else {
    warningTitle(texts.detectionStopped, step, width, metrics)
}

/** The largest count, up to [byWidth] sp, whose line is no higher than [room] dp. */
private fun countWithin(
    byWidth: Float,
    room: Float,
    metrics: DisplayMetrics,
): Float = largestFit(byWidth, MIN_FIT_COUNT) { lineHeight(it, metrics) <= room }

private fun baseCount(
    warning: Boolean,
    step: WidgetStep,
) = squareCount(step).value * if (warning && step != WidgetStep.Compact) WARNING_COUNT_FACTOR else 1f

/** The gap above the bar: its usual size, or what is [spare] when that is less, but never under [MIN_BAR_GAP]. */
private fun barGap(
    step: WidgetStep,
    spare: Float,
): Float {
    val usual = if (step == WidgetStep.Compact) ABOVE_BAR_COMPACT else metricsFor(step).segmentThickness.value * ABOVE_BAR_FACTOR
    return (spare + MIN_BAR_GAP).coerceIn(MIN_BAR_GAP, maxOf(usual, MIN_BAR_GAP))
}

/**
 * The plan of a body [boxWidth] dp wide, as high as the declared height of [step] less its paddings. [secondaryText] is the muted
 * line under the main footer line (the last visit, the month's total, the workdays left; null when the state has none): it goes
 * when there is no room for it. [withBadge] says whether the title leaves room for the symbol badge beside it.
 */
internal fun bodyPlan(
    state: WidgetState,
    texts: WidgetTexts,
    step: WidgetStep,
    boxWidth: Float,
    secondaryText: String?,
    withBadge: Boolean,
    metrics: DisplayMetrics,
): BodyPlan {
    val m = metricsFor(step)
    val warning = !state.canDetect
    // Detection stopped draws a 2 dp border on every side, which the body does not have otherwise.
    val width = bodyTextWidth(boxWidth, warning)
    val hasBar = !warning && state.target != null
    val title = titleFor(state, texts, withBadge, step, width, metrics)
    val byWidth = countByWidth(texts, baseCount(warning, step), step, width, metrics)
    val keep = minOf(byWidth, squareCount(WidgetStep.Compact).value)
    val room =
        declaredHeight(step) - 2 * m.verticalPadding.value - title.height - HEIGHT_SAFETY - if (hasBar) m.segmentThickness.value + MIN_BAR_GAP else 0f

    fun count(footer: Float) = countWithin(byWidth, room - footer, metrics)

    // The lines that may go, in the order they go: the long hint gives way to the short one, the secondary line to nothing.
    val main = mainFooterHeight(state, step, metrics)
    val hint = if (warning) hintFor(texts, step, width, metrics) else Hint(m.footer.value, null)
    val longHint = hint.height != null && count(hint.height) >= keep
    // A little under the Compact count is allowed to keep the line: the margin above stays, the count gives a sp or two.
    val secondaryLine = secondaryText?.let { lineHeight(secondarySize(m, step).value, metrics) }
    val secondary = secondaryText.takeIf { secondaryLine != null && count(main + secondaryLine) >= keep - KEEP_TOLERANCE }
    val footer = (if (longHint) hint.height else null) ?: (main + if (secondary != null) secondaryLine ?: 0f else 0f)
    // With the secondary line kept inside the tolerance, the count takes the sp or so it lacks from the safety margin.
    val count = if (secondary != null) maxOf(count(footer), keep) else count(footer)
    val gap = barGap(step, room - footer - lineHeight(count, metrics))
    return BodyPlan(title, count.sp, gap, secondary, longHint, hint.size.sp, width)
}

internal const val MET_FOOTER_FACTOR = 1.1f

private fun hintLines(
    texts: WidgetTexts,
    sp: Float,
    metrics: DisplayMetrics,
    width: Float,
) = wrappedLines(texts.detectionHint, sp, false, metrics, width - FIT_MARGIN)

/** The width the texts of a body have: the body, less the warning border on both sides while detection is stopped. */
private fun bodyTextWidth(
    boxWidth: Float,
    warning: Boolean,
) = if (warning) boxWidth - WARNING_INSET else boxWidth
