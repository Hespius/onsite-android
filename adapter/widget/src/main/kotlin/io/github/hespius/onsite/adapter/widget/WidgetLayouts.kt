package io.github.hespius.onsite.adapter.widget

import android.util.DisplayMetrics
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.TextAlign
import io.github.hespius.onsite.domain.model.Cadence

// Every layout has to fit the declared size it is rendered for (WidgetSizes): 57x51, 130x51, 276x51 and the
// square and large ones at 117, 160, 220 and 300 high (the steps; a Samsung 4x2 measured 334-358 x 173-185 dp is
// the 160 one), the large ones also 320 wide from the Medium step up. Text sizes come from the step's metrics, or from the body
// plan. The layouts fill whatever larger box the launcher really gives them, and the extra height (up to about 60 dp) is spread
// between the blocks with weights.
private const val SMALL_SEGMENT_HEIGHT = 6
private const val RING_BADGE = 14
private const val STRIP_BADGE = 16
private const val DIGIT_WIDTH = 0.6f
private const val TEXT_WIDTH = 0.52f
internal const val COUNT_GAP = 6f
private const val MIN_COUNT = 24f
private const val LARGE_DIVIDER = 1f
private const val LARGE_PANEL_GAP = 8f
private const val LARGE_LEFT_COLUMN = 108f
private const val WARNING_BORDER_SIDES = 4f
private const val LARGE_SIDE_PADDING = 14f
private const val COMPACT_LARGE_SIDE_PADDING = 12f
private const val COMPACT_SQUARE_SIDE_PADDING = 10f
private const val SQUARE_SIDE_PADDING = 12f
private const val COMPACT_DAY_TILE = 22

/** The Square sides: 12 dp from Medium up, which is as little as a two-digit count with its "of N" needs at font scale 1.3. */
internal fun squarePadding(step: WidgetStep) = (if (step == WidgetStep.Compact) COMPACT_SQUARE_SIDE_PADDING else SQUARE_SIDE_PADDING).dp

internal fun largePadding(step: WidgetStep) = (if (step == WidgetStep.Compact) COMPACT_LARGE_SIDE_PADDING else LARGE_SIDE_PADDING).dp

/** The width of the count block of the Compact Large layout at the declared box: the whole panel, or its left half beside the week. */
internal fun largeBodyWidth(
    step: WidgetStep,
    withWeek: Boolean,
): Float {
    val inner = WidgetSizes.Large.width.value - 2 * largePadding(step).value
    return if (withWeek) (inner - LARGE_DIVIDER - 2 * LARGE_PANEL_GAP) / 2 else inner
}

/** The count of the 2x2 and of the 4x2's count column: bigger than [metricsFor]'s, which the Compact Large layout keeps. */
internal fun squareCount(step: WidgetStep): TextUnit =
    when (step) {
        WidgetStep.Compact -> SQUARE_COUNT_COMPACT
        WidgetStep.Medium -> SQUARE_COUNT_MEDIUM
        WidgetStep.Regular -> SQUARE_COUNT_REGULAR
        WidgetStep.Tall -> SQUARE_COUNT_TALL
    }.sp

private const val SQUARE_COUNT_COMPACT = 34
private const val SQUARE_COUNT_MEDIUM = 52
private const val SQUARE_COUNT_REGULAR = 64
private const val SQUARE_COUNT_TALL = 80

/** The width of the Square's count block at the declared box. */
private fun squareBodyWidth(step: WidgetStep) = WidgetSizes.Square.width.value - 2 * squarePadding(step).value

/**
 * The "of N" text next to the count. It stays at 13 sp at every step: a two-digit count (12 of 16) at font scale 1.3 only
 * keeps growing with the step if this text and the padding stay small, and the count is what the eye reads.
 */
internal fun ofTargetSize(
    @Suppress("UNUSED_PARAMETER") step: WidgetStep,
) = OF_TARGET_SP.sp

private const val OF_TARGET_SP = 13

@Composable
private fun fontScale() = LocalContext.current.resources.configuration.fontScale

/** [base], or a smaller size when the count and its "of N" text would not fit in [width] dp (a two-digit count). */
internal fun fittedCount(
    base: TextUnit,
    digits: Int,
    ofText: String?,
    ofSp: Float,
    width: Float,
    scale: Float,
): TextUnit {
    val ofWidth = ofText?.let { COUNT_GAP + it.length * TEXT_WIDTH * ofSp } ?: 0f
    val needed = (digits * DIGIT_WIDTH * base.value + ofWidth) * scale
    if (needed <= width) return base
    return maxOf((width / scale - ofWidth) / (digits * DIGIT_WIDTH), MIN_COUNT).sp
}

