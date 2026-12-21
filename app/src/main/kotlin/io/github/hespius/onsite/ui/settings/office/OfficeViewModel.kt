package io.github.hespius.onsite.ui.settings.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Where the user asks the app to put the office. */
data class Coordinates(
    val latitude: Double,
    val longitude: Double,
)

/** One-off position fix. A null result means no fix could be obtained (no permission, location off, timeout). */
interface CurrentLocation {
    suspend fun current(): Coordinates?
}

enum class LocatingStatus { IDLE, LOCATING, FAILED }

/**
 * State of the office form. [radius] is the draft shown on the slider; it follows the saved
 * [office] whenever the office changes.
 */
data class OfficeUiState(
    val office: OfficeLocation? = null,
    val radius: Int = OfficeLocation.DEFAULT_RADIUS,
    val locating: LocatingStatus = LocatingStatus.IDLE,
    val confirmingRemoval: Boolean = false,
)

/** Actions of the office form. Every action defaults to a no-op so tests and previews stay short. */
data class OfficeCallbacks(
    val onUseCurrentLocation: () -> Unit = {},
    val onRadiusChange: (Int) -> Unit = {},
    val onSaveRadius: () -> Unit = {},
    val onRequestRemove: () -> Unit = {},
    val onConfirmRemove: () -> Unit = {},
    val onCancelRemove: () -> Unit = {},
)

@HiltViewModel
class OfficeViewModel
    @Inject
    constructor(
        private val configureOffice: ConfigureOffice,
        private val currentLocation: CurrentLocation,
    ) : ViewModel() {
        private val draftRadius = MutableStateFlow<Int?>(null)
        private val locating = MutableStateFlow(LocatingStatus.IDLE)
        private val confirmingRemoval = MutableStateFlow(false)

        val state: StateFlow<OfficeUiState> =
            combine(configureOffice.observe(), draftRadius, locating, confirmingRemoval) { office, draft, locating, confirming ->
                OfficeUiState(
                    office = office,
                    radius = draft ?: office?.radiusMeters ?: OfficeLocation.DEFAULT_RADIUS,
                    locating = locating,
                    confirmingRemoval = confirming,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), OfficeUiState())

        init {
            // The draft follows the saved office: once the office changes, the slider shows its radius again.
            viewModelScope.launch { configureOffice.observe().distinctUntilChanged().collect { draftRadius.value = null } }
        }

        fun setRadius(radius: Int) {
            draftRadius.value = radius.coerceIn(OfficeLocation.RADIUS_RANGE)
        }

        fun useCurrentLocation() {
            if (locating.value == LocatingStatus.LOCATING) return
            viewModelScope.launch {
                locating.value = LocatingStatus.LOCATING
                val fix = runCatching { currentLocation.current() }.getOrNull()
                if (fix == null) {
                    locating.value = LocatingStatus.FAILED
                    return@launch
                }
                val radius = currentRadius()
                // Saving always succeeds; registering the geofence may wait for "Allow all the time".
                runCatching { configureOffice.set(OfficeLocation(fix.latitude, fix.longitude, radius)) }
                locating.value = LocatingStatus.IDLE
            }
        }

        fun saveRadius() {
            viewModelScope.launch {
                val saved = configureOffice.observe().first() ?: return@launch
                val radius = currentRadius()
                runCatching { configureOffice.set(saved.copy(radiusMeters = radius)) }
            }
        }

        /** Draft first, then the saved radius: [state] is stale while nobody collects it (first-run setup). */
        private suspend fun currentRadius(): Int =
            draftRadius.value ?: configureOffice.observe().first()?.radiusMeters ?: OfficeLocation.DEFAULT_RADIUS

        fun requestRemove() {
            confirmingRemoval.value = true
        }

        fun confirmRemove() {
            if (!confirmingRemoval.value) return
            confirmingRemoval.value = false
            viewModelScope.launch { runCatching { configureOffice.clear() } }
        }

        fun cancelRemove() {
            confirmingRemoval.value = false
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
