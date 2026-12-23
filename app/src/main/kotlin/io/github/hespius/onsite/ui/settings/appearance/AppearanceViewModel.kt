package io.github.hespius.onsite.ui.settings.appearance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ProFeature
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import io.github.hespius.onsite.domain.port.input.ObservePlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private val DefaultSeed = (Appearance.DEFAULT.colorSource as ColorSource.Seed).argb

/**
 * What the Appearance screen shows. [appearance] is the draft (not saved yet). [hex] is the text of the hex field:
 * the "#RRGGBB" of the seed, or whatever the user typed. While [hexInvalid], the draft keeps the last valid colour.
 */
data class AppearanceUiState(
    val appearance: Appearance = Appearance.DEFAULT,
    val hex: String = HexColorParser.format(DefaultSeed),
    val hexInvalid: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val companyColorLocked: Boolean = false,
) {
    val canSave: Boolean get() = !hexInvalid
}

/** Actions of the Appearance screen. Every action defaults to a no-op so tests and previews stay short. */
data class AppearanceCallbacks(
    val onThemeMode: (ThemeMode) -> Unit = {},
    val onWallpaper: () -> Unit = {},
    val onPreset: (Int) -> Unit = {},
    val onHexChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onOpenPro: () -> Unit = {},
)

@HiltViewModel
class AppearanceViewModel
    @Inject
    constructor(
        private val manageAppearance: ManageAppearance,
        observePlan: ObservePlan,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(AppearanceUiState())
        val state: StateFlow<AppearanceUiState> = mutableState.asStateFlow()

        private val mutableSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Emits once after each successful write, never on failure. The screen leaves when it fires. */
        val saved: SharedFlow<Unit> = mutableSaved.asSharedFlow()

        /** What the user changed in this draft. A null field follows the effective appearance. */
        private var chosenTheme: ThemeMode? = null
        private var chosenColor: ColorSource? = null
        private var chosenHex: String? = null

        // The two flows may report in either order, so each keeps its latest value and every change redraws the draft.
        private var effective: Appearance = Appearance.DEFAULT
        private var locked = false

        init {
            viewModelScope.launch {
                manageAppearance.observe().collect {
                    effective = it
                    refresh()
                }
            }
            viewModelScope.launch {
                // A plan that is unknown or fails to load leaves the color unlocked: the domain still refuses what the plan lacks.
                observePlan
                    .current()
                    .map { !it.includes(ProFeature.COMPANY_COLOR) }
                    .catch { emit(false) }
                    .collect {
                        locked = it
                        refresh()
                    }
            }
        }

        fun setThemeMode(mode: ThemeMode) {
            chosenTheme = mode
            refresh()
        }

        fun selectWallpaper() {
            if (chosenHex.isInvalidHex()) chosenHex = HexColorParser.format(lastSeed(draft()))
            chosenColor = ColorSource.Wallpaper
            refresh()
        }

        fun selectPreset(argb: Int) {
            chosenColor = ColorSource.Seed(argb)
            chosenHex = HexColorParser.format(argb)
            refresh()
        }

        fun setHex(text: String) {
            val argb = HexColorParser.parse(text)
            // An invalid text keeps the last valid color in the draft.
            chosenColor = if (argb == null) draft().colorSource else ColorSource.Seed(argb)
            chosenHex = text
            refresh()
        }

        /**
         * Saves the draft. The returned job completes when the write ends; it is already complete when the hex is
         * invalid or a save is running. A failed write resets [AppearanceUiState.saving] and sets `saveFailed`.
         */
        fun save(): Job {
            val current = mutableState.value
            if (!current.canSave || current.saving) return Job().apply { complete() }
            mutableState.update { it.copy(saving = true, saveFailed = false) }
            return viewModelScope.launch {
                var failure: Throwable? = null
                try {
                    failure = runCatching { manageAppearance.save(current.appearance) }.exceptionOrNull()
                    if (failure is CancellationException) throw failure
                } finally {
                    mutableState.update { it.copy(saving = false, saveFailed = failure != null) }
                }
                if (failure == null) mutableSaved.tryEmit(Unit)
            }
        }

        private fun draft(): Appearance = Appearance(chosenTheme ?: effective.themeMode, chosenColor ?: effective.colorSource)

        private fun String?.isInvalidHex(): Boolean = this != null && HexColorParser.parse(this) == null

        /** Redraws the state from the user's choices over the effective appearance, without touching the save progress. */
        private fun refresh() {
            // Without the plan, a company color or an invalid hex cannot be saved: the color goes back to the effective one.
            val chosen = chosenColor
            if (locked && (chosen.isCompanyColor() || chosenHex.isInvalidHex())) {
                chosenColor = null
                chosenHex = null
            }
            val draft = draft()
            mutableState.update {
                it.copy(
                    appearance = draft,
                    // Without a typed text the color is the effective one or the wallpaper, so the text shows the effective seed.
                    hex = chosenHex ?: HexColorParser.format(lastSeed(effective)),
                    hexInvalid = chosenHex.isInvalidHex(),
                    companyColorLocked = locked,
                )
            }
        }

        private fun ColorSource?.isCompanyColor(): Boolean = this is ColorSource.Seed && this !in ColorSource.PRESETS

        private fun lastSeed(appearance: Appearance): Int = (appearance.colorSource as? ColorSource.Seed)?.argb ?: DefaultSeed
    }
