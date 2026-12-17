package io.github.hespius.onsite.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.policy.GoalSchedule
import io.github.hespius.onsite.domain.port.input.ManageGoalRules
import io.github.hespius.onsite.ui.formatMedium
import io.github.hespius.onsite.ui.fromPickerMillis
import io.github.hespius.onsite.ui.toPickerMillis
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class GoalsState(
    val rules: List<GoalRule> = emptyList(),
    val inForceId: Long? = null,
)

@HiltViewModel
class GoalsViewModel
    @Inject
    constructor(
        private val manageGoalRules: ManageGoalRules,
    ) : ViewModel() {
        val state: StateFlow<GoalsState> =
            manageGoalRules
                .observe()
                .map { rules -> GoalsState(rules.sortedByDescending { it.effectiveFrom }, GoalSchedule(rules).ruleFor(LocalDate.now())?.id) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsState())

        fun add(
            effectiveFrom: LocalDate,
            target: Int,
            cadence: Cadence,
        ) = viewModelScope.launch { manageGoalRules.add(effectiveFrom, target, cadence) }

        fun remove(id: Long) = viewModelScope.launch { manageGoalRules.remove(id) }
    }

@Composable
fun GoalsScreen(viewModel: GoalsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text(stringResource(R.string.goals_explanation), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (state.rules.isEmpty()) item { Text(stringResource(R.string.goals_empty)) }
            items(state.rules, key = { it.id }) { rule ->
                Card(Modifier.fillMaxWidth()) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        headlineContent = { Text(rule.describe(), style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text(stringResource(R.string.goals_since, rule.effectiveFrom.formatMedium())) },
                        overlineContent = if (rule.id == state.inForceId) ({ Text(stringResource(R.string.goals_in_force)) }) else null,
                        trailingContent = {
                            IconButton(onClick = { viewModel.remove(rule.id) }) {
                                Icon(Icons.Filled.Delete, stringResource(R.string.goals_delete))
                            }
                        },
                    )
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true },
            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
            text = { Text(stringResource(R.string.goals_add)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
    if (adding) {
        AddGoalDialog(onDismiss = { adding = false }, onConfirm = { date, target, cadence -> viewModel.add(date, target, cadence) })
    }
}

@Composable
private fun GoalRule.describe(): String =
    when (cadence) {
        Cadence.MONTHLY -> stringResource(R.string.goals_per_month, target)
        Cadence.WEEKLY -> stringResource(R.string.goals_per_week, target)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddGoalDialog(
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, Int, Cadence) -> Unit,
) {
    var cadence by remember { mutableStateOf(Cadence.MONTHLY) }
    var target by remember { mutableIntStateOf(DEFAULT_MONTHLY_TARGET) }
    var start by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var pickingDate by remember { mutableStateOf(false) }
    val max = if (cadence == Cadence.MONTHLY) GoalRule.MAX_PER_MONTH else GoalRule.MAX_PER_WEEK

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goals_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    Cadence.entries.forEachIndexed { index, option ->
                        SegmentedButton(
                            selected = cadence == option,
                            onClick = {
                                cadence = option
                                target = target.coerceAtMost(if (option == Cadence.MONTHLY) GoalRule.MAX_PER_MONTH else GoalRule.MAX_PER_WEEK)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index, Cadence.entries.size),
                        ) {
                            Text(stringResource(if (option == Cadence.MONTHLY) R.string.goals_cadence_monthly else R.string.goals_cadence_weekly))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.goals_target), Modifier.weight(1f))
                    IconButton(onClick = { if (target > 1) target-- }) { Icon(Icons.Filled.Remove, contentDescription = "-") }
                    Text(target.toString(), style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = { if (target < max) target++ }) { Icon(Icons.Filled.Add, contentDescription = "+") }
                }
                AssistChip(onClick = { pickingDate = true }, label = { Text(stringResource(R.string.goals_start, start.formatMedium())) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onConfirm(start, target, cadence)
                onDismiss()
            }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

    if (pickingDate) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = start.toPickerMillis())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { start = it.fromPickerMillis() }
                    pickingDate = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(state = pickerState) }
    }
}

private const val DEFAULT_MONTHLY_TARGET = 8
