package io.github.hespius.onsite.adapter.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

internal enum class WidgetLayout { Ring, Wide, Strip, Square, Large }

/**
 * The sizes the widget declares to Glance Responsive, taken from what launchers really give each cell span
 * (about 57x102 dp for a portrait 1x1, 130x220 for a 2x2, 276x220 for a 4x2; landscape cells are shorter and wider).
 * Glance renders for the largest declared size that fits the room it has, or else the smallest one, so each
 * entry is also the minimum box its layout has to fit in. The compact entries serve short cells such as a
 * landscape 2x2.
 */
internal object WidgetSizes {
    val Ring = DpSize(57.dp, 51.dp)
    val Wide = DpSize(130.dp, 51.dp)
    val Strip = DpSize(276.dp, 51.dp)
    val SquareCompact = DpSize(130.dp, 117.dp)
    val Square = DpSize(130.dp, 220.dp)
    val LargeCompact = DpSize(276.dp, 117.dp)
    val Large = DpSize(276.dp, 220.dp)

    val layouts: Map<DpSize, WidgetLayout> =
        mapOf(
            Ring to WidgetLayout.Ring,
            Wide to WidgetLayout.Wide,
            Strip to WidgetLayout.Strip,
            SquareCompact to WidgetLayout.Square,
            Square to WidgetLayout.Square,
            LargeCompact to WidgetLayout.Large,
            Large to WidgetLayout.Large,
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

/** True for the short variants of the square and large layouts (a landscape 2x2 or 4x2). */
internal fun isCompact(size: DpSize): Boolean = declaredSizeFor(size).height < WidgetSizes.Square.height
