package io.github.hespius.onsite.adapter.persistence

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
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

    @Upsert
    suspend fun upsert(entity: SettingsEntity)
}

@Database(
    entities = [DayRecordEntity::class, GoalRuleEntity::class, PresenceSessionEntity::class, SettingsEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class OnsiteDatabase : RoomDatabase() {
    abstract fun dayRecordDao(): DayRecordDao

    abstract fun goalRuleDao(): GoalRuleDao

    abstract fun presenceSessionDao(): PresenceSessionDao

    abstract fun settingsDao(): SettingsDao

    companion object {
        fun create(context: Context): OnsiteDatabase = Room.databaseBuilder(context, OnsiteDatabase::class.java, "onsite.db").build()
    }
}
