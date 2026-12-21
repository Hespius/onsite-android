package io.github.hespius.onsite.ui.calendar

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import io.github.hespius.onsite.R
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.fromPickerMillis
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.LocalDate

/** Picks a range of days to mark as vacation. Confirming reports the range; the host closes the dialog. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VacationRangeDialog(
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val state = rememberDateRangePickerState()
    val start = state.selectedStartDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("vacation_range_dialog"),
        confirmButton = {
            TextButton(
                enabled = start != null,
                onClick = {
                    if (start != null) {
                        val from = start.fromPickerMillis()
                        onConfirm(from, state.selectedEndDateMillis?.fromPickerMillis() ?: from)
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    stringResource(R.string.vacation_range_title),
                    Modifier.padding(start = OnsiteSpacing.xl, top = OnsiteSpacing.lg),
                )
            },
            modifier = Modifier.weight(1f),
        )
    }
}

@OnsitePreviews
@Composable
private fun VacationRangeDialogPreview() {
    OnsitePreview { VacationRangeDialog(onDismiss = {}, onConfirm = { _, _ -> }) }
}
