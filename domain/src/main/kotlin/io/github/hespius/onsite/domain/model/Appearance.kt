package io.github.hespius.onsite.domain.model

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** Where the app's accent colors come from. */
sealed interface ColorSource {
    /** Follow the device wallpaper (dynamic color). */
    data object Wallpaper : ColorSource

    /** A fixed brand color, as opaque ARGB. */
    data class Seed(
        val argb: Int,
    ) : ColorSource {
        init {
            require((argb ushr ALPHA_SHIFT) == OPAQUE_ALPHA) { "Seed color must be opaque" }
        }
    }
}

data class Appearance(
    val themeMode: ThemeMode,
    val colorSource: ColorSource,
) {
    companion object {
        val DEFAULT = Appearance(ThemeMode.DARK, ColorSource.Seed(0xFFB8F28B.toInt()))
    }
}

private const val ALPHA_SHIFT = 24
private const val OPAQUE_ALPHA = 0xFF
