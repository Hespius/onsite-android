package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

private val SummaryMaxWidth = 160.dp
private const val STACKED_FONT_SCALE = 1.3f

/** Tappable row with a title, an optional summary and a trailing chevron (Settings lists). */
@Composable
fun ListRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    // At large font scales the summary goes under the title, so it is never cut.
    val stacked = LocalDensity.current.fontScale > STACKED_FONT_SCALE
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = OnsiteSizes.touchTarget)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = OnsiteSpacing.lg, vertical = OnsiteSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (summary != null && stacked) SummaryText(summary)
        }
        if (summary != null && !stacked) SummaryText(summary, Modifier.widthIn(max = SummaryMaxWidth))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun SummaryText(
    summary: String,
    modifier: Modifier = Modifier,
) = Text(
    summary,
    modifier = modifier,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis,
)

@OnsitePreviews
@Composable
private fun ListRowPreview() {
    OnsitePreview {
        Column {
            ListRow("Office", onClick = {}, summary = "150 m")
            ListRow("Privacy", onClick = {})
        }
    }
}
