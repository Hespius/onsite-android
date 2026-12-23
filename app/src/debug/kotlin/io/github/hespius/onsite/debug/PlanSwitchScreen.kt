package io.github.hespius.onsite.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.Plan
import io.github.hespius.onsite.ui.theme.OnsiteTheme

/** Picks the plan the test build behaves as. */
@Composable
fun PlanSwitchScreen(
    current: Plan,
    onSelect: (Plan) -> Unit,
) {
    OnsiteTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.plan_switch_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.plan_switch_notice), style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.selectableGroup()) {
                    PlanOption(Plan.STANDARD, R.string.plan_switch_standard, "plan_option_standard", current, onSelect)
                    PlanOption(Plan.PRO, R.string.plan_switch_pro, "plan_option_pro", current, onSelect)
                }
            }
        }
    }
}

@Composable
private fun PlanOption(
    plan: Plan,
    label: Int,
    tag: String,
    current: Plan,
    onSelect: (Plan) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(tag)
            .selectable(selected = plan == current, onClick = { onSelect(plan) }, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = plan == current, onClick = null)
        Text(stringResource(label), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
