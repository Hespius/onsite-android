package io.github.hespius.onsite.adapter.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlin.math.roundToInt

private const val MAX_SEGMENTS = 16

/** Glance has no custom fonts, so numbers use the system sans in bold. */
@Composable
internal fun WText(
    text: String,
    color: ColorProvider,
    size: TextUnit,
    modifier: GlanceModifier = GlanceModifier,
    bold: Boolean = false,
    align: TextAlign? = null,
    maxLines: Int = 1,
    struck: Boolean = false,
    underlined: Boolean = false,
) = Text(
    text = text,
    modifier = modifier,
    style =
        TextStyle(
            color = color,
            fontSize = size,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            textAlign = align,
            textDecoration = decorationOf(struck, underlined),
        ),
    maxLines = maxLines,
)

private fun decorationOf(
    struck: Boolean,
    underlined: Boolean,
): TextDecoration? =
    listOfNotNull(
        TextDecoration.LineThrough.takeIf { struck },
        TextDecoration.Underline.takeIf { underlined },
    ).takeIf { it.isNotEmpty() }?.let { TextDecoration.combine(it) }

private fun filledSegments(
    attended: Int,
    target: Int,
    segments: Int,
) = (attended.toFloat() / target * segments).roundToInt().coerceIn(0, segments)

/**
 * One block per visit of the target (at most [MAX_SEGMENTS]), filled for the visits made. Glance keeps only the first
 * 10 children of a Row, so the blocks are not views: two alpha-mask bitmaps (the filled blocks and the remaining ones)
 * are stretched over the bar and tinted with the theme's accent and track, which still follow a system dark switch
 * without a redraw.
 */
@Composable
internal fun SegmentBar(
    attended: Int,
    target: Int,
    theme: WidgetTheme,
    thickness: Dp,
) {
    if (target <= 0) return
    val segments = target.coerceAtMost(MAX_SEGMENTS)
    val filled = filledSegments(attended, target, segments)
    Box(modifier = GlanceModifier.fillMaxWidth().height(thickness)) {
        if (filled < segments) BarMask(BarMasks.get(segments, filled, segments), theme.track)
        if (filled > 0) BarMask(BarMasks.get(segments, 0, filled), theme.accent)
    }
}

@Composable
private fun BarMask(
    mask: Bitmap,
    color: ColorProvider,
) = Image(
    provider = ImageProvider(mask),
    contentDescription = null,
    modifier = GlanceModifier.fillMaxSize(),
    contentScale = ContentScale.FillBounds,
    colorFilter = ColorFilter.tint(color),
)

/**
 * The bar masks, all [BAR_WIDTH_PX] x [BAR_HEIGHT_PX] (about 30 KB each) whatever the target, so the gap and the corner
 * radius stay the same share of the bar for 1 to 16 blocks. Bars of the same target share their bitmaps, across every
 * declared size, so the RemoteViews carry each of them once; the cache holds the most recent few.
 */
internal object BarMasks {
    private const val BAR_WIDTH_PX = 480
    private const val BAR_HEIGHT_PX = 16
    private const val GAP_PX = 8f
    private const val RADIUS_PX = 3f
    private const val MAX_CACHED = 8

    private val cache =
        object : LinkedHashMap<Triple<Int, Int, Int>, Bitmap>(MAX_CACHED, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Triple<Int, Int, Int>, Bitmap>) = size > MAX_CACHED
        }

    /** White blocks [from] until [until] of [segments] equal blocks on a transparent bitmap. */
    @Synchronized
    fun get(
        segments: Int,
        from: Int,
        until: Int,
    ): Bitmap = cache.getOrPut(Triple(segments, from, until)) { draw(segments, from, until) }

    private fun draw(
        segments: Int,
        from: Int,
        until: Int,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(BAR_WIDTH_PX, BAR_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }
        val block = (BAR_WIDTH_PX - (segments - 1) * GAP_PX) / segments
        val radius = minOf(RADIUS_PX, block / 2)
        for (index in from until until) {
            val left = index * (block + GAP_PX)
            canvas.drawRoundRect(RectF(left, 0f, left + block, BAR_HEIGHT_PX.toFloat()), radius, radius, paint)
        }
        return bitmap
    }
}

/**
 * A segmented ring filling its box, with [content] centered in it; drawn as a bitmap because Glance has no arcs.
 * The bitmap uses the palette of the mode at render time, so after a system dark switch it keeps the old colors
 * until the widget is next redrawn (the text and the other layouts recolor at once).
 */
@Composable
internal fun SegmentRing(
    attended: Int,
    target: Int?,
    theme: WidgetTheme,
    content: @Composable () -> Unit,
) {
    val palette = theme.current
    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Image(
            provider = ImageProvider(ringBitmap(attended, target, palette.accent.toArgb(), palette.track.toArgb())),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.Fit,
        )
        content()
    }
}

/** The ring is shown about this big (the 1x1 box minus padding); the bitmap is drawn at 3.5x that for sharpness. */
private const val RING_DIAMETER_DP = 44
private const val RING_SCALE = 3.5f
private val RING_SIZE_PX = (RING_DIAMETER_DP * RING_SCALE).roundToInt()
private const val RING_STROKE_FRACTION = 0.1f
private const val RING_GAP_DEGREES = 7.5f
private const val FULL_CIRCLE = 360f
private const val START_ANGLE = -90f

internal fun ringBitmap(
    attended: Int,
    target: Int?,
    accent: Int,
    track: Int,
): Bitmap {
    val bitmap = Bitmap.createBitmap(RING_SIZE_PX, RING_SIZE_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val stroke = RING_SIZE_PX * RING_STROKE_FRACTION
    val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
        }
    val inset = stroke / 2
    val bounds = RectF(inset, inset, RING_SIZE_PX - inset, RING_SIZE_PX - inset)
    if (target == null || target <= 0) {
        paint.color = accent
        canvas.drawArc(bounds, 0f, FULL_CIRCLE, false, paint)
        return bitmap
    }
    val segments = target.coerceAtMost(MAX_SEGMENTS)
    val filled = filledSegments(attended, target, segments)
    val slice = FULL_CIRCLE / segments
    val gap = minOf(RING_GAP_DEGREES, slice * 0.25f)
    repeat(segments) { index ->
        paint.color = if (index < filled) accent else track
        canvas.drawArc(bounds, START_ANGLE + index * slice + gap / 2, slice - gap, false, paint)
    }
    return bitmap
}

/** The Onsite symbol on an accent chip. */
@Composable
internal fun SymbolBadge(
    theme: WidgetTheme,
    size: Dp,
) {
    Box(
        modifier = GlanceModifier.size(size).cornerRadius(size / 3).background(theme.accent),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_symbol),
            contentDescription = null,
            modifier = GlanceModifier.size(size * 0.7f),
            colorFilter = ColorFilter.tint(theme.background),
        )
    }
}

/** A round "!" that says detection stopped without relying on color; the root's description announces it. */
@Composable
internal fun WarningBadge(
    theme: WidgetTheme,
    diameter: Dp,
    textSize: TextUnit,
) {
    Box(
        modifier =
            GlanceModifier
                .size(diameter)
                .cornerRadius(diameter / 2)
                .background(theme.accent),
        contentAlignment = Alignment.Center,
    ) {
        WText("!", theme.background, textSize, bold = true, align = TextAlign.Center)
    }
}
