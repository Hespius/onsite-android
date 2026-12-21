package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

/** Heading of a group of content inside a screen. */
@Composable
fun SectionHeader(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(vertical = OnsiteSpacing.sm).semantics { heading() },
    )
}

@OnsitePreviews
@Composable
private fun SectionHeaderPreview() {
    OnsitePreview { SectionHeader("Onsite") }
}
