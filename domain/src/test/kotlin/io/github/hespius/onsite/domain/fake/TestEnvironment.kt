package io.github.hespius.onsite.domain.fake

import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.model.NotificationPreferences
import io.github.hespius.onsite.domain.policy.DailyPresencePolicy
import io.github.hespius.onsite.domain.service.ProgressService
import io.github.hespius.onsite.domain.usecase.ApplyPlanService
import io.github.hespius.onsite.domain.usecase.CheckDetectionService
import io.github.hespius.onsite.domain.usecase.ManageAppearanceService
import io.github.hespius.onsite.domain.usecase.ManageHolidaysService
import io.github.hespius.onsite.domain.usecase.ObserveMonthlyReportService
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
    val appearances = InMemoryAppearanceRepository()
    val appearancePublisher = RecordingAppearancePublisher()
    val probe = FakeDetectionProbe()
    val detectionState = InMemoryDetectionStateRepository()
    val detectionPublisher = RecordingDetectionPublisher()
    val detectionAlerter = RecordingDetectionAlerter()
    val holidaySettings = InMemoryHolidaySettingsRepository()
    val plans = InMemoryPlanSource()
    val presencePolicy = DailyPresencePolicy()

    val manageAppearance = ManageAppearanceService(appearances, appearancePublisher, plans)
    val checkDetection = CheckDetectionService(probe, detectionState, detectionPublisher, detectionAlerter, office, geofence)
    val progress = ProgressService(days, rules, holidaySettings, plans, publisher, clock)
    val manageHolidays = ManageHolidaysService(holidaySettings, progress)
    val applyPlan = ApplyPlanService(plans, progress, manageAppearance)
    val observeMonthlyReport = ObserveMonthlyReportService(days, rules, holidaySettings, plans, clock)

    suspend fun eightPerMonth() = rules.save(GoalRule(effectiveFrom = LocalDate.of(2026, 1, 1), target = 8, cadence = Cadence.MONTHLY))
}
