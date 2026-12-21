package io.github.hespius.onsite.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.ui.theme.OnsiteTheme
import io.github.hespius.onsite.ui.theme.isDarkTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val shell: ShellViewModel by viewModels()
    private var pendingLink by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The window starts dark (see the theme); the real style follows the appearance as soon as it is read.
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        // A restored activity already handled its launch link: opening it again would undo the user's navigation.
        if (savedInstanceState == null) pendingLink = linkOf(intent)
        setContent {
            val saved by shell.appearance.collectAsStateWithLifecycle()
            val appearance = saved ?: Appearance.DEFAULT
            val dark = isDarkTheme(appearance, isSystemInDarkTheme())
            DisposableEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, SCRIM)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose {}
            }
            OnsiteTheme(appearance) {
                if (saved == null) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                } else {
                    OnsiteApp(shell, pendingLink, onLinkConsumed = { pendingLink = null })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        linkOf(intent)?.let { pendingLink = it }
    }

    override fun onResume() {
        super.onResume()
        shell.check()
    }

    private fun linkOf(intent: Intent?): String? =
        intent
            ?.takeIf { it.action == Intent.ACTION_VIEW && it.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }
            ?.let { DeepLinks.parse(it.dataString) }

    private companion object {
        /** Translucent dark scrim for light system bars on API levels without dark-icon support. */
        val SCRIM = Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
