package io.github.hespius.onsite.adapter.persistence

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

// Persistence model. Kept separate from the domain model on purpose: dates are stored as
// ISO strings / epoch millis and enums by name, so the schema never depends on domain classes.

@Entity(tableName = "day_record")
data class DayRecordEntity(
    @PrimaryKey val date: String,
    val mark: String,
)

@Entity(tableName = "goal_rule")
data class GoalRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val effectiveFrom: String,
    val target: Int,
    val cadence: String,
)

@Entity(tableName = "presence_session")
data class PresenceSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val enteredAtMillis: Long,
    val exitedAtMillis: Long?,
)

/** Single-row table holding the office location and notification preferences. */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,
    val officeLatitude: Double? = null,
    val officeLongitude: Double? = null,
    val officeRadiusMeters: Int? = null,
    val notifyPresence: Boolean = true,
    val notifyBehindSchedule: Boolean = true,
    val behindScheduleMinuteOfDay: Int = DEFAULT_CHECK_MINUTE_OF_DAY,
    @ColumnInfo(defaultValue = "DARK") val themeMode: String = "DARK",
    @ColumnInfo(defaultValue = "SEED") val colorSource: String = "SEED",
    @ColumnInfo(defaultValue = "NULL") val seedArgb: Int? = null,
    @ColumnInfo(defaultValue = "0") val detectionWasOk: Boolean = false,
    @ColumnInfo(defaultValue = "1") val automaticHolidays: Boolean = true,
) {
    companion object {
        const val SINGLETON_ID = 1
        const val DEFAULT_CHECK_MINUTE_OF_DAY = 540 // 09:00
    }
}

@Dao
interface DayRecordDao {
    @Query("SELECT * FROM day_record ORDER BY date")
    fun observeAll(): Flow<List<DayRecordEntity>>

    @Query("SELECT * FROM day_record ORDER BY date")
    suspend fun getAll(): List<DayRecordEntity>

    @Query("SELECT * FROM day_record WHERE date = :date")
    suspend fun get(date: String): DayRecordEntity?

    @Upsert
    suspend fun upsert(entity: DayRecordEntity)

    @Query("DELETE FROM day_record WHERE date = :date")
    suspend fun delete(date: String)
}

@Dao
interface GoalRuleDao {
    @Query("SELECT * FROM goal_rule ORDER BY effectiveFrom")
    fun observeAll(): Flow<List<GoalRuleEntity>>

    @Query("SELECT * FROM goal_rule ORDER BY effectiveFrom")
    suspend fun getAll(): List<GoalRuleEntity>

    @Upsert
    suspend fun upsert(entity: GoalRuleEntity)

    @Query("DELETE FROM goal_rule WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface PresenceSessionDao {
    @Query("SELECT * FROM presence_session WHERE exitedAtMillis IS NULL ORDER BY enteredAtMillis DESC LIMIT 1")
    suspend fun open(): PresenceSessionEntity?

    @Upsert
    suspend fun upsert(entity: PresenceSessionEntity)

    @Query(
        "SELECT * FROM presence_session WHERE enteredAtMillis < :toMillis AND (exitedAtMillis IS NULL OR exitedAtMillis > :fromMillis) " +
            "ORDER BY enteredAtMillis",
    )
    suspend fun overlapping(
        fromMillis: Long,
        toMillis: Long,
    ): List<PresenceSessionEntity>
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = 1")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = 1")
    suspend fun get(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: SettingsEntity): Long

    @Query("UPDATE settings SET officeLatitude = :latitude, officeLongitude = :longitude, officeRadiusMeters = :radius WHERE id = 1")
    suspend fun updateOffice(
        latitude: Double?,
        longitude: Double?,
        radius: Int?,
    )

    @Query(
        "UPDATE settings SET notifyPresence = :presence, notifyBehindSchedule = :behind, " +
            "behindScheduleMinuteOfDay = :minuteOfDay WHERE id = 1",
    )
    suspend fun updatePreferences(
        presence: Boolean,
        behind: Boolean,
        minuteOfDay: Int,
    )

    @Query("UPDATE settings SET themeMode = :themeMode, colorSource = :colorSource, seedArgb = :seedArgb WHERE id = 1")
    suspend fun updateAppearance(
        themeMode: String,
        colorSource: String,
        seedArgb: Int?,
    )

    @Query("UPDATE settings SET detectionWasOk = :wasOk WHERE id = 1")
    suspend fun updateDetection(wasOk: Boolean)

    // Each save is one transaction of targeted statements: a concurrent save of another
    // column group can never be overwritten by a stale read-modify-write.
    @Transaction
    suspend fun saveOffice(
        latitude: Double,
        longitude: Double,
        radius: Int,
    ) {
        insertIfAbsent(SettingsEntity())
        updateOffice(latitude, longitude, radius)
    }

    @Transaction
    suspend fun savePreferences(
        presence: Boolean,
        behind: Boolean,
        minuteOfDay: Int,
    ) {
        insertIfAbsent(SettingsEntity())
        updatePreferences(presence, behind, minuteOfDay)
    }

    @Transaction
    suspend fun saveAppearance(
        themeMode: String,
        colorSource: String,
        seedArgb: Int?,
    ) {
        insertIfAbsent(SettingsEntity())
        updateAppearance(themeMode, colorSource, seedArgb)
    }

    @Transaction
    suspend fun saveDetection(wasOk: Boolean) {
        insertIfAbsent(SettingsEntity())
        updateDetection(wasOk)
    }
}

/** Targeted access to the automatic holidays column of the settings row. */
@Dao
interface HolidaySettingsDao {
    @Query("SELECT automaticHolidays FROM settings WHERE id = 1")
    fun observe(): Flow<Boolean?>

    @Query("SELECT automaticHolidays FROM settings WHERE id = 1")
    suspend fun get(): Boolean?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(entity: SettingsEntity): Long

    @Query("UPDATE settings SET automaticHolidays = :enabled WHERE id = 1")
    suspend fun update(enabled: Boolean)

    @Transaction
    suspend fun save(enabled: Boolean) {
        insertIfAbsent(SettingsEntity())
        update(enabled)
    }
}

@Database(
    entities = [DayRecordEntity::class, GoalRuleEntity::class, PresenceSessionEntity::class, SettingsEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class OnsiteDatabase : RoomDatabase() {
    abstract fun dayRecordDao(): DayRecordDao

    abstract fun goalRuleDao(): GoalRuleDao

    abstract fun presenceSessionDao(): PresenceSessionDao

    abstract fun settingsDao(): SettingsDao

    abstract fun holidaySettingsDao(): HolidaySettingsDao

    companion object {
        val MIGRATION_1_2: Migration =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE settings ADD COLUMN themeMode TEXT NOT NULL DEFAULT 'DARK'")
                    db.execSQL("ALTER TABLE settings ADD COLUMN colorSource TEXT NOT NULL DEFAULT 'SEED'")
                    db.execSQL("ALTER TABLE settings ADD COLUMN seedArgb INTEGER DEFAULT NULL")
                    db.execSQL("ALTER TABLE settings ADD COLUMN detectionWasOk INTEGER NOT NULL DEFAULT 0")
                }
            }

        val MIGRATION_2_3: Migration =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE settings ADD COLUMN automaticHolidays INTEGER NOT NULL DEFAULT 1")
                }
            }

        fun create(context: Context): OnsiteDatabase =
            Room
                .databaseBuilder(context, OnsiteDatabase::class.java, "onsite.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
