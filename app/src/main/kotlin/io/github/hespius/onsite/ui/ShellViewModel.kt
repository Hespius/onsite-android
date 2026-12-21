package io.github.hespius.onsite.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Remembers, for the life of the process only, that the user finished or skipped first-run setup. Nothing is stored. */
@Singleton
class SetupDismissal
    @Inject
    constructor() {
        @Volatile
        var dismissed: Boolean = false
    }

/** What the shell needs: the theme, whether to start on first-run setup, and the detection health for the Settings badge. */
@HiltViewModel
class ShellViewModel
    @Inject
    constructor(
        configureOffice: ConfigureOffice,
        manageAppearance: ManageAppearance,
        private val checkDetection: CheckDetection,
        private val dismissal: SetupDismissal,
    ) : ViewModel() {
        /** The saved appearance, or null until it is read. */
        val appearance: StateFlow<Appearance?> =
            manageAppearance
                .observe()
                .map<Appearance, Appearance?> { it }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)

        /**
         * Whether the app starts on setup: no office yet and setup not dismissed in this process. Decided once, from
         * the first reading, because saving the office during setup must not change the graph under the user.
         */
        val startWithSetup: StateFlow<Boolean?> =
            flow { emit(configureOffice.observe().first() == null && !dismissal.dismissed) }
                .stateIn(viewModelScope, SharingStarted.Eagerly, null)

        /** The last reading of the detection health, or null before the first one. */
        val health: StateFlow<DetectionHealth?> =
            checkDetection
                .observe()
                .map<DetectionHealth, DetectionHealth?> { it }
                .onStart { emit(null) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        fun onSetupFinished() {
            dismissal.dismissed = true
        }

        /** Re-reads the device permissions and settings. Call when the app resumes. */
        fun check() {
            viewModelScope.launch { checkDetection.check() }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
