package io.github.hespius.onsite.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.policy.GoalSchedule
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.ManageGoalRules
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** What the Settings list summarizes. [health] is null until the first reading arrives. */
data class SettingsUiState(
    val office: OfficeLocation? = null,
    val goal: GoalRule? = null,
    val preferences: NotificationPreferences = NotificationPreferences(),
    val health: DetectionHealth? = null,
    val holidaysEnabled: Boolean = true,
)

/** Actions of the Settings screen: navigation and the holidays switch. Every action defaults to a no-op so tests and previews stay short. */
data class SettingsCallbacks(
    val onOpenOffice: () -> Unit = {},
    val onOpenGoals: () -> Unit = {},
    val onOpenNotifications: () -> Unit = {},
    val onOpenAppearance: () -> Unit = {},
    val onOpenPrivacy: () -> Unit = {},
    val onOpenDetection: () -> Unit = {},
    val onHolidaysChange: (Boolean) -> Unit = {},
)

/**
 * Settings reads everything except one write: the national holidays switch. It never registers the geofence:
 * the domain CheckDetection service does that when detection becomes possible, so doing it here as well
 * would register twice.
 */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        configureOffice: ConfigureOffice,
        manageGoalRules: ManageGoalRules,
        managePreferences: ManagePreferences,
        private val manageHolidays: ManageHolidays,
        private val checkDetection: CheckDetection,
        private val clock: Clock,
    ) : ViewModel() {
        val state: StateFlow<SettingsUiState> =
            combine(
                configureOffice.observe(),
                manageGoalRules.observe(),
                managePreferences.observe(),
                // Starts from the last shown value, so a restarted flow does not flash the default before the stored one arrives.
                manageHolidays.enabled().onStart { emit(state.value.holidaysEnabled) },
                checkDetection.observe().map<DetectionHealth, DetectionHealth?> { it }.onStart { emit(null) },
            ) { office, rules, preferences, holidaysEnabled, health ->
                SettingsUiState(
                    office = office,
                    goal = GoalSchedule(rules).ruleFor(LocalDate.now(clock)),
                    preferences = preferences,
                    health = health,
                    holidaysEnabled = holidaysEnabled,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

        /** Re-reads the device permissions and settings. Call when the screen resumes. */
        fun check() {
            viewModelScope.launch { checkDetection.check() }
        }

        /** Saves the holidays switch. A failed save is swallowed: the state keeps following the stored value. */
        fun setHolidaysEnabled(enabled: Boolean): Job =
            viewModelScope.launch {
                val failure = runCatching { manageHolidays.setEnabled(enabled) }.exceptionOrNull()
                if (failure is CancellationException) throw failure
            }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
