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

    companion object {
        /** The eight preset accent colors of the appearance screen; the first is the default. */
        val PRESETS: List<Seed> =
            listOf(0xFFB8F28B, 0xFF7CC7FF, 0xFFFFB86B, 0xFFF5A3D0, 0xFFC4B5FD, 0xFF5EEAD4, 0xFFFDE047, 0xFFFCA5A5)
                .map { Seed(it.toInt()) }
    }
}

data class Appearance(
    val themeMode: ThemeMode,
    val colorSource: ColorSource,
) {
    companion object {
        val DEFAULT = Appearance(ThemeMode.DARK, ColorSource.PRESETS.first())
    }
}

private const val ALPHA_SHIFT = 24
private const val OPAQUE_ALPHA = 0xFF
