# 5. Data never leaves the phone

Date: 2026-12-16 · Status: accepted, amended by [ADR 0011](0011-store-edition-network.md) and [ADR 0012](0012-monthly-report-pdf.md)

## Decision
All data lives in a local Room database. The merged manifest removes `INTERNET`; Android backup and device-to-device transfer are disabled. There is no account and no server.

## Consequences
- A location history is sensitive; this way there is nothing to leak.
- Changing phones means starting over (a CSV export is in the backlog).
- The planned Play Store edition may use the network for billing and opt-in analytics. See [ADR 0011](0011-store-edition-network.md). Until it exists, `INTERNET` stays removed.
- The one way out that the person starts is sharing the monthly report PDF through the share sheet. The app itself still sends nothing and has no `INTERNET` permission. See [ADR 0012](0012-monthly-report-pdf.md).
