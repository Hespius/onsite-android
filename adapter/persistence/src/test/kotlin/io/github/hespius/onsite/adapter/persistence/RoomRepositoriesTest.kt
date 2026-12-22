package io.github.hespius.onsite.adapter.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Appearance
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.ColorSource
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.PresenceSession
import io.github.hespius.onsite.domain.model.ThemeMode
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RoomRepositoriesTest {
    private lateinit var db: OnsiteDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, OnsiteDatabase::class.java).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun dayRecordsRoundTripAndEmitChanges() =
        runTest {
            val repository = PersistenceAdapter(db).days
            val day = LocalDate.of(2026, 12, 16)

            repository.observeAll().test {
                awaitItem() shouldBe emptyList()
                repository.upsert(DayRecord(day, DayMark.ATTENDED_AUTOMATIC))
                awaitItem() shouldContainExactly listOf(DayRecord(day, DayMark.ATTENDED_AUTOMATIC))
                repository.upsert(DayRecord(day, DayMark.NOT_ATTENDED_MANUAL))
                awaitItem() shouldContainExactly listOf(DayRecord(day, DayMark.NOT_ATTENDED_MANUAL))
                repository.delete(day)
                awaitItem() shouldBe emptyList()
            }
        }

    @Test
    fun goalRulesInsertThenUpdate() =
        runTest {
            val repository = PersistenceAdapter(db).rules

            repository.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 8, cadence = Cadence.MONTHLY))
            val stored = repository.getAll().single()
            repository.save(stored.copy(target = 3, cadence = Cadence.WEEKLY))

            repository.getAll() shouldContainExactly listOf(stored.copy(target = 3, cadence = Cadence.WEEKLY))
        }

    @Test
    fun sessionsFindTheOpenOneAndOverlaps() =
        runTest {
            val repository = PersistenceAdapter(db).sessions
            val nine = Instant.parse("2026-12-16T12:00:00Z")

            repository.save(PresenceSession(enteredAt = nine))
            val open = repository.openSession()!!
            repository.save(open.copy(exitedAt = nine.plusSeconds(3600)))

            repository.openSession().shouldBeNull()
            repository.overlapping(nine.plusSeconds(1800), nine.plusSeconds(7200)).size shouldBe 1
            repository.overlapping(nine.plusSeconds(3600), nine.plusSeconds(7200)).size shouldBe 0
        }

    @Test
    fun officeAndPreferencesShareTheSettingsRowWithoutClobberingEachOther() =
        runTest {
            val office = PersistenceAdapter(db).office
            val preferences = PersistenceAdapter(db).preferences
            val location = OfficeLocation(-23.56, -46.65, 200)
            val custom = NotificationPreferences(notifyPresence = false, behindScheduleTime = LocalTime.of(8, 30))

            preferences.get() shouldBe NotificationPreferences()
            office.save(location)
            preferences.save(custom)

            office.get() shouldBe location
            preferences.get() shouldBe custom

            office.clear()
            office.get().shouldBeNull()
            preferences.get() shouldBe custom
        }

    @Test
    fun appearanceEmitsNullBeforeAnythingIsSaved() =
        runTest {
            PersistenceAdapter(db).appearance.observe().test {
                awaitItem().shouldBeNull()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun appearanceRoundTripsEachThemeModeWithASeed() =
        runTest {
            val repository = PersistenceAdapter(db).appearance
            ThemeMode.entries.forEach { mode ->
                val appearance = Appearance(mode, ColorSource.Seed(0xFF3366CC.toInt()))
                repository.save(appearance)
                repository.observe().first() shouldBe appearance
            }
        }

    @Test
    fun appearanceRoundTripsTheWallpaperColorSource() =
        runTest {
            val repository = PersistenceAdapter(db).appearance
            val appearance = Appearance(ThemeMode.SYSTEM, ColorSource.Wallpaper)

            repository.save(appearance)

            repository.observe().first() shouldBe appearance
        }

    @Test
    fun appearanceEmitsEachSavedChange() =
        runTest {
            val repository = PersistenceAdapter(db).appearance
            val light = Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper)

            repository.observe().test {
                awaitItem().shouldBeNull()
                repository.save(Appearance.DEFAULT)
                awaitItem() shouldBe Appearance.DEFAULT
                repository.save(light)
                awaitItem() shouldBe light
            }
        }

    @Test
    fun appearanceFallsBackToTheDefaultSeedWhenTheStoredSeedIsMissing() =
        runTest {
            val adapter = PersistenceAdapter(db)
            adapter.preferences.save(NotificationPreferences())
            adapter.appearance.save(Appearance(ThemeMode.LIGHT, ColorSource.Seed(0xFF3366CC.toInt())))
            db.openHelper.writableDatabase.execSQL(
                "UPDATE settings SET colorSource = 'SEED', seedArgb = NULL WHERE id = 1",
            )

            adapter.appearance.observe().first() shouldBe
                Appearance(ThemeMode.LIGHT, Appearance.DEFAULT.colorSource)
        }

    @Test
    fun appearanceFallsBackToTheDefaultSeedWhenTheStoredSeedIsNotOpaque() =
        runTest {
            val adapter = PersistenceAdapter(db)
            adapter.preferences.save(NotificationPreferences())
            adapter.appearance.save(Appearance(ThemeMode.SYSTEM, ColorSource.Seed(0xFF3366CC.toInt())))
            db.openHelper.writableDatabase.execSQL(
                "UPDATE settings SET colorSource = 'SEED', seedArgb = ${0x803366CC} WHERE id = 1",
            )

            adapter.appearance.observe().first() shouldBe
                Appearance(ThemeMode.SYSTEM, Appearance.DEFAULT.colorSource)
        }

    @Test
    fun savingAppearanceKeepsOfficeAndPreferences() =
        runTest {
            val adapter = PersistenceAdapter(db)
            val location = OfficeLocation(-23.56, -46.65, 200)
            val custom = NotificationPreferences(notifyPresence = false, behindScheduleTime = LocalTime.of(8, 30))
            adapter.office.save(location)
            adapter.preferences.save(custom)

            adapter.appearance.save(Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper))
            adapter.detection.save(true)

            adapter.office.get() shouldBe location
            adapter.preferences.get() shouldBe custom
        }

    @Test
    fun detectionWasNotWorkingBeforeAnythingIsSaved() =
        runTest {
            PersistenceAdapter(db).detection.wasDetecting() shouldBe false
        }

    @Test
    fun detectionStateRoundTripsTrueThenFalse() =
        runTest {
            val repository = PersistenceAdapter(db).detection

            repository.save(true)
            repository.wasDetecting() shouldBe true
            repository.save(false)
            repository.wasDetecting() shouldBe false
        }

    @Test
    fun savingOfficeAndPreferencesKeepsAppearanceAndDetectionState() =
        runTest {
            val adapter = PersistenceAdapter(db)
            val light = Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper)
            adapter.appearance.save(light)
            adapter.detection.save(true)

            adapter.office.save(OfficeLocation(-23.56, -46.65, 200))
            adapter.appearance.observe().first() shouldBe light
            adapter.detection.wasDetecting() shouldBe true

            adapter.office.clear()
            adapter.appearance.observe().first() shouldBe light
            adapter.detection.wasDetecting() shouldBe true

            adapter.preferences.save(NotificationPreferences(notifyPresence = false))
            adapter.appearance.observe().first() shouldBe light
            adapter.detection.wasDetecting() shouldBe true
        }

    @Test
    fun appearanceAndDetectionStateBothPersistWhenTheyCreateTheFirstRow() =
        runTest {
            val adapter = PersistenceAdapter(db)
            val light = Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper)

            adapter.appearance.save(light)
            adapter.detection.save(true)

            adapter.appearance.observe().first() shouldBe light
            adapter.detection.wasDetecting() shouldBe true
        }

    @Test
    fun detectionStateSavedFirstSurvivesTheFirstAppearanceSave() =
        runTest {
            val adapter = PersistenceAdapter(db)
            val light = Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper)

            adapter.detection.save(true)
            adapter.appearance.save(light)

            adapter.detection.wasDetecting() shouldBe true
            adapter.appearance.observe().first() shouldBe light
        }

    @Test
    fun automaticHolidaysAreOnWhenThereIsNoSettingsRow() =
        runTest {
            val repository = PersistenceAdapter(db).holidaySettings

            repository.isEnabled() shouldBe true
            repository.observe().first() shouldBe true
        }

    @Test
    fun automaticHolidaysRoundTripAndEmitEachChange() =
        runTest {
            val repository = PersistenceAdapter(db).holidaySettings

            repository.observe().test {
                awaitItem() shouldBe true
                repository.save(false)
                awaitItem() shouldBe false
                repository.isEnabled() shouldBe false
                repository.save(true)
                awaitItem() shouldBe true
                repository.isEnabled() shouldBe true
            }
        }

    @Test
    fun turningAutomaticHolidaysOffWithoutASettingsRowKeepsTheOtherDefaults() =
        runTest {
            val adapter = PersistenceAdapter(db)

            adapter.holidaySettings.save(false)

            adapter.holidaySettings.isEnabled() shouldBe false
            adapter.office.get().shouldBeNull()
            adapter.preferences.get() shouldBe NotificationPreferences()
            adapter.detection.wasDetecting() shouldBe false
        }

    @Test
    fun savingAutomaticHolidaysKeepsOfficePreferencesAppearanceAndDetectionState() =
        runTest {
            val adapter = PersistenceAdapter(db)
            val location = OfficeLocation(-23.56, -46.65, 200)
            val custom = NotificationPreferences(notifyPresence = false, behindScheduleTime = LocalTime.of(8, 30))
            val light = Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper)
            adapter.office.save(location)
            adapter.preferences.save(custom)
            adapter.appearance.save(light)
            adapter.detection.save(true)

            adapter.holidaySettings.save(false)

            adapter.office.get() shouldBe location
            adapter.preferences.get() shouldBe custom
            adapter.appearance.observe().first() shouldBe light
            adapter.detection.wasDetecting() shouldBe true
        }

    @Test
    fun savingOfficePreferencesAppearanceAndDetectionKeepsAutomaticHolidaysOff() =
        runTest {
            val adapter = PersistenceAdapter(db)
            adapter.holidaySettings.save(false)

            adapter.office.save(OfficeLocation(-23.56, -46.65, 200))
            adapter.holidaySettings.isEnabled() shouldBe false
            adapter.office.clear()
            adapter.holidaySettings.isEnabled() shouldBe false
            adapter.preferences.save(NotificationPreferences(notifyPresence = false))
            adapter.holidaySettings.isEnabled() shouldBe false
            adapter.appearance.save(Appearance(ThemeMode.LIGHT, ColorSource.Wallpaper))
            adapter.holidaySettings.isEnabled() shouldBe false
            adapter.detection.save(true)
            adapter.holidaySettings.isEnabled() shouldBe false
            adapter.holidaySettings.observe().first() shouldBe false
        }
}
