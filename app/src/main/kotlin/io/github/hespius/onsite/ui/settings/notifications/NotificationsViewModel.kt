package io.github.hespius.onsite.ui.settings.notifications

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalTime
import javax.inject.Inject

data class NotificationsUiState(
    val preferences: NotificationPreferences = NotificationPreferences(),
)

/** Actions of the Notifications screen. Every action defaults to a no-op so tests and previews stay short. */
data class NotificationsCallbacks(
    val onNotifyPresence: (Boolean) -> Unit = {},
    val onNotifyBehindSchedule: (Boolean) -> Unit = {},
    val onBehindScheduleTime: (LocalTime) -> Unit = {},
)

@HiltViewModel
class NotificationsViewModel
    @Inject
    constructor(
        private val managePreferences: ManagePreferences,
    ) : ViewModel() {
        val state: StateFlow<NotificationsUiState> =
            managePreferences
                .observe()
                .map { NotificationsUiState(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), NotificationsUiState())

        fun setNotifyPresence(value: Boolean) = update { it.copy(notifyPresence = value) }

        fun setNotifyBehindSchedule(value: Boolean) = update { it.copy(notifyBehindSchedule = value) }

        fun setBehindScheduleTime(time: LocalTime) = update { it.copy(behindScheduleTime = time) }

        private fun update(change: (NotificationPreferences) -> NotificationPreferences) {
            viewModelScope.launch { managePreferences.save(change(managePreferences.observe().first())) }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
