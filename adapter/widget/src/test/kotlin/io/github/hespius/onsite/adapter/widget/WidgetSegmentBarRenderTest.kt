package io.github.hespius.onsite.adapter.widget

import android.content.Context
import android.graphics.Bitmap
import android.widget.ImageView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.testing.GlanceNodeMatcher
import androidx.glance.testing.unit.MappedNode
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayVisit
import io.kotest.matchers.shouldBe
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

    /** The two colors of the bar: [filled] for the visits made and [empty] for the rest. */
    private class BarColors(
        val filled: Int,
        val empty: Int,
    )

    private val accent = 0xFFB8F28B.toInt()
    private val track = 0xFF2A3330.toInt()
    private val normal = BarColors(filled = accent, empty = track)

    /** The met palette: the background is the accent, the bar is drawn in the on-accent color (0xFF0E1211) over it. */
    private val met = BarColors(filled = 0xFF0E1211.toInt(), empty = track)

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

    /** Composes, translates, applies, lays out and paints [state] in a box of [size]; see [io.github.hespius.onsite.adapter.widget.paint]. */
    private fun paint(
        state: WidgetState,
        size: DpSize,
        fontScale: Float = 1f,
    ): PaintedWidget = paint(context, state, size, fontScale)

    private fun near(
        pixel: Int,
        color: Int,
    ): Boolean =
        listOf(16, 8, 0).all { shift -> abs(((pixel shr shift) and 0xFF) - ((color shr shift) and 0xFF)) <= TOLERANCE }

    /** Runs of filled or empty pixels at least [MIN_BLOCK_PX] wide on one row. */
    private fun blocksIn(
        bitmap: Bitmap,
        y: Int,
        colors: BarColors = normal,
    ): List<Block> {
        val blocks = mutableListOf<Block>()
        var x = 0
        while (x < bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            val isAccent = near(pixel, colors.filled)
            if (isAccent || near(pixel, colors.empty)) {
                var end = x
                while (end < bitmap.width && near(bitmap.getPixel(end, y), if (isAccent) colors.filled else colors.empty)) end++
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
        colors: BarColors = normal,
    ): Bar? {
        val rows = (0 until bitmap.height).map { barCandidate(blocksIn(bitmap, it, colors)) }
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
        colors: BarColors = normal,
    ): String? {
        val (bitmap, density) = paint(state(attended, target), size)
        val label = "${size.width.value.toInt()}x${size.height.value.toInt()} $attended of $target"
        val blocks = findBar(bitmap, density, colors)?.blocks ?: return "$label: no bar found"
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
        colors: BarColors = normal,
    ) {
        val problems = sizes.mapNotNull { problemWith(it, attended, target, expectedSegments, expectedFilled, colors) }
        problems shouldBe emptyList()
    }

    /**
     * A lower bound for the bar width: the box minus 16dp padding each side (the 2x2 and strips), or half of it for the 4x2 at the
     * Compact step, where last week is on the right. M5: from Medium up the bar of a state without a month (the state of an earlier
     * version) has the whole width too; with a month it is the left column's ([leftColumnBar] checks that one).
     */
    private fun minSpanDp(size: DpSize): Float {
        val inner = size.width.value - 2 * MAX_PADDING_DP
        val compactLarge = size.width.value >= 276f && size.height.value == 117f
        return if (compactLarge) (inner - DIVIDER_AND_GAPS_DP) / 2 - SPAN_SLACK_DP else inner - SPAN_SLACK_DP
    }

    private val wideMedium = DpSize(320.dp, 160.dp)
    private val wideRegular = DpSize(320.dp, 220.dp)
    private val wideTall = DpSize(320.dp, 300.dp)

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
            "Large medium wide" to wideMedium,
            "Large regular wide" to wideRegular,
            "Large tall wide" to wideTall,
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

    // --- the finder itself ---

    @Test
    fun theFinderSeesNoBarWhenThereIsNoGoalInAnyLayout() {
        val found =
            (barSizes.map { it.second } + WidgetSizes.Ring).mapNotNull { size ->
                val (bitmap, density) = paint(state(5, 8).copy(target = null), size)
                findBar(bitmap, density)?.let { "${size.width.value.toInt()}x${size.height.value.toInt()}: ${it.blocks.size} blocks" }
            }
        found shouldBe emptyList()
    }

    // --- M3: the Square (2x2) keeps its bar when the goal is met, and has a bigger count ---

    @Test
    fun eightOfEightDrawsAFullBarOfEightBlocksInTheSquareAtEveryStep() {
        check(squareSteps.map { it.second }, attended = 8, target = 8, colors = met)
    }

    @Test
    fun nineOfEightDrawsAFullBarOfEightBlocksInTheSquareAtEveryStep() {
        check(squareSteps.map { it.second }, attended = 9, target = 8, expectedFilled = 8, colors = met)
    }

    @Test
    fun theLargeLayoutAtTheCompactStepStillHasNoBarWhenTheGoalIsMet() {
        val found =
            listOf(8, 9).mapNotNull { attended ->
                val (bitmap, density) = paint(state(attended, 8), WidgetSizes.LargeCompact)
                findBar(bitmap, density, met)?.let { "$attended of 8: ${it.blocks.size} blocks" }
            }
        found shouldBe emptyList()
    }

    // --- M5: the Large layout keeps a full bar from the Medium step up, and the bar is the left column's when there is a month ---

    private val largeFromMedium =
        listOf(WidgetSizes.LargeMedium, WidgetSizes.Large, WidgetSizes.LargeTall, wideMedium, wideRegular, wideTall)

    @Test
    fun eightOfEightDrawsAFullBarOfEightBlocksInTheLargeLayoutFromMediumUp() {
        check(largeFromMedium, attended = 8, target = 8, colors = met)
    }

    @Test
    fun nineOfEightDrawsAFullBarOfEightBlocksInTheLargeLayoutFromMediumUp() {
        check(largeFromMedium, attended = 9, target = 8, expectedFilled = 8, colors = met)
    }

    /** The left column of the widget (the bar's column) as pixels: the month panel starts well after 130 dp. */
    private fun leftColumn(painted: PaintedWidget): Bitmap =
        Bitmap.createBitmap(painted.bitmap, 0, 0, (LEFT_COLUMN_LIMIT_DP * painted.density).toInt(), painted.bitmap.height)

    /** Null, or why the bar of the left column is not [expectedSegments] blocks, [expectedFilled] filled, about 108 dp wide. */
    private fun leftColumnProblem(
        size: DpSize,
        attended: Int,
        target: Int,
        expectedSegments: Int,
        expectedFilled: Int,
        colors: BarColors,
        density: Int,
    ): String? {
        val painted = paint(context, state(attended, target).withMonth(), size, 1f, density)
        val label = "${size.width.value.toInt()}x${size.height.value.toInt()} $attended of $target at $density dpi"
        val blocks = findBar(leftColumn(painted), painted.density, colors)?.blocks ?: return "$label: no bar in the left column"
        val span = (blocks.last().left + blocks.last().width - blocks.first().left) / painted.density
        return when {
            blocks.size != expectedSegments || blocks.map { it.filled } != List(expectedSegments) { it < expectedFilled } ->
                "$label: ${blocks.size} blocks, ${blocks.count { it.filled }} filled, expected $expectedSegments blocks, $expectedFilled filled"
            span < LEFT_BAR_MIN_DP || span > LEFT_BAR_MAX_DP -> "$label: the bar is $span dp wide, expected $LEFT_BAR_MIN_DP to $LEFT_BAR_MAX_DP"
            else -> shapeProblem(label, blocks, size, painted.density, "$attended / $target").takeIf { it?.contains("bar spans") != true }
        }
    }

    private fun checkLeftColumn(
        attended: Int,
        target: Int,
        expectedSegments: Int = target,
        expectedFilled: Int = attended * expectedSegments / target,
        colors: BarColors = normal,
    ) {
        val problems =
            testDensities.flatMap { density ->
                largeFromMedium.mapNotNull { leftColumnProblem(it, attended, target, expectedSegments, expectedFilled, colors, density) }
            }
        problems shouldBe emptyList()
    }

    @Test
    fun withAMonthTheBarIsTheLeftColumnsFiveOfEightDrawsEightBlocksAboutOneHundredAndEightDpWide() {
        checkLeftColumn(attended = 5, target = 8)
    }

    @Test
    fun withAMonthTwelveOfSixteenDrawsSixteenBlocksInTheLeftColumn() {
        checkLeftColumn(attended = 12, target = 16)
    }

    @Test
    fun withAMonthTwoOfThreeDrawsThreeBlocksInTheLeftColumn() {
        checkLeftColumn(attended = 2, target = 3)
    }

    @Test
    fun withAMonthEightOfEightDrawsAFullBarInTheLeftColumn() {
        checkLeftColumn(attended = 8, target = 8, colors = met)
    }

    @Test
    fun withAMonthNineOfEightDrawsAFullBarOfEightBlocksInTheLeftColumn() {
        checkLeftColumn(attended = 9, target = 8, expectedFilled = 8, colors = met)
    }

    @Test
    fun theLargeLayoutAtTheCompactStepHasNoBarWhenTheGoalIsMetEvenWithAMonthInTheState() {
        val found =
            listOf(WidgetSizes.LargeCompact, DpSize(553.dp, 117.dp)).flatMap { size ->
                listOf(8, 9).mapNotNull { attended ->
                    val (bitmap, density) = paint(state(attended, 8).withMonth(), size)
                    findBar(bitmap, density, met)?.let { "${size.width.value.toInt()}x117 $attended of 8: ${it.blocks.size} blocks" }
                }
            }
        found shouldBe emptyList()
    }

    /** The count is drawn at the Square's own size: 34, 52, 64 and 80 sp, as the user's font scale is 1. */
    @Test
    fun theSquareCountIsDrawnAtItsBaseSizeAtEveryStepWithoutFontScaling() {
        val drawn =
            squareSteps.associate { (step, size) ->
                val painted = paint(state(5, 8), size)
                step to textView(painted, "5").textSize / painted.density
            }
        drawn shouldBe mapOf(WidgetStep.Compact to 34f, WidgetStep.Medium to 52f, WidgetStep.Regular to 64f, WidgetStep.Tall to 80f)
    }

    @Test
    fun aMetSquareDrawsItsCountAtTheSameSizeAsAnUnmetOne() {
        val drawn =
            squareSteps.map { (_, size) ->
                val painted = paint(state(8, 8), size)
                textView(painted, "8").textSize / painted.density
            }
        drawn shouldBe listOf(34f, 52f, 64f, 80f)
    }

    @Test
    fun twelveOfSixteenIsNotCutInTheSquareAtEveryStepAtFontScalesOneAndOnePointThree() {
        val problems =
            fontScales.flatMap { scale ->
                squareSteps.flatMap { (step, size) ->
                    val painted = paint(state(12, 16), size, scale)
                    listOf("12", "of 16").mapNotNull { text ->
                        cutProblem(PlacedView(textView(painted, text), 0, 0))?.let { "$step at font scale $scale: $it" }
                    }
                }
            }
        problems shouldBe emptyList()
    }

    @Test
    fun theCountOfTheSquareNeverShrinksFromOneStepToTheNext() {
        val shrinking =
            fontScales.flatMap { scale ->
                listOf(5 to 8, 12 to 16).mapNotNull { (attended, target) ->
                    val sizes =
                        squareSteps.map { (_, size) ->
                            val painted = paint(state(attended, target), size, scale)
                            textView(painted, attended.toString()).textSize
                        }
                    "$attended of $target at font scale $scale: $sizes px".takeIf { sizes.zipWithNext().any { (a, b) -> b < a } }
                }
            }
        shrinking shouldBe emptyList()
    }

    @Test
    fun theTitleCountBarAndFooterFitTheMediumSquareAtFontScaleOnePointThree() {
        val size = WidgetSizes.SquareMedium
        val painted = paint(state(12, 16), size, 1.3f)
        val views = contentViews(painted.root)
        val texts = views.mapNotNull { it.text }
        texts.containsAll(listOf("December", "12", "of 16", "4 to go", "Last: Dec 16")) shouldBe true
        views.any { it.view is android.widget.ImageView && it.view.width > 60 * painted.density } shouldBe true
        fitProblems("130x160 at 1.3", painted, size) shouldBe emptyList()
    }

    @Test
    fun everythingFitsTheSquareAtEveryStepFromMediumUpAtFontScalesOneAndOnePointThree() {
        val problems =
            fontScales.flatMap { scale ->
                squareSteps.drop(1).flatMap { (step, size) ->
                    listOf(state(5, 8), state(12, 16)).flatMap {
                        fitProblems("$step at font scale $scale", paint(it, size, scale), size)
                    }
                }
            }
        problems shouldBe emptyList()
    }

    @Test
    fun theMetSquareWithItsBarFitsAtFontScaleOnePointThreeToo() {
        val problems =
            squareSteps.drop(1).flatMap { (step, size) ->
                fitProblems("met $step at font scale 1.3", paint(state(8, 8), size, 1.3f), size)
            }
        problems shouldBe emptyList()
    }

    private val fromMedium = squareSteps.drop(1)

    private fun fitProblemsFromMedium(
        label: String,
        state: WidgetState,
        scales: List<Float> = fontScales,
    ): List<String> =
        scales.flatMap { scale ->
            fromMedium.flatMap { (step, size) -> fitProblems("$label, $step at font scale $scale", paint(state, size, scale), size) }
        }

    @Test
    fun theMetSquareIsNotCutFromMediumUpAtFontScalesOneAndOnePointThree() {
        fitProblemsFromMedium("met", state(8, 8)) shouldBe emptyList()
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun thePortugueseSquareShowsTheTitleFooterAndLastVisitWholeFromMediumUpAtFontScaleOnePointThree() {
        val december = state(5, 8)
        val february = december.copy(periodStart = LocalDate.of(2027, 2, 1))
        listOf(december to "Dezembro", february to "Fevereiro").forEach { (state, title) ->
            val texts = contentViews(paint(state, WidgetSizes.SquareMedium, 1.3f).root).mapNotNull { it.text }
            texts.containsAll(listOf(title, "faltam 3", "Última: 16 de dez.")) shouldBe true
            fitProblemsFromMedium("pt $title", state, listOf(1.3f)) shouldBe emptyList()
        }
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun thePortugueseMetSquareShowsMetaBatidaWholeFromMediumUpAtFontScaleOnePointThree() {
        val texts = contentViews(paint(state(8, 8), WidgetSizes.SquareMedium, 1.3f).root).mapNotNull { it.text }
        texts.contains("Meta batida") shouldBe true
        fitProblemsFromMedium("pt met", state(8, 8), listOf(1.3f)) shouldBe emptyList()
    }

    @Test
    @Config(qualifiers = "pt-rBR")
    fun thePortugueseTwelveOfSixteenFitsFromMediumUpAtFontScaleOnePointThree() {
        fitProblemsFromMedium("pt 12 de 16", state(12, 16), listOf(1.3f)) shouldBe emptyList()
    }

    // --- the ring, wide and strip are not touched by the Square's changes (their existing bar tests above stay as they are) ---

    @Test
    fun theRingWideAndStripKeepTheirCountSizes() {
        fun sizeOf(
            size: DpSize,
            text: String,
        ): Float {
            val painted = paint(state(5, 8), size)
            return textView(painted, text).textSize / painted.density
        }
        sizeOf(WidgetSizes.Ring, "5/8") shouldBe 13f
        sizeOf(WidgetSizes.Wide, "5 / 8") shouldBe 24f
        sizeOf(WidgetSizes.Strip, "5 / 8") shouldBe 28f
    }

    // --- generic guard ---

    @Test
    fun noRowColumnOrBoxHasMoreThanTenChildrenInAnyLayoutOrState() {
        val tooMany = GlanceNodeMatcher<MappedNode>("has more than 10 children") { it.children().size > MAX_CHILDREN }
        val sizes = barSizes.map { it.second } + listOf(WidgetSizes.Ring)
        val august = august2026
        val today = LocalDate.of(2026, 8, 28)
        val states =
            listOf(
                state(5, 8),
                state(12, 16),
                state(10, 20),
                state(9, 8),
                state(5, 8).copy(canDetect = false),
                state(5, 8).copy(target = null),
                // M5: the Large layout draws the month; August 2026 starts on a Saturday and has six week rows.
                state(5, 8).withMonth(august, today),
                state(12, 16).withMonth(august, today),
                state(9, 8).withMonth(august, today),
                state(5, 8).copy(canDetect = false).withMonth(august, today),
                state(5, 8).copy(target = null).withMonth(august, today),
                state(5, 8).withMonth(),
            )
        sizes.forEach { size ->
            states.forEach { state ->
                runWidgetTest {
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
        const val LEFT_COLUMN_LIMIT_DP = 130f
        const val LEFT_BAR_MIN_DP = 100f
        const val LEFT_BAR_MAX_DP = 112f
    }
}
