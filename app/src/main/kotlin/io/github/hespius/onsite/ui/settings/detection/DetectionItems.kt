package io.github.hespius.onsite.ui.settings.detection

import androidx.annotation.StringRes
import io.github.hespius.onsite.R
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.DetectionItem

/** Total number of checks in [DetectionHealth]; the strings say "N of 5". */
internal const val DETECTION_ITEM_COUNT = 5

@StringRes
internal fun DetectionItem.titleRes(): Int =
    when (this) {
        DetectionItem.LOCATION -> R.string.health_location
        DetectionItem.BACKGROUND_LOCATION -> R.string.health_background
        DetectionItem.NOTIFICATIONS -> R.string.health_notifications
        DetectionItem.UNRESTRICTED_BATTERY -> R.string.health_battery
        DetectionItem.NOT_PAUSED -> R.string.health_not_paused
    }

@StringRes
internal fun DetectionItem.hintRes(): Int =
    when (this) {
        DetectionItem.LOCATION -> R.string.health_location_hint
        DetectionItem.BACKGROUND_LOCATION -> R.string.health_background_hint
        DetectionItem.NOTIFICATIONS -> R.string.health_notifications_hint
        DetectionItem.UNRESTRICTED_BATTERY -> R.string.health_battery_hint
        DetectionItem.NOT_PAUSED -> R.string.health_not_paused_hint
    }

internal fun DetectionHealth.isOk(item: DetectionItem): Boolean = item !in failing
