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

/**
 * Null, or the word that [layout] breaks in the middle. [cutProblem] does not notice it: a text whose word is split over two
 * lines is still whole. A break is inside a word when the characters on both sides of it are letters or digits.
 */
fun wordSplitProblem(layout: TextLayoutResult): String? {
    val text = layout.layoutInput.text.text
    for (line in 0 until layout.lineCount - 1) {
        val end = layout.getLineEnd(line)
        if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) {
            val start = text.take(end).indexOfLast { !it.isLetterOrDigit() } + 1
            val stop = text.indexOfFirst(end) { !it.isLetterOrDigit() }.let { if (it < 0) text.length else it }
            return "'${text.substring(start, stop)}' is split between line ${line + 1} and ${line + 2} of '$text'"
        }
    }
    return null
}

private inline fun String.indexOfFirst(
    from: Int,
    predicate: (Char) -> Boolean,
): Int {
    for (i in from until length) if (predicate(this[i])) return i
    return -1
}
