# 8. Appearance and detection health go through the domain

Date: 2026-12-21 · Status: accepted

## Decision
- **Appearance** (theme mode dark, light or system, and a color source: wallpaper or a seed color) is a domain model with its own input port, output ports (repository, publisher) and service. Saving it persists it and publishes it, so the widget adapter receives it without the UI knowing the widget exists.
- **Detection health** has five items: location, background location ("all the time"), notifications, unrestricted battery, and "not paused" (the unused-app restrictions that pause apps). It is also a domain model, fed by a probe port that an adapter implements. The service publishes it to the widget, saves the last known state, and asks an alerter port for a notification.
- The alert fires only when `canDetect` goes from true to false, never twice in a row. When it becomes true again, the geofence is registered again.
- **Detection stopped vs at risk.** The status block turns orange when any of the five items fails. The title is "Detection stopped" only when location or background location fails (`canDetect` is false); otherwise it is "Detection at risk".
- **Default appearance.** Dark theme with seed `#B8F28B` uses the hand-made dark tokens of the design. Any other seed, and the light theme, use a scheme generated from the seed (material-kolor).
- **Remaining workdays** use the rule of the behind-schedule check: workdays from the first day still available (today, if it has no visit) to the end of the period, minus vacation. The rule lives in one place and both features use it. Days off and national holidays also leave this count, see [ADR 0009](0009-national-holidays.md).
- **Fonts** are bundled as resources (`res/font`). Downloadable fonts need the network and would break ADR 0005. Glance cannot use custom fonts, so the widget uses the system sans.

## Consequences
- The widget and notification adapters get appearance and health through ports, and the Konsist rules still hold.
- The app has no `INTERNET` permission and ships the font files (a few hundred KB).
- The Room schema gains columns for appearance and the last known detection state (a version bump with a migration).
- The bundled fonts stay in the Play Store edition too, even though it may hold `INTERNET` for other uses ([ADR 0011](0011-store-edition-network.md)).
