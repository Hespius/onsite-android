package io.github.hespius.onsite.adapter.persistence

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.kotest.matchers.shouldBe
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var migrated: OnsiteDatabase? = null

    @Before
    fun setUp() {
        context.deleteDatabase(DB_NAME)
    }

    @After
    fun tearDown() {
        migrated?.close()
        context.deleteDatabase(DB_NAME)
    }

    /** Builds the file of the given version from the exported schema, so the test needs no MigrationTestHelper. */
    private fun createDatabase(version: Int) {
        val schema = JSONObject(File("schemas/${OnsiteDatabase::class.java.name}/$version.json").readText())
        val database = schema.getJSONObject("database")
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(DB_NAME), null)
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", entity.getString("tableName")))
        }
        val setup = database.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.execSQL("INSERT INTO day_record (date, mark) VALUES ('2026-12-15', 'ATTENDED_MANUAL')")
        db.execSQL("INSERT INTO day_record (date, mark) VALUES ('2026-12-16', 'NOT_ATTENDED_MANUAL')")
        db.execSQL("INSERT INTO goal_rule (id, effectiveFrom, target, cadence) VALUES (1, '2026-01-01', 8, 'MONTHLY')")
        db.execSQL("INSERT INTO goal_rule (id, effectiveFrom, target, cadence) VALUES (2, '2026-06-01', 3, 'WEEKLY')")
        db.execSQL("INSERT INTO presence_session (id, enteredAtMillis, exitedAtMillis) VALUES (1, 1000, 5000)")
        db.execSQL("INSERT INTO presence_session (id, enteredAtMillis, exitedAtMillis) VALUES (2, 9000, NULL)")
        val settings =
            ContentValues().apply {
                put("id", 1)
                put("officeLatitude", -23.56)
                put("officeLongitude", -46.65)
                put("officeRadiusMeters", 200)
                put("notifyPresence", 0)
                put("notifyBehindSchedule", 1)
                put("behindScheduleMinuteOfDay", 510)
                if (version >= 2) {
                    put("themeMode", "LIGHT")
                    put("colorSource", "WALLPAPER")
                    put("detectionWasOk", 1)
                }
            }
        db.insert("settings", null, settings)
        db.version = version
        db.close()
    }

    private fun migrate(fromVersion: Int = 1): SupportSQLiteDatabase {
        createDatabase(fromVersion)
        val room =
            Room
                .databaseBuilder(context, OnsiteDatabase::class.java, DB_NAME)
                .addMigrations(OnsiteDatabase.MIGRATION_1_2, OnsiteDatabase.MIGRATION_2_3)
                .allowMainThreadQueries()
                .build()
        migrated = room
        return room.openHelper.writableDatabase
    }

    @Test
    fun version1DataSurvivesTheMigrationToVersion2() {
        val db = migrate()

        db.query("SELECT date, mark FROM day_record ORDER BY date").use {
            it.count shouldBe 2
            it.moveToFirst()
            it.getString(0) shouldBe "2026-12-15"
            it.getString(1) shouldBe "ATTENDED_MANUAL"
        }
        db.query("SELECT id, effectiveFrom, target, cadence FROM goal_rule ORDER BY id").use {
            it.count shouldBe 2
            it.moveToLast()
            it.getLong(0) shouldBe 2L
            it.getString(1) shouldBe "2026-06-01"
            it.getInt(2) shouldBe 3
            it.getString(3) shouldBe "WEEKLY"
        }
        db.query("SELECT id, enteredAtMillis, exitedAtMillis FROM presence_session ORDER BY id").use {
            it.count shouldBe 2
            it.moveToLast()
            it.getLong(1) shouldBe 9000L
            it.isNull(2) shouldBe true
        }
        db
            .query(
                "SELECT officeLatitude, officeLongitude, officeRadiusMeters, notifyPresence, " +
                    "notifyBehindSchedule, behindScheduleMinuteOfDay FROM settings WHERE id = 1",
            ).use {
                it.moveToFirst() shouldBe true
                it.getDouble(0) shouldBe -23.56
                it.getDouble(1) shouldBe -46.65
                it.getInt(2) shouldBe 200
                it.getInt(3) shouldBe 0
                it.getInt(4) shouldBe 1
                it.getInt(5) shouldBe 510
            }
    }

    @Test
    fun migratedSettingsRowGetsTheAppearanceAndDetectionDefaults() {
        val db = migrate()

        db.query("SELECT themeMode, colorSource, seedArgb, detectionWasOk FROM settings WHERE id = 1").use {
            it.moveToFirst() shouldBe true
            it.getString(0) shouldBe "DARK"
            it.getString(1) shouldBe "SEED"
            // Plan: seedArgb is nullable; null reads back as the default seed (see RoomRepositoriesTest).
            it.isNull(2) shouldBe true
            it.getInt(3) shouldBe 0
        }
    }

    @Test
    fun version1DatabaseOpensAtVersion3WithAutomaticHolidaysOnAndDataKept() {
        val db = migrate(fromVersion = 1)

        db.version shouldBe 3
        db.query("SELECT automaticHolidays, officeRadiusMeters, notifyBehindSchedule FROM settings WHERE id = 1").use {
            it.moveToFirst() shouldBe true
            it.getInt(0) shouldBe 1
            it.getInt(1) shouldBe 200
            it.getInt(2) shouldBe 1
        }
        db.query("SELECT date, mark FROM day_record").use { it.count shouldBe 2 }
        db.query("SELECT id FROM goal_rule").use { it.count shouldBe 2 }
        db.query("SELECT id FROM presence_session").use { it.count shouldBe 2 }
    }

    @Test
    fun version2DatabaseOpensAtVersion3WithAutomaticHolidaysOnAndDataKept() {
        val db = migrate(fromVersion = 2)

        db.version shouldBe 3
        db
            .query(
                "SELECT automaticHolidays, officeLatitude, notifyPresence, themeMode, colorSource, detectionWasOk " +
                    "FROM settings WHERE id = 1",
            ).use {
                it.moveToFirst() shouldBe true
                it.getInt(0) shouldBe 1
                it.getDouble(1) shouldBe -23.56
                it.getInt(2) shouldBe 0
                it.getString(3) shouldBe "LIGHT"
                it.getString(4) shouldBe "WALLPAPER"
                it.getInt(5) shouldBe 1
            }
        db.query("SELECT date, mark FROM day_record").use { it.count shouldBe 2 }
        db.query("SELECT id FROM goal_rule").use { it.count shouldBe 2 }
        db.query("SELECT id FROM presence_session").use { it.count shouldBe 2 }
    }

    private companion object {
        const val DB_NAME = "migration-test.db"
    }
}
