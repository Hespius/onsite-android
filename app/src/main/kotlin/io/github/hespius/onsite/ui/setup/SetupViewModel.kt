package io.github.hespius.onsite.ui.setup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.ui.settings.office.LocatingStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The three steps of the first-run setup, in order. */
enum class SetupStep { OFFICE, EXPLAINER, PERMISSIONS }

/** State of the first-run setup. [health] is null until the first detection reading arrives. */
data class SetupUiState(
    val step: SetupStep = SetupStep.OFFICE,
    val office: OfficeLocation? = null,
    val health: DetectionHealth? = null,
) {
    /** The setup has nothing left to ask: the office is set and visits can be detected. */
    val complete: Boolean get() = office != null && health?.canDetect == true

    /**
     * Nothing left to ask, so the setup can close by itself. On the permissions step it waits until all five items are
     * ok, so the user can still fix notifications, battery and pause-when-unused.
     */
    val autoFinish: Boolean get() = complete && (step != SetupStep.PERMISSIONS || health?.failing?.isEmpty() == true)

    /**
     * A failed position fix while the location permission is missing is a permission problem, with its own way out
     * (app settings). With the permission granted it is a plain "location off" failure.
     */
    fun isLocationPermissionMissing(locating: LocatingStatus): Boolean = locating == LocatingStatus.FAILED && health?.location == false
}

/** Actions of the setup screen. Every action defaults to a no-op so tests and previews stay short. */
data class SetupCallbacks(
    val onNext: () -> Unit = {},
    val onSkip: () -> Unit = {},
    val onOpenPermissions: () -> Unit = {},
    val onOpenAppSettings: () -> Unit = {},
    val onFix: (DetectionItem) -> Unit = {},
    val onDone: () -> Unit = {},
)

/** Walks the first-run steps and exposes the saved office and the detection health. The office form has its own ViewModel. */
@HiltViewModel
class SetupViewModel
    @Inject
    constructor(
        configureOffice: ConfigureOffice,
        private val checkDetection: CheckDetection,
    ) : ViewModel() {
        private val step = MutableStateFlow(SetupStep.OFFICE)

        // observe() has no initial value (it emits after the first check), so start from "unknown".
        private val health = checkDetection.observe().map<DetectionHealth, DetectionHealth?> { it }.onStart { emit(null) }

        val state: StateFlow<SetupUiState> =
            combine(step, configureOffice.observe(), health) { step, office, health -> SetupUiState(step, office, health) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, SetupUiState())

        fun next() {
            step.value = SetupStep.entries[(step.value.ordinal + 1).coerceAtMost(SetupStep.entries.lastIndex)]
        }

        /** Re-reads the device; the domain registers the geofence when detection becomes possible. */
        fun check() {
            viewModelScope.launch { checkDetection.check() }
        }
    }
