# 6. Framework-free domain; Hilt only at the edges

Date: 2026-12-16 · Status: accepted

## Decision
The domain has no annotations. `:app` builds the domain services by hand in Hilt `@Module`s and binds every output port to its adapter there. Adapters that Android instantiates (broadcast receivers, workers) reach the input ports through Hilt `@EntryPoint`s instead of field injection.

## Consequences
- The domain can be reused or tested without any DI container.
- Wiring is explicit and readable in one file (`di/AppModule.kt`).
