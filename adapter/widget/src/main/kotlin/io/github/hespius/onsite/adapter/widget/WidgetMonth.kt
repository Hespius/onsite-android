package io.github.hespius.onsite.adapter.widget

import android.util.DisplayMetrics
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.TextAlign
import androidx.glance.unit.ColorProvider
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.MonthDay
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

// The mini calendar of the 4x2 widget: seven columns from Monday, a row of weekday letters and one row per week of the month
// (4 to 6), every row with the same weight, so the tiles take whatever height the panel has. Each day is one box that sets
// the cell (its weight and the gap between tiles) holding the tile (a box with the fill) around the number. Today's outline and
// the holiday dot are overlaid on the cell box: a plain day is three views and no deeper than Row > Box > Box > Text. A weekend
// day without a mark has no tile to hold, so it is only its number, centered by the week's row: a view costs bytes in the
// RemoteViews, which the launcher receives for every declared size.
private const val DAYS_IN_WEEK = 7
private const val MAX_WEEK_ROWS = 6

private const val TILE_RADIUS = 4
private const val TILE_GAP_COMPACT = 1f
private const val TILE_GAP = 1.25f
private const val RING_WIDTH = 1.25f
private const val RING_GAP = 1.25f
private const val TODAY_INSET = RING_WIDTH + RING_GAP
private const val DOT_SIZE = 3f
private const val DOT_BOTTOM = 0.5f
private const val GLYPH_SHARE = 0.6f

private const val NUMBER_MARGIN = 1.5f
private const val MIN_NUMBER_SP = 5f
private const val NUMBER_COMPACT = 10
private const val NUMBER_MEDIUM = 12
private const val NUMBER_REGULAR = 13
private const val NUMBER_TALL = 14
private const val WIDEST_NUMBER = "88"

private fun baseNumber(step: WidgetStep): TextUnit =
    when (step) {
        WidgetStep.Compact -> NUMBER_COMPACT
        WidgetStep.Medium -> NUMBER_MEDIUM
        WidgetStep.Regular -> NUMBER_REGULAR
        WidgetStep.Tall -> NUMBER_TALL
    }.sp

/** [dp] as the layout draws it: Glance truncates paddings to whole px. */
private fun layoutDp(
    dp: Float,
    metrics: DisplayMetrics,
) = floor(dp * metrics.density) / metrics.density

/**
 * The size of every number: [baseNumber], or the largest that a 6-row month still shows whole in the tile of today (the
 * smallest one) at [width] (the narrowest panel the layout guarantees at the declared size) and the declared height of [step],
 * with this device's font scale. The rows split the height left after the letters. The only margin kept back is px rounding: a
 * text view rounds its ascent and its descent up to whole px, so a line is up to 2 px higher than [lineHeight] says.
 */
private fun numberSize(
    step: WidgetStep,
    width: Float,
    letters: Float,
    lostHeight: Float,
    metrics: DisplayMetrics,
): TextUnit {
    val rounding = 2 / metrics.density
    val inset = layoutDp(TODAY_INSET, metrics)
    val height = declaredHeight(step) - 2 * metricsFor(step).verticalPadding.value - lostHeight
    val tileHeight = (height - lineHeight(letters, metrics) - rounding) / MAX_WEEK_ROWS - 2 * inset
    val tileWidth = width / DAYS_IN_WEEK - 2 * inset
    // From Medium up the number also leaves the room under it to the dot of a holiday (the glyph is about 0.6 of its line).
    val dotRoom = if (step == WidgetStep.Compact) 0f else 2 * (DOT_SIZE + DOT_BOTTOM)
    return largestFit(baseNumber(step).value, MIN_NUMBER_SP) {
        val line = lineHeight(it, metrics) + rounding
        textWidth(WIDEST_NUMBER, it, true, metrics) <= tileWidth - NUMBER_MARGIN && line <= tileHeight && line * GLYPH_SHARE + dotRoom <= tileHeight
    }.sp
}

/** The gap between tiles is twice this: wider from Medium up, where a tile still holds its number whole. */
private fun tileGap(step: WidgetStep) = if (step == WidgetStep.Compact) TILE_GAP_COMPACT else TILE_GAP

/** How a day is drawn: its tile (none for a weekend without a mark), its number and whether the number is struck. */
private class DayLook(
    val fill: ColorProvider?,
    val text: ColorProvider,
    val bold: Boolean = false,
    val struck: Boolean = false,
    val underlined: Boolean = false,
)

private fun lookOf(
    day: MonthDay,
    theme: WidgetTheme,
): DayLook {
    val weekend = day.date.dayOfWeek == DayOfWeek.SATURDAY || day.date.dayOfWeek == DayOfWeek.SUNDAY
    return when (day.mark) {
        DayMark.ATTENDED_AUTOMATIC, DayMark.ATTENDED_MANUAL -> DayLook(theme.dayVisitedFill, theme.dayVisitedText, bold = true)
        DayMark.VACATION -> DayLook(theme.dayVacationFill, theme.dayVacationText, bold = true, underlined = true)
        DayMark.ABSENCE -> DayLook(theme.dayIdleFill, theme.dayIdleText, struck = true)
        DayMark.NOT_ATTENDED_MANUAL, null ->
            if (weekend) DayLook(null, theme.muted) else DayLook(theme.dayIdleFill, theme.dayIdleText)
    }
}

