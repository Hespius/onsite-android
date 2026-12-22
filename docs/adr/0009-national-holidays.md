# 9. National holidays leave the remaining workdays

Date: 2026-12-22 · Status: accepted

## Context
Holidays and days off did not change the count of remaining workdays, so on a week with a holiday the app and the widget promised more days than the user had. ADR 0004 keeps holidays out of the target, and that does not change. What was missing is a more honest count of the days still available.

## Decision
- **Remaining workdays** leave out vacation, days off (`DayMark.ABSENCE`) and Brazilian national holidays. A day is subtracted once, however many reasons it has. The app, the widget and the behind-schedule check share this one count (`BehindSchedulePolicy.remainingWorkdays`).
- **Targets do not change.** Only vacation lowers a target. The vacation formula and its denominator (all Monday-to-Friday workdays of the period) stay as in ADR 0004.
- **Workday** stays Monday to Friday. Holidays leave only the remaining count.
- **The behind-schedule check does not run** on vacation, on a day off or, while the setting is on, on a national holiday.
- **A visit on a holiday counts.** A manual mark or a detected visit wins the calendar look over the holiday.
- **Holidays are calculated, never stored.** `BrazilianHolidays` returns them for any year. They are not saved as a `DayRecord`: `RecordOfficeTransition` skips days that already have a record, so a stored holiday would block detection.
- **The setting is on by default** and can be turned off in Settings ("National holidays (Brazil)"), right below Goals. It sits behind `ManageHolidays` and `HolidaySettingsRepository`. The device region was rejected as the default: a phone in Brazil set to English (US) would silently count holidays again.
- **Which holidays.** The list is national only:
  - Lei 662/1949, as amended by Lei 10.607/2002: 1 Jan, 21 Apr, 1 May, 7 Sep, 2 Nov, 15 Nov and 25 Dec.
  - Lei 6.802/1980: 12 Oct.
  - Lei 14.759/2023: 20 Nov, national since 2024.
  - Good Friday is in none of these laws. Lei 9.093/1995 treats it as a religious holiday that municipalities declare. The yearly federal ordinance does list it among the national holidays (for 2026, Portaria MGI 11.460/2025), so the app includes it. Its date comes from Easter.
- **Not listed.** Carnival and Corpus Christi are optional days (*ponto facultativo*). State and municipal holidays vary by place. The user marks all of these by hand as days off.

## Consequences
- Lower counts make the behind-schedule warning come earlier.
- A single holiday cannot be put back into the count. The only way is to turn all holidays off.
- A change of law (a new national holiday, or a removed one) needs an app update.
- No new data is stored apart from the setting, and no network is needed (ADR 0005).
