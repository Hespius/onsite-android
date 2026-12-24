package io.github.hespius.onsite.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The slots of [OnsiteNavHost] with nothing in them (no text either), except the ones a test fills. */
internal fun blankScreens(
    setup: @Composable () -> Unit = {},
    home: @Composable () -> Unit = {},
    calendar: @Composable (Modifier) -> Unit = {},
    settings: @Composable () -> Unit = {},
    office: @Composable () -> Unit = {},
) = OnsiteScreens(
    setup = { setup() },
    home = { _, _, _, _ -> home() },
    calendar = { _, _, modifier -> calendar(modifier) },
    settings = { _, _, _, _, _, _, _, _ -> settings() },
    goals = {},
    office = { office() },
    notifications = {},
    privacy = {},
    appearance = { _, _ -> },
    detection = {},
    pro = {},
    report = { _, _, _ -> },
)
