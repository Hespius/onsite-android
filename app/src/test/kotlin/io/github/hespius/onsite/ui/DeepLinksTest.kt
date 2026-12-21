package io.github.hespius.onsite.ui

import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * Target API (implementer creates), package io.github.hespius.onsite.ui, file OnsiteRoutes.kt (pure Kotlin, no android types):
 *  - `object Routes { SETUP = "setup"; HOME = "home"; CALENDAR = "calendar"; SETTINGS = "settings";
 *    GOALS = "settings/goals"; OFFICE = "settings/office"; NOTIFICATIONS = "settings/notifications";
 *    APPEARANCE = "settings/appearance"; PRIVACY = "settings/privacy"; DETECTION = "settings/detection" }` (const val String)
 *  - `object DeepLinks { fun parse(uri: String?): String? }` returns Routes.GOALS / Routes.DETECTION or null.
 */
class DeepLinksTest {
    @Test
    fun goalsLinkOpensGoals() {
        DeepLinks.parse("onsite://settings/goals") shouldBe Routes.GOALS
    }

    @Test
    fun detectionLinkOpensDetection() {
        DeepLinks.parse("onsite://settings/detection") shouldBe Routes.DETECTION
    }

    @Test
    fun trailingSlashIsTolerated() {
        DeepLinks.parse("onsite://settings/goals/") shouldBe Routes.GOALS
    }

    @Test
    fun unknownPathIsNull() {
        DeepLinks.parse("onsite://settings/unknown") shouldBe null
        DeepLinks.parse("onsite://settings") shouldBe null
    }

    @Test
    fun otherSchemeOrHostIsNull() {
        DeepLinks.parse("https://settings/goals") shouldBe null
        DeepLinks.parse("onsite://other/goals") shouldBe null
    }

    @Test
    fun nullOrBlankIsNull() {
        DeepLinks.parse(null) shouldBe null
        DeepLinks.parse("") shouldBe null
    }

    @Test
    fun detectionAtRiskIsFalseWithoutHealthAndWhenPerfect() {
        detectionAtRisk(null) shouldBe false
        detectionAtRisk(io.github.hespius.onsite.domain.model.DetectionHealth(true, true, true, true, true)) shouldBe false
    }

    @Test
    fun detectionAtRiskWhenCannotDetectOrAnyItemFails() {
        val h = io.github.hespius.onsite.domain.model.DetectionHealth(true, true, true, true, true)

        detectionAtRisk(h.copy(location = false)) shouldBe true
        detectionAtRisk(h.copy(backgroundLocation = false)) shouldBe true
        detectionAtRisk(h.copy(notifications = false)) shouldBe true
        detectionAtRisk(h.copy(unrestrictedBattery = false)) shouldBe true
        detectionAtRisk(h.copy(notPaused = false)) shouldBe true
    }
}
