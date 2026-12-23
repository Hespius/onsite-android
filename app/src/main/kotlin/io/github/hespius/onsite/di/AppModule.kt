package io.github.hespius.onsite.di

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.hespius.onsite.adapter.location.AndroidDetectionProbe
import io.github.hespius.onsite.adapter.location.PlayServicesGeofenceRegistrar
import io.github.hespius.onsite.adapter.notification.AndroidNotifier
import io.github.hespius.onsite.adapter.persistence.PersistenceAdapter
import io.github.hespius.onsite.adapter.widget.GlanceProgressPublisher
import io.github.hespius.onsite.domain.policy.DailyPresencePolicy
import io.github.hespius.onsite.domain.port.input.ApplyPlan
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.CheckSchedule
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.EditDay
import io.github.hespius.onsite.domain.port.input.ManageAppearance
import io.github.hespius.onsite.domain.port.input.ManageGoalRules
import io.github.hespius.onsite.domain.port.input.ManageHolidays
import io.github.hespius.onsite.domain.port.input.ManagePreferences
import io.github.hespius.onsite.domain.port.input.ObserveDays
import io.github.hespius.onsite.domain.port.input.ObserveMonthlyReport
import io.github.hespius.onsite.domain.port.input.ObservePlan
import io.github.hespius.onsite.domain.port.input.ObserveProgress
import io.github.hespius.onsite.domain.port.input.RecordOfficeTransition
import io.github.hespius.onsite.domain.port.input.RefreshProgress
import io.github.hespius.onsite.domain.port.output.AppearancePublisher
import io.github.hespius.onsite.domain.port.output.AppearanceRepository
import io.github.hespius.onsite.domain.port.output.DayRecordRepository
import io.github.hespius.onsite.domain.port.output.DetectionAlerter
import io.github.hespius.onsite.domain.port.output.DetectionProbe
import io.github.hespius.onsite.domain.port.output.DetectionPublisher
import io.github.hespius.onsite.domain.port.output.DetectionStateRepository
import io.github.hespius.onsite.domain.port.output.GeofenceRegistrar
import io.github.hespius.onsite.domain.port.output.GoalRuleRepository
import io.github.hespius.onsite.domain.port.output.HolidaySettingsRepository
import io.github.hespius.onsite.domain.port.output.Notifier
import io.github.hespius.onsite.domain.port.output.OfficeRepository
import io.github.hespius.onsite.domain.port.output.PlanSource
import io.github.hespius.onsite.domain.port.output.PreferencesRepository
import io.github.hespius.onsite.domain.port.output.PresenceSessionRepository
import io.github.hespius.onsite.domain.port.output.ProgressPublisher
import io.github.hespius.onsite.domain.service.ProgressService
import io.github.hespius.onsite.domain.usecase.ApplyPlanService
import io.github.hespius.onsite.domain.usecase.CheckDetectionService
import io.github.hespius.onsite.domain.usecase.CheckScheduleService
import io.github.hespius.onsite.domain.usecase.ConfigureOfficeService
import io.github.hespius.onsite.domain.usecase.EditDayService
import io.github.hespius.onsite.domain.usecase.ManageAppearanceService
import io.github.hespius.onsite.domain.usecase.ManageGoalRulesService
import io.github.hespius.onsite.domain.usecase.ManageHolidaysService
import io.github.hespius.onsite.domain.usecase.ManagePreferencesService
import io.github.hespius.onsite.domain.usecase.ObserveDaysService
import io.github.hespius.onsite.domain.usecase.ObserveMonthlyReportService
import io.github.hespius.onsite.domain.usecase.ObservePlanService
import io.github.hespius.onsite.domain.usecase.ObserveProgressService
import io.github.hespius.onsite.domain.usecase.RecordOfficeTransitionService
import io.github.hespius.onsite.ui.report.PdfReportExporter
import io.github.hespius.onsite.ui.report.ReportExporter
import io.github.hespius.onsite.ui.report.ReportPdf
import io.github.hespius.onsite.ui.report.ReportShare
import java.time.Clock
import javax.inject.Singleton

/**
 * Composition root: the only place where driven ports meet their adapters.
 * The domain itself carries no framework annotations, so its services are built here by hand.
 */
@Module
@InstallIn(SingletonComponent::class)
object InfrastructureModule {
    @Provides
    fun context(
        @ApplicationContext context: Context,
    ): Context = context

    @Provides
    @Singleton
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    fun persistence(context: Context): PersistenceAdapter = PersistenceAdapter(context)

    @Provides fun days(p: PersistenceAdapter): DayRecordRepository = p.days

    @Provides fun rules(p: PersistenceAdapter): GoalRuleRepository = p.rules

    @Provides fun sessions(p: PersistenceAdapter): PresenceSessionRepository = p.sessions

    @Provides fun office(p: PersistenceAdapter): OfficeRepository = p.office

    @Provides fun preferences(p: PersistenceAdapter): PreferencesRepository = p.preferences

    @Provides fun appearance(p: PersistenceAdapter): AppearanceRepository = p.appearance

    @Provides fun detectionState(p: PersistenceAdapter): DetectionStateRepository = p.detection

