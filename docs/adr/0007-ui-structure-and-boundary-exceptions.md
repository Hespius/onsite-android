# 7. UI structure and accepted boundary exceptions

Date: 2026-12-21 · Status: accepted

## Decision
- Every screen is split into a **Route** and a **Screen**. The Route gets the ViewModel and the input ports, collects state and passes plain values and lambdas down. The Screen is stateless: it receives state and callbacks only, so it has a `@Preview` (dark and light, English and Portuguese) and can be tested without a ViewModel.
- UI strings live in one file per feature (`strings_home.xml`, `strings_goals.xml`, ...), in `res/values` and `res/values-pt`. Both languages carry the same keys.
- The UI reaches the domain through input ports only (ADR 0001). Three imports are accepted as exceptions and are the only ones the Konsist test allows:
  - `adapter.location.DeviceLocation` and `adapter.location.LocationPermissions`: both wrap Android APIs that need an `Activity` or `Context` (a one-shot location fix, runtime permission state). A port would only forward them, because they are tied to the UI's lifecycle.
  - `domain.policy.GoalSchedule`: a pure, stateless rule (which rule is in force). The UI needs it to mark the rule in force without a use case that only calls it.
- The widget and the notifications open the app with `onsite://` deep links (for example `onsite://settings/goals` and `onsite://settings/detection`). The adapters only build the link; navigation stays in `:app`, so they need no dependency on the UI.

## Consequences
- Previews and screen tests are cheap; ViewModels are tested with in-memory fakes of the input ports.
- A new boundary exception needs a new ADR and a change to the allowlist in `HexagonalArchitectureTest`.
- `CurrentLocation` (the one-shot location fix behind *Use my current location*) is bound in the `ui` package, by `CurrentLocationModule` in `ui/settings/office/DeviceCurrentLocation.kt`. It must never be bound again in `AppModule`: Hilt would report a duplicate binding.
