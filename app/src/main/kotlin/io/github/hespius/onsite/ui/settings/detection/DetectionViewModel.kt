package io.github.hespius.onsite.ui.settings.detection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.port.input.CheckDetection
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Detection health for the Detection sub-screen; null until the first reading arrives. */
@HiltViewModel
class DetectionViewModel
    @Inject
    constructor(
        private val checkDetection: CheckDetection,
    ) : ViewModel() {
        val health: StateFlow<DetectionHealth?> =
            checkDetection.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        /** Re-reads the device; the domain re-registers the geofence when detection becomes possible. */
        fun check() {
            viewModelScope.launch { checkDetection.check() }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
