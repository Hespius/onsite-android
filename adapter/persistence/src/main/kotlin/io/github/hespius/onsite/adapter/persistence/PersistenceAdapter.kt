package io.github.hespius.onsite.adapter.persistence

import android.content.Context
import io.github.hespius.onsite.domain.port.output.AppearanceRepository
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.DetectionStateRepository
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.HolidaySettingsRepository
import io.github.hespius.onsite.domain.port.output.OfficeRepository
import io.github.hespius.onsite.domain.port.output.PreferencesRepository
import io.github.hespius.onsite.domain.port.output.PresenceSessionRepository

/**
 * The persistence adapter seen from outside: domain ports only.
 * Room stays an implementation detail of this module.
 */
class PersistenceAdapter internal constructor(
    database: OnsiteDatabase,
) {
    constructor(context: Context) : this(OnsiteDatabase.create(context))

    val days: DayRecordRepository = RoomDayRecordRepository(database.dayRecordDao())
    val rules: GoalRuleRepository = RoomGoalRuleRepository(database.goalRuleDao())
    val sessions: PresenceSessionRepository = RoomPresenceSessionRepository(database.presenceSessionDao())
    val office: OfficeRepository = RoomOfficeRepository(database.settingsDao())
    val preferences: PreferencesRepository = RoomPreferencesRepository(database.settingsDao())
    val appearance: AppearanceRepository = RoomAppearanceRepository(database.settingsDao())
    val detection: DetectionStateRepository = RoomDetectionStateRepository(database.settingsDao())
    val holidaySettings: HolidaySettingsRepository = RoomHolidaySettingsRepository(database.holidaySettingsDao())
}
