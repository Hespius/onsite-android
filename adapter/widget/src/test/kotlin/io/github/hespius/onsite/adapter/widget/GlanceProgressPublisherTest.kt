package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class GlanceProgressPublisherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val week = Period.Week(LocalDate.of(2026, 12, 14))

    private fun snapshot(attended: Int) =
        ProgressSnapshot(
            today = LocalDate.of(2026, 12, 16),
            current = PeriodProgress(week, attended, baseTarget = 3, target = 3, vacationWorkdays = 0),
            attendedThisMonth = attended,
        )

    private fun storedAttended() = WidgetStateStore(context).load()?.attended

    @Test
    fun aHungWidgetUpdateEndsAfterFiveSecondsAndPublishReturns() =
        runTest {
            val publisher = GlanceProgressPublisher(context) { awaitCancellation() }

            val publishing = async(start = CoroutineStart.UNDISPATCHED) { runCatching { publisher.publish(snapshot(2)) } }
            advanceTimeBy(4_999)
            runCurrent()
            publishing.isCompleted shouldBe false

            advanceTimeBy(2)
            runCurrent()
            val finishedInTime = publishing.isCompleted
            if (!finishedInTime) publishing.cancel()
            finishedInTime shouldBe true
            publishing.await().isSuccess shouldBe true
        }

    @Test
    fun theStateIsStoredBeforeTheWidgetUpdateIsCalled() =
        runTest {
            var storedWhenUpdateStarted: Int? = null
            val publisher =
                GlanceProgressPublisher(context) {
                    storedWhenUpdateStarted = storedAttended()
                    awaitCancellation()
                }

            val publishing = async(start = CoroutineStart.UNDISPATCHED) { runCatching { publisher.publish(snapshot(2)) } }
            advanceTimeBy(5_001)
            runCurrent()
            if (!publishing.isCompleted) publishing.cancel()

            storedWhenUpdateStarted shouldBe 2
            storedAttended() shouldBe 2
        }

    @Test
    fun theNextPublicationWorksAfterAHungUpdate() =
        runTest {
            var calls = 0
            val publisher =
                GlanceProgressPublisher(context) {
                    calls++
                    if (calls == 1) awaitCancellation()
                }

            val first = async(start = CoroutineStart.UNDISPATCHED) { runCatching { publisher.publish(snapshot(1)) } }
            advanceTimeBy(5_001)
            runCurrent()
            if (!first.isCompleted) first.cancel()

            val second = async(start = CoroutineStart.UNDISPATCHED) { runCatching { publisher.publish(snapshot(3)) } }
            runCurrent()

            second.isCompleted shouldBe true
            second.await().isSuccess shouldBe true
            calls shouldBe 2
            storedAttended() shouldBe 3
        }

    @Test
    fun anOutsideCancellationStillPropagatesInsteadOfBeingSwallowedAsATimeout() =
        runTest {
            val publisher = GlanceProgressPublisher(context) { awaitCancellation() }
            var outcome: Throwable? = null

            val job =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        publisher.publish(snapshot(2))
                    } catch (e: CancellationException) {
                        outcome = e
                        throw e
                    }
                }
            advanceTimeBy(1_000)
            job.cancel()
            runCurrent()

            job.isCancelled shouldBe true
            (outcome is CancellationException) shouldBe true
        }

    @Test
    fun anOutsideCancellationDuringAnAppearanceUpdatePropagates() =
        runTest {
            val publisher = GlanceProgressPublisher(context) { awaitCancellation() }
            var outcome: Throwable? = null

            val job =
                launch(start = CoroutineStart.UNDISPATCHED) {
                    try {
                        publisher.publish(
                            io.github.hespius.onsite.domain.model.Appearance(
                                themeMode = io.github.hespius.onsite.domain.model.ThemeMode.DARK,
                                colorSource = io.github.hespius.onsite.domain.model.ColorSource.Seed(0xFF336699.toInt()),
                            ),
                        )
                    } catch (e: CancellationException) {
                        outcome = e
                        throw e
                    }
                }
            advanceTimeBy(1_000)
            job.cancel()
            runCurrent()

            (outcome is CancellationException) shouldBe true
        }

    @Test
    fun aHungWidgetUpdateEndsAfterFiveSecondsAndPublishAppearanceReturns() =
        runTest {
            val appearance = Appearance(ThemeMode.DARK, ColorSource.Seed(0xFF336699.toInt()))
            var storedWhenUpdateStarted: Appearance? = null
            val publisher =
                GlanceProgressPublisher(context) {
                    storedWhenUpdateStarted = WidgetStateStore(context).loadAppearance()
                    awaitCancellation()
                }

            val publishing = async(start = CoroutineStart.UNDISPATCHED) { runCatching { publisher.publish(appearance) } }
            advanceTimeBy(5_001)
            runCurrent()
            val finishedInTime = publishing.isCompleted
            if (!finishedInTime) publishing.cancel()

            finishedInTime shouldBe true
            publishing.await().isSuccess shouldBe true
            storedWhenUpdateStarted shouldBe appearance
            WidgetStateStore(context).loadAppearance() shouldBe appearance
        }

    @Test
    fun aHungWidgetUpdateEndsAfterFiveSecondsAndPublishDetectionHealthReturns() =
        runTest {
            val blind =
                DetectionHealth(
                    location = false,
                    backgroundLocation = false,
                    notifications = true,
                    unrestrictedBattery = true,
                    notPaused = true,
                )
            val prefs = context.getSharedPreferences("onsite_widget", Context.MODE_PRIVATE)
            var canDetectWhenUpdateStarted: Boolean? = null
            val publisher =
                GlanceProgressPublisher(context) {
                    canDetectWhenUpdateStarted = prefs.getBoolean("can_detect", true)
                    awaitCancellation()
                }

            val publishing = async(start = CoroutineStart.UNDISPATCHED) { runCatching { publisher.publish(blind) } }
            advanceTimeBy(5_001)
            runCurrent()
            val finishedInTime = publishing.isCompleted
            if (!finishedInTime) publishing.cancel()

            finishedInTime shouldBe true
            publishing.await().isSuccess shouldBe true
            canDetectWhenUpdateStarted shouldBe false
            prefs.getBoolean("can_detect", true) shouldBe false
        }
}