/** The weekday letters from Monday, in the language of the device. */
@Composable
private fun weekdayLetters(): List<String> {
    val locale: Locale = LocalContext.current.resources.configuration.locales[0]
    return DayOfWeek.entries.map { it.getDisplayName(TextStyle.NARROW, locale) }
}

/** The days of a month as rows of seven, from Monday; null where the week has no day of the month. */
private fun weeks(month: List<MonthDay>): List<List<MonthDay?>> {
    val leading = month.first().date.dayOfWeek.value - 1
    val cells = List<MonthDay?>(leading) { null } + month
    val rows = ceil(cells.size.toFloat() / DAYS_IN_WEEK).toInt()
    return List(rows) { row -> List(DAYS_IN_WEEK) { cells.getOrNull(row * DAYS_IN_WEEK + it) } }
}

/**
 * The month as a mini calendar filling its box. [today], when it falls in [month], is outlined; a holiday has a dot.
 * [width] is the smallest width the layout guarantees the panel at the declared size, and the declared height less [lostHeight]
 * is the height; the number size is fitted to them.
 * An empty [month] draws nothing.
 */
@Composable
internal fun MonthPanel(
    month: List<MonthDay>,
    today: LocalDate?,
    theme: WidgetTheme,
    step: WidgetStep,
    width: Dp,
    lostHeight: Dp = 0.dp,
) {
    if (month.isEmpty()) return
    val metrics = LocalContext.current.resources.displayMetrics
    val letterSize = metricsFor(step).dayLabel
    val numberSize = numberSize(step, width.value, letterSize.value, lostHeight.value, metrics)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            weekdayLetters().forEach { letter ->
                WText(letter, theme.muted, letterSize, GlanceModifier.defaultWeight(), align = TextAlign.Center, maxLines = Int.MAX_VALUE)
            }
        }
        weeks(month).forEach { week ->
            Row(modifier = GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(GlanceModifier.defaultWeight().fillMaxHeight())
                    } else {
                        DayCell(day, day.date == today, theme, numberSize, tileGap(step), GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: MonthDay,
    isToday: Boolean,
    theme: WidgetTheme,
    numberSize: TextUnit,
    gap: Float,
    modifier: GlanceModifier, // the cell's weight in its row
) {
    val look = lookOf(day, theme)
    if (!isToday && look.fill == null && !day.isHoliday) {
        WText(day.date.dayOfMonth.toString(), look.text, numberSize, modifier, align = TextAlign.Center, maxLines = Int.MAX_VALUE)
        return
    }
    if (!isToday) {
        Box(modifier = modifier.fillMaxHeight().padding(gap.dp), contentAlignment = cellAlignment(day)) { TileWithDot(day, look, numberSize) }
        return
    }
    // Today's tile is inset from the outline, so the outline shows also on a filled tile: the cell box has no padding.
    Box(modifier = modifier.fillMaxHeight()) {
        Image(
            provider = ImageProvider(R.drawable.widget_today_outline),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(theme.onBackground),
        )
        Box(modifier = GlanceModifier.fillMaxSize().padding(TODAY_INSET.dp), contentAlignment = cellAlignment(day)) {
            TileWithDot(day, look, numberSize)
        }
    }
}

/** The tile fills its cell, so only the dot of a holiday needs the cell to align to the bottom (an alignment is bytes in the RemoteViews). */
private fun cellAlignment(day: MonthDay) = if (day.isHoliday) Alignment.BottomCenter else Alignment.TopStart

/** The tile and, over its lower edge, the dot of a holiday. The box around them aligns to the bottom. */
@Composable
private fun TileWithDot(
    day: MonthDay,
    look: DayLook,
    numberSize: TextUnit,
) {
    DayTile(day, look, numberSize)
    if (day.isHoliday) {
        Image(
            provider = ImageProvider(R.drawable.widget_holiday_dot),
            contentDescription = null,
            modifier = GlanceModifier.size(width = DOT_SIZE.dp, height = (DOT_SIZE + DOT_BOTTOM).dp),
            contentScale = ContentScale.FillBounds,
            colorFilter = ColorFilter.tint(look.text),
        )
    }
}

/** The tile with its number centered: the text has no vertical centering of its own, so the tile is the box around it. */
@Composable
private fun DayTile(
    day: MonthDay,
    look: DayLook,
    numberSize: TextUnit,
) {
    val plain = GlanceModifier.fillMaxSize()
    Box(modifier = if (look.fill == null) plain else plain.cornerRadius(TILE_RADIUS.dp).background(look.fill), contentAlignment = Alignment.Center) {
        WText(
            day.date.dayOfMonth.toString(),
            look.text,
            numberSize,
            bold = look.bold,
            maxLines = Int.MAX_VALUE,
            struck = look.struck,
            underlined = look.underlined,
        )
    }
}