@Composable
internal fun OpenApp(
    text: String,
    theme: WidgetTheme,
) = WText(text, theme.onBackground, 13.sp, GlanceModifier.padding(8.dp), align = TextAlign.Center, maxLines = 3)

@Composable
internal fun RingLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
) = Box(modifier = GlanceModifier.fillMaxSize().padding(4.dp), contentAlignment = Alignment.Center) {
    SegmentRing(state.attended, state.target, theme) {
        WText(texts.compactCount, theme.onBackground, 13.sp, bold = true, align = TextAlign.Center)
    }
    if (!state.canDetect) {
        Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.TopEnd) {
            WarningBadge(theme, RING_BADGE.dp, 10.sp)
        }
    }
}

@Composable
internal fun WideLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
) = Column(
    modifier = GlanceModifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!state.canDetect) {
            WarningBadge(theme, STRIP_BADGE.dp, 11.sp)
            Spacer(GlanceModifier.width(4.dp))
        }
        WText(texts.spacedCount, theme.accent, 24.sp, bold = true)
        Spacer(GlanceModifier.defaultWeight())
        Column(horizontalAlignment = Alignment.End) {
            if (state.canDetect) WText(texts.periodTitle, theme.muted, 11.sp)
            val line = if (state.isGoalMet) texts.goalMet else texts.remaining ?: texts.setGoal
            WText(line, theme.onBackground, 12.sp, bold = true)
        }
    }
    state.target?.let {
        Spacer(GlanceModifier.height(4.dp))
        SegmentBar(state.attended, it, theme, SMALL_SEGMENT_HEIGHT.dp)
    }
}

@Composable
internal fun StripLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
) = Row(
    modifier = GlanceModifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (!state.canDetect) {
        WarningBadge(theme, STRIP_BADGE.dp, 11.sp)
        Spacer(GlanceModifier.width(6.dp))
    }
    WText(texts.spacedCount, theme.accent, 28.sp, bold = true)
    Spacer(GlanceModifier.width(10.dp))
    Column(modifier = GlanceModifier.defaultWeight()) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            val headline =
                when {
                    // Not "Detection stopped": the root description already says it, and the tests want a single node.
                    !state.canDetect -> texts.detectionHintShort
                    state.target == null -> texts.visitsThisMonth
                    state.isGoalMet -> texts.goalMet
                    else -> texts.remainingInPeriod ?: texts.periodTitle
                }
            WText(headline, theme.onBackground, 12.sp, GlanceModifier.defaultWeight(), bold = true)
            if (state.canDetect) WText(texts.workdays ?: if (state.target == null) texts.setGoal else "", theme.muted, 11.sp)
        }
        state.target?.let {
            Spacer(GlanceModifier.height(3.dp))
            SegmentBar(state.attended, it, theme, SMALL_SEGMENT_HEIGHT.dp)
        }
        texts.lastVisit?.let {
            Spacer(GlanceModifier.height(3.dp))
            WText(it, theme.muted, 11.sp)
        }
    }
}

@Composable
internal fun SquareLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    step: WidgetStep,
) = Box(
    modifier =
        GlanceModifier
            .fillMaxSize()
            .padding(horizontal = squarePadding(step), vertical = metricsFor(step).verticalPadding),
) {
    StateBody(state, texts, theme, step, Body.Square, squareBodyWidth(step), squareSecondary(state, texts, step))
}

/** The Square's muted line under the main footer line: the last visit, or the month's total beside a weekly goal. */
private fun squareSecondary(
    state: WidgetState,
    texts: WidgetTexts,
    step: WidgetStep,
): String? =
    when {
        !state.canDetect || (state.target != null && state.isGoalMet) -> null
        state.target == null -> texts.lastVisitShort.takeIf { step != WidgetStep.Compact }
        state.cadence == Cadence.WEEKLY -> texts.monthTotal
        else -> texts.lastVisitShort
    }

/** The Large layout's muted line under "N to go": the workdays left (none when there are none, or when the goal is met). */
private fun largeSecondary(
    state: WidgetState,
    texts: WidgetTexts,
) = texts.workdays.takeIf { state.canDetect && state.target != null && !state.isGoalMet }

/**
 * The 4x2 widget. [width] is the declared width of the size it is drawn for. From the Medium step up it is the count column of
 * about 108 dp (planned like the 2x2) and the month of the calendar beside it, or only the column over the whole width when the
 * state has no month. The Compact step is too short for that: it keeps the count and, when there is one, last week.
 */
@Composable
internal fun LargeLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    step: WidgetStep,
    width: Dp,
) = if (step == WidgetStep.Compact) CompactLargeLayout(state, texts, theme) else MonthLargeLayout(state, texts, theme, step, width)

