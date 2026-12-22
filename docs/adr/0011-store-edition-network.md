# 11. The Play Store edition may use the network for two things

Date: 2026-12-22 · Status: accepted

## Context
Two editions are planned, and neither is built yet:
- **GitHub:** complete and free, with no billing library, no analytics and no `INTERNET` permission.
- **Play Store:** a standard plan and a Pro plan.

Selling Pro on Google Play needs Google's billing library, which needs the network. The author also wants to learn which features people use.

## Decision
This amends [ADR 0005](0005-local-only-data.md). Only the Play Store edition may hold `INTERNET`, and only for two uses:
1. **Google Play Billing**, the library as Google ships it, including its own telemetry.
2. **Usage analytics** (Firebase Analytics). It stays off until the user accepts, and the user can turn it off again.

Analytics may send:
- screens and features used;
- the goal type (monthly or weekly);
- Pro screen and purchase events;
- an optional company name that the user types.

Analytics never sends visits, sessions, times, office location or notes. The company is never inferred from the location.

Firebase Analytics also collects technical data of its own: an app instance id, device model, country and its own "session" events (not our Sessions). This must be declared in the store form.

Apart from the items listed for analytics, all app data stays on the phone in both editions. An own server, ads, an account and cloud backup stay out.

Until the editions exist, the app keeps removing `INTERNET`.

## Consequences
- In the Play edition, Android no longer guarantees that no data leaves the phone. It depends on the code and its review.
- The store's data safety form and the privacy policy must declare both uses.
- A company name plus usage can identify people in a small company. So consent is asked first. We recommend reading results by company only for groups of 10 or more users.
- The in-app privacy texts and the README change when the Play edition is built. Today's texts are still true.
