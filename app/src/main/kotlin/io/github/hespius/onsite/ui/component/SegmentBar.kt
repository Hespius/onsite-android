package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R

private val SegmentHeight = 10.dp
private val SegmentGap = 4.dp
private val SegmentRadius = 4.dp

/** One segment per visit of the goal; the first [filled] are accent coloured. Renders nothing when [total] is 0. */
@Composable
fun SegmentBar(
    filled: Int,
    total: Int,
    modifier: Modifier = Modifier,
) {
    val done = filled.coerceIn(0, maxOf(total, 0))
    val description = pluralStringResource(R.plurals.segment_bar_description, total, done, total)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("segment_bar")
                .semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(SegmentGap),
    ) {
        repeat(total) { index -> Segment(filled = index < done) }
    }
}

@Composable
private fun RowScope.Segment(filled: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .weight(1f)
            .height(SegmentHeight)
            .clip(RoundedCornerShape(SegmentRadius))
            .background(if (filled) colors.primary else colors.outlineVariant)
            .testTag("segment"),
    )
}

@OnsitePreviews
@Composable
private fun SegmentBarPreview() {
    OnsitePreview { SegmentBar(filled = 5, total = 8) }
}
