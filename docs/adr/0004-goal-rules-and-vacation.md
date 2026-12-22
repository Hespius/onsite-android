# 4. Goals as dated rules; only vacation lowers a target

Date: 2026-12-16 · Status: accepted (vacation formula provisional)

## Context
Today the goal is 8 visits per month; from 2028 it will be 3 per week. Vacation should lower the goal; holidays and other days off should not.

## Decision
- A goal is a `GoalRule(effectiveFrom, target, cadence)`. The rule in force for a day is the newest one that starts on or before the end of that day's period, so a new rule already governs the period in which it starts. Past periods keep being judged by the rule of their time.
- Vacation adjustment: `ceil(target × (workdays − vacation workdays) / workdays)`, with workdays = Monday–Friday. It sits behind the `VacationAdjustment` interface because the company rule still has to be confirmed.
- Weekend visits count toward the goal.
- Holidays and days off never lower a target. They do leave the count of remaining workdays, see [ADR 0009](0009-national-holidays.md).

## Consequences
- Switching to the weekly goal in 2028 is data, not code.
- Changing the vacation formula is one new class plus its tests.
- Rules are never edited in place, with one exception: `ManageGoalRules.add` on a start date that already has a rule replaces it (one rule per start date). Changing the target of a date that is already taken is a correction, not a new rule; it still never alters periods governed by earlier rules.
