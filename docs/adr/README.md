# Architecture Decision Records

Short records of the decisions that shaped Onsite, in the format of Michael Nygard's ADRs.

| # | Decision |
|---|---|
| [0001](0001-hexagonal-architecture.md) | Hexagonal architecture with Gradle modules |
| [0002](0002-geofence-detection.md) | Detect presence with a geofence, not with the office Wi-Fi |
| [0003](0003-sessions-summed-per-day.md) | Count a visit from summed sessions, not from a single dwell event |
| [0004](0004-goal-rules-and-vacation.md) | Goals as dated rules; only vacation lowers a target |
| [0005](0005-local-only-data.md) | Data never leaves the phone |
| [0006](0006-framework-free-domain-and-hilt-at-the-edge.md) | Framework-free domain; Hilt only at the edges |
| [0007](0007-ui-structure-and-boundary-exceptions.md) | Stateless Route/Screen UI; the accepted UI boundary exceptions |
| [0008](0008-appearance-and-detection-health.md) | Appearance and detection health go through the domain |
| [0009](0009-national-holidays.md) | National holidays and days off leave the remaining workdays |
| [0010](0010-standard-and-pro-plans.md) | Two plans, standard and Pro, enforced by the domain |
| [0011](0011-store-edition-network.md) | The Play Store edition may use the network for billing and opt-in analytics |
| [0012](0012-monthly-report-pdf.md) | The monthly report is a one-page PDF, made on the device and shared by the person |
