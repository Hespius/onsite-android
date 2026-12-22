package io.github.hespius.onsite.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.hespius.onsite.domain.model.Plan
import javax.inject.Inject

/** Test builds only: binds [PlanSwitchScreen] to the [SwitchablePlanSource] singleton. */
@AndroidEntryPoint
class PlanSwitchActivity : ComponentActivity() {
    @Inject lateinit var source: SwitchablePlanSource

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val plan by source.observe().collectAsStateWithLifecycle(Plan.PRO)
            PlanSwitchScreen(current = plan, onSelect = source::select)
        }
    }
}
