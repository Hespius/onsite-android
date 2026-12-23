package io.github.hespius.onsite.ui

import io.github.hespius.onsite.domain.model.DetectionHealth
import java.time.YearMonth

/** Navigation routes of the app. Sub-screens of Settings live under `settings/`. */
object Routes {
    const val SETUP = "setup"
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val SETTINGS = "settings"
    const val GOALS = "settings/goals"
    const val OFFICE = "settings/office"
    const val NOTIFICATIONS = "settings/notifications"
    const val APPEARANCE = "settings/appearance"
    const val PRIVACY = "settings/privacy"
    const val DETECTION = "settings/detection"
    const val PRO = "settings/pro"
    const val REPORT = "calendar/report/{month}"

    /** The monthly report of [month], opened from the Calendar. */
    fun report(month: YearMonth): String = "calendar/report/$month"
}

/** The `onsite://` links that the widget and the notifications open (ADR 0007). */
object DeepLinks {
    private const val PREFIX = "onsite://"

    /** The route a link opens, or null when it is not one of ours. */
    fun parse(uri: String?): String? {
        if (uri == null || !uri.startsWith(PREFIX)) return null
        val target = uri.removePrefix(PREFIX).substringBefore('?').substringBefore('#').trimEnd('/')
        return when (target) {
            "settings/goals" -> Routes.GOALS
            "settings/detection" -> Routes.DETECTION
            else -> null
        }
    }
}

/** True when detection works with less than the full setup: the badge of the Settings tab. Null means not read yet. */
fun detectionAtRisk(health: DetectionHealth?): Boolean = health != null && !health.isPerfect
