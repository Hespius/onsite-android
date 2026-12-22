package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Parcel
import android.os.Process
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBinder
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/**
 * The 4x2 widget (the Large layout) from the Medium step up, as a launcher draws it: composed, translated to RemoteViews,
 * applied, laid out and painted, at 160 and 420 dpi, in English and Portuguese, at font scales 1.0 and 1.3. The left column
 * (title, count with "of N", bar, footer) is a fixed 108 dp wide; the month fills the rest. The Compact step keeps last week.
 *
 * The left column is told from the month by position: the month panel starts well after [LEFT_LIMIT_DP] (14 dp of padding, 108 dp
 * of column, a divider and the gaps around it), and every view that starts before it belongs to the column.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetLargeRenderTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun paint(
        state: WidgetState,
        size: DpSize,
        scale: Float = 1f,
        dpi: Int = BASE_DENSITY_DPI,
    ): PaintedWidget = paint(context, state, size, scale, dpi)

    private val darkPalette = widgetColors(Appearance.DEFAULT, isSystemDark = true)

    /** The declared sizes of the left column's fit rules, in dp: 276 and 320 wide at the Medium step, and 276 wide at Regular and Tall. */
    private val fitSizes = listOf(DpSize(276.dp, 160.dp), DpSize(320.dp, 160.dp), DpSize(276.dp, 220.dp), DpSize(276.dp, 300.dp))

    private val weekStart = LocalDate.of(2026, 12, 14)

    private val fitCases: List<Pair<String, WidgetState>> =
        listOf(
            "5 of 8" to monthState(5, 8).withMonth(),
            "8 of 8" to monthState(8, 8).withMonth(),
            "12 of 16 with 10 workdays" to monthState(12, 16).copy(remainingWorkdays = 10).withMonth(),
            "weekly 2 of 3" to monthState(2, 3).copy(cadence = Cadence.WEEKLY, periodStart = weekStart, attendedThisMonth = 12).withMonth(),
            "weekly 3 of 3" to monthState(3, 3).copy(cadence = Cadence.WEEKLY, periodStart = weekStart, attendedThisMonth = 12).withMonth(),
            "no goal" to monthState(5, 8).copy(target = null).withMonth(),
            "detection stopped" to monthState(5, 8).copy(canDetect = false).withMonth(),
        )

    // --- what is on screen ---

    private val digits = Regex("\\d{1,2}")

    private fun leftViews(painted: PaintedWidget): List<PlacedView> = contentViews(painted.root).filter { it.left < LEFT_LIMIT_DP * painted.density }

    private fun monthViews(painted: PaintedWidget): List<PlacedView> = contentViews(painted.root).filter { it.left >= LEFT_LIMIT_DP * painted.density }

    private fun monthNumbers(painted: PaintedWidget): Map<Int, PlacedView> =
        monthViews(painted).filter { it.view is TextView && it.text?.matches(digits) == true }.associateBy { it.text!!.toInt() }

    private fun floorPx(
        scale: Float,
        dpi: Int,
    ): Float {
        val configuration =
            Configuration(context.resources.configuration).apply {
                fontScale = scale
                densityDpi = dpi
            }
        val metrics = context.createConfigurationContext(configuration).resources.displayMetrics
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, MIN_TEXT_SP, metrics)
    }

    private fun outsideProblems(
        label: String,
        views: List<PlacedView>,
        painted: PaintedWidget,
        size: DpSize,
    ): List<String> {
        val width = (size.width.value * painted.density).toInt()
        val height = (size.height.value * painted.density).toInt()
        return views
            .filter { it.left < 0 || it.top < 0 || it.right > width || it.bottom > height }
            .map { "$label: '${it.text ?: "image"}' is at ${it.left},${it.top} to ${it.right},${it.bottom}, outside ${width}x$height" }
    }

    /** What is wrong with the views of the left column: a text cut, outside the box, over another text or the bar, or under the floor. */
    private fun columnProblems(
        label: String,
        painted: PaintedWidget,
        size: DpSize,
        scale: Float,
        dpi: Int,
    ): List<String> {
        val views = leftViews(painted)
        val area = size.width.value * painted.density * size.height.value * painted.density
        val texts = views.filter { it.view is TextView }
        val overlapping =
            texts.flatMapIndexed { index, a ->
                (texts.drop(index + 1) + views.filter { it.view !is TextView && it.view.width * it.view.height < area / 2 })
                    .filter { overlap(a, it) }
                    .map { "$label: '${a.text}' overlaps '${it.text ?: "an image"}'" }
            }
        val floor = floorPx(scale, dpi)
        val small =
            texts.mapNotNull { placed ->
                val view = placed.view as TextView
                "$label: '${view.text}' is ${view.textSize / painted.density} dp, under the 9 sp floor".takeIf { view.textSize < floor - 0.5f }
            }
        return outsideProblems(label, views, painted, size) + views.mapNotNull { cutProblem(it)?.let { problem -> "$label: $problem" } } + overlapping + small
    }

    /** What must never be dropped from the column: the count, its "of N", the title, the bar, the main footer line, "Set goal", the hint. */
    private fun missingProblems(
        label: String,
        state: WidgetState,
        painted: PaintedWidget,
        scale: Float,
    ): List<String> {
        val texts = WidgetTexts(context, state)
        val views = leftViews(painted)
        val shown = views.mapNotNull { it.text }
        val problems = requiredTexts(state, texts, scale).filter { it !in shown }.map { "$label: '$it' is missing from the left column" }.toMutableList()
        if (!state.canDetect && texts.detectionHint !in shown && texts.detectionHintShort !in shown) problems += "$label: no hint shown"
        val hasBar = views.any { it.view is ImageView && it.view.width >= BAR_MIN_DP * painted.density && it.view.height < BAR_MAX_HEIGHT_DP * painted.density }
        if (state.canDetect && state.target != null && !hasBar) problems += "$label: no bar in the left column"
        return problems + stackingProblems(label, state, texts, views)
    }

    private fun isUnmetMonthly(state: WidgetState) = state.canDetect && state.target != null && !state.isGoalMet && state.cadence == Cadence.MONTHLY

    private fun requiredTexts(
        state: WidgetState,
        texts: WidgetTexts,
        scale: Float,
    ): List<String> =
        buildList {
            add(texts.attended)
            texts.ofTarget?.let { add(it) }
            when {
                !state.canDetect -> add(texts.detectionStopped)
                state.target == null -> addAll(listOf(texts.visitsThisMonth, texts.setGoal))
                else -> {
                    add(texts.periodTitle)
                    add(if (state.isGoalMet) texts.goalMet else texts.remaining.orEmpty())
                }
            }
            // The second footer line goes first when the height is short (and the 1.3 font makes it short), so only at scale 1.
            if (isUnmetMonthly(state) && scale == 1f) texts.workdays?.let { add(it) }
        }

    /** "N workdays" is a line of its own under "N to go". */
    private fun stackingProblems(
        label: String,
        state: WidgetState,
        texts: WidgetTexts,
        views: List<PlacedView>,
    ): List<String> {
        val first = texts.remaining?.let { line -> views.firstOrNull { it.text == line } }
        val second = texts.workdays?.let { line -> views.firstOrNull { it.text == line } }
        val stacked = first == null || second == null || second.top >= first.bottom - 1
        return if (isUnmetMonthly(state) && !stacked) listOf("$label: '${second?.text}' is not on a line under '${first?.text}'") else emptyList()
    }

    /** What is wrong with the month: a day missing, a number cut, outside the box or over another number. */
    private fun monthProblems(
        label: String,
        state: WidgetState,
        painted: PaintedWidget,
        size: DpSize,
    ): List<String> {
        val numbers = monthNumbers(painted)
        val expected = (1..YearMonth.from(state.month.first().date).lengthOfMonth()).toSet()
        val problems = mutableListOf<String>()
        if (numbers.keys != expected) problems += "$label: month numbers found ${numbers.keys.sorted()}"
        val views = monthViews(painted)
        problems += outsideProblems(label, views, painted, size)
        problems += views.mapNotNull { cutProblem(it)?.let { problem -> "$label: $problem" } }
        val list = numbers.values.toList()
        problems += list.flatMapIndexed { index, a -> list.drop(index + 1).filter { overlap(a, it) }.map { "$label: '${a.text}' overlaps '${it.text}'" } }
        return problems
    }

    private fun allProblems(
        label: String,
        state: WidgetState,
        size: DpSize,
        scale: Float,
        dpi: Int,
    ): List<String> {
        val painted = paint(state, size, scale, dpi)
        return columnProblems(label, painted, size, scale, dpi) +
            missingProblems(label, state, painted, scale) +
            monthProblems(label, state, painted, size)
    }

    private fun fitMatrix(
        scales: List<Float>,
        densities: List<Int>,
    ): List<String> =
        densities.flatMap { dpi ->
            scales.flatMap { scale ->
                fitCases.flatMap { (name, state) ->
                    fitSizes.flatMap { size ->
                        allProblems("$name, ${size.width.value.toInt()}x${size.height.value.toInt()}, font $scale, $dpi dpi", state, size, scale, dpi)
                    }
                }
            }
        }

    // --- the left column: every text whole, inside and clear of the others; the month whole beside it ---

    @Test
    fun everyTextOfTheLeftColumnIsWholeInsideAndClearOfTheOthersInEnglish() {
        fitMatrix(fontScales, testDensities) shouldBe emptyList()
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun everyTextOfTheLeftColumnIsWholeInsideAndClearOfTheOthersInPortuguese() {
        fitMatrix(fontScales, listOf(BASE_DENSITY_DPI)) shouldBe emptyList()
    }

    // --- 5 of 8 at the tall phone's real boxes ---

    private val phoneBoxes = listOf(DpSize(334.dp, 173.dp), DpSize(357.dp, 185.dp))

    private fun shownTexts(painted: PaintedWidget) = contentViews(painted.root).mapNotNull { it.text }

    @Test
    fun fiveOfEightAtTheTallPhoneBoxesShowsThreeToGoEightWorkdaysAndTheMonthAndNoLastWeekOrPreviousPeriods() {
        val problems =
            testDensities.flatMap { dpi ->
                phoneBoxes.flatMap { box ->
                    val painted = paint(monthState(5, 8).withMonth(), box, 1f, dpi)
                    val label = "${box.width.value.toInt()}x${box.height.value.toInt()} at $dpi dpi"
                    val shown = shownTexts(painted)
                    listOf("3 to go", "8 workdays", "December").filter { it !in shown }.map { "$label: '$it' is missing" } +
                        shown.filter { it.contains("Last week") || it.contains("November") || it.contains("October") }.map { "$label: '$it' is shown" } +
                        monthProblems(label, monthState(5, 8).withMonth(), painted, box)
                }
            }
        problems shouldBe emptyList()
    }

    @Test
    fun theMonthOfTheTallPhoneBoxesHasTodayOutlinedAndNoOtherDay() {
        val problems =
            testDensities.flatMap { dpi ->
                phoneBoxes.mapNotNull { box ->
                    val state = monthState(5, 8).withMonth()
                    val with = paint(state, box, 1f, dpi)
                    val without = paint(state.copy(today = null), box, 1f, dpi)
                    outlineProblem("${box.width.value.toInt()}x${box.height.value.toInt()} at $dpi dpi", with, without, 16)
                }
            }
        problems shouldBe emptyList()
    }

    /** The pixels that differ with and without today must surround the number of today (and be nothing else): the outline. */
    private fun outlineProblem(
        label: String,
        with: PaintedWidget,
        without: PaintedWidget,
        day: Int,
    ): String? {
        val changed =
            (0 until with.bitmap.height).flatMap { y ->
                (0 until with.bitmap.width).filter { x -> with.bitmap.getPixel(x, y) != without.bitmap.getPixel(x, y) }.map { x -> x to y }
            }
        if (changed.isEmpty()) return "$label: nothing is outlined"
        val number = monthNumbers(with).getValue(day)
        val box = listOf(changed.minOf { it.first }, changed.minOf { it.second }, changed.maxOf { it.first }, changed.maxOf { it.second })
        val surrounds = box[0] < number.left && box[1] < number.top && box[2] >= number.right && box[3] >= number.bottom
        val small = box[2] - box[0] < OUTLINE_MAX_NUMBERS * number.view.width && box[3] - box[1] < OUTLINE_MAX_NUMBERS * number.view.height
        return when {
            !surrounds -> "$label: the outline $box does not surround the $day (${number.left},${number.top} to ${number.right},${number.bottom})"
            !small -> "$label: what changes with today is $box, more than an outline"
            else -> null
        }
    }

    // --- the month fills its panel down to the padded bottom ---

    private val bottomSizes =
        listOf(DpSize(276.dp, 160.dp), DpSize(334.dp, 173.dp), DpSize(357.dp, 185.dp), DpSize(357.dp, 220.dp), DpSize(357.dp, 285.dp))

    /** 4, 5 and 6 week rows: February 2027 starts on a Monday, December 2026 on a Tuesday and August 2026 on a Saturday. */
    private val rowMonths =
        listOf(
            Triple(february2027, 4, LocalDate.of(2027, 2, 10)),
            Triple(december2026, 5, LocalDate.of(2026, 12, 16)),
            Triple(august2026, 6, LocalDate.of(2026, 8, 12)),
        )

    private fun near(
        pixel: Int,
        color: Color,
        tolerance: Int,
    ): Boolean = listOf(16, 8, 0).all { shift -> abs(((pixel shr shift) and 0xFF) - ((color.toArgb() shr shift) and 0xFF)) <= tolerance }

    /**
     * How far above the bottom of the padded area the last row of tiles ends, in dp: the lowest pixel of the idle tile color in the
     * month's part of the widget (from a little left of its first number, so the divider and the left column are out of it).
     */
    private fun lastTileGap(
        painted: PaintedWidget,
        size: DpSize,
    ): Float? {
        val bitmap = painted.bitmap
        val first = monthNumbers(painted).values.minOfOrNull { it.left } ?: return null
        val from = (first - 5 * painted.density).toInt().coerceAtLeast(0)
        val lowest =
            (bitmap.height - 1 downTo 0).firstOrNull { y ->
                (from until bitmap.width).any { x -> near(bitmap.getPixel(x, y), darkPalette.dayIdleFill, 4) }
            } ?: return null
        val paddedBottom = bitmap.height - metricsFor(stepFor(size)).verticalPadding.value * painted.density
        return (paddedBottom - 1 - lowest) / painted.density
    }

    @Test
    fun theLastRowOfTheMonthEndsWithinThreeDpOfTheBottomOfThePaddedAreaForFourFiveAndSixWeekRows() {
        val problems = mutableListOf<String>()
        for ((month, rows, today) in rowMonths) {
            for (size in bottomSizes) {
                for (dpi in testDensities) {
                    val label = "$rows rows at ${size.width.value.toInt()}x${size.height.value.toInt()} and $dpi dpi"
                    val painted = paint(monthState(5, 8).withMonth(month, today), size, 1f, dpi)
                    val gap = lastTileGap(painted, size)
                    // At 160 dpi a dp is a pixel: one more than at the phone density for the rounding of the tiles.
                    val allowed = 3f + BASE_DENSITY_DPI.toFloat() / dpi
                    when {
                        gap == null -> problems += "$label: no tile found"
                        gap > allowed -> problems += "$label: the last tile ends $gap dp above the bottom of the padded area, over $allowed"
                        gap < -1f -> problems += "$label: the last tile ends ${-gap} dp below the padded area"
                    }
                }
            }
        }
        problems shouldBe emptyList()
    }

    // --- day numbers: 9 sp at 276x160 and 10 sp at 320x160 at font scale 1.0 ---

    private fun smallestNumberDp(painted: PaintedWidget): Float = monthNumbers(painted).values.minOf { (it.view as TextView).textSize } / painted.density

    @Test
    fun theDayNumbersAreAtLeastNineSpAt276By160AndTenSpAt320By160AtFontScaleOne() {
        val problems = mutableListOf<String>()
        for ((size, minimum) in listOf(DpSize(276.dp, 160.dp) to 9f, DpSize(320.dp, 160.dp) to 10f)) {
            for ((month, rows, today) in rowMonths.drop(1)) {
                for (dpi in testDensities) {
                    val busy = monthState(5, 8).withMonth(month, today)
                    val painted = paint(busy, size, 1f, dpi)
                    val sp = smallestNumberDp(painted)
                    val label = "${size.width.value.toInt()}x160, $rows rows, $dpi dpi"
                    if (sp < minimum - 0.05f) problems += "$label: the numbers are $sp sp, under $minimum"
                    problems += monthProblems(label, busy, painted, size)
                }
            }
        }
        problems shouldBe emptyList()
    }

    // --- detection stopped: the 2 dp warning border is not the month's ---

    @Test
    fun whenDetectionStoppedASixRowMonthWithTodayVisitedIsWholeInsideTheBoxAndNotOverTheBorder() {
        val state = monthState(8, 8).copy(canDetect = false).withMonth(august2026, LocalDate.of(2026, 8, 12))
        val problems = mutableListOf<String>()
        for (size in listOf(DpSize(276.dp, 160.dp), DpSize(320.dp, 160.dp))) {
            for (scale in fontScales) {
                for (dpi in testDensities) {
                    val label = "${size.width.value.toInt()}x160, font $scale, $dpi dpi"
                    val painted = paint(state, size, scale, dpi)
                    problems += monthProblems(label, state, painted, size)
                    val border = WARNING_BORDER_DP * painted.density
                    val width = (size.width.value * painted.density).toInt()
                    val height = (size.height.value * painted.density).toInt()
                    monthViews(painted)
                        .filter { it.left < border - 1 || it.top < border - 1 || it.right > width - border + 1 || it.bottom > height - border + 1 }
                        .forEach { problems += "$label: '${it.text ?: "image"}' is over the warning border" }
                }
            }
        }
        problems shouldBe emptyList()
    }

    // --- the month in the palette of the state ---

    private fun pixelsNear(
        painted: PaintedWidget,
        color: Color,
    ): Int {
        val from = (LEFT_LIMIT_DP * painted.density).toInt()
        return (0 until painted.bitmap.height).sumOf { y -> (from until painted.bitmap.width).count { x -> near(painted.bitmap.getPixel(x, y), color, 4) } }
    }

    @Test
    fun whenDetectionStoppedTheMonthIsDrawnInTheWarningPalette() {
        listOf(DpSize(276.dp, 160.dp), DpSize(320.dp, 160.dp), DpSize(357.dp, 185.dp)).forEach { size ->
            val painted = paint(monthState(5, 8).copy(canDetect = false).withMonth(), size)
            (pixelsNear(painted, WarningPalette.dayIdleFill) > 0) shouldBe true
            pixelsNear(painted, darkPalette.dayIdleFill) shouldBe 0
        }
    }

    @Test
    fun whenTheGoalIsMetTheMonthIsDrawnInTheGoalMetPalette() {
        val met = darkPalette.goalMet()
        listOf(DpSize(276.dp, 160.dp), DpSize(320.dp, 160.dp), DpSize(357.dp, 185.dp)).forEach { size ->
            val painted = paint(monthState(8, 8).withMonth(), size)
            (pixelsNear(painted, met.dayVisitedFill) > 0) shouldBe true
            (pixelsNear(painted, met.dayIdleFill) > 0) shouldBe true
        }
    }

    // --- a state without a month (saved by an earlier version): the column takes the whole width and nothing stands in for the month ---

    private val withoutMonth = monthState(5, 8)

    @Test
    fun withoutAMonthTheLeftColumnTakesTheWholeWidthAndNoMonthIsDrawn() {
        val problems = mutableListOf<String>()
        for (size in fitSizes + DpSize(320.dp, 220.dp)) {
            for (dpi in testDensities) {
                val painted = paint(withoutMonth, size, 1f, dpi)
                val label = "${size.width.value.toInt()}x${size.height.value.toInt()} at $dpi dpi"
                val views = contentViews(painted.root)
                if (views.any { it.text?.matches(digits) == true && it.text != "5" }) problems += "$label: a day number is drawn"
                if (views.none { it.view is ImageView && it.view.width >= (size.width.value - 2 * LARGE_PADDING_DP - 4) * painted.density }) {
                    problems += "$label: the bar does not take the whole width"
                }
                problems += fitProblems(label, painted, size)
            }
        }
        problems shouldBe emptyList()
    }

    // --- the Compact step keeps today's layout exactly: the month in the state changes nothing there ---

    @Test
    fun theCompactStepDrawsTheSamePixelsWithOrWithoutAMonthInTheState() {
        val problems = mutableListOf<String>()
        for (size in listOf(WidgetSizes.LargeCompact, DpSize(553.dp, 117.dp))) {
            for (dpi in testDensities) {
                for (state in listOf(monthState(5, 8), monthState(8, 8), monthState(5, 8).copy(target = null), monthState(5, 8).copy(canDetect = false))) {
                    val label = "${size.width.value.toInt()}x117, ${state.target}, ${state.canDetect}, $dpi dpi"
                    val plain = paint(state, size, 1f, dpi)
                    val withMonth = paint(state.withMonth(), size, 1f, dpi)
                    if (!plain.bitmap.sameAs(withMonth.bitmap)) problems += "$label: the Compact widget changes with a month in the state"
                    if ("Last week" !in shownTexts(withMonth)) problems += "$label: no last week"
                }
            }
        }
        problems shouldBe emptyList()
    }

    // --- no group with more than 10 children, August 2026 (six week rows) included ---

    private fun groups(view: View): List<ViewGroup> =
        (view as? ViewGroup)?.let { listOf(it) + (0 until it.childCount).flatMap { index -> groups(it.getChildAt(index)) } }.orEmpty()

    @Test
    fun noGroupOfTheLargeLayoutHasMoreThanTenChildrenAndEveryDayOfAugustIsThere() {
        val today = LocalDate.of(2026, 8, 28)
        val states =
            listOf(
                monthState(5, 8).withMonth(august2026, today),
                monthState(9, 8).withMonth(august2026, today),
                monthState(12, 16).withMonth(august2026, today),
                monthState(5, 8).copy(canDetect = false).withMonth(august2026, today),
                monthState(5, 8).copy(target = null).withMonth(august2026, today),
            )
        val problems = mutableListOf<String>()
        for (state in states) {
            for (size in listOf(DpSize(276.dp, 160.dp), DpSize(320.dp, 160.dp), DpSize(320.dp, 220.dp), DpSize(320.dp, 300.dp), DpSize(357.dp, 185.dp))) {
                val painted = paint(state, size, 1f, PHONE_DENSITY_DPI)
                val label = "${state.target}/${state.attended}/${state.canDetect} at ${size.width.value.toInt()}x${size.height.value.toInt()}"
                groups(painted.root).filter { it.childCount > MAX_CHILDREN }.forEach { problems += "$label: a group has ${it.childCount} children" }
                if (monthNumbers(painted).keys != (1..31).toSet()) problems += "$label: the numbers of August are ${monthNumbers(painted).keys.sorted()}"
            }
        }
        problems shouldBe emptyList()
    }

    // --- the real responsive widget as the launcher process receives it ---

    private class ShippedResponsiveWidget(
        private val state: WidgetState,
    ) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Responsive(WidgetSizes.all)

        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent { WidgetContent(state) }
    }

    /** What a Parcel of the views weighs: all of it, and the part that is not bitmaps (see [inlineBytes]). */
    private class Parceled(
        val total: Int,
        val inline: Int,
    )

    /**
     * The bytes of the distinct bitmaps of [views] (the sized RemoteViews of a Responsive widget share them), found by reflection on
     * the framework's bitmap caches: there is no public way to list them.
     */
    private fun distinctBitmapBytes(views: RemoteViews): Int {
        val seen = java.util.IdentityHashMap<Bitmap, Boolean>()

        fun field(
            owner: Any,
            name: String,
        ): Any? =
            generateSequence<Class<*>>(owner.javaClass) { it.superclass }
                .firstNotNullOfOrNull { type -> runCatching { type.getDeclaredField(name).also { it.isAccessible = true }.get(owner) }.getOrNull() }

        fun walk(current: RemoteViews) {
            val cache = field(current, "mBitmapCache")
            (cache?.let { field(it, "mBitmaps") } as? List<*>)?.filterIsInstance<Bitmap>()?.forEach { seen[it] = true }
            (field(current, "mSizedRemoteViews") as? List<*>)?.filterIsInstance<RemoteViews>()?.forEach { walk(it) }
            field(current, "mLandscape")?.let { walk(it as RemoteViews) }
            field(current, "mPortrait")?.let { walk(it as RemoteViews) }
        }
        walk(views)
        return seen.keys.sumOf { it.allocationByteCount }
    }

    /** The size of [views] in a Parcel, or why reading it back failed; the caller's uid is an app's, as in the launcher. */
    private fun roundTrip(views: RemoteViews): Pair<String, Parceled?> {
        ShadowBinder.setCallingUid(Process.FIRST_APPLICATION_UID)
        val parcel = Parcel.obtain()
        return try {
            views.writeToParcel(parcel, 0)
            val size = parcel.dataSize()
            parcel.setDataPosition(0)
            RemoteViews.CREATOR.createFromParcel(parcel)
            "ok $size" to Parceled(size, size - distinctBitmapBytes(views))
        } catch (expected: IllegalArgumentException) {
            "FAILED ${expected.message}" to null
        } finally {
            parcel.recycle()
            ShadowBinder.reset()
        }
    }

    @Test
    fun theRealResponsiveWidgetWithAllFourteenSizesSurvivesAParcelRoundTripUnderHalfAMegabyteMetAndUnmet() {
        val today = LocalDate.of(2026, 8, 28)
        val states =
            listOf(
                "unmet August" to monthState(5, 8).withMonth(august2026, today),
                "met August" to monthState(8, 8).withMonth(august2026, today),
                "unmet December" to monthState(5, 8).withMonth(),
                "no goal" to monthState(5, 8).copy(target = null).withMonth(),
                "detection stopped" to monthState(5, 8).copy(canDetect = false).withMonth(),
            )
        val results =
            states.map { (name, state) ->
                name to roundTrip(runBlocking { ShippedResponsiveWidget(state).compose(context, AppWidgetId(1), Bundle.EMPTY) })
            }
        // The sizes are printed for the report: they are in the test's standard output.
        println("responsive widget parcel sizes (${WidgetSizes.all.size} sizes): ${results.map { (name, r) -> "$name ${r.first} inline ${r.second?.inline}" }}")
        // Bitmaps travel in shared memory, not in the transaction. What counts is the one-way call to the launcher, whose budget is
        // about 512 KB for all the pending updates: so the inline size (all of it, less the distinct bitmaps) has its own, lower limit.
        val problems =
            results.flatMap { (name, result) ->
                val parceled = result.second
                when {
                    parceled == null -> listOf("$name: ${result.first}")
                    else ->
                        listOfNotNull(
                            "$name: ${parceled.total} bytes in the Parcel, over $PARCEL_LIMIT".takeIf { parceled.total >= PARCEL_LIMIT },
                            "$name: ${parceled.inline} inline bytes, over $INLINE_LIMIT".takeIf { parceled.inline >= INLINE_LIMIT },
                        )
                }
            }
        problems shouldBe emptyList()
        WidgetSizes.all.size shouldBe 14
    }

    private companion object {
        const val LEFT_LIMIT_DP = 130f
        const val LARGE_PADDING_DP = 14f
        const val MIN_TEXT_SP = 9f
        const val BAR_MIN_DP = 60
        const val BAR_MAX_HEIGHT_DP = 24
        const val MAX_CHILDREN = 10
        const val WARNING_BORDER_DP = 2f
        const val OUTLINE_MAX_NUMBERS = 4
        const val PARCEL_LIMIT = 512 * 1024
        const val INLINE_LIMIT = 270 * 1024
    }
}
