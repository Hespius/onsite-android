package io.github.hespius.onsite.ui.settings.appearance

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The 8 preset seeds of the design spec (opaque ARGB), in display order. */
val AppearancePresets: List<Int> =
    listOf(0xFFB8F28B, 0xFF7CC7FF, 0xFFFFB86B, 0xFFF5A3D0, 0xFFC4B5FD, 0xFF5EEAD4, 0xFFFDE047, 0xFFFCA5A5).map { it.toInt() }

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
)

@HiltViewModel
class AppearanceViewModel
    @Inject
    constructor(
        private val manageAppearance: ManageAppearance,
    ) : ViewModel() {
        private val mutableState = MutableStateFlow(AppearanceUiState())
        val state: StateFlow<AppearanceUiState> = mutableState.asStateFlow()

        private val mutableSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

        /** Emits once after each successful write, never on failure. The screen leaves when it fires. */
        val saved: SharedFlow<Unit> = mutableSaved.asSharedFlow()

        private var edited = false

        init {
            viewModelScope.launch {
                val stored = manageAppearance.observe().first()
                mutableState.update { if (edited) it else stored.toUiState() }
            }
        }

        fun setThemeMode(mode: ThemeMode) = edit { it.copy(appearance = it.appearance.copy(themeMode = mode)) }

        fun selectWallpaper() =
            edit {
                it.copy(
                    appearance = it.appearance.copy(colorSource = ColorSource.Wallpaper),
                    hex = if (it.hexInvalid) HexColorParser.format(lastSeed(it.appearance)) else it.hex,
                    hexInvalid = false,
                )
            }

        fun selectPreset(argb: Int) =
            edit {
                it.copy(
                    appearance = it.appearance.copy(colorSource = ColorSource.Seed(argb)),
                    hex = HexColorParser.format(argb),
                    hexInvalid = false,
                )
            }

        fun setHex(text: String) =
            edit {
                val argb = HexColorParser.parse(text)
                if (argb == null) {
                    it.copy(hex = text, hexInvalid = true)
                } else {
                    it.copy(appearance = it.appearance.copy(colorSource = ColorSource.Seed(argb)), hex = text, hexInvalid = false)
                }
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

        private fun edit(change: (AppearanceUiState) -> AppearanceUiState) {
            edited = true
            mutableState.update(change)
        }

        private fun lastSeed(appearance: Appearance): Int = (appearance.colorSource as? ColorSource.Seed)?.argb ?: DefaultSeed

        private fun Appearance.toUiState() = AppearanceUiState(appearance = this, hex = HexColorParser.format(lastSeed(this)))
    }
