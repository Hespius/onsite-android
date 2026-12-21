package io.github.hespius.onsite.ui.component

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Target API: `@Composable fun SegmentBar(filled: Int, total: Int, modifier: Modifier = Modifier)`.
 * Contract: root has testTag "segment_bar" and a contentDescription "5 of 8 visits" (en) / "5 de 8 idas" (pt);
 * each segment has testTag "segment". total = 0 renders no segments.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SegmentBarTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rendersOneSegmentPerVisitOfTheGoal() {
        composeRule.setContent { SegmentBar(filled = 5, total = 8) }

        composeRule.onAllNodesWithTag("segment", useUnmergedTree = true).assertCountEquals(8)
    }

    @Test
    fun describesProgressAsFilledOfTotal() {
        composeRule.setContent { SegmentBar(filled = 5, total = 8) }

        val description =
            composeRule
                .onNodeWithTag("segment_bar", useUnmergedTree = true)
                .fetchSemanticsNode()
                .config
                .getOrNull(SemanticsProperties.ContentDescription)
                ?.joinToString()
        assertTrue("was $description", description != null && Regex("5 (of|de) 8 (visits|idas)").containsMatchIn(description))
    }

    @Test
    fun rendersNothingWhenThereIsNoGoal() {
        composeRule.setContent { SegmentBar(filled = 0, total = 0) }

        composeRule.onAllNodesWithTag("segment", useUnmergedTree = true).assertCountEquals(0)
    }
}
