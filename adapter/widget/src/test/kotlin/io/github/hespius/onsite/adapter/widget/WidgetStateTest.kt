package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.YearMonth

@RunWith(RobolectricTestRunner::class)
class WidgetStateTest {
    private val week = Period.Week(LocalDate.of(2026, 12, 14))

    private fun snapshot(
        attended: Int,
        target: Int?,
    ) = ProgressSnapshot(
        today = LocalDate.of(2026, 12, 16),
        current = PeriodProgress(week, attended, baseTarget = target, target = target, vacationWorkdays = 0),
        attendedThisMonth = 6,
    )

    @Test
    fun mapsTheSnapshotToWhatTheWidgetShows() {
        val state = WidgetState.from(snapshot(attended = 2, target = 3))

        state.remaining shouldBe 1
        state.isGoalMet shouldBe false
        state.attendedThisMonth shouldBe 6
        state.fraction shouldBe 2f / 3f
    }

    @Test
    fun progressBarNeverOverflowsWhenTheGoalIsExceeded() {
        val state = WidgetState.from(snapshot(attended = 5, target = 3))

        state.isGoalMet shouldBe true
        state.remaining shouldBe 0
        state.fraction shouldBe 1f
    }

    @Test
    fun withoutAGoalThereIsNothingRemaining() {
        WidgetState.from(snapshot(attended = 4, target = null)).remaining shouldBe null
    }

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun healthy() = DetectionHealth(location = true, backgroundLocation = true, notifications = true, unrestrictedBattery = true, notPaused = true)

    private val richSnapshot =
        ProgressSnapshot(
            today = LocalDate.of(2026, 12, 16),
            current = PeriodProgress(Period.Month(YearMonth.of(2026, 12)), 5, baseTarget = 8, target = 8, vacationWorkdays = 0),
            attendedThisMonth = 5,
            lastVisit = LocalDate.of(2026, 12, 16),
            remainingWorkdays = 8,
            lastWeek = (14..18).map { DayVisit(LocalDate.of(2026, 12, it), visited = it == 16) },
            previousPeriods =
                listOf(
                    PeriodProgress(Period.Month(YearMonth.of(2026, 11)), 9, baseTarget = 8, target = 8, vacationWorkdays = 0),
                    PeriodProgress(Period.Month(YearMonth.of(2026, 10)), 7, baseTarget = 8, target = 8, vacationWorkdays = 0),
                ),
        )

    @Test
    fun copiesTheSnapshotExtrasTheLargerLayoutsShow() {
        val state = WidgetState.from(richSnapshot)

        state.lastVisit shouldBe LocalDate.of(2026, 12, 16)
        state.remainingWorkdays shouldBe 8
        state.lastWeek.map { it.date.dayOfMonth to it.visited } shouldBe listOf(14 to false, 15 to false, 16 to true, 17 to false, 18 to false)
        state.previousPeriods.map { Triple(it.periodStart, it.attended, it.target) } shouldBe
            listOf(Triple(LocalDate.of(2026, 11, 1), 9, 8), Triple(LocalDate.of(2026, 10, 1), 7, 8))
        state.previousPeriods.map { it.cadence } shouldBe listOf(Cadence.MONTHLY, Cadence.MONTHLY)
    }

    @Test
    fun aFreshStateAssumesDetectionWorksAndUsesTheDefaultAppearance() {
        val state = WidgetState.from(snapshot(attended = 2, target = 3))

        state.canDetect shouldBe true
        state.appearance shouldBe Appearance.DEFAULT
    }

    @Test
    fun theStoreRoundTripsTheSnapshotExtras() {
        val store = WidgetStateStore(context)
        val saved = WidgetState.from(richSnapshot)

        store.save(saved)

        store.load() shouldBe saved
    }

    @Test
    fun theStoreRoundTripsAGoallessSnapshotWithoutALastVisit() {
        val store = WidgetStateStore(context)
        val saved = WidgetState.from(snapshot(attended = 4, target = null))

        store.save(saved)

        store.load() shouldBe saved
        store.load()!!.lastVisit shouldBe null
    }

    @Test
    fun detectionHealthIsStoredAsWhetherVisitsCanBeDetected() {
        val store = WidgetStateStore(context)
        store.save(WidgetState.from(richSnapshot))

        store.saveDetection(healthy().copy(backgroundLocation = false))
        store.load()!!.canDetect shouldBe false

        store.saveDetection(healthy().copy(notifications = false))
        store.load()!!.canDetect shouldBe true
    }

    @Test
    fun theAppearanceIsStoredAndRestored() {
        val store = WidgetStateStore(context)
        val appearance = Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF7CC7FF.toInt()))
        store.save(WidgetState.from(richSnapshot))

        store.saveAppearance(appearance)

        store.load()!!.appearance shouldBe appearance
        store.loadAppearance() shouldBe appearance
    }

    @Test
    fun theWallpaperColorSourceSurvivesTheStore() {
        val store = WidgetStateStore(context)
        val appearance = Appearance(ThemeMode.SYSTEM, ColorSource.Wallpaper)

        store.saveAppearance(appearance)

        store.loadAppearance() shouldBe appearance
    }

    @Test
    fun theAppearanceIsAvailableBeforeAnySnapshotArrives() {
        val store = WidgetStateStore(context)
        val appearance = Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFFF5A3D0.toInt()))

        store.saveAppearance(appearance)

        store.load() shouldBe null
        store.loadAppearance() shouldBe appearance
    }

    @Test
    fun withoutAnythingStoredTheAppearanceIsTheDefault() {
        WidgetStateStore(context).loadAppearance() shouldBe Appearance.DEFAULT
    }

    @Test
    fun aStateSavedWithOnlyTheOldKeysStillLoadsWithEmptyNewFields() {
        // Written by the previous app version, before the redesign.
        context.getSharedPreferences("onsite_widget", Context.MODE_PRIVATE).edit(commit = true) {
            clear()
            putString("period_start", "2026-12-14")
            putString("cadence", "WEEKLY")
            putInt("attended", 2)
            putInt("target", 3)
            putInt("attended_this_month", 6)
        }

        val state = WidgetStateStore(context).load()!!

        state.cadence shouldBe Cadence.WEEKLY
        state.attended shouldBe 2
        state.target shouldBe 3
        state.attendedThisMonth shouldBe 6
        state.lastVisit shouldBe null
        state.remainingWorkdays shouldBe 0
        state.lastWeek shouldBe emptyList()
        state.previousPeriods shouldBe emptyList()
        state.canDetect shouldBe true
        state.appearance shouldBe Appearance.DEFAULT
    }

    @Test
    fun theStoreEmitsAgainWhenOnlyTheDetectionChanges() {
        val store = WidgetStateStore(context)
        store.save(WidgetState.from(richSnapshot))
        val before = store.load()

        store.saveDetection(healthy().copy(location = false))

        (store.load() == before) shouldBe false
    }
}
