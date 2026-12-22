package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.text.Layout
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.MonthDay
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.ceil
import kotlin.time.Duration.Companion.seconds

/**
 * The single entry point for rendering a widget in a test. The library default timeout is 2 seconds, which a cold
 * first render on a slow CI runner can exceed (UncompletedCoroutinesError), so every caller gets a generous one.
 */
internal fun runWidgetTest(block: GlanceAppWidgetUnitTest.() -> Unit) =
    runGlanceAppWidgetUnitTest(timeout = 30.seconds, block = block)

/** The widget as [WidgetContent] draws it for [state], sized to whatever box the test gives it (SizeMode.Exact). */
internal class TestWidget(
    private val state: WidgetState,
) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) = provideContent { WidgetContent(state) }
}

/**
 * A widget painted the way a launcher does it. Destructures as `(bitmap, density)`; [root] is the laid-out view tree,
 * for tests that measure views instead of pixels.
 */
internal data class PaintedWidget(
    val bitmap: Bitmap,
    val density: Float,
    val root: View,
)

/**
 * Composes [state] in a box of [size], translates it to real RemoteViews (where Glance keeps only the first 10 children
 * of a Row), applies them, lays them out and draws them. [fontScale] is the user's font size setting (1.0 to 1.3 and
 * beyond): it is set on the context the widget is composed and applied with, so `sp` text grows as on a device.
 * [densityDpi] is the screen density: [BASE_DENSITY_DPI] (1 px per dp, the default) or [PHONE_DENSITY_DPI] (2.625 px per dp,
 * a typical phone); the box is [size] in dp, so it is 2.625 times as many px at the phone density. Dimensions the tests read
 * back are in px: divide by [PaintedWidget.density] for dp.
 */
internal fun paint(
    context: Context,
    state: WidgetState,
    size: DpSize,
    fontScale: Float = 1f,
    densityDpi: Int = BASE_DENSITY_DPI,
): PaintedWidget {
    val configuration =
        Configuration(context.resources.configuration).apply {
            this.fontScale = fontScale
            this.densityDpi = densityDpi
        }
    val scaled = context.createConfigurationContext(configuration)
    val density = scaled.resources.displayMetrics.density
    val views = runBlocking { TestWidget(state).compose(scaled, AppWidgetId(1), Bundle.EMPTY, size) }
    val root = views.apply(scaled, FrameLayout(scaled))
    val width = (size.width.value * density).toInt()
    val height = (size.height.value * density).toInt()
    root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
    root.layout(0, 0, width, height)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    root.draw(Canvas(bitmap))
    return PaintedWidget(bitmap, density, root)
}

/** A text or image view with its box in the coordinates of the widget root, in px. */
internal class PlacedView(
    val view: View,
    val left: Int,
    val top: Int,
) {
    val right: Int get() = left + view.width
    val bottom: Int get() = top + view.height
    val text: String? get() = (view as? TextView)?.text?.toString()
}

/** Every visible [TextView] and [ImageView] of [root] (the leaves that draw content), placed in root coordinates. */
internal fun contentViews(root: View): List<PlacedView> {
    val found = mutableListOf<PlacedView>()

    fun walk(
        view: View,
        left: Int,
        top: Int,
    ) {
        if (view.visibility != View.VISIBLE) return
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                val child = view.getChildAt(index)
                walk(child, left + child.left, top + child.top)
            }
        } else if (view is TextView || view is ImageView) {
            found += PlacedView(view, left, top)
        }
    }
    walk(root, 0, 0)
    return found
}

// --- what the Square tests share ---

/** 160 dpi: one px per dp, what Robolectric uses unless told otherwise. */
internal const val BASE_DENSITY_DPI = 160

/** 420 dpi (2.625 px per dp): a typical phone, where px and dp differ. */
internal const val PHONE_DENSITY_DPI = 420

internal val testDensities = listOf(BASE_DENSITY_DPI, PHONE_DENSITY_DPI)