    @Provides fun detectionProbe(context: Context): DetectionProbe = AndroidDetectionProbe(context)
}

@Module
@InstallIn(SingletonComponent::class)
interface OutputPortModule {
    @Binds fun geofence(impl: PlayServicesGeofenceRegistrar): GeofenceRegistrar

    @Binds fun notifier(impl: AndroidNotifier): Notifier

    @Binds fun detectionAlerter(impl: AndroidNotifier): DetectionAlerter

    @Binds fun publisher(impl: GlanceProgressPublisher): ProgressPublisher

    @Binds fun appearancePublisher(impl: GlanceProgressPublisher): AppearancePublisher

    @Binds fun detectionPublisher(impl: GlanceProgressPublisher): DetectionPublisher
}

@Module
@InstallIn(SingletonComponent::class)
object InputPortModule {
    @Provides
    @Singleton
    fun progressService(
        days: DayRecordRepository,
        rules: GoalRuleRepository,
        holidaySettings: HolidaySettingsRepository,
        plans: PlanSource,
        publisher: ProgressPublisher,
        clock: Clock,
    ) = ProgressService(days, rules, holidaySettings, plans, publisher, clock)

    @Provides fun refreshProgress(progress: ProgressService): RefreshProgress = progress

    @Provides
    fun recordOfficeTransition(
        sessions: PresenceSessionRepository,
        days: DayRecordRepository,
        preferences: PreferencesRepository,
        notifier: Notifier,
        progress: ProgressService,
        clock: Clock,
    ): RecordOfficeTransition = RecordOfficeTransitionService(sessions, days, preferences, notifier, progress, DailyPresencePolicy(), clock)

    @Provides fun observeProgress(progress: ProgressService): ObserveProgress = ObserveProgressService(progress)

    @Provides fun observeDays(days: DayRecordRepository): ObserveDays = ObserveDaysService(days)

    @Provides
    fun observeMonthlyReport(
        days: DayRecordRepository,
        rules: GoalRuleRepository,
        holidaySettings: HolidaySettingsRepository,
        plans: PlanSource,
        clock: Clock,
    ): ObserveMonthlyReport = ObserveMonthlyReportService(days, rules, holidaySettings, plans, clock)

    @Provides
    fun editDay(
        days: DayRecordRepository,
        progress: ProgressService,
        clock: Clock,
    ): EditDay = EditDayService(days, progress, clock)

    @Provides
    fun manageGoalRules(
        rules: GoalRuleRepository,
        progress: ProgressService,
    ): ManageGoalRules = ManageGoalRulesService(rules, progress)

    @Provides
    fun configureOffice(
        office: OfficeRepository,
        geofence: GeofenceRegistrar,
    ): ConfigureOffice = ConfigureOfficeService(office, geofence)

    @Provides fun managePreferences(preferences: PreferencesRepository): ManagePreferences = ManagePreferencesService(preferences)

    @Provides
    fun checkSchedule(
        days: DayRecordRepository,
        preferences: PreferencesRepository,
        holidaySettings: HolidaySettingsRepository,
        notifier: Notifier,
        progress: ProgressService,
        clock: Clock,
    ): CheckSchedule = CheckScheduleService(days, preferences, holidaySettings, notifier, progress, clock)
}

@Module
@InstallIn(SingletonComponent::class)
object DetectionAndAppearanceModule {
    // Singleton: ApplyPlanService needs its publish(), which is not on the input port, so both share this instance.
    @Provides
    @Singleton
    fun manageAppearanceService(
        repository: AppearanceRepository,
        publisher: AppearancePublisher,
        plans: PlanSource,
    ): ManageAppearanceService = ManageAppearanceService(repository, publisher, plans)

    @Provides fun manageAppearance(service: ManageAppearanceService): ManageAppearance = service

    // Singleton: its replayed observe() flow and its Mutex must be shared by every caller.
    @Provides
    @Singleton
    fun checkDetection(
        probe: DetectionProbe,
        state: DetectionStateRepository,
        publisher: DetectionPublisher,
        alerter: DetectionAlerter,
        office: OfficeRepository,
        geofence: GeofenceRegistrar,
    ): CheckDetection = CheckDetectionService(probe, state, publisher, alerter, office, geofence)
}

@Module
@InstallIn(SingletonComponent::class)
object HolidayModule {
    @Provides fun holidaySettings(p: PersistenceAdapter): HolidaySettingsRepository = p.holidaySettings

    @Provides
    fun manageHolidays(
        settings: HolidaySettingsRepository,
        progress: ProgressService,
    ): ManageHolidays = ManageHolidaysService(settings, progress)
}

@Module
@InstallIn(SingletonComponent::class)
object PlanModule {
    @Provides fun observePlan(plans: PlanSource): ObservePlan = ObservePlanService(plans)

    @Provides
    fun applyPlan(
        plans: PlanSource,
        progress: ProgressService,
        appearance: ManageAppearanceService,
    ): ApplyPlan = ApplyPlanService(plans, progress, appearance)
}

@Module
@InstallIn(SingletonComponent::class)
object ReportModule {
    @Provides
    fun reportExporter(context: Context): ReportExporter = PdfReportExporter(ReportPdf(context), ReportShare(context))
}
