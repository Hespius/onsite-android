package io.github.hespius.onsite.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult

/**
 * Null, or why [shown] is not whole. Not hasVisualOverflow: the semantics layout is rebuilt at the full width offered,
 * so that flag is also true for an uncut line that is shorter than its column. Needs native graphics to measure text.
 */
fun cutProblem(
    shown: String,
    layout: TextLayoutResult,
): String? {
    val lines = 0 until layout.lineCount
    return when {
        layout.didOverflowHeight -> "'$shown' is higher than its node or exceeds its max lines"
        lines.any { layout.isLineEllipsized(it) } -> "'$shown' is ellipsized"
        layout.getLineEnd(layout.lineCount - 1, visibleEnd = true) < shown.trimEnd().length -> "'$shown' does not end on its last line"
        lines.any { layout.getLineRight(it) - layout.getLineLeft(it) > layout.size.width + 1f } -> "'$shown' has a line wider than its node"
        else -> null
    }
}

/** The text layout of the node, or null when it has none (the node is not a text, or it was not measured). */
fun SemanticsNodeInteraction.textLayout(): TextLayoutResult? {
    val layouts = mutableListOf<TextLayoutResult>()
    fetchSemanticsNode().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    return layouts.firstOrNull()
}
