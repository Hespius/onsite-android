# 3. Count a visit from summed sessions, not from a single dwell event

Date: 2026-12-16 · Status: accepted

## Context
Geofencing offers a `DWELL` transition, but it resets when the user leaves: going out for lunch after 50 minutes would lose the morning.

## Decision
Store every enter/exit as a `PresenceSession` and let `DailyPresencePolicy` sum the parts of the sessions that fall on a day. A day with ≥ 60 minutes becomes a visit. A session without an exit is closed at 23:59 of its day. Besides the exit event, the day is evaluated 62 minutes after entering (WorkManager), at midnight and when the app starts.

## Consequences
- The rule is a pure function, fully unit-tested (lunch breaks, midnight crossings, open sessions).
- Raw sessions are kept on the device, which also allows changing the minimum later.