internal val squareSteps =
    listOf(
        WidgetStep.Compact to WidgetSizes.SquareCompact,
        WidgetStep.Medium to WidgetSizes.SquareMedium,
        WidgetStep.Regular to WidgetSizes.Square,
        WidgetStep.Tall to WidgetSizes.SquareTall,
    )

internal val fontScales = listOf(1f, 1.3f)

internal fun textView(
    painted: PaintedWidget,
    text: String,
): TextView = contentViews(painted.root).mapNotNull { it.view as? TextView }.first { it.text.toString() == text }

/** Null, or why a text of [placed] does not show whole: wider or higher than its view. */
internal fun cutProblem(placed: PlacedView): String? {
    val view = placed.view as? TextView ?: return null
    val layout = view.layout ?: return null
    val availableWidth = view.width - view.totalPaddingLeft - view.totalPaddingRight
    val availableHeight = view.height - view.totalPaddingTop - view.totalPaddingBottom
    if (view.maxLines > 1) return wrappedProblem(view, layout, availableWidth, availableHeight)
    val needed = ceil(Layout.getDesiredWidth(view.text, view.paint)).toInt()
    return when {
        needed > availableWidth -> "'${view.text}' needs $needed px, its view has $availableWidth"
        layout.height > availableHeight -> "'${view.text}' is ${layout.height} px high, its view has $availableHeight"
        else -> null
    }
}

/** A text allowed several lines is whole when its last line ends the text, no line is wider than the view and the view holds them. */
internal fun wrappedProblem(
    view: TextView,
    layout: Layout,
    availableWidth: Int,
    availableHeight: Int,
): String? {
    val lines = 0 until layout.lineCount
    return when {
        layout.getLineEnd(layout.lineCount - 1) < view.text.length || lines.any { layout.getEllipsisCount(it) > 0 } ->
            "'${view.text}' is truncated after ${layout.lineCount} lines"
        lines.any { layout.getLineWidth(it) > availableWidth } -> "'${view.text}' has a line wider than its view ($availableWidth px)"
        layout.height > availableHeight -> "'${view.text}' is ${layout.height} px high, its view has $availableHeight"
        else -> null
    }
}

internal fun overlap(
    a: PlacedView,
    b: PlacedView,
) = minOf(a.right, b.right) - maxOf(a.left, b.left) > 1 && minOf(a.bottom, b.bottom) - maxOf(a.top, b.top) > 1

/**
 * What is wrong with the widget laid out in [size]: a text cut, a view outside the box, or a text over another text
 * or over the symbol or the bar. The two stacked bar bitmaps overlap by design, so images are only checked against texts,
 * and an image covering most of the box is a background that Glance draws as a view.
 */
internal fun fitProblems(
    label: String,
    painted: PaintedWidget,
    size: DpSize,
): List<String> {
    val width = (size.width.value * painted.density).toInt()
    val height = (size.height.value * painted.density).toInt()
    val views = contentViews(painted.root)
    val outside =
        views
            .filter { it.left < 0 || it.top < 0 || it.right > width || it.bottom > height }
            .map { "$label: '${it.text ?: "image"}' is at ${it.left},${it.top} to ${it.right},${it.bottom}, outside ${width}x$height" }
    val cut = views.mapNotNull { v -> cutProblem(v)?.let { "$label: $it" } }
    val texts = views.filter { it.view is TextView }
    val overlapping =
        texts.flatMapIndexed { index, a ->
            (texts.drop(index + 1) + views.filter { it.view !is TextView && it.view.width * it.view.height < width * height / 2 })
                .filter { overlap(a, it) }
                .map { "$label: '${a.text}' overlaps '${it.text ?: "an image"}'" }
        }
    return outside + cut + overlapping
}

/** A monthly December state with a last visit on Dec 16, [attended] of [target]. */
internal fun monthState(
    attended: Int,
    target: Int,
) = WidgetState(
    periodStart = LocalDate.of(2026, 12, 1),
    cadence = Cadence.MONTHLY,
    attended = attended,
    target = target,
    attendedThisMonth = attended,
    lastVisit = LocalDate.of(2026, 12, 16),
    remainingWorkdays = 8,
    lastWeek = (14..18).map { DayVisit(LocalDate.of(2026, 12, it), visited = it == 16) },
    canDetect = true,
    appearance = Appearance.DEFAULT,
)

