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
import io.github.hespius.onsite.domain.port.input.ManagePreferences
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
)

/** Navigation actions of the Settings screen. Every action defaults to a no-op so tests and previews stay short. */
data class SettingsCallbacks(
    val onOpenOffice: () -> Unit = {},
    val onOpenGoals: () -> Unit = {},
    val onOpenNotifications: () -> Unit = {},
    val onOpenAppearance: () -> Unit = {},
    val onOpenPrivacy: () -> Unit = {},
    val onOpenDetection: () -> Unit = {},
)

/**
 * Settings only reads. It never registers the geofence: the domain CheckDetection service does that
 * when detection becomes possible, so doing it here as well would register twice.
 */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        configureOffice: ConfigureOffice,
        manageGoalRules: ManageGoalRules,
        managePreferences: ManagePreferences,
        private val checkDetection: CheckDetection,
        private val clock: Clock,
    ) : ViewModel() {
        val state: StateFlow<SettingsUiState> =
            combine(
                configureOffice.observe(),
                manageGoalRules.observe(),
                managePreferences.observe(),
                checkDetection.observe().map<DetectionHealth, DetectionHealth?> { it }.onStart { emit(null) },
            ) { office, rules, preferences, health ->
                SettingsUiState(
                    office = office,
                    goal = GoalSchedule(rules).ruleFor(LocalDate.now(clock)),
                    preferences = preferences,
                    health = health,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SettingsUiState())

        /** Re-reads the device permissions and settings. Call when the screen resumes. */
        fun check() {
            viewModelScope.launch { checkDetection.check() }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
