# 10. Two plans, standard and Pro, enforced by the domain

Date: 2026-12-22 · Status: accepted

## Context
The author plans to sell a Pro plan on Google Play, and wants more Pro features to fit in later with little code. The GitHub build stays complete and free. Network use for billing is in [ADR 0011](0011-store-edition-network.md).

## Decision
- **Two plans:** `Plan.STANDARD` and `Plan.PRO`. Each `ProFeature` is an enum entry, and `Plan.includes(feature)` answers whether a plan has it. Standard includes none; Pro includes all, also those added later.
- **The domain enforces the gate, not only the UI.** A hidden button would still leave the feature reachable by another path, and the widget has no UI of ours.
  - `ProgressService` publishes an empty month on the standard plan.
  - `ManageAppearanceService` refuses to save a company color without the plan, and publishes the effective appearance.
  - `ApplyPlan` republishes progress and appearance when the plan changes. The app calls it at start.
- **Pro features today:**
  - `MONTH_WIDGET`: the whole month in the 4x2 widget. On standard, the widget shows the count over the full width. The widget adapter does not know about plans; `ObserveProgress` still returns the whole month.
  - `COMPANY_COLOR`: a custom seed color. The 8 presets and the wallpaper colors stay free.
  - `MONTHLY_REPORT`: the monthly report as a PDF to share. `ObserveMonthlyReportService` returns no data on standard. See [ADR 0012](0012-monthly-report-pdf.md).
- **A stored company color is kept on standard.** The app shows the default color with the same theme mode, the repository is not changed, and the color comes back with Pro, unless the user saves another preset or the wallpaper colors on the standard plan. This also holds after a theme-only change: saving only the theme mode on standard does not erase the stored color. Saving the default color keeps the stored one too, because the service cannot tell that choice from a theme-only change.
- **`PlanSource` emits at once** from a local value and never waits for the network. A store or network error never ends the flow: it falls back to the last known plan.
- **Publications run one at a time** (a lock in `ProgressService`), so the last one carries the latest data.
- **The GitHub build is always Pro** (`UnlockedPlanSource` in `:adapter:plan`). Test builds pick the plan by hand (`SwitchablePlanSource`, debug only). `PlanSource` is bound in `app/src/debug` and `app/src/release`, not in `AppModule.kt`.
- **No trial.** A local trial restarts on reinstall, and the standard plan already shows the app.
- **File backup, if it is built, stays free.**

Planned, not built:
- Product flavors `github` and `play`, with different application ids.
- Play Billing in a `:adapter:billing` module, bound in the `play` flavor (network use: [ADR 0011](0011-store-edition-network.md)).
- The purchase itself. Pro is not on sale.

## Consequences
- The repository is public and MIT. Anyone can build the full app, so the gate separates offers; it does not protect against copying.
- A new Pro feature needs three things: an entry in `ProFeature`, its gate in the use case, and its text on the Pro screen. The Pro screen lists every entry with an exhaustive `when`, so a missing text does not compile.
- Two editions are two apps (different ids). Data does not move between them without a backup.
