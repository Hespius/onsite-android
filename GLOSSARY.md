# Glossary

The ubiquitous language of Onsite. Code, tests and docs use these words with exactly these meanings.

| Term | Meaning | In code |
|---|---|---|
| **Office** | The single place that counts as "on site": a point and a radius (50–1000 m). | `OfficeLocation` |
| **Session** | A stretch of time inside the office area, from an *enter* to an *exit* geofence transition. A session without an exit is closed at 23:59 of the day it started. | `PresenceSession` |
| **Time in office** | Sum of the parts of every session that fall on one calendar day. A lunch break does not reset it. | `DailyPresencePolicy.timeInOffice` |
| **Visit** (*ida*) | A calendar day with at least **60 minutes** of time in office, or one added by hand. At most one per day. Weekends count. | `DayMark.ATTENDED_*` |
| **Day mark** | What is known about one day: visit (automatic or manual), *removed by hand*, vacation, or day off. A day without a mark is just a day. Manual marks always win over detection. | `DayMark`, `DayRecord` |
| **Day off** (*folga*) | Sick leave, any other absence, including a holiday marked by hand. It leaves the remaining workdays; it never changes the target. | `DayMark.ABSENCE` |
| **National holiday** (*feriado nacional*) | A Brazilian national holiday, calculated and never stored as a day mark. It leaves the remaining workdays when the setting is on (the default); it never changes the target, and a visit on it counts. Carnival, Corpus Christi and state or city holidays are not included: mark them as a day off. See ADR 0009. | `BrazilianHolidays`, `Holiday` |
| **Vacation** (*férias*) | Days that lower the target of their period. | `DayMark.VACATION` |
| **Workday** | Monday to Friday. Holidays are *not* excluded; they leave only the remaining workdays (see ADR 0009). | `LocalDate.isWorkday` |
| **Period** | What a goal is measured over: a calendar **month**, or a Monday-to-Sunday **week**. | `Period.Month`, `Period.Week` |
| **Goal rule** | "*N* visits per month/week, from date *D* on". Rules never get edited in place; a new rule with a later date takes over. The one exception is a rule added on the same start date as an existing one: it replaces that rule (one rule per start date), keeping its identity. This corrects a typo; it never changes a period that an earlier rule governs. | `GoalRule` |
| **Rule in force** | The newest rule whose start date falls on or before the end of the period: a rule governs the *whole* period in which it starts. | `GoalSchedule.ruleFor` |
| **Base target** / **target** | The rule's *N*, and that number after the vacation adjustment. | `PeriodProgress.baseTarget` / `.target` |
| **Vacation adjustment** | `ceil(N × (workdays − vacation workdays) / workdays)`. Provisional until the company rule is confirmed. | `ProportionalVacationAdjustment` |
| **Progress** | Visits, target and what remains for one period. | `PeriodProgress` |
| **Snapshot** | What a glanceable surface shows: today's progress, the month's total, the last visit, the remaining workdays, the last week (the most recent completed work week, Monday to Friday, visited or not), up to two previous periods, most recent first, and the days of the calendar month with their marks and holidays. The published snapshot carries the month only when the plan includes `MONTH_WIDGET`; on the standard plan it is empty. | `ProgressSnapshot` |
| **Appearance** | Theme mode (dark, light or system) and color source (wallpaper on Android 12+, or a seed color). Shared by the app and the widget. | `Appearance` |
| **Behind schedule** | The visits still needed leave at most one spare workday in the period, counted over the remaining workdays. Checked once per workday at a chosen time; it does not run on vacation, on a day off or, while the setting is on, on a national holiday. | `BehindSchedulePolicy` |
| **Detection health** | Five checks that say whether visits can be detected: location, background location ("all the time"), notifications, unrestricted battery, and not paused by unused-app restrictions. | `DetectionHealth` |
| **Detection stopped** (*detecção parada*) | Location or background location fails, so no visit can be detected (`canDetect` is false). If only another item fails, detection is *at risk* (*em risco*). The alert fires only when `canDetect` goes from true to false. | `DetectionHealth.canDetect` |
| **Last visit** (*última ida*) | The most recent day with a visit, up to today, automatic or manual. | `ProgressSnapshot.lastVisit` |
| **Remaining workdays** (*dias úteis restantes*) | Workdays from the first day still available (today, if it has no visit) to the end of the period, minus vacation, days off and, while the setting is on, national holidays. A day is subtracted once. | `ProgressSnapshot.remainingWorkdays` |
| **Last week** (*semana passada*) | The most recent completed work week (Monday to Friday): the previous week on workdays, the current week on Saturday and Sunday. | `ProgressSnapshot.lastWeek` |
| **Plan** | Which set of features the user has: standard or Pro. Not the same as an *edition*, which is a build of the app (GitHub or Play Store): the Play Store edition will have both plans. It comes from a local value and never waits for the network. The GitHub build is always Pro. See ADR 0010. | `Plan`, `PlanSource` |
| **Standard plan** | The plan with no Pro feature. Everything else works: detection, goals, calendar, notifications, the 8 preset colors and the wallpaper colors. | `Plan.STANDARD` |
| **Pro** | The plan that includes every Pro feature, also those added later. Not on sale yet. | `Plan.PRO` |
| **Pro feature** | A feature that only the Pro plan includes: the whole month in the large widget (`MONTH_WIDGET`), a custom company color (`COMPANY_COLOR`) and the monthly report (`MONTHLY_REPORT`). The domain enforces it. | `ProFeature`, `Plan.includes` |
| **Company color** | A custom seed color typed in hex. A Pro feature. On the standard plan it is kept but not shown, and it comes back with Pro, unless the user saves another preset or the wallpaper colors on the standard plan. The 8 presets are not company colors. | `ColorSource.Seed` outside `ColorSource.PRESETS` |
| **Monthly report** (*relatório do mês*) | A one-page A4 PDF summary of one calendar month, a Pro feature. It holds the visits (detected and added by hand), the goal and its outcome for each period, vacation, days off and national holidays. A period is the month or each whole week that touches it; when the goal changes from monthly to weekly mid-month, the month line and the weeks overlap. It leaves out times, sessions, the office location and radius, and visits removed by hand. It is made on the device and shared only when the person chooses, through the share sheet. See ADR 0012. | `MonthlyReport`, `ReportPeriod`, `ProFeature.MONTHLY_REPORT` |
