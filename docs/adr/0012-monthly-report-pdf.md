# 12. The monthly report is a one-page PDF, made on the device and shared by the person

Date: 2026-12-23 · Status: accepted

## Context
People who follow a hybrid policy may need to show a month of visits to someone else. The report must print well and look the same on every phone. It must not add a library or a permission, and it must not break [ADR 0005](0005-local-only-data.md): the app sends nothing by itself.

## Decision
This amends [ADR 0005](0005-local-only-data.md) in one point: a way out of the phone that only the person starts.
- **A Pro feature.** `ProFeature.MONTHLY_REPORT`. `ObserveMonthlyReportService` returns `Locked`, with no data, on the standard plan; it does not even read the days, rules or holiday setting. The Calendar opens the report of the month shown (on standard, it opens the Pro screen). A month after the current one is refused: the Calendar entry is disabled for it on Pro, and the use case refuses it too. See [ADR 0010](0010-standard-and-pro-plans.md).
- **A one-page A4 PDF**, drawn on the device with `android.graphics.pdf.PdfDocument`. A PDF prints well and has a fixed look. It needs no new library and no permission.
- **Shared only by an action of the person**, through the Android share sheet. The app never sends the file anywhere. What happens after the person picks an app is outside the app.
- **What it holds:** visits of the month (detected, and added by hand), the goal and its outcome for each period, vacation, days off and national holidays (while the holiday setting is on). A week line also lists its visit days in the neighbouring month.
- **What it leaves out:** times, sessions, the office location and radius, and visits removed by hand. `MonthlyReport` has no field for them.
- **The file lives only in `cache/reports`.** Before a new report is written, older ones are deleted. The chosen app gets read-only access to that one file, through a private `FileProvider`. The system may clear the cache at any time.

## Consequences
- The goal numbers are those of Home (`ProgressCalculator`, with every record, so vacation planned after today lowers the target).
- When the goal changes from monthly to weekly in the middle of a month, the month line and the weeks overlap on purpose. Each line covers its whole period, also days outside the month.
- The page is drawn at a fixed size, not from a layout that follows the screen. Day names and month names come from string resources, not from the locale, so they read the same on every Android version. Every new string needs English and Portuguese.
- The screen preview and the PDF share the texts and the summary (`ReportTexts`, `ReportSummary`), so they say the same.
- `PdfDocument` does not run under Robolectric: the tests of `ReportPdf.write` are skipped there. Any change to it needs a check on a device or an emulator.
- Once the person shares the PDF, it holds their visit days, and the app cannot take it back.
- The Play Store edition ([ADR 0011](0011-store-edition-network.md)) sends no report: analytics never carry visits, and the report is never uploaded. Sharing by the person works the same in both editions.
