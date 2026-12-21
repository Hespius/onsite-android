# Glossary

The ubiquitous language of Onsite. Code, tests and docs use these words with exactly these meanings.

| Term | Meaning | In code |
|---|---|---|
| **Office** | The single place that counts as "on site": a point and a radius (50–1000 m). | `OfficeLocation` |
| **Session** | A stretch of time inside the office area, from an *enter* to an *exit* geofence transition. A session without an exit is closed at 23:59 of the day it started. | `PresenceSession` |
| **Time in office** | Sum of the parts of every session that fall on one calendar day. A lunch break does not reset it. | `DailyPresencePolicy.timeInOffice` |
| **Visit** (*ida*) | A calendar day with at least **60 minutes** of time in office, or one added by hand. At most one per day. Weekends count. | `DayMark.ATTENDED_*` |
| **Day mark** | What is known about one day: visit (automatic or manual), *removed by hand*, vacation, or day off. A day without a mark is just a day. Manual marks always win over detection. | `DayMark`, `DayRecord` |
| **Day off** (*folga*) | Holiday, sick leave, any other absence. Recorded only; it never changes the target. | `DayMark.ABSENCE` |
| **Vacation** (*férias*) | Days that lower the target of their period. | `DayMark.VACATION` |
| **Workday** | Monday to Friday. Holidays are *not* excluded (see ADR 0004). | `LocalDate.isWorkday` |
| **Period** | What a goal is measured over: a calendar **month**, or a Monday-to-Sunday **week**. | `Period.Month`, `Period.Week` |
| **Goal rule** | "*N* visits per month/week, from date *D* on". Rules never get edited in place; a new rule with a later date takes over. The one exception is a rule added on the same start date as an existing one: it replaces that rule (one rule per start date), keeping its identity. This corrects a typo; it never changes a period that an earlier rule governs. | `GoalRule` |
| **Rule in force** | The newest rule whose start date falls on or before the end of the period: a rule governs the *whole* period in which it starts. | `GoalSchedule.ruleFor` |
| **Base target** / **target** | The rule's *N*, and that number after the vacation adjustment. | `PeriodProgress.baseTarget` / `.target` |
| **Vacation adjustment** | `ceil(N × (workdays − vacation workdays) / workdays)`. Provisional until the company rule is confirmed. | `ProportionalVacationAdjustment` |
| **Progress** | Visits, target and what remains for one period. | `PeriodProgress` |
| **Snapshot** | What a glanceable surface shows: today's progress, the month's total, the last visit, the remaining workdays, the last week (the most recent completed work week, Monday to Friday, visited or not) and up to two previous periods, most recent first. | `ProgressSnapshot` |
| **Appearance** | Theme mode (dark, light or system) and color source (wallpaper on Android 12+, or a seed color). Shared by the app and the widget. | `Appearance` |
| **Behind schedule** | The visits still needed leave at most one spare workday in the period. Checked once per workday at a chosen time. | `BehindSchedulePolicy` |
| **Detection health** | Five checks that say whether visits can be detected: location, background location ("all the time"), notifications, unrestricted battery, and not paused by unused-app restrictions. | `DetectionHealth` |
| **Detection stopped** (*detecção parada*) | Location or background location fails, so no visit can be detected (`canDetect` is false). If only another item fails, detection is *at risk* (*em risco*). The alert fires only when `canDetect` goes from true to false. | `DetectionHealth.canDetect` |
| **Last visit** (*última ida*) | The most recent day with a visit, up to today, automatic or manual. | `ProgressSnapshot.lastVisit` |
| **Remaining workdays** (*dias úteis restantes*) | Workdays from the first day still available (today, if it has no visit) to the end of the period, minus vacation. | `ProgressSnapshot.remainingWorkdays` |
| **Last week** (*semana passada*) | The most recent completed work week (Monday to Friday): the previous week on workdays, the current week on Saturday and Sunday. | `ProgressSnapshot.lastWeek` |
