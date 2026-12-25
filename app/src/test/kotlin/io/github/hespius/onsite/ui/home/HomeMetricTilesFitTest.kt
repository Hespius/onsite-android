package io.github.hespius.onsite.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.ui.cutProblem
import io.github.hespius.onsite.ui.textLayout
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import io.github.hespius.onsite.ui.wordSplitProblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth

private const val REMAINING = "home_tile_remaining"
private const val WORKDAYS = "home_tile_workdays"

/** One state of Home that shows the two tiles, with what each tile must say, value then label. */
private class TileState(
    val name: String,
    val current: PeriodProgress,
    val workdaysLeft: Int,
    val remaining: Pair<List<String>, List<String>>,
    val workdays: Pair<List<String>, List<String>>,
)

private val december = Period.Month(YearMonth.of(2026, 12))
private val week = Period.Week(LocalDate.of(2026, 12, 14))

private fun visitsToGo(count: Int) =
    listOf("$count", if (count == 1) "visit to go" else "visits to go") to
        listOf("$count", if (count == 1) "ida faltando" else "idas faltando")

private fun workdaysLeft(count: Int) =
    listOf("$count", if (count == 1) "workday left" else "workdays left") to
        listOf("$count", if (count == 1) "dia útil restante" else "dias úteis restantes")

private fun state(
    name: String,
    period: Period,
    attended: Int,
    target: Int,
    workdays: Int,
) = TileState(
    name,
    PeriodProgress(period, attended, target, target, 0),
    workdays,
    visitsToGo(maxOf(target - attended, 0)),
    workdaysLeft(workdays),
)

/** Without a goal Home has no tiles (HomeScreenTest). */
private val states =
    listOf(
        state("monthly", december, attended = 5, target = 8, workdays = 11),
        state("monthly, one of each", december, attended = 7, target = 8, workdays = 1),
        state("monthly, goal met", december, attended = 8, target = 8, workdays = 5),
        state("monthly, last day", december, attended = 5, target = 8, workdays = 0),
        state("monthly, largest numbers", december, attended = 0, target = 99, workdays = 23),
        state("weekly", week, attended = 1, target = 3, workdays = 4),
        state("weekly, one of each", week, attended = 2, target = 3, workdays = 1),
        state("weekly, goal met", week, attended = 3, target = 3, workdays = 2),
    )

/**
 * The two metric tiles of Home at every width and font scale: no word is split over two lines ("faltand / o"), no text is cut,
 * each tile is still read as one "value, label" node, and at the default font size the tiles stay side by side.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HomeMetricTilesFitTest(
    private val name: String,
    private val qualifiers: String,
    private val fontScale: Float,
) {
    @get:Rule(order = 0)
    val device =
        object : ExternalResource() {
            override fun before() {
                RuntimeEnvironment.setQualifiers(qualifiers)
                RuntimeEnvironment.setFontScale(fontScale)
            }
        }

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    private val portuguese get() = qualifiers.startsWith("pt")

    private var shown by mutableStateOf(states.first())

    private fun show() =
        composeRule.setContent {
            val snapshot =
                ProgressSnapshot(
                    today = LocalDate.of(2026, 12, 16),
                    current = shown.current,
                    attendedThisMonth = shown.current.attendedDays,
                    remainingWorkdays = shown.workdaysLeft,
                )
            OnsiteTheme { HomeContent(HomeUiState(snapshot), HomeCallbacks()) }
        }

    private fun forEachState(check: (TileState) -> List<String>) {
        show()
        val problems =
            states.flatMap { state ->
                shown = state
                composeRule.waitForIdle()
                check(state).map { "${state.name}: $it" }
            }
        assertEquals("$name:\n${problems.joinToString("\n")}", emptyList<String>(), problems)
    }

    private fun inTile(tag: String) = hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))

    private val hasTexts = SemanticsMatcher("has text") { it.config.getOrNull(SemanticsProperties.Text) != null }

    private fun SemanticsNodeInteraction.unclipped(): Rect {
        val node = fetchSemanticsNode()
        return Rect(node.positionInRoot.x, node.positionInRoot.y, node.positionInRoot.x + node.size.width, node.positionInRoot.y + node.size.height)
    }

    private fun tileProblems(tag: String): List<String> {
        composeRule.onNodeWithTag(tag).performScrollTo()
        val screen = composeRule.onRoot().unclipped()
        val tile = composeRule.onNodeWithTag(tag).unclipped()
        val texts = composeRule.onAllNodes(inTile(tag) and hasTexts, useUnmergedTree = true)
        val count = texts.fetchSemanticsNodes().size
        val problems = mutableListOf<String>()
        if (count != 2) problems += "$tag has $count texts, not a value and a label"
        if (tile.left < 0f || tile.right > screen.right) problems += "$tag $tile runs off the screen $screen"
        repeat(count) { index ->
            val node = texts[index]
            val bounds = node.unclipped()
            val layout = node.textLayout()
            if (layout == null) {
                problems += "$tag: a text was not measured"
            } else {
                val text = layout.layoutInput.text.text
                cutProblem(text, layout)?.let { problems += it }
                wordSplitProblem(layout)?.let { problems += it }
                val inside =
                    bounds.left >= tile.left && bounds.right <= tile.right && bounds.top >= tile.top && bounds.bottom <= tile.bottom
                if (!inside) problems += "'$text' $bounds is outside $tag $tile"
            }
        }
        return problems
    }

    @Test
    fun noWordIsSplitAndNoTextIsCut() {
        forEachState { tileProblems(REMAINING) + tileProblems(WORKDAYS) }
    }

    @Test
    fun eachTileIsReadAsOneValueAndLabel() {
        forEachState { state ->
            listOf(REMAINING to state.remaining, WORKDAYS to state.workdays).mapNotNull { (tag, texts) ->
                val expected = if (portuguese) texts.second else texts.first
                val spoken =
                    composeRule
                        .onAllNodes(inTile(tag) and hasTexts)
                        .fetchSemanticsNodes()
                        .map { node -> node.config[SemanticsProperties.Text].map { it.text } }
                val description =
                    composeRule
                        .onAllNodes(inTile(tag))
                        .fetchSemanticsNodes()
                        .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription) }
                when {
                    spoken != listOf(expected) -> "$tag reads $spoken, not ${listOf(expected)}"
                    description.isNotEmpty() -> "$tag is described as $description over its texts"
                    else -> null
                }
            }
        }
    }

    @Test
    fun atTheDefaultFontSizeTheTilesStaySideBySide() {
        if (fontScale != 1f) return
        forEachState {
            composeRule.onNodeWithTag(WORKDAYS).performScrollTo()
            val remaining = composeRule.onNodeWithTag(REMAINING).unclipped()
            val workdays = composeRule.onNodeWithTag(WORKDAYS).unclipped()
            assertTrue(remaining.width > 0f && workdays.width > 0f)
            val sideBySide = remaining.top == workdays.top && remaining.right <= workdays.left
            if (sideBySide) emptyList() else listOf("remaining $remaining and workdays $workdays are not side by side")
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun variants(): List<Array<Any>> =
            listOf("en-rUS" to "en", "pt-rBR" to "pt").flatMap { (language, short) ->
                listOf(
                    "320" to "w320dp-h640dp-xhdpi",
                    "360" to "w360dp-h780dp-xxhdpi",
                    "411" to "w411dp-h891dp-420dpi",
                ).flatMap { (width, screen) ->
                    listOf(1f, 1.5f, 2f).map { scale ->
                        arrayOf<Any>("$short ${width}dp font $scale", "$language-$screen", scale)
                    }
                }
            }
    }
}