@Composable
private fun CompactLargeLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
) = Row(
    modifier =
        GlanceModifier
            .fillMaxSize()
            .padding(horizontal = largePadding(WidgetStep.Compact), vertical = metricsFor(WidgetStep.Compact).verticalPadding),
) {
    Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
        StateBody(state, texts, theme, WidgetStep.Compact, Body.CompactLarge, largeBodyWidth(WidgetStep.Compact, state.lastWeek.isNotEmpty()), null)
    }
    if (state.lastWeek.isNotEmpty()) {
        Spacer(GlanceModifier.width(LARGE_PANEL_GAP.dp))
        Box(modifier = GlanceModifier.width(LARGE_DIVIDER.dp).fillMaxHeight().background(theme.dayIdleFill)) {}
        Spacer(GlanceModifier.width(LARGE_PANEL_GAP.dp))
        Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            WeekPanel(texts, theme)
        }
    }
}

@Composable
private fun MonthLargeLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    step: WidgetStep,
    width: Dp,
) = Row(
    modifier =
        GlanceModifier
            .fillMaxSize()
            .padding(horizontal = largePadding(step), vertical = metricsFor(step).verticalPadding),
) {
    val inner = width.value - 2 * largePadding(step).value
    val secondary = largeSecondary(state, texts)
    if (state.month.isEmpty()) {
        Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) { StateBody(state, texts, theme, step, Body.Large, inner, secondary) }
    } else {
        Box(modifier = GlanceModifier.width(LARGE_LEFT_COLUMN.dp).fillMaxHeight()) {
            StateBody(state, texts, theme, step, Body.Large, LARGE_LEFT_COLUMN, secondary)
        }
        Spacer(GlanceModifier.width(LARGE_PANEL_GAP.dp))
        Box(modifier = GlanceModifier.width(LARGE_DIVIDER.dp).fillMaxHeight().background(theme.dayIdleFill)) {}
        Spacer(GlanceModifier.width(LARGE_PANEL_GAP.dp))
        Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            // What the declared size guarantees the month: the width less the paddings, the column, the divider and its two gaps.
            // Detection stopped draws a border of 2 dp on each side of the whole widget, which the panel loses in both directions.
            val border = if (state.canDetect) 0f else WARNING_BORDER_SIDES
            val monthWidth = inner - LARGE_LEFT_COLUMN - LARGE_DIVIDER - 2 * LARGE_PANEL_GAP - border
            MonthPanel(state.month, state.today, theme, step, monthWidth.dp, border.dp)
        }
    }
}

@Composable
private fun TitleRow(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    step: WidgetStep,
    plan: BodyPlan?,
) {
    val m = metricsFor(step)
    val warning = !state.canDetect
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        when {
            plan == null && warning -> {
                WarningBadge(theme, m.title.value.dp * BADGE_FACTOR, m.title)
                Spacer(GlanceModifier.width(WARNING_GAP.dp))
                WText(texts.detectionStopped, theme.accent, m.title, GlanceModifier.defaultWeight(), bold = true)
            }
            plan == null -> WText(texts.periodTitle, theme.muted, m.title, GlanceModifier.defaultWeight(), bold = state.isGoalMet)
            warning -> {
                WarningBadge(theme, plan.title.badge.dp, plan.title.mark)
                Spacer(GlanceModifier.width(WARNING_GAP.dp))
                WText(texts.detectionStopped, theme.accent, plan.title.size, GlanceModifier.defaultWeight(), bold = true, maxLines = 2)
            }
            else -> {
                WText(texts.periodTitle, theme.muted, plan.title.size, GlanceModifier.defaultWeight(), bold = state.isGoalMet)
                if (plan.title.badge > 0f) SymbolBadge(theme, plan.title.badge.dp)
            }
        }
    }
}

/** Where a body is drawn: the 2x2 (with the symbol badge), the count column of the 4x2, or that of the short Compact 4x2. */
private enum class Body { Square, Large, CompactLarge }

/**
 * The title, count with its "of N", bar and footer: the 2x2's content, which the 4x2 widget reuses for its count column. They
 * are planned for [width] dp and the declared height (bodyPlan); [secondary] is the muted line under the footer. The Compact
 * Large layout keeps its own sizes, as it always had, and shows no bar once the goal is met.
 */