// --- what the Large layout tests share ---

internal val december2026: YearMonth = YearMonth.of(2026, 12)
internal val august2026: YearMonth = YearMonth.of(2026, 8)
internal val february2027: YearMonth = YearMonth.of(2027, 2)

private const val LAST_WORKDAY_OF_WEEK = 5
private const val DEFAULT_TODAY_OF_MONTH = 16
private const val CHRISTMAS = 25

/**
 * [this] with the days of [month] (every one of them) and [today] in it, as the app saves them: the first [visits] workdays
 * from the 1st up to [today] are detected visits (no visit on a future day), and Christmas is a holiday. A monthly period
 * moves to [month]; a weekly one keeps its week, as the month is always the calendar month.
 */
internal fun WidgetState.withMonth(
    month: YearMonth = december2026,
    today: LocalDate = month.atDay(DEFAULT_TODAY_OF_MONTH),
    visits: Int = attendedThisMonth,
): WidgetState {
    val workdays = (1..today.dayOfMonth).map { month.atDay(it) }.filter { it.dayOfWeek.value <= LAST_WORKDAY_OF_WEEK }
    require(visits <= workdays.size) { "$visits visits do not fit the ${workdays.size} workdays of $month up to $today" }
    val marks = workdays.take(visits).associate { it.dayOfMonth to DayMark.ATTENDED_AUTOMATIC }
    val holidays = if (month.monthValue == 12) setOf(CHRISTMAS) else emptySet()
    return copy(
        periodStart = if (cadence == Cadence.MONTHLY) month.atDay(1) else periodStart,
        today = today,
        month = monthDays(month, marks, holidays),
    )
}

// --- what the month panel tests share ---

/** Any composable, sized to the box the test gives it (SizeMode.Exact), for parts that are not a whole widget. */
internal class TestPartWidget(
    private val content: @Composable () -> Unit,
) : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) = provideContent { content() }
}

/** Like [paint], for one composable: it is drawn on [background] filling the box. */
internal fun paintPart(
    context: Context,
    size: DpSize,
    background: WidgetTheme,
    fontScale: Float = 1f,
    densityDpi: Int = BASE_DENSITY_DPI,
    content: @Composable () -> Unit,
): PaintedWidget {
    val configuration =
        Configuration(context.resources.configuration).apply {
            this.fontScale = fontScale
            this.densityDpi = densityDpi
        }
    val scaled = context.createConfigurationContext(configuration)
    val density = scaled.resources.displayMetrics.density
    val widget = TestPartWidget { Box(modifier = GlanceModifier.fillMaxSize().background(background.background)) { content() } }
    val views = runBlocking { widget.compose(scaled, AppWidgetId(1), Bundle.EMPTY, size) }
    val root = views.apply(scaled, FrameLayout(scaled))
    val width = (size.width.value * density).toInt()
    val height = (size.height.value * density).toInt()
    root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
    root.layout(0, 0, width, height)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    root.draw(Canvas(bitmap))
    return PaintedWidget(bitmap, density, root)
}

/** The days of [month] (every one of them), with the marks and holidays the test names by day of month. */
internal fun monthDays(
    month: YearMonth,
    marks: Map<Int, DayMark> = emptyMap(),
    holidays: Set<Int> = emptySet(),
): List<MonthDay> =
    (1..month.lengthOfMonth()).map { MonthDay(month.atDay(it), marks[it], it in holidays) }

/** The WCAG contrast ratio of two opaque colors. */
internal fun contrast(
    a: Color,
    b: Color,
): Float {
    val high = maxOf(a.luminance(), b.luminance())
    val low = minOf(a.luminance(), b.luminance())
    return (high + 0.05f) / (low + 0.05f)
}
