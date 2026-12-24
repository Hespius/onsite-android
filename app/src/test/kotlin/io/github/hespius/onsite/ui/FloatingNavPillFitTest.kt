package io.github.hespius.onsite.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.rememberNavController
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sqrt

private const val ROWS = 40
private const val SCROLL_TO_END = 100_000f
private const val PIXEL_SLACK = 1f

/**
 * The labels of the floating pill are never cut: 320 and 411 dp wide, font scale 1.0, 1.5 and 2.0 (the system setting), Portuguese
 * and English, each tab selected, with and without the Settings badge. A solution may leave a label out, but the accessible name
 * of every item stays, and its target stays at least 48 dp. The last row of a tab still scrolls clear of the pill.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FloatingNavPillFitTest(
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

    private val tags = listOf("nav_home", "nav_calendar", "nav_settings")
    private var badge by mutableStateOf(false)

    private fun string(id: Int) = RuntimeEnvironment.getApplication().getString(id)

    @Composable
    private fun Rows(modifier: Modifier) {
        Column(Modifier.fillMaxSize().testTag("scroll").verticalScroll(rememberScrollState()).then(modifier)) {
            repeat(ROWS) { Box(Modifier.width(40.dp).height(40.dp).testTag("row_$it")) }
        }
    }

    private fun begin() {
        composeRule.setContent {
            OnsiteTheme {
                OnsiteNavHost(
                    rememberNavController(),
                    showSetup = false,
                    detectionAtRisk = badge,
                    screens =
                        blankScreens(
                            home = { Rows(Modifier.padding(bottom = LocalNavPillClearance.current)) },
                            calendar = { Rows(it) },
                            settings = { Rows(Modifier.padding(bottom = LocalNavPillClearance.current)) },
                        ),
                )
            }
        }
    }

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun inEveryState(check: (selected: Int, where: String) -> Unit) {
        begin()
        for (withBadge in listOf(false, true)) {
            composeRule.runOnIdle { badge = withBadge }
            tags.forEachIndexed { index, tag ->
                composeRule.onNodeWithTag(tag).performClick()
                composeRule.waitForIdle()
                check(index, "[$name, $tag selected, badge $withBadge]")
            }
        }
    }

    @Test
    fun noLabelOfThePillIsCut() {
        val problems = mutableListOf<String>()
        inEveryState { _, where ->
            val items = tags.map { bounds(it) }
            val drawn = composeRule.onNodeWithTag(tags.first()).drawnTextsOfTheScreen()
            drawn.forEach { text ->
                cutProblem(text.text, text.layout)?.let { problems += "$where $it" }
                wordSplitProblem(text.layout)?.let { problems += "$where $it" }
                val inside =
                    items.any { item ->
                        text.bounds.left >= item.left - PIXEL_SLACK &&
                            text.bounds.right <= item.right + PIXEL_SLACK &&
                            text.bounds.top >= item.top - PIXEL_SLACK &&
                            text.bounds.bottom <= item.bottom + PIXEL_SLACK
                    }
                if (!inside) problems += "$where '${text.text}' ${text.bounds} is not inside its item: $items"
                if (!isInsideTheRoundedEnds(text, items)) problems += "$where '${text.text}' is cut by a rounded end of the pill"
            }
        }
        assertTrue(problems.joinToString("\n", "cut labels:\n"), problems.isEmpty())
    }

    /**
     * Both ends of every baseline of [text] lie inside the pill's shape: a rectangle around its [items] whose corners are rounded by
     * half the pill's normal height. A label can be whole in its own box and still lose its first or last letter to that curve.
     */
    private fun isInsideTheRoundedEnds(
        text: DrawnText,
        items: List<Rect>,
    ): Boolean {
        val left = items.minOf { it.left }
        val right = items.maxOf { it.right }
        val top = items.minOf { it.top }
        val bottom = items.maxOf { it.bottom }
        val radius = minOf(with(composeRule.density) { (NavPillHeight / 2).toPx() }, (bottom - top) / 2)
        return (0 until text.layout.lineCount).all { line ->
            val y = text.bounds.top + text.layout.getLineBaseline(line)
            val dy = maxOf(0f, y - (bottom - radius), top + radius - y)
            val inset = radius - sqrt(maxOf(0f, radius * radius - dy * dy))
            text.bounds.left + text.layout.getLineLeft(line) >= left + inset - PIXEL_SLACK &&
                text.bounds.left + text.layout.getLineRight(line) <= right - inset + PIXEL_SLACK
        }
    }

    /** Guards the test above against passing because nothing is drawn: at the normal size the selected tab names itself. */
    @Test
    fun atTheNormalSizeTheSelectedTabStillShowsItsLabel() {
        if (fontScale != 1f) return
        val labels = listOf(string(R.string.nav_home), string(R.string.nav_calendar), string(R.string.nav_settings))
        inEveryState { selected, where ->
            val drawn = composeRule.onNodeWithTag(tags.first()).drawnTextsOfTheScreen().map { it.text }
            assertTrue("$where the label of the selected tab is not drawn: $drawn", labels[selected] in drawn)
        }
    }

    @Test
    fun everyItemKeepsItsAccessibleName() {
        inEveryState { _, where ->
            val expected =
                listOf(
                    string(R.string.nav_home),
                    string(R.string.nav_calendar),
                    string(if (badge) R.string.nav_settings_attention else R.string.nav_settings),
                )
            val spoken =
                tags.map { composeRule.onNodeWithTag(it).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription) }
            assertEquals(where, expected.map { listOf(it) }, spoken)
        }
    }

    @Test
    fun everyItemIsATargetOfAtLeast48dpAndNoneOverlaps() {
        inEveryState { _, where ->
            val min = with(composeRule.density) { 48.dp.toPx() } - PIXEL_SLACK
            val items = tags.map { bounds(it) }
            items.forEach {
                assertTrue("$where target $it is under 48 dp", it.width >= min && it.height >= min)
                assertTrue("$where target $it leaves the screen", it.left >= 0 && it.right <= rootWidth())
            }
            items.zipWithNext().forEach { (a, b) -> assertTrue("$where $a overlaps $b", a.right <= b.left + PIXEL_SLACK) }
        }
    }

    private fun rootWidth(): Float {
        val metrics = RuntimeEnvironment.getApplication().resources.displayMetrics
        return metrics.widthPixels.toFloat()
    }

    @Test
    fun theLastRowOfEveryTabScrollsClearOfThePill() {
        inEveryState { _, where ->
            composeRule.onNodeWithTag("scroll").performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, SCROLL_TO_END) }
            composeRule.waitForIdle()
            val last = bounds("row_${ROWS - 1}")
            val pillTop = tags.minOf { bounds(it).top }
            assertTrue("$where the last row ($last) is under the pill (top $pillTop)", last.bottom <= pillTop + PIXEL_SLACK)
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun devices(): List<Array<Any>> =
            listOf("en-rUS", "pt-rBR").flatMap { language ->
                listOf("w320dp-h640dp-xhdpi", "w411dp-h891dp-420dpi").flatMap { screen ->
                    listOf(1f, 1.5f, 2f).map { scale -> arrayOf<Any>("$language $screen font $scale", "$language-$screen", scale) }
                }
            }
    }
}