@Composable
private fun StateBody(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    step: WidgetStep,
    body: Body,
    width: Float,
    secondary: String?,
) = Column(modifier = GlanceModifier.fillMaxSize()) {
    val m = metricsFor(step)
    val warning = !state.canDetect
    val scale = fontScale()
    val metrics = LocalContext.current.resources.displayMetrics
    val plan = if (body == Body.CompactLarge) null else bodyPlan(state, texts, step, width, secondary, body == Body.Square, metrics)
    TitleRow(state, texts, theme, step, plan)
    Spacer(GlanceModifier.defaultWeight())
    if (state.target == null && !warning) {
        WText(texts.attended, theme.accent, plan?.count ?: m.count, bold = true)
        WText(texts.visitsThisMonth, theme.onBackground, if (plan == null) m.footer else fitSp(texts.visitsThisMonth, m.footer, false, width, metrics))
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            val base = if (warning && step != WidgetStep.Compact) m.count * 0.8f else m.count
            val countSize = plan?.count ?: fittedCount(base, texts.attended.length, texts.ofTarget, ofTargetSize(step).value, width, scale)
            WText(texts.attended, if (warning) theme.onBackground else theme.accent, countSize, bold = true)
            texts.ofTarget?.let {
                Spacer(GlanceModifier.width(COUNT_GAP.dp))
                WText(it, theme.onBackground, ofTargetSize(step))
            }
        }
        if (!warning && (!state.isGoalMet || plan != null)) {
            val gap = plan?.barGap ?: if (step == WidgetStep.Compact) ABOVE_BAR_COMPACT else m.segmentThickness.value * ABOVE_BAR_FACTOR
            Spacer(GlanceModifier.height(gap.dp))
            SegmentBar(state.attended, state.target ?: 0, theme, m.segmentThickness)
        }
    }
    Spacer(GlanceModifier.defaultWeight())
    Footer(state, texts, theme, step, plan?.width ?: width, metrics, plan)
}

@Composable
private fun Footer(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    step: WidgetStep,
    width: Float,
    metrics: DisplayMetrics,
    plan: BodyPlan?,
) = Column {
    val m = metricsFor(step)
    val compactLarge = plan == null

    /** [size], or the size at which [text] fits one line of the body (the Compact Large layout is left as it was). */
    fun sized(
        text: String,
        size: TextUnit,
        bold: Boolean = false,
        reserved: Float = 0f,
    ) = if (compactLarge) size else fitSp(text, size, bold, width, metrics, reserved)
    when {
        !state.canDetect ->
            if (plan != null && plan.longHint) {
                WText(texts.detectionHint, theme.onBackground, plan.hintSize, maxLines = 3)
            } else {
                WText(texts.detectionHintShort, theme.onBackground, sized(texts.detectionHintShort, m.footer))
            }
        state.target == null -> {
            WText(texts.setGoal, theme.accent, sized(texts.setGoal, m.footer, true), bold = true)
            plan?.secondary?.let { WText(it, theme.muted, sized(it, secondarySize(m, step))) }
        }
        state.isGoalMet -> {
            val metSize = m.footer * MET_FOOTER_FACTOR
            val size = sized("✓${texts.goalMet}", metSize, true, COUNT_GAP)
            Row(verticalAlignment = Alignment.CenterVertically) {
                WText("✓", theme.onBackground, size, bold = true)
                Spacer(GlanceModifier.width(COUNT_GAP.dp))
                WText(texts.goalMet, theme.onBackground, size, bold = true)
            }
        }
        plan == null -> texts.summary?.let { WText(it, theme.onBackground, (m.footer.value - 1).sp, bold = true, maxLines = 2) }
        else -> {
            texts.remaining?.let { WText(it, theme.onBackground, sized(it, m.footer, true), bold = true) }
            plan.secondary?.let { WText(it, theme.muted, sized(it, secondarySize(m, step))) }
        }
    }
}

/** The secondary lines (last visit, month total, workdays): a point under `small` from Medium up, so they fit the body's width. */
internal fun secondarySize(
    m: WidgetMetrics,
    step: WidgetStep,
) = if (step == WidgetStep.Compact) m.small else (m.small.value - 1).sp

/** The five last-week day tiles of the Compact Large layout, mid-panel with the spare height split above and below them. */
@Composable
private fun WeekPanel(
    texts: WidgetTexts,
    theme: WidgetTheme,
) = Column(modifier = GlanceModifier.fillMaxSize()) {
    val m = metricsFor(WidgetStep.Compact)
    WText(texts.lastWeekTitle, theme.muted, m.small)
    Spacer(GlanceModifier.defaultWeight())
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        texts.weekDays.forEach { day ->
            Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 2.dp)) {
                    Box(
                        modifier =
                            GlanceModifier
                                .fillMaxWidth()
                                .height(COMPACT_DAY_TILE.dp)
                                .cornerRadius(6.dp)
                                .background(if (day.visited) theme.dayVisitedFill else theme.dayIdleFill),
                        contentAlignment = Alignment.Center,
                    ) {
                        WText(day.number, if (day.visited) theme.dayVisitedText else theme.dayIdleText, m.dayText, bold = true, align = TextAlign.Center)
                    }
                }
                Spacer(GlanceModifier.height(2.dp))
                WText(day.label, theme.muted, m.dayLabel, GlanceModifier.fillMaxWidth(), align = TextAlign.Center)
            }
        }
    }
    Spacer(GlanceModifier.defaultWeight())
}
