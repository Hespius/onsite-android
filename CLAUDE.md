# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

Onsite is an Android app (Kotlin, min SDK 26) that counts office visits from geofence transitions and shows goal progress in a home-screen widget. Everything stays on the device: no `INTERNET` permission, no backup (ADR 0005). The app never sends anything by itself. The one way out is made by the person: sharing the monthly report PDF through the share sheet (ADR 0012). The planned Play Store edition is the only exception to the network rule: it may hold `INTERNET`, only for Play Billing and opt-in usage analytics, which never send visits, sessions, times, office location or notes; the analytics may include a company name that the person types (ADR 0011). It is not built yet: until then keep `INTERNET` removed, and never add it to the GitHub edition. Do not add any other network access or analytics, ads, an account, an own server or cloud backup.

## Commands

The CI in `.github/workflows/ci.yml` runs these checks, in this order, on JDK 21:

```bash
./gradlew ktlintCheck detekt   # formatting + static analysis (ktlintFormat fixes formatting)
./gradlew test                 # domain, adapter and architecture tests
./gradlew lint                 # Android lint
./gradlew assembleDebug        # app/build/outputs/apk/debug/
```

To run a single test:

```bash
# :domain and :architecture-test are JVM modules (JUnit 5)
./gradlew :domain:test --tests "io.github.hespius.onsite.domain.policy.GoalScheduleTest"
# Android modules (JUnit 4 + Robolectric) use the variant task
./gradlew :adapter:persistence:testDebugUnitTest --tests "*RoomRepositoriesTest"
```

To compile or format one source set only (every module has these tasks; `ktlintFormat` rewrites main **and** test sources):

```bash
./gradlew :domain:compileTestKotlin :app:compileDebugUnitTestKotlin    # test sources (JVM / Android module)
./gradlew :app:ktlintTestSourceSetFormat    # test files only (test-writer)
./gradlew :app:detekt                       # static analysis of one module, main and test sources
./gradlew :app:ktlintMainSourceSetFormat    # production files only (implementers)
```

Releases: pushing a `v*` tag makes `release.yml` build a signed APK. Signing reads the `ONSITE_KEYSTORE_*` environment variables, or the untracked `keystore.properties` file when building locally.

## Architecture

The app uses a hexagonal (ports and adapters) architecture. Gradle modules separate the layers, and Konsist rules in `architecture-test/.../HexagonalArchitectureTest.kt` enforce them. **A wrong-way dependency fails `./gradlew test`.**

- `:domain` is pure Kotlin. It can use only the stdlib, coroutines and `java.time`: no `android.*`, `androidx.*`, `dagger.*`, `javax.inject` or `com.google.*`, and **no DI annotations** (ADR 0006).
  - `model/` holds the models.
  - `policy/` holds pure rules: `DailyPresencePolicy`, `GoalSchedule`, `VacationAdjustment`, `BehindSchedulePolicy`, `BrazilianHolidays`, `ProgressCalculator`.
  - `port/input/` holds the use case interfaces, and `usecase/` their `*Service` implementations.
  - `port/output/` holds the interfaces that adapters implement.
  - `service/ProgressService` recalculates progress and publishes it. Use cases that change data call it.
- `:adapter:*` modules (`persistence` with Room, `location` with geofencing, `widget` with Glance, `notification`, `plan`) implement output ports. They may import only domain ports and models, never `usecase`/`service`, and never another adapter. Every output port must have an adapter implementation.
- `:app` is the composition root and the Compose UI. The UI may use only **input ports**, never use cases, output ports or persistence.
- `build-logic/convention` holds the convention plugins (`onsite.jvm.library`, `onsite.android.library`, compose, application). They set the SDK and Java 17 levels and apply ktlint and detekt to every module. Dependency versions are in `gradle/libs.versions.toml`.

Wiring: `app/.../di/AppModule.kt` is the only place where ports meet adapters, except `PlanSource`: it is bound in `app/src/debug` and `app/src/release` (`PlanSourceModule`). Domain services are built **by hand** in `@Provides` methods, so a new use case or a constructor change requires editing this file. Classes that Android instantiates (geofence broadcast receivers, WorkManager workers) cannot use constructor injection. They get input ports through Hilt `@EntryPoint`s instead (`LocationEntryPoint` in `:adapter:location`, `WorkEntryPoint` in `app/.../work/DailyWork.kt`).

