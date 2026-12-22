package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.compose.ui.unit.DpSize
import androidx.glance.GlanceId
import androidx.glance.appwidget.AppWidgetId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.compose
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.GlanceNodeMatcher
import androidx.glance.testing.unit.MappedNode
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayVisit
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.abs

/**
 * The segment bar as a launcher draws it: the widget is composed, translated to RemoteViews (where Glance keeps only the
 * first 10 children of a Row), applied, laid out and painted, and the blocks are counted from the pixels. The Glance
 * unit-test tree does not truncate, so [WidgetLayoutTest] cannot see this.
 *
 * Colors are the default dark design tokens (accent 0xFFB8F28B, track 0xFF2A3330). Everything else on screen is either
 * another color or narrower than [MIN_BLOCK_PX], so [findBar] looks for a stable pattern of equal blocks.
 * The largest drawn target is 16 (MAX_SEGMENTS in WidgetParts.kt); the literal is repeated here on purpose.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetSegmentBarRenderTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val accent = 0xFFB8F28B.toInt()
    private val track = 0xFF2A3330.toInt()

    private fun state(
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
        previousPeriods =
            listOf(
                WidgetPeriodResult(LocalDate.of(2026, 11, 1), Cadence.MONTHLY, attended = 9, target = 8),
                WidgetPeriodResult(LocalDate.of(2026, 10, 1), Cadence.MONTHLY, attended = 7, target = 8),
            ),
        canDetect = true,
        appearance = Appearance.DEFAULT,
    )

    private class Block(
        val left: Int,
        val width: Int,
        val filled: Boolean,
    )

    private class Bar(
        val blocks: List<Block>,
        val row: Int,
    )

    private class TestWidget(
        private val state: WidgetState,
    ) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Exact

        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) = provideContent { WidgetContent(state) }
    }

    /** Composes, translates, applies, lays out and paints [state] in a box of [size]; returns the bitmap and the density. */
    private fun paint(
        state: WidgetState,
        size: DpSize,
    ): Pair<Bitmap, Float> {
        val density = context.resources.displayMetrics.density
        val views =
            runBlocking { TestWidget(state).compose(context, AppWidgetId(1), Bundle.EMPTY, size) }
        val root = views.apply(context, FrameLayout(context))
        val width = (size.width.value * density).toInt()
        val height = (size.height.value * density).toInt()
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, width, height)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        return bitmap to density
    }

    private fun near(
        pixel: Int,
        color: Int,
    ): Boolean =
        listOf(16, 8, 0).all { shift -> abs(((pixel shr shift) and 0xFF) - ((color shr shift) and 0xFF)) <= TOLERANCE }

    /** Runs of accent or track pixels at least [MIN_BLOCK_PX] wide on one row. */
    private fun blocksIn(
        bitmap: Bitmap,
        y: Int,
    ): List<Block> {
        val blocks = mutableListOf<Block>()
        var x = 0
        while (x < bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            val isAccent = near(pixel, accent)
            if (isAccent || near(pixel, track)) {
                var end = x
                while (end < bitmap.width && near(bitmap.getPixel(end, y), if (isAccent) accent else track)) end++
                if (end - x >= MIN_BLOCK_PX) blocks += Block(x, end - x, isAccent)
                x = end
            } else {
                x++
            }
        }
        return blocks
    }

    private fun sameRuns(
        a: List<Block>,
        b: List<Block>,
    ) = a.size == b.size && a.indices.all { abs(a[it].left - b[it].left) <= 1 && abs(a[it].width - b[it].width) <= 1 }

    /**
     * The longest stretch of consecutive blocks on a row that are equal in width and evenly spaced, or empty when it has
     * fewer than [MIN_BAR_BLOCKS]. Text may share the row with the bar (the count beside it in the strip), so only this
     * stretch is looked at. Glyph strokes are narrow and unevenly spaced.
     */
    private fun barCandidate(blocks: List<Block>): List<Block> {
        var best = emptyList<Block>()
        for (start in blocks.indices) {
            var end = start
            while (end + 1 < blocks.size && fitsPattern(blocks.subList(start, end + 2))) end++
            if (end - start + 1 > best.size) best = blocks.subList(start, end + 1)
        }
        return if (best.size >= MIN_BAR_BLOCKS) best else emptyList()
    }

    private fun fitsPattern(blocks: List<Block>): Boolean {
        val widths = blocks.map { it.width }
        val gaps = blocks.zipWithNext { a, b -> b.left - (a.left + a.width) }
        val equalWidths = widths.max() - widths.min() <= EQUAL_WIDTH_PX
        return equalWidths && (gaps.isEmpty() || gaps.max() - gaps.min() <= EQUAL_WIDTH_PX)
    }

    /**
     * The blocks of the bar, or null when there is none. The bar is a stretch of equal, evenly spaced accent/track runs
     * that stays the same (within 1px) over at least [MIN_BAR_HEIGHT_DP] of consecutive pixel rows. Glyph strokes change
     * from row to row, and a day tile is a single run. The pattern with the most blocks wins.
     */
    private fun findBar(
        bitmap: Bitmap,
        density: Float,
    ): Bar? {
        val rows = (0 until bitmap.height).map { barCandidate(blocksIn(bitmap, it)) }
        val minRows = (MIN_BAR_HEIGHT_DP * density).toInt()
        var best: Bar? = null
        var y = 0
        while (y < rows.size) {
            val first = rows[y]
            var end = y
            while (end + 1 < rows.size && sameRuns(first, rows[end + 1])) end++
            if (first.isNotEmpty() && end - y + 1 >= minRows && first.size > (best?.blocks?.size ?: 0)) best = Bar(first, (y + end) / 2)
            y = end + 1
        }
        return best
    }

    /** Null when the bar is right, else what is wrong; every failing size is collected by the caller. */
    private fun problemWith(
        size: DpSize,
        attended: Int,
        target: Int,
        expectedSegments: Int,
        expectedFilled: Int,
    ): String? {
        val (bitmap, density) = paint(state(attended, target), size)
        val label = "${size.width.value.toInt()}x${size.height.value.toInt()} $attended of $target"
        val blocks = findBar(bitmap, density)?.blocks ?: return "$label: no bar found"
        val found = "${blocks.size} blocks, ${blocks.count { it.filled }} filled"
        if (blocks.size != expectedSegments || blocks.map { it.filled } != List(expectedSegments) { it < expectedFilled }) {
            return "$label: $found, expected $expectedSegments blocks, $expectedFilled filled"
        }
        return shapeProblem(label, blocks, size, density, "$attended / $target")
    }

    /** Equal widths, a small gap at every target, and the span: the bar's drawn shape. */
    private fun shapeProblem(
        label: String,
        blocks: List<Block>,
        size: DpSize,
        density: Float,
        countText: String,
    ): String? {
        val widths = blocks.map { it.width }
        val gaps = blocks.zipWithNext { a, b -> b.left - (a.left + a.width) }
        val maxGap = (MAX_GAP_DP * density).toInt() + 1
        val right = blocks.last().left + blocks.last().width
        val span = right - blocks.first().left
        // The first problem found wins, in this order.
        val checks =
            sequenceOf(
                { "$label: unequal block widths $widths".takeIf { widths.max() - widths.min() > EQUAL_WIDTH_PX } },
                { "$label: gaps $gaps px, expected at most $maxGap".takeIf { gaps.any { it > maxGap } } },
                { stripEdgeProblem(label, size, density, right) },
                { spanProblem(label, size, density, span, countText) },
            )
        return checks.firstNotNullOfOrNull { it() }
    }

    /** The count shares the strip's row: the bar ends 14dp from the right edge. */
    private fun stripEdgeProblem(
        label: String,
        size: DpSize,
        density: Float,
        right: Int,
    ): String? {
        if (size != WidgetSizes.Strip) return null
        val wanted = ((STRIP_WIDTH_DP - STRIP_PADDING_DP) * density).toInt()
        return "$label: bar ends at $right px, expected $wanted px".takeIf { abs(right - wanted) > (EDGE_SLACK_DP * density).toInt() }
    }

    /** The strip's bar starts after the count text; every other size has the box minus its paddings. */
    private fun spanProblem(
        label: String,
        size: DpSize,
        density: Float,
        span: Int,
        countText: String,
    ): String? {
        val minDp = if (size == WidgetSizes.Strip) (STRIP_BAR_BASE_DP - STRIP_CHAR_DP * countText.length).toFloat() else minSpanDp(size)
        val min = (minDp * density).toInt()
        return "$label: bar spans $span px, expected at least $min".takeIf { span < min }
    }

    /**
     * Targets of one or two blocks are below what [findBar] needs. The bar sits on the same row as in a 5 of 8 widget of
     * the same size, so the runs on that row that are wider than glyph strokes are the blocks.
     */
    private fun problemWithTinyTarget(
        size: DpSize,
        attended: Int,
        target: Int,
    ): String? {
        val label = "${size.width.value.toInt()}x${size.height.value.toInt()} $attended of $target"
        val (reference, density) = paint(state(5, 8), size)
        val row = findBar(reference, density)?.row ?: return "$label: no bar found in the 5 of 8 widget of this size"
        val (bitmap, _) = paint(state(attended, target), size)
        val blocks = blocksIn(bitmap, row).filter { it.width >= (MIN_TINY_BLOCK_DP * density).toInt() }
        val expected = List(target) { it < attended }
        if (blocks.map { it.filled } !=
            expected
        ) {
            return "$label: ${blocks.size} blocks, ${blocks.count { it.filled }} filled, expected $target blocks, $attended filled"
        }
        return shapeProblem(label, blocks, size, density, "$attended / $target")
    }

    private fun checkTiny(
        sizes: List<DpSize>,
        attended: Int,
        target: Int,
    ) {
        sizes.mapNotNull { problemWithTinyTarget(it, attended, target) } shouldBe emptyList()
    }

    private fun check(
        sizes: List<DpSize>,
        attended: Int,
        target: Int,
        expectedSegments: Int = target,
        expectedFilled: Int = attended * expectedSegments / target,
    ) {
        val problems = sizes.mapNotNull { problemWith(it, attended, target, expectedSegments, expectedFilled) }
        problems shouldBe emptyList()
    }

    /** A lower bound for the bar width: the box minus 16dp padding each side (the 2x2 and strips), or half of it for the 4x2. */
    private fun minSpanDp(size: DpSize): Float {
        val inner = size.width.value - 2 * MAX_PADDING_DP
        return if (size.width.value >= 276f && size.height.value >= 117f) (inner - DIVIDER_AND_GAPS_DP) / 2 - SPAN_SLACK_DP else inner - SPAN_SLACK_DP
    }

    private val barSizes =
        listOf(
            "Wide" to WidgetSizes.Wide,
            "Strip" to WidgetSizes.Strip,
            "Square compact" to WidgetSizes.SquareCompact,
            "Square medium" to WidgetSizes.SquareMedium,
            "Square regular" to WidgetSizes.Square,
            "Square tall" to WidgetSizes.SquareTall,
            "Large compact" to WidgetSizes.LargeCompact,
            "Large medium" to WidgetSizes.LargeMedium,
            "Large regular" to WidgetSizes.Large,
            "Large tall" to WidgetSizes.LargeTall,
        )

    // --- criterion 1 ---

    @Test
    fun fiveOfEightDrawsEightBlocksFiveFilledInEveryLayoutWithABar() {
        check(barSizes.map { it.second }, attended = 5, target = 8)
    }

    // --- criterion 2 ---

    @Test
    fun twelveOfSixteenDrawsSixteenBlocksTwelveFilledInEveryLayoutWithABar() {
        check(barSizes.map { it.second }, attended = 12, target = 16)
    }

    @Test
    fun theLargestTargetIsDrawnBlockByBlock() {
        check(barSizes.map { it.second }, attended = 10, target = 16)
    }

    @Test
    fun aTargetAboveTheLargestDrawsSixteenBlocksFilledInProportion() {
        // 10 of 20 is half: 8 of the 16 blocks.
        check(barSizes.map { it.second }, attended = 10, target = 20, expectedSegments = 16, expectedFilled = 8)
    }

    // --- criterion 3 is asserted in [check]: equal widths within EQUAL_WIDTH_PX and the span of the bar ---

    // --- small targets (weekly goals): the bitmap must not stretch the gaps and corners ---

    @Test
    fun twoOfThreeDrawsThreeBlocksTwoFilledWithSmallGapsInEveryLayoutWithABar() {
        check(barSizes.map { it.second }, attended = 2, target = 3)
    }

    @Test
    fun aTargetOfTwoDrawsTwoBlocksWithASmallGapInEveryLayoutWithABar() {
        checkTiny(barSizes.map { it.second }, attended = 1, target = 2)
    }

    @Test
    fun aTargetOfOneDrawsOneBlockInEveryLayoutWithABar() {
        checkTiny(barSizes.map { it.second }, attended = 0, target = 1)
    }

    // --- the finder itself (a met goal is not used: the whole widget turns accent, so there is no bar colour to tell apart) ---

    @Test
    fun theFinderSeesNoBarWhenThereIsNoGoalInAnyLayout() {
        val found =
            (barSizes.map { it.second } + WidgetSizes.Ring).mapNotNull { size ->
                val (bitmap, density) = paint(state(5, 8).copy(target = null), size)
                findBar(bitmap, density)?.let { "${size.width.value.toInt()}x${size.height.value.toInt()}: ${it.blocks.size} blocks" }
            }
        found shouldBe emptyList()
    }

    // --- generic guard ---

    @Test
    fun noRowColumnOrBoxHasMoreThanTenChildrenInAnyLayoutOrState() {
        val tooMany = GlanceNodeMatcher<MappedNode>("has more than 10 children") { it.children().size > MAX_CHILDREN }
        val sizes = barSizes.map { it.second } + listOf(WidgetSizes.Ring)
        val states =
            listOf(
                state(5, 8),
                state(12, 16),
                state(10, 20),
                state(9, 8),
                state(5, 8).copy(canDetect = false),
                state(5, 8).copy(target = null),
            )
        sizes.forEach { size ->
            states.forEach { state ->
                runGlanceAppWidgetUnitTest {
                    setContext(context)
                    setAppWidgetSize(size)
                    provideComposable { WidgetContent(state) }
                    onAllNodes(tooMany).assertCountEquals(0)
                }
            }
        }
    }

    private companion object {
        const val TOLERANCE = 6
        const val MIN_BLOCK_PX = 2
        const val MAX_GAP_DP = 5
        const val MIN_TINY_BLOCK_DP = 8
        const val STRIP_WIDTH_DP = 276
        const val STRIP_PADDING_DP = 14
        const val EDGE_SLACK_DP = 2
        const val STRIP_BAR_BASE_DP = 248 - 10
        const val STRIP_CHAR_DP = 14
        const val MIN_BAR_BLOCKS = 3
        const val MIN_BAR_HEIGHT_DP = 4
        const val EQUAL_WIDTH_PX = 2
        const val MAX_CHILDREN = 10
        const val MAX_PADDING_DP = 16f
        const val DIVIDER_AND_GAPS_DP = 17f
        const val SPAN_SLACK_DP = 2f
    }
}
