package io.github.hespius.onsite.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.ui.component.OnsiteCard
import io.github.hespius.onsite.ui.component.OnsitePreview
import io.github.hespius.onsite.ui.component.OnsitePreviews
import io.github.hespius.onsite.ui.component.SubScreenScaffold
import io.github.hespius.onsite.ui.formatMedium
import io.github.hespius.onsite.ui.theme.OnsiteRadius
import io.github.hespius.onsite.ui.theme.OnsiteSizes
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import java.time.LocalDate

/** Hilt-backed entry point of the Goals sub-screen. */
@Composable
fun GoalsRoute(
    onBack: () -> Unit,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val callbacks =
        GoalsCallbacks(
            onAdd = viewModel::startAdding,
            onCadence = viewModel::selectCadence,
            onIncrement = viewModel::increment,
            onDecrement = viewModel::decrement,
            onStartChange = viewModel::setStart,
            onConfirmAdd = viewModel::confirmAdd,
            onDismissAdd = viewModel::dismissAdding,
            onRequestRemove = viewModel::requestRemove,
            onConfirmRemove = viewModel::confirmRemove,
            onCancelRemove = viewModel::cancelRemove,
        )
    GoalsScreen(state, callbacks, onBack)
}

/**
 * Transitional entry point for the old shell, which shows Goals as a tab without a back action.
 * T20 replaces the call in OnsiteApp with [GoalsRoute] and removes this function.
 */
@Composable
fun GoalsScreen() = GoalsRoute(onBack = {})

@Composable
fun GoalsScreen(
    state: GoalsUiState,
    callbacks: GoalsCallbacks,
    onBack: () -> Unit,
) {
    SubScreenScaffold(title = stringResource(R.string.goals_title), onBack = onBack, scrollable = false) {
        Text(
            stringResource(R.string.goals_explanation),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.rules.isEmpty()) {
            Text(
                stringResource(R.string.goals_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm),
                contentPadding = PaddingValues(bottom = OnsiteSpacing.sm),
            ) {
                items(state.rules, key = { it.id }) { rule ->
                    GoalRuleRow(rule, inForce = rule.id == state.inForceId, onDelete = { callbacks.onRequestRemove(rule.id) })
                }
            }
        }
        Button(
            onClick = callbacks.onAdd,
            modifier = Modifier.fillMaxWidth().heightIn(min = OnsiteSizes.touchTarget).padding(bottom = OnsiteSpacing.lg),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.goals_add), modifier = Modifier.padding(start = OnsiteSpacing.sm))
        }
    }
    state.draft?.let { AddGoalSheet(it, callbacks) }
    state.pendingRemoval?.let { ConfirmRemoveDialog(it, callbacks) }
}

@Composable
private fun GoalRuleRow(
    rule: GoalRule,
    inForce: Boolean,
    onDelete: () -> Unit,
) {
    OnsiteCard(modifier = Modifier.fillMaxWidth().testTag("goal_rule_${rule.id}"), padding = OnsiteSpacing.md) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(OnsiteSpacing.sm)) {
            Column(Modifier.weight(1f).padding(start = OnsiteSpacing.xs), verticalArrangement = Arrangement.spacedBy(OnsiteSpacing.xs)) {
                if (inForce) InForceChip()
                Text(rule.label(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    stringResource(R.string.goals_since, rule.effectiveFrom.formatMedium()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.heightIn(min = OnsiteSizes.touchTarget)) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.goals_delete),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun InForceChip() {
    Surface(
        shape = RoundedCornerShape(OnsiteRadius.chip),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.testTag("goal_in_force"),
    ) {
        Text(
            stringResource(R.string.goals_in_force),
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.padding(horizontal = OnsiteSpacing.sm, vertical = OnsiteSpacing.xs),
        )
    }
}

@Composable
private fun ConfirmRemoveDialog(
    rule: GoalRule,
    callbacks: GoalsCallbacks,
) {
    AlertDialog(
        onDismissRequest = callbacks.onCancelRemove,
        modifier = Modifier.testTag("confirm_remove_dialog"),
        title = { Text(stringResource(R.string.goals_remove_title)) },
        text = { Text(stringResource(R.string.goals_remove_message, rule.label(), rule.effectiveFrom.formatMedium())) },
        confirmButton = {
            TextButton(onClick = callbacks.onConfirmRemove, modifier = Modifier.testTag("confirm_remove")) {
                Text(stringResource(R.string.goals_remove_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = callbacks.onCancelRemove, modifier = Modifier.testTag("cancel_remove")) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
internal fun GoalRule.label(): String =
    when (cadence) {
        Cadence.MONTHLY -> stringResource(R.string.goals_per_month, target)
        Cadence.WEEKLY -> stringResource(R.string.goals_per_week, target)
    }

private val previewRules =
    listOf(
        GoalRule(2, LocalDate.of(2026, 6, 1), 3, Cadence.WEEKLY),
        GoalRule(1, LocalDate.of(2026, 1, 1), 8, Cadence.MONTHLY),
    )

@OnsitePreviews
@Composable
private fun GoalsScreenPreview() {
    OnsitePreview { GoalsScreen(GoalsUiState(previewRules, inForceId = 2), GoalsCallbacks(), onBack = {}) }
}

@OnsitePreviews
@Composable
private fun GoalsScreenEmptyPreview() {
    OnsitePreview { GoalsScreen(GoalsUiState(), GoalsCallbacks(), onBack = {}) }
}

@OnsitePreviews
@Composable
private fun GoalRuleRowPreview() {
    OnsitePreview { GoalRuleRow(previewRules.first(), inForce = true, onDelete = {}) }
}

@OnsitePreviews
@Composable
private fun InForceChipPreview() {
    OnsitePreview { InForceChip() }
}

@OnsitePreviews
@Composable
private fun ConfirmRemoveDialogPreview() {
    OnsitePreview { ConfirmRemoveDialog(previewRules.first(), GoalsCallbacks()) }
}
