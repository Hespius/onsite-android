package io.github.hespius.onsite.ui.settings.appearance

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing

/** Text field of the company colour: "#RRGGBB" or "RRGGBB". Shows [errorText] and exposes it to screen readers when [isError]. */
@Composable
fun HexColorField(
    value: String,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val errorText = stringResource(R.string.appearance_hex_error)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = OnsiteSizes.touchTarget)
                .testTag("appearance_hex_field")
                .semantics { if (isError) error(errorText) },
        label = { Text(stringResource(R.string.appearance_hex_label)) },
        singleLine = true,
        isError = isError,
        shape = RoundedCornerShape(OnsiteRadius.chip),
        keyboardOptions =
            KeyboardOptions(
                capitalization = KeyboardCapitalization.Characters,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
            ),
    )
    if (isError) {
        Text(
            errorText,
            modifier =
                Modifier
                    .padding(start = OnsiteSpacing.lg, top = OnsiteSpacing.xs)
                    .testTag("appearance_hex_error"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@OnsitePreviews
@Composable
private fun HexColorFieldPreview() {
    OnsitePreview { HexColorField("#E30613", isError = false, onValueChange = {}) }
}

@OnsitePreviews
@Composable
private fun HexColorFieldErrorPreview() {
    OnsitePreview { HexColorField("#E3", isError = true, onValueChange = {}) }
}
