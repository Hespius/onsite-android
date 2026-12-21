package io.github.hespius.onsite.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.formatMedium
import io.github.hespius.onsite.ui.fromPickerMillis
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.toPickerMillis
import java.time.LocalDate

/** Bottom sheet that composes a new goal: cadence, target (stepper) and start date. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGoalSheet(
    draft: GoalDraft,
    callbacks: GoalsCallbacks,
) {
    ModalBottomSheet(
        onDismissRequest = callbacks.onDismissAdd,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        AddGoalContent(draft, callbacks)
    }
}

@Composable
private fun AddGoalContent(
    draft: GoalDraft,
    callbacks: GoalsCallbacks,
) {
    var pickingDate by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().padding(horizontal = OnsiteSpacing.screen).padding(bottom = OnsiteSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.lg),
    ) {
        Text(
            stringResource(R.string.goals_add),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        CadenceSelector(draft.cadence, callbacks.onCadence)
        TargetStepper(draft, callbacks)
        OutlinedButton(
            onClick = { pickingDate = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget),
        ) { Text(stringResource(R.string.goals_start, draft.effectiveFrom.formatMedium())) }
        Row(horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = callbacks.onDismissAdd,
                modifier = Modifier.weight(1f).heightIn(min = OnsiteSizes.touchTarget),
            ) { Text(stringResource(R.string.cancel)) }
            Button(
                onClick = callbacks.onConfirmAdd,
                modifier = Modifier.weight(1f).heightIn(min = OnsiteSizes.touchTarget),
            ) { Text(stringResource(R.string.save)) }
        }
    }
    if (pickingDate) {
        StartDatePicker(draft.effectiveFrom, onPicked = callbacks.onStartChange, onDismiss = { pickingDate = false })
    }
}

@Composable
private fun CadenceSelector(
    selected: Cadence,
    onSelect: (Cadence) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        Cadence.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = selected == option,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, Cadence.entries.size),
                modifier = Modifier.heightIn(min = OnsiteSizes.touchTarget),
            ) {
                Text(stringResource(if (option == Cadence.MONTHLY) R.string.goals_cadence_monthly else R.string.goals_cadence_weekly))
            }
        }
    }
}

@Composable
private fun TargetStepper(
    draft: GoalDraft,
    callbacks: GoalsCallbacks,
) {
    val valueDescription = pluralStringResource(R.plurals.goals_target_value, draft.target, draft.target)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
        Text(
            stringResource(R.string.goals_target),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(onClick = callbacks.onDecrement, enabled = draft.target > 1) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(R.string.goals_decrease))
        }
        Text(
            draft.target.toString(),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier =
                Modifier.widthIn(min = OnsiteSizes.touchTarget).semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = valueDescription
                },
        )
        FilledTonalIconButton(onClick = callbacks.onIncrement, enabled = draft.target < draft.maxTarget) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.goals_increase))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDatePicker(
    current: LocalDate,
    onPicked: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = current.toPickerMillis())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                pickerState.selectedDateMillis?.let { onPicked(it.fromPickerMillis()) }
                onDismiss()
            }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) { DatePicker(state = pickerState) }
}

private val previewDraft = GoalDraft(Cadence.MONTHLY, 8, LocalDate.of(2026, 12, 1), GoalRule.MAX_PER_MONTH)

@OnsitePreviews
@Composable
private fun AddGoalContentPreview() {
    OnsitePreview { AddGoalContent(previewDraft, GoalsCallbacks()) }
}

@OnsitePreviews
@Composable
private fun TargetStepperPreview() {
    OnsitePreview { TargetStepper(previewDraft, GoalsCallbacks()) }
}

@OnsitePreviews
@Composable
private fun CadenceSelectorPreview() {
    OnsitePreview { CadenceSelector(Cadence.WEEKLY, onSelect = {}) }
}