Plans: the app has a standard plan and a Pro plan, and the domain enforces the gate (ADR 0010). A new Pro feature adds a `ProFeature` entry, its gate in the use case and its text on the Pro screen. In debug builds, switch plans with the second launcher icon, "Onsite plan" (the default is Pro); release builds are always Pro.

Monthly report (ADR 0012): `MonthlyReportCalculator` in the domain, gated by `ObserveMonthlyReportService` (`MONTHLY_REPORT`). The UI is in `app/.../ui/report/`: `ReportTexts` (wording, from `strings_report.xml`) and `ReportSummary` (outcomes) are shared by the PDF and the screen: change them there, not in one of the two. The report holds no times, sessions, office location or visits removed by hand. `ReportPdf.write` is not covered by the local tests (Robolectric has no `PdfDocument`): check it on a device or an emulator.

Main flows:
- A geofence transition reaches the receiver in `:adapter:location`, which calls `RecordOfficeTransition`. That stores a `PresenceSession`. `DailyPresencePolicy` sums the day's sessions, and the day becomes a visit at 60 minutes. Then `ProgressService` publishes a `ProgressSnapshot`, which `GlanceProgressPublisher` turns into a widget redraw.
- The daily workers in `:app/work` refresh progress at midnight and run the "behind schedule" check on workdays.

## Domain rules and conventions

- `GLOSSARY.md` defines the domain language (visit, session, day mark, rule in force, vacation adjustment, …). Code, tests and docs use these terms with exactly those meanings. Read it before changing domain logic, and update it when a term changes.
- `docs/adr/` records the decisions behind the non-obvious rules:
  - sessions are summed per day, not counted from a single dwell event;
  - goal rules are dated and never edited in place;
  - only vacation lowers a target; holidays and days off only leave the remaining workdays;
  - manual day marks always win over detection.

  Add a new ADR when a decision of that size changes.
- The domain is developed test-first. Tests use JUnit 5, Kotest assertions and Turbine, with **in-memory fakes instead of mocks** (`domain/src/test/.../fake/`). `TestEnvironment` wires every service to the fakes and fixes the clock at 2026-12-16 08:00. Time always comes from an injected `java.time.Clock`.
- `CheckDetection.observe()` is a `SharedFlow` with no value until the first check: combine it with `onStart { emit(...) }`, and its test fakes must not emit an initial value either.
- Compose UI tests run under Robolectric, whose default screen (320x470dp) is smaller than a phone. Set `@Config(qualifiers = "w411dp-h891dp")` and call `performScrollTo()` before asserting on content below the fold; never shrink a screen to fit the test. To check that a text is not cut, use `cutProblem` (`TextCut.kt`) with `@GraphicsMode(NATIVE)`, not `hasVisualOverflow`, which is also true for whole texts.
- Render or check the colors of a whole screen through the app's real root, `OnsiteTheme` + `OnsiteNavHost`, as `OnsiteTabContentColorTest` does: a screen on its own does not get the content color that the root provides.
- Widget tests render through `runWidgetTest` (`WidgetTestSupport.kt`), not `runGlanceAppWidgetUnitTest`, whose 2 s default timeout can be too short on a slow CI runner. Glance keeps only the first 10 children of a `Row` or `Column`, and its unit-test tree does not show the cut: check such layouts from the rendered `RemoteViews`, as `WidgetSegmentBarRenderTest` does.
- Widget fit tests paint at both densities in `testDensities` (160 and 420 dpi, `WidgetTestSupport.kt`): at 160 dpi a dp equals a pixel, which hides px/dp mistakes. To look at the widget, run `ONSITE_WIDGET_RENDERS=1 ./gradlew :adapter:widget:testDebugUnitTest --tests "*WidgetRenderDumpTest" --rerun`; the PNGs go to `adapter/widget/build/widget-renders/`, and the test's KDoc lists the options (font scale, language, density, seed color). To look at the app's screens, run `ONSITE_SCREEN_RENDERS=1 ./gradlew :app:testDebugUnitTest --tests "*ScreenRenderDumpTest" --rerun`; the PNGs go to `app/build/screen-renders/`.
- Source and resource files are UTF-8 with LF line endings (`ResourceEncodingTest` guards the strings). On Windows, scripts that write files must set the encoding and newline explicitly (Python: `encoding="utf-8", newline="\n"`).
- The Room schema is exported to `adapter/persistence/schemas/`. A schema change needs a version bump and a migration.
- UI strings exist in English (`res/values`) and Brazilian Portuguese (`res/values-pt`) in `:app`, `:adapter:widget` and `:adapter:notification`. Add every new string to both.
