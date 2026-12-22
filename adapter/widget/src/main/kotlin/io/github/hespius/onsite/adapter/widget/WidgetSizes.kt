package io.github.hespius.onsite.adapter.widget

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal enum class WidgetLayout { Ring, Wide, Strip, Square, Large }

/** How much room the square and large layouts have, by declared height: they grow their text and tiles with it. */
internal enum class WidgetStep { Compact, Medium, Regular, Tall }

/**
 * The sizes the widget declares to Glance Responsive, taken from what launchers really give each cell span
 * (about 57x102 dp for a portrait 1x1, 130x220 for a 2x2, 276x220 for a 4x2; landscape cells are shorter and wider).
 * A Samsung phone measured a 4x2 at 334-358 x 173-185 dp, between the 117 and 220 heights, so there are also
 * 160 (medium) and 300 (tall) high entries. The large layout also has a 320 wide version of each of the three upper
 * steps, for the boxes of 320 dp and more, where the month beside the count has more room. Glance renders for the largest
 * declared size that fits the room it has, or else the smallest one, so each entry is also the minimum box its layout has
 * to fit in. The real box can be up to about 60 dp taller than the declared one (LocalSize is the declared size). The
 * compact entries serve short cells such as a landscape 2x2.
 */
internal object WidgetSizes {
    val Ring = DpSize(57.dp, 51.dp)
    val Wide = DpSize(130.dp, 51.dp)
    val Strip = DpSize(276.dp, 51.dp)
    val SquareCompact = DpSize(130.dp, 117.dp)
    val SquareMedium = DpSize(130.dp, 160.dp)
    val Square = DpSize(130.dp, 220.dp)
    val SquareTall = DpSize(130.dp, 300.dp)
    val LargeCompact = DpSize(276.dp, 117.dp)
    val LargeMedium = DpSize(276.dp, 160.dp)
    val Large = DpSize(276.dp, 220.dp)
    val LargeTall = DpSize(276.dp, 300.dp)
    val LargeWideMedium = DpSize(320.dp, 160.dp)
    val LargeWide = DpSize(320.dp, 220.dp)
    val LargeWideTall = DpSize(320.dp, 300.dp)

    val layouts: Map<DpSize, WidgetLayout> =
        mapOf(
            Ring to WidgetLayout.Ring,
            Wide to WidgetLayout.Wide,
            Strip to WidgetLayout.Strip,
            SquareCompact to WidgetLayout.Square,
            SquareMedium to WidgetLayout.Square,
            Square to WidgetLayout.Square,
            SquareTall to WidgetLayout.Square,
            LargeCompact to WidgetLayout.Large,
            LargeMedium to WidgetLayout.Large,
            Large to WidgetLayout.Large,
            LargeTall to WidgetLayout.Large,
            LargeWideMedium to WidgetLayout.Large,
            LargeWide to WidgetLayout.Large,
            LargeWideTall to WidgetLayout.Large,
        )

    val all: Set<DpSize> = layouts.keys
}

/** The declared size Glance renders [available] room for: the largest that fits, else the smallest. */
internal fun declaredSizeFor(available: DpSize): DpSize =
    WidgetSizes.all
        .filter { it.width <= available.width && it.height <= available.height }
        .maxByOrNull { it.width.value * it.height.value }
        ?: WidgetSizes.all.minBy { it.width.value * it.height.value }

internal fun layoutFor(size: DpSize): WidgetLayout = WidgetSizes.layouts.getValue(declaredSizeFor(size))

/** The step of the declared size Glance renders [size] room for. */
internal fun stepFor(size: DpSize): WidgetStep {
    val height = declaredSizeFor(size).height
    return when {
        height >= WidgetSizes.SquareTall.height -> WidgetStep.Tall
        height >= WidgetSizes.Square.height -> WidgetStep.Regular
        height >= WidgetSizes.SquareMedium.height -> WidgetStep.Medium
        else -> WidgetStep.Compact
    }
}

/** The sizes of a step; [small] is the title of last week and the secondary lines. */
internal class WidgetMetrics(
    val count: TextUnit,
    val title: TextUnit,
    val footer: TextUnit,
    val small: TextUnit,
    val dayText: TextUnit,
    val dayLabel: TextUnit,
    val segmentThickness: Dp,
    val verticalPadding: Dp,
)

internal fun metricsFor(step: WidgetStep): WidgetMetrics =
    when (step) {
        WidgetStep.Compact -> WidgetMetrics(34.sp, 12.sp, 13.sp, 11.sp, 10.sp, 9.sp, 6.dp, 6.dp)
        WidgetStep.Medium -> WidgetMetrics(44.sp, 13.sp, 14.sp, 13.sp, 11.sp, 10.sp, 8.dp, 8.dp)
        WidgetStep.Regular -> WidgetMetrics(56.sp, 14.sp, 15.sp, 13.sp, 12.sp, 10.sp, 8.dp, 16.dp)
        WidgetStep.Tall -> WidgetMetrics(68.sp, 15.sp, 16.sp, 14.sp, 14.sp, 10.sp, 10.dp, 16.dp)
    }
