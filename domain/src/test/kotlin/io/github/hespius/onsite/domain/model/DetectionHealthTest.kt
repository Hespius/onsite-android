package io.github.hespius.onsite.domain.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class DetectionHealthTest {
    private val ok = DetectionHealth(true, true, true, true, true)

    @Test
    fun `everything granted is perfect, can detect and has nothing failing`() {
        ok.isPerfect shouldBe true
        ok.canDetect shouldBe true
        ok.failing shouldBe emptyList()
    }

    @Test
    fun `can detect needs location and background location`() {
        ok.copy(location = false).canDetect shouldBe false
        ok.copy(backgroundLocation = false).canDetect shouldBe false
    }

    @Test
    fun `notifications, battery and paused do not stop detection but make it imperfect`() {
        val degraded = ok.copy(notifications = false, unrestrictedBattery = false, notPaused = false)

        degraded.canDetect shouldBe true
        degraded.isPerfect shouldBe false
    }

    @Test
    fun `failing lists exactly the items that are off`() {
        val health = ok.copy(backgroundLocation = false, notPaused = false)

        health.failing shouldBe listOf(DetectionItem.BACKGROUND_LOCATION, DetectionItem.NOT_PAUSED)
    }
}
