package io.github.hespius.onsite.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Spacing tokens from the design spec. */
object OnsiteSpacing {
    val screen = 20.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
}

/** Corner radii from the design spec (dp). */
object OnsiteRadius {
    val card = 18.dp
    val hero = 22.dp
    val chip = 12.dp
    val widget = 28.dp
}

/** Minimum touch target, in line with Material and Android accessibility guidance. */
object OnsiteSizes {
    val touchTarget = 48.dp
}

/** Warning palette (detection stopped): fixed on purpose, so the alert always reads as a warning. */
object WarningColors {
    val container = Color(0xFF2A1F12)
    val accent = Color(0xFFFFB86B)
    val onContainer = Color(0xFFF6E7D6)
}
