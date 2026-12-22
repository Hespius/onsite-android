package io.github.hespius.onsite.adapter.widget

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.glance.testing.unit.hasText
import androidx.glance.testing.unit.hasTextEqualTo
import androidx.test.core.app.ApplicationProvider
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayVisit
import io.github.hespius.onsite.domain.model.DetectionHealth
import io.github.hespius.onsite.domain.model.MonthDay
import io.github.hespius.onsite.domain.model.Period
import io.github.hespius.onsite.domain.model.PeriodProgress
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.matchers.collections.shouldNotContain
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
    }

    // --- M5: the previous periods leave the widget ---

    @Test
    fun theWidgetStateNoLongerCarriesThePreviousPeriodsEvenWhenTheSnapshotHasThem() {
        // The snapshot still has them (the app's screens use them); the widget copies and stores none.
        (richSnapshot.previousPeriods.size) shouldBe 2
        WidgetState::class.java.declaredFields.map { it.name } shouldNotContain "previousPeriods"
        WidgetState::class.java.declaredMethods.map { it.name } shouldNotContain "getPreviousPeriods"
        WidgetStateStore(context).save(WidgetState.from(richSnapshot))
        context.getSharedPreferences("onsite_widget", Context.MODE_PRIVATE).all.keys shouldNotContain "previous_periods"
    }

    @Test
    fun theWidgetPeriodResultTypeAndTheTextsOfThePreviousPeriodsAreGone() {
        runCatching { Class.forName("io.github.hespius.onsite.adapter.widget.WidgetPeriodResult") }.isFailure shouldBe true
        WidgetTexts::class.java.declaredMethods.map { it.name } shouldNotContain "getPreviousPeriods"
    }

    @Test
    fun aStateSavedWithThePreviousPeriodsKeyStillLoadsAndDrawsWithoutTheMonth() {
        // Written by an earlier version: it has the previous_periods key and no month.
        prefs().edit(commit = true) {
            clear()
            putString("period_start", "2026-12-01")
            putString("cadence", "MONTHLY")
            putInt("attended", 5)
            putInt("target", 8)
            putInt("attended_this_month", 5)
            putString("last_visit", "2026-12-16")
            putInt("remaining_workdays", 8)
            putString("last_week", "2026-12-14|0;2026-12-15|0;2026-12-16|1;2026-12-17|0;2026-12-18|0")
            putString("previous_periods", "2026-11-01|MONTHLY|9|8;2026-10-01|MONTHLY|7|8")
        }

        val state = WidgetStateStore(context).load()!!

        state.attended shouldBe 5
        state.target shouldBe 8
        state.lastWeek.size shouldBe 5
        state.month shouldBe emptyList()
        state.today shouldBe null
        listOf(WidgetSizes.LargeCompact, DpSize(320.dp, 160.dp), WidgetSizes.Large, DpSize(320.dp, 300.dp)).forEach { size ->
            runWidgetTest {
                setContext(context)
                setAppWidgetSize(size)
                provideComposable { WidgetContent(state) }
                onNode(hasTextEqualTo("December")).assertExists()
                onNode(hasTextEqualTo("5")).assertExists()
                onNode(hasText("November")).assertDoesNotExist()
                onNode(hasText("October")).assertDoesNotExist()
                onNode(hasTextEqualTo("31")).assertDoesNotExist()
            }
        }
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
        state.month shouldBe emptyList()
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

    private fun december(overrides: Map<Int, Pair<DayMark?, Boolean>> = emptyMap()) =
        (1..31).map { day ->
            val (mark, holiday) = overrides[day] ?: (null to false)
            MonthDay(LocalDate.of(2026, 12, day), mark, holiday)
        }

    private val markedDecember =
        december(
            mapOf(
                2 to (DayMark.ATTENDED_AUTOMATIC to false),
                3 to (DayMark.ATTENDED_MANUAL to false),
                7 to (DayMark.VACATION to false),
                9 to (DayMark.ABSENCE to false),
                10 to (DayMark.NOT_ATTENDED_MANUAL to false),
                25 to (null to true),
            ),
        )

    private fun snapshotWithMonth(month: List<MonthDay>) = richSnapshot.copy(month = month)

    private fun prefs() = context.getSharedPreferences("onsite_widget", Context.MODE_PRIVATE)

    private fun rawMonth(vararg items: String) = items.joinToString(";")

    private fun storedWithRawMonth(raw: String): WidgetState {
        val store = WidgetStateStore(context)
        store.save(WidgetState.from(richSnapshot))
        prefs().edit(commit = true) { putString("month", raw) }
        return store.load()!!
    }

    @Test
    fun fromCopiesTodayAndTheDaysOfTheMonth() {
        val state = WidgetState.from(snapshotWithMonth(markedDecember))

        state.today shouldBe LocalDate.of(2026, 12, 16)
        state.month shouldBe markedDecember
    }

    @Test
    fun theStoreRoundTripsTheMonthWithEveryKindOfMarkAndTheChristmasFlag() {
        val store = WidgetStateStore(context)
        val saved = WidgetState.from(snapshotWithMonth(markedDecember))

        store.save(saved)

        store.load() shouldBe saved
        store.load()!!.month shouldBe markedDecember
        store.load()!!.today shouldBe LocalDate.of(2026, 12, 16)
    }

    @Test
    fun aStateSavedByThePreviousVersionLoadsWithoutTodayAndMonth() {
        prefs().edit(commit = true) {
            clear()
            putString("period_start", "2026-12-14")
            putString("cadence", "WEEKLY")
            putInt("attended", 2)
            putInt("target", 3)
            putInt("attended_this_month", 6)
            putString("last_visit", "2026-12-15")
            putInt("remaining_workdays", 4)
            putString("last_week", "2026-12-14|1;2026-12-15|0")
        }

        val state = WidgetStateStore(context).load()!!

        state.today shouldBe null
        state.month shouldBe emptyList()
        state.cadence shouldBe Cadence.WEEKLY
        state.attended shouldBe 2
        state.target shouldBe 3
        state.attendedThisMonth shouldBe 6
        state.lastVisit shouldBe LocalDate.of(2026, 12, 15)
        state.remainingWorkdays shouldBe 4
        state.lastWeek.map { it.visited } shouldBe listOf(true, false)
    }

    @Test
    fun aBrokenDateInTheMonthGivesAnEmptyMonthAndKeepsTheRestOfTheState() {
        val good = december().map { "${it.date}||0" }.toMutableList()
        good[4] = "2026-12-xx||0"

        val state = storedWithRawMonth(rawMonth(*good.toTypedArray()))

        state.month shouldBe emptyList()
        state shouldBe WidgetState.from(richSnapshot)
    }

    @Test
    fun anUnknownMarkInTheMonthGivesAnEmptyMonthAndKeepsTheRestOfTheState() {
        val items = december().map { "${it.date}||0" }.toMutableList()
        items[4] = "2026-12-05|SICK_LEAVE|0"

        val state = storedWithRawMonth(rawMonth(*items.toTypedArray()))

        state.month shouldBe emptyList()
        state shouldBe WidgetState.from(richSnapshot)
    }

    @Test
    fun anItemMissingAFieldGivesAnEmptyMonthAndKeepsTheRestOfTheState() {
        val items = december().map { "${it.date}||0" }.toMutableList()
        items[4] = "2026-12-05|"

        val state = storedWithRawMonth(rawMonth(*items.toTypedArray()))

        state.month shouldBe emptyList()
        state shouldBe WidgetState.from(richSnapshot)
    }

    @Test
    fun aMissingDayInTheMiddleOfTheMonthGivesAnEmptyMonth() {
        val items = december().filter { it.date.dayOfMonth != 12 }.map { "${it.date}||0" }

        val state = storedWithRawMonth(rawMonth(*items.toTypedArray()))

        state.month shouldBe emptyList()
        state shouldBe WidgetState.from(richSnapshot)
    }

    @Test
    fun aMonthThatStopsBeforeTheLastDayGivesAnEmptyMonth() {
        val items = december().take(30).map { "${it.date}||0" }

        storedWithRawMonth(rawMonth(*items.toTypedArray())).month shouldBe emptyList()
    }

    @Test
    fun aMonthThatDoesNotStartOnTheFirstDayGivesAnEmptyMonth() {
        val items = december().drop(1).map { "${it.date}||0" }

        storedWithRawMonth(rawMonth(*items.toTypedArray())).month shouldBe emptyList()
    }

    @Test
    fun aWellFormedRawMonthIsReadBackDayByDay() {
        val items =
            december().map { day ->
                when (day.date.dayOfMonth) {
                    2 -> "${day.date}|ATTENDED_AUTOMATIC|0"
                    25 -> "${day.date}||1"
                    else -> "${day.date}||0"
                }
            }

        val month = storedWithRawMonth(rawMonth(*items.toTypedArray())).month

        month shouldBe december(mapOf(2 to (DayMark.ATTENDED_AUTOMATIC to false), 25 to (null to true)))
    }

    @Test
    fun anUnreadableTodayGivesNullAndKeepsTheRestOfTheState() {
        val store = WidgetStateStore(context)
        val saved = WidgetState.from(snapshotWithMonth(markedDecember))
        store.save(saved)
        prefs().edit(commit = true) { putString("today", "not-a-date") }

        store.load() shouldBe saved.copy(today = null)
    }

    @Test
    fun savingALaterStateWithAnEmptyMonthOverwritesTheStoredMonth() {
        val store = WidgetStateStore(context)
        store.save(WidgetState.from(snapshotWithMonth(markedDecember)))

        store.save(WidgetState.from(richSnapshot))

        store.load()!!.month shouldBe emptyList()
    }
}
