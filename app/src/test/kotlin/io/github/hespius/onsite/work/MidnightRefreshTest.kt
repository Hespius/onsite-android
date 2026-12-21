package io.github.hespius.onsite.work

import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.CheckSchedule
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition
import io.github.hespius.onsite.domain.port.input.RefreshProgress
import io.github.hespius.onsite.ui.fake.FakeCheckDetection
import io.github.hespius.onsite.ui.fake.FakeCheckSchedule
import io.github.hespius.onsite.ui.fake.FakeRecordOfficeTransition
import io.github.hespius.onsite.ui.fake.FakeRefreshProgress
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test

class MidnightRefreshTest {
    private val record = FakeRecordOfficeTransition()
    private val refresh = FakeRefreshProgress()
    private val detection = FakeCheckDetection()

    private val entryPoint =
        object : WorkEntryPoint {
            override fun refreshProgress(): RefreshProgress = refresh

            override fun recordOfficeTransition(): RecordOfficeTransition = record

            override fun checkSchedule(): CheckSchedule = FakeCheckSchedule()

            override fun checkDetection(): CheckDetection = detection
        }

    @Test
    fun midnightRefreshChecksDetectionHealth() =
        runTest {
            runMidnightRefresh(entryPoint)

            detection.checkCalls shouldBe 1
        }

    @Test
    fun midnightRefreshStillClosesSessionsAndRefreshesProgress() =
        runTest {
            runMidnightRefresh(entryPoint)

            record.evaluateCalls shouldBe 1
            refresh.refreshCalls shouldBe 1
        }
}
