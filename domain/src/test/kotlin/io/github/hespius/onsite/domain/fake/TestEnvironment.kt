package io.github.hespius.onsite.domain.fake

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.policy.DailyPresencePolicy
import io.github.hespius.onsite.domain.service.ProgressService
import java.time.LocalDate
import java.time.LocalTime

/** Wires every domain service to in-memory fakes, like the app's composition root does with real adapters. */
class TestEnvironment(
    today: LocalDate = LocalDate.of(2026, 12, 16),
    time: LocalTime = LocalTime.of(8, 0),
    preferences: NotificationPreferences = NotificationPreferences(),
) {
    val clock = MutableClock.at(today, time)
    val days = InMemoryDayRecordRepository()
    val rules = InMemoryGoalRuleRepository()
    val sessions = InMemoryPresenceSessionRepository()
    val office = InMemoryOfficeRepository()
    val preferences = InMemoryPreferencesRepository(preferences)
    val notifier = RecordingNotifier()
    val publisher = RecordingProgressPublisher()
    val geofence = RecordingGeofenceRegistrar()
    val presencePolicy = DailyPresencePolicy()

    val progress = ProgressService(days, rules, publisher, clock)

    suspend fun eightPerMonth() = rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 8, cadence = Cadence.MONTHLY))
}
