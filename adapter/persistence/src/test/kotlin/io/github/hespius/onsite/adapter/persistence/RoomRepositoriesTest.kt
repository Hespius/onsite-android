package io.github.hespius.onsite.adapter.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.DayMark
import io.github.hespius.onsite.domain.model.DayRecord
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.model.OfficeLocation
import io.github.hespius.onsite.domain.model.PresenceSession
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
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
}
