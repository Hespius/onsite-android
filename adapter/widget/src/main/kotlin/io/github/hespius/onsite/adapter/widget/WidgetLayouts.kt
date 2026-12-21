package io.github.hespius.onsite.adapter.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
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
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.TextAlign
import io.github.hespius.onsite.domain.model.Cadence

// Every layout has to fit the declared size it is rendered for (WidgetSizes): 57x51, 130x51, 276x51 and the
// square and large ones at 117 and 220 high. They fill whatever larger box the launcher really gives them.
private const val SMALL_SEGMENT_HEIGHT = 6
private const val SMALL_SEGMENT_GAP = 3
private const val RING_BADGE = 14
private const val STRIP_BADGE = 16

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
        SegmentBar(state.attended, it, theme, thickness = SMALL_SEGMENT_HEIGHT.dp, gap = SMALL_SEGMENT_GAP.dp)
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
            SegmentBar(state.attended, it, theme, thickness = SMALL_SEGMENT_HEIGHT.dp, gap = SMALL_SEGMENT_GAP.dp)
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
    compact: Boolean,
) = Box(modifier = GlanceModifier.fillMaxSize().padding(horizontal = if (compact) 10.dp else 16.dp, vertical = if (compact) 6.dp else 16.dp)) {
    StateBody(state, texts, theme, large = false, compact = compact)
}

@Composable
internal fun LargeLayout(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    compact: Boolean,
) = Row(modifier = GlanceModifier.fillMaxSize().padding(horizontal = if (compact) 12.dp else 14.dp, vertical = if (compact) 6.dp else 16.dp)) {
    Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
        StateBody(state, texts, theme, large = true, compact = compact)
    }
    if (state.lastWeek.isNotEmpty()) {
        Spacer(GlanceModifier.width(8.dp))
        Box(modifier = GlanceModifier.width(1.dp).fillMaxHeight().background(theme.dayIdleFill)) {}
        Spacer(GlanceModifier.width(8.dp))
        Box(modifier = GlanceModifier.defaultWeight().fillMaxHeight()) {
            WeekPanel(texts, theme, compact)
        }
    }
}

/** The 2x2 content, which the 4x2 widget reuses on its left half. */
@Composable
private fun StateBody(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    large: Boolean,
    compact: Boolean,
) = Column(modifier = GlanceModifier.fillMaxSize()) {
    val warning = !state.canDetect
    val countSize = if (compact) 34.sp else 56.sp
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (warning) {
            WarningBadge(theme, if (compact) 18.dp else 24.dp, if (compact) 11.sp else 14.sp)
            Spacer(GlanceModifier.width(6.dp))
            WText(texts.detectionStopped, theme.accent, if (compact) 12.sp else 14.sp, GlanceModifier.defaultWeight(), bold = true)
        } else {
            WText(texts.periodTitle, theme.muted, if (compact) 12.sp else 13.sp, GlanceModifier.defaultWeight(), bold = state.isGoalMet)
            if (!large && !compact) SymbolBadge(theme)
        }
    }
    Spacer(GlanceModifier.defaultWeight())
    if (state.target == null && !warning) {
        WText(texts.attended, theme.accent, countSize, bold = true)
        WText(texts.visitsThisMonth, theme.onBackground, if (compact) 12.sp else 15.sp)
    } else {
        Row(verticalAlignment = Alignment.Bottom) {
            WText(texts.attended, if (warning) theme.onBackground else theme.accent, if (warning && !compact) 44.sp else countSize, bold = true)
            texts.ofTarget?.let {
                Spacer(GlanceModifier.width(6.dp))
                WText(it, theme.onBackground, if (compact) 13.sp else 16.sp)
            }
        }
        if (!warning && !state.isGoalMet) {
            Spacer(GlanceModifier.height(if (compact) 4.dp else 10.dp))
            SegmentBar(
                state.attended,
                state.target ?: 0,
                theme,
                thickness = if (compact) SMALL_SEGMENT_HEIGHT.dp else 8.dp,
                gap = if (compact) SMALL_SEGMENT_GAP.dp else 4.dp,
            )
        }
    }
    Spacer(GlanceModifier.defaultWeight())
    Footer(state, texts, theme, large, compact)
}

@Composable
private fun Footer(
    state: WidgetState,
    texts: WidgetTexts,
    theme: WidgetTheme,
    large: Boolean,
    compact: Boolean,
) = Column {
    val main = if (compact) 13.sp else 15.sp
    val small = if (compact) 11.sp else 12.sp
    when {
        !state.canDetect ->
            if (compact) {
                WText(texts.detectionHintShort, theme.onBackground, 12.sp)
            } else {
                WText(texts.detectionHint, theme.onBackground, 14.sp, maxLines = 3)
            }
        state.target == null -> {
            WText(texts.setGoal, theme.accent, if (compact) 13.sp else 14.sp, bold = true)
            if (!compact && !large) texts.lastVisit?.let { WText(it, theme.muted, small) }
        }
        state.isGoalMet ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                WText("✓", theme.onBackground, if (compact) 14.sp else 16.sp, bold = true)
                Spacer(GlanceModifier.width(6.dp))
                WText(texts.goalMet, theme.onBackground, if (compact) 14.sp else 16.sp, bold = true)
            }
        large -> texts.summary?.let { WText(it, theme.onBackground, if (compact) 12.sp else 14.sp, bold = true, maxLines = 2) }
        else -> {
            texts.remaining?.let { WText(it, theme.onBackground, main, bold = true) }
            val secondary = if (state.cadence == Cadence.WEEKLY) texts.monthTotal else texts.lastVisit
            secondary?.let { WText(it, theme.muted, small) }
        }
    }
}

/** The five last-week day tiles, with the previous periods under them when there is room. */
@Composable
private fun WeekPanel(
    texts: WidgetTexts,
    theme: WidgetTheme,
    compact: Boolean,
) = Column(modifier = GlanceModifier.fillMaxSize()) {
    WText(texts.lastWeekTitle, theme.muted, if (compact) 11.sp else 13.sp)
    Spacer(GlanceModifier.defaultWeight())
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        texts.weekDays.forEach { day ->
            Column(modifier = GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier =
                        GlanceModifier
                            .size(22.dp)
                            .cornerRadius(6.dp)
                            .background(if (day.visited) theme.dayVisitedFill else theme.dayIdleFill),
                    contentAlignment = Alignment.Center,
                ) {
                    WText(day.number, if (day.visited) theme.dayVisitedText else theme.dayIdleText, 10.sp, bold = true, align = TextAlign.Center)
                }
                Spacer(GlanceModifier.height(2.dp))
                WText(day.label, theme.muted, 9.sp, align = TextAlign.Center)
            }
        }
    }
    if (!compact) {
        Spacer(GlanceModifier.defaultWeight())
        texts.previous?.let { WText(it, theme.muted, 11.sp, maxLines = 2) }
    }
}
