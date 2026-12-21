package io.github.hespius.onsite.domain.model

enum class DetectionItem { LOCATION, BACKGROUND_LOCATION, NOTIFICATIONS, UNRESTRICTED_BATTERY, NOT_PAUSED }

/** What the device currently allows the app to do to detect office visits. */
data class DetectionHealth(
    val location: Boolean,
    val backgroundLocation: Boolean,
    val notifications: Boolean,
    val unrestrictedBattery: Boolean,
    val notPaused: Boolean,
) {
    val canDetect: Boolean get() = location && backgroundLocation

    val failing: List<DetectionItem>
        get() =
            listOfNotNull(
                DetectionItem.LOCATION.takeUnless { location },
                DetectionItem.BACKGROUND_LOCATION.takeUnless { backgroundLocation },
                DetectionItem.NOTIFICATIONS.takeUnless { notifications },
                DetectionItem.UNRESTRICTED_BATTERY.takeUnless { unrestrictedBattery },
                DetectionItem.NOT_PAUSED.takeUnless { notPaused },
            )

    val isPerfect: Boolean get() = failing.isEmpty()
}
