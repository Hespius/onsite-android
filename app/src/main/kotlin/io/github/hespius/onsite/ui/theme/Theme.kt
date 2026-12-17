package io.github.hespius.onsite.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Green = Color(0xFF2E6B4F)

/** Fixed colors for day marks, readable on both light and dark dynamic schemes. */
object MarkColors {
    val vacation = Color(0xFFF2B33D)
    val goalMet = Color(0xFF2E7D32)
}

/** Material 3 with dynamic colors (Android 12+), so the app follows the One UI wallpaper palette. */
@Composable
fun OnsiteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme =
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            darkTheme -> darkColorScheme(primary = Color(0xFF8FD3AE))
            else -> lightColorScheme(primary = Green)
        }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
