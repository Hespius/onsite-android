package io.github.hespius.onsite.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.SemanticsModifierNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize

private const val BACKWARDS_COMPAT = "BackwardsCompatNode"

/** A text as it is laid out on screen: [bounds] in root pixels, not clipped by any ancestor. */
class DrawnText(
    val text: String,
    val layout: TextLayoutResult,
    val bounds: Rect,
)

/**
 * Every placed text of the whole composition that holds this node, including texts that screen readers cannot see: a label with
 * `clearAndSetSemantics {}` has no semantics node, so the test rule cannot ask it for its layout. This walks the layout tree
 * instead and asks each text modifier for its layout. The walk uses internal Compose getters by reflection; DrawnTextsTest
 * fails if a Compose update renames them.
 */
fun SemanticsNodeInteraction.drawnTextsOfTheScreen(): List<DrawnText> {
    var root: LayoutInfo = fetchSemanticsNode().layoutInfo
    while (true) root = root.parentInfo ?: break
    return drawnTexts(root)
}

private fun drawnTexts(info: LayoutInfo): List<DrawnText> {
    if (!info.isPlaced) return emptyList()
    val own =
        generateSequence(info.internal("getNodes")?.internal("getHead") as Modifier.Node?) { it.internal("getChild") as Modifier.Node? }
            .filterIsInstance<SemanticsModifierNode>()
            // The adapter of old-style modifiers claims to be every kind of node and throws for the ones it does not wrap.
            .filterNot { it.javaClass.simpleName == BACKWARDS_COMPAT }
            .mapNotNull { node ->
                val config = SemanticsConfiguration()
                with(node) { config.applySemantics() }
                val layouts = mutableListOf<TextLayoutResult>()
                config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                layouts.firstOrNull()
            }.map { layout ->
                val position: Offset = info.coordinates.positionInRoot()
                DrawnText(layout.layoutInput.text.text, layout, Rect(position, info.coordinates.size.toSize()))
            }.toList()

    @Suppress("UNCHECKED_CAST")
    val children = info.internalList("getChildren") as List<LayoutInfo>
    return own + children.flatMap { drawnTexts(it) }
}

/** Calls the Kotlin-internal getter [name], whose JVM name carries a module suffix after a `$`. */
private fun Any.internal(name: String): Any? {
    val method =
        generateSequence<Class<*>>(javaClass) { it.superclass }
            .flatMap { it.declaredMethods.asSequence() }
            .first { it.parameterCount == 0 && (it.name == name || it.name.startsWith("$name$")) }
    method.isAccessible = true
    return method.invoke(this)
}

private fun Any.internalList(name: String): List<*> = internal(name) as List<*>
