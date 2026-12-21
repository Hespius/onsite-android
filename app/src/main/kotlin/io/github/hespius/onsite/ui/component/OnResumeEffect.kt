package io.github.hespius.onsite.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/** Runs [onResume] each time the host lifecycle reaches ON_RESUME, e.g. back from an Android settings screen. */
@Composable
fun OnResumeEffect(onResume: () -> Unit) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME, onEvent = onResume)
}

@OnsitePreviews
@Composable
private fun OnResumeEffectPreview() {
    OnsitePreview {
        OnResumeEffect {}
        Text("onResume", color = MaterialTheme.colorScheme.onSurface)
    }
}
