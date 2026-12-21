package io.github.hespius.onsite.ui.component

import android.content.res.Configuration.UI_MODE_NIGHT_NO
import android.content.res.Configuration.UI_MODE_NIGHT_YES
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ThemeMode
import io.github.hespius.onsite.ui.theme.OnsiteSpacing
import io.github.hespius.onsite.ui.theme.OnsiteTheme

/** Multipreview: dark and light, English and Portuguese. */
@Preview(name = "dark en", uiMode = UI_MODE_NIGHT_YES, locale = "en", showBackground = true)
@Preview(name = "light en", uiMode = UI_MODE_NIGHT_NO, locale = "en", showBackground = true)
@Preview(name = "dark pt", uiMode = UI_MODE_NIGHT_YES, locale = "pt", showBackground = true)
@Preview(name = "light pt", uiMode = UI_MODE_NIGHT_NO, locale = "pt", showBackground = true)
annotation class OnsitePreviews

/** Wraps a preview in the app theme, following the preview's night mode, on the screen background. */
@Composable
fun OnsitePreview(content: @Composable () -> Unit) {
    val mode = if (isSystemInDarkTheme()) ThemeMode.DARK else ThemeMode.LIGHT
    OnsiteTheme(Appearance.DEFAULT.copy(themeMode = mode)) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(OnsiteSpacing.screen)) { content() }
        }
    }
}
