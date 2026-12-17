# 1. Hexagonal architecture with Gradle modules

Date: 2026-12-16 · Status: accepted

## Context
Onsite is small, but its value is in rules (what counts as a visit, which goal applies, how vacation changes it) that must be easy to test and to change when the company policy changes. It is also a portfolio project, so the structure should be explicit and checkable.

## Decision
Ports and adapters, enforced by the build:

- `:domain` is a **pure Kotlin/JVM module**: models, policies, input ports (one interface per use case), output ports and their implementations. It cannot see Android at all.
- Every adapter is its own Android library depending only on `:domain`: `persistence` (Room), `location` (geofencing, driving), `widget` (Glance), `notification`.
- `:app` is the composition root plus the Compose UI, itself a driving adapter that talks to input ports only.
- `:architecture-test` uses Konsist to fail the build if a dependency points the wrong way.

## Consequences
- Domain tests run on the JVM in milliseconds, without Robolectric or an emulator.
- More modules and more interfaces than a typical small app; accepted for clarity.
- Room is hidden behind `PersistenceAdapter`, so even the composition root never sees a DAO.
