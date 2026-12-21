package io.github.hespius.onsite.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.theme.WarningColors

/** Orange banner for a problem the user can fix (detection stopped, setup missing). The action is optional. */
@Composable
fun WarningBanner(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(OnsiteRadius.card),
        color = WarningColors.container,
        border = BorderStroke(1.dp, WarningColors.accent),
    ) {
        Row(
            Modifier.padding(OnsiteSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.md),
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = WarningColors.accent)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = WarningColors.accent)
                Text(message, style = MaterialTheme.typography.bodyMedium, color = WarningColors.onContainer)
                if (actionLabel != null && onAction != null) {
                    TextButton(
                        onClick = onAction,
                        modifier = Modifier.heightIn(min = OnsiteSizes.touchTarget),
                        colors = ButtonDefaults.textButtonColors(contentColor = WarningColors.accent),
                    ) { Text(actionLabel) }
                }
            }
        }
    }
}

@OnsitePreviews
@Composable
private fun WarningBannerPreview() {
    OnsitePreview {
        WarningBanner(
            title = "Detection stopped",
            message = "Location is not allowed all the time.",
            actionLabel = "Fix",
            onAction = {},
        )
    }
}
