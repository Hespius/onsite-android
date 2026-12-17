package io.github.hespius.onsite.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.ObserveProgress
import io.github.hespius.onsite.ui.label
import io.github.hespius.onsite.ui.settings.rememberHealth
import io.github.hespius.onsite.ui.theme.MarkColors
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val HISTORY_SIZE = 6

data class HomeState(
    val snapshot: ProgressSnapshot? = null,
    val history: List<PeriodProgress> = emptyList(),
    val officeSet: Boolean = true,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        observeProgress: ObserveProgress,
        configureOffice: ConfigureOffice,
    ) : ViewModel() {
        val state: StateFlow<HomeState> =
            combine(observeProgress.current(), observeProgress.history(HISTORY_SIZE), configureOffice.observe()) { snapshot, history, office ->
                HomeState(snapshot, history, officeSet = office != null)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())
    }

@Composable
fun HomeScreen(
    onOpenGoals: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val health = rememberHealth()
    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!state.officeSet || !health.canDetect) {
            item { SetupCard(onOpenSettings) }
        }
        state.snapshot?.let { snapshot -> item { ProgressCard(snapshot, onOpenGoals) } }
        item { Text(stringResource(R.string.home_history), style = MaterialTheme.typography.titleMedium) }
        if (state.history.isEmpty()) {
            item { Text(stringResource(R.string.home_history_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(state.history) { HistoryRow(it) }
    }
}

@Composable
private fun SetupCard(onOpenSettings: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, contentDescription = null)
                Text(stringResource(R.string.home_setup_title), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.home_setup_text), Modifier.padding(vertical = 8.dp))
            FilledTonalButton(onClick = onOpenSettings) { Text(stringResource(R.string.home_setup_action)) }
        }
    }
}

@Composable
private fun ProgressCard(
    snapshot: ProgressSnapshot,
    onOpenGoals: () -> Unit,
) {
    val progress = snapshot.current
    val target = progress.target
    val accent = if (progress.isGoalMet) MarkColors.goalMet else MaterialTheme.colorScheme.primary
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            val title = if (progress.cadence == Cadence.WEEKLY) stringResource(R.string.home_this_week) else progress.period.label()
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = if (target != null) "${progress.attendedDays} / $target" else progress.attendedDays.toString(),
                style = MaterialTheme.typography.displayLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
            )
            if (target == null) {
                Text(stringResource(R.string.home_no_goal))
                Spacer(Modifier.height(8.dp))
                FilledTonalButton(onClick = onOpenGoals) { Text(stringResource(R.string.home_set_goal)) }
                return@Column
            }
            LinearProgressIndicator(
                progress = { if (target == 0) 1f else (progress.attendedDays.toFloat() / target).coerceAtMost(1f) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).height(8.dp),
                color = accent,
            )
            Text(
                text = if (progress.isGoalMet) stringResource(R.string.home_goal_met) else stringResource(R.string.home_remaining, progress.remaining ?: 0),
                style = MaterialTheme.typography.titleMedium,
            )
            if (progress.baseTarget != null && progress.baseTarget != target) {
                Text(
                    stringResource(R.string.home_vacation_adjusted, progress.baseTarget!!, progress.vacationWorkdays),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (progress.cadence == Cadence.WEEKLY) {
                Text(stringResource(R.string.home_month_total, snapshot.attendedThisMonth), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HistoryRow(progress: PeriodProgress) {
    ListItem(
        headlineContent = { Text(progress.period.label()) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(progress.target?.let { "${progress.attendedDays} / $it" } ?: progress.attendedDays.toString())
                if (progress.isGoalMet) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MarkColors.goalMet, modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
    )
}
