# Onsite

[![CI](https://github.com/Hespius/onsite-android/actions/workflows/ci.yml/badge.svg)](https://github.com/Hespius/onsite-android/actions/workflows/ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

**Counts your days at the office automatically, and shows the score on your home screen.**

Hybrid work policies say things like "8 days a month at the office" or "3 days a week". Onsite tracks that for you: a geofence notices when you are at the office, a day counts once you have spent an hour there, and a home-screen widget shows `5 / 8` the moment you unlock the phone.

[Leia em português](#português)

## Features

- **Automatic detection**: geofence enter/exit events; time inside is summed per day, so a lunch break does not reset it. One visit per day once it reaches 60 minutes.
- **Home**: a goal hero with the current period, tiles (last visit, remaining workdays), last week at a glance, previous periods and banners when something needs attention.
- **Home-screen widget**: responsive, from a compact 1x1 ring up to wide and large layouts. Shows progress, a bar, and "3 to go" or "Goal met ✓". The large widget also shows the whole month beside the progress: visits, vacation, days off and holidays (a Pro feature). When detection has stopped, tapping it opens the fix screen.
- **Goals that change over time**: dated rules, e.g. *8 per month* today and *3 per week* from 2028. Each period is judged by the rule of its time.
- **Vacation-aware**: vacation days lower the target proportionally. Days off and Brazilian national holidays do not lower it, but they leave the remaining workdays, which the "behind schedule" warning uses.
- **Calendar**: fix what detection missed, mark vacation ranges and days off, and see the national holidays; manual marks always win.
- **Goals**: add and review dated rules, with the rule in force highlighted.
- **Settings**: a detection status block and a **Detection** screen that lists each check (location, all-the-time location, notifications, battery, unused-app restrictions) with a *Fix* button per item, and explains why background location is needed. A switch turns the Brazilian national holidays on or off (on by default).
- **Appearance**: dark, light or follow the system; 8 presets; wallpaper colors on Android 12+; a custom company color in hex (a Pro feature).
- **Monthly report**: a one-page A4 PDF of a month, opened from the Calendar and made on the device. It shows visits, the goal and outcome per period, vacation, days off and national holidays. It has no times, sessions, office location or visits removed by hand. You choose whether to share it, through the Android share sheet (a Pro feature).
- **Standard and Pro**: everything in this list is in the standard plan, except the three Pro features: the whole month in the large widget, the company color and the monthly report. Pro is not on sale yet, and the GitHub build includes everything. See [ADR 0010](docs/adr/0010-standard-and-pro-plans.md).
- **First-run setup**: pick the office, read why background location is needed, and grant the permissions.
- **Gentle nudges**: a notification when a visit is registered, and a warning on workdays when the goal is at risk.
- **Private by design**: no internet permission, no account, no backup. The app never sends anything by itself, and your location history never leaves the phone. Only the monthly report can be shared, by you, when you want.
- English and Brazilian Portuguese.

## Architecture

Hexagonal (ports and adapters), enforced by Gradle modules and by architecture tests.

```mermaid
flowchart LR
    subgraph driving[Driving adapters]
        UI[":app<br/>Compose UI"]
        GEO[":adapter:location<br/>geofence receiver,<br/>workers"]
    end
    subgraph hexagon[":domain — pure Kotlin"]
        IN([input ports]) --> UC[use cases<br/>+ policies] --> OUT([output ports])
    end
    subgraph driven[Driven adapters]
        DB[":adapter:persistence<br/>Room"]
        W[":adapter:widget<br/>Glance"]
        N[":adapter:notification"]
        PL[":adapter:plan"]
        GR[":adapter:location<br/>geofence registrar"]
    end
    UI --> IN
    GEO --> IN
    OUT --> DB
    OUT --> W
    OUT --> N
    OUT --> PL
    OUT --> GR
```

| Module | Role |
|---|---|
| `:domain` | Models, policies (`DailyPresencePolicy`, `GoalSchedule`, `VacationAdjustment`, `BehindSchedulePolicy`, `BrazilianHolidays`), plans (`Plan`, `ProFeature`), input/output ports, use cases. **No Android, no DI framework.** |
| `:adapter:persistence` | Room database hidden behind `PersistenceAdapter`, which exposes only domain ports. |
| `:adapter:location` | Registers the office geofence; turns transitions into `RecordOfficeTransition` calls; restores the geofence after reboot. |
| `:adapter:widget` | Glance widget; `GlanceProgressPublisher` implements the `ProgressPublisher` port. |
| `:adapter:notification` | `AndroidNotifier` implements the `Notifier` port. |
| `:adapter:plan` | `UnlockedPlanSource` implements the `PlanSource` port: always Pro, for the GitHub build. Debug builds use a switchable source in `:app`. |
| `:app` | Composition root (Hilt modules), Compose UI, daily workers. |
| `:architecture-test` | Konsist rules: the domain imports no framework, adapters do not know each other, the UI only uses input ports. |
| `build-logic` | Gradle convention plugins shared by all modules. |

Design decisions are recorded in [`docs/adr`](docs/adr) and the domain language in [`GLOSSARY.md`](GLOSSARY.md).

## Tech stack

Kotlin 2.5 · Jetpack Compose + Material 3 · Glance · Room · Hilt · WorkManager · Coroutines/Flow · Play Services Location · `java.time`
Testing: JUnit 5 + Kotest assertions + Turbine (domain, test-first, with in-memory fakes instead of mocks), Robolectric (Room), Konsist (architecture).
Quality: ktlint, detekt, Android lint, GitHub Actions.

## Building

Requirements: Android Studio (or JDK 17+ and the Android SDK).

```bash
./gradlew test             # domain, adapters and architecture tests
./gradlew ktlintCheck detekt lint
./gradlew assembleDebug    # app/build/outputs/apk/debug/
```

Releases: pushing a `v*` tag builds a signed APK and attaches it to a GitHub release. Signing reads `ONSITE_KEYSTORE_FILE`, `ONSITE_KEYSTORE_PASSWORD`, `ONSITE_KEY_ALIAS` and `ONSITE_KEY_PASSWORD` from the environment, or from an untracked `keystore.properties` locally.

## Privacy

Onsite needs your location to work, so it was built to keep it:

- The app has **no `INTERNET` permission** (it is removed from the merged manifest), so it never sends anything by itself. The only way data leaves the phone is when you share a monthly report PDF, through the share sheet.
- Data lives only in the app's local database. Android cloud backup and device-to-device transfer are disabled.
- No account, no analytics, no ads.

## Setup on the phone

1. Install the APK from the latest release.
2. On first run the setup walks you through the office and permissions. Later: **Settings → Office**: at the office, tap *Use my current location* and adjust the radius.
3. **Settings → Detection**: allow location *all the time*, notifications and *unrestricted* battery use (important on Samsung).
4. **Goals**: add your rule, e.g. 8 per month.
5. Long-press the home screen → Widgets → **Onsite**.

---

## Português

**Conta automaticamente os dias em que você vai ao escritório e mostra o placar na tela inicial.**

Políticas de trabalho híbrido pedem coisas como "8 idas por mês" ou "3 por semana". O Onsite acompanha isso para você: uma geofence percebe quando você está no escritório, o dia conta depois de uma hora lá dentro, e um widget mostra `5 / 8` assim que você desbloqueia o celular.

### Funcionalidades

- **Detecção automática** por geofence: o tempo é somado ao longo do dia (sair para almoçar não zera), e com 60 minutos o dia vira uma ida. No máximo uma por dia; fins de semana também contam.
- **Início** com a meta em destaque, blocos (última ida, dias úteis restantes), a semana passada, períodos anteriores e avisos quando algo precisa de atenção.
- **Widget** responsivo na tela inicial, do anel compacto 1x1 até layouts largos e grandes, com progresso, barra e "faltam 3" ou "Meta batida ✓". O widget grande mostra também o mês inteiro ao lado do progresso: idas, férias, folgas e feriados (recurso Pro). Com a detecção parada, tocar nele abre a tela para corrigir.
- **Metas que mudam com o tempo**: regras com data de início, por exemplo *8 por mês* hoje e *3 por semana* a partir de 2028.
- **Férias** reduzem a meta proporcionalmente. Folgas e feriados nacionais não reduzem a meta, mas saem dos dias úteis restantes, que o aviso de meta em risco usa.
- **Calendário** para corrigir o que a detecção perdeu e marcar férias e folgas, e ver os feriados nacionais; marcações manuais sempre prevalecem.
- **Metas**: regras com data de início, com a regra em vigor destacada.
- **Ajustes** com o status da detecção e a tela **Detecção**, que lista cada item (localização, localização o tempo todo, notificações, bateria, restrições de apps não usados) com um botão **Corrigir** e explica por que a localização em segundo plano é necessária. Uma chave liga ou desliga os feriados nacionais (Brasil), ligada por padrão.
- **Aparência**: escuro, claro ou do sistema; 8 temas prontos; cores do papel de parede no Android 12+; cor da empresa em hexadecimal (recurso Pro).
- **Relatório do mês**: um PDF de uma página A4 com o resumo de um mês, aberto pelo Calendário e feito no próprio celular. Mostra idas, a meta e o resultado de cada período, férias, folgas e feriados nacionais. Não tem horários, sessões, local do escritório nem idas removidas à mão. Você decide se compartilha, pela tela de compartilhamento do Android (recurso Pro).
- **Padrão e Pro**: tudo nesta lista faz parte do plano padrão, exceto os três recursos Pro: o mês inteiro no widget grande, a cor da empresa e o relatório do mês. O Pro ainda não está à venda, e a versão do GitHub inclui tudo. Veja o [ADR 0010](docs/adr/0010-standard-and-pro-plans.md).
- **Configuração inicial**: escolha o escritório, entenda a localização em segundo plano e conceda as permissões.
- **Notificações** quando a ida é registrada e quando a meta está em risco.
- **Privacidade**: sem permissão de internet, sem conta, sem backup. O app nunca envia nada sozinho, e seu histórico de localização nunca sai do celular. Só o relatório do mês pode ser compartilhado, por você, quando quiser.

### Arquitetura

Hexagonal (portas e adaptadores), garantida por módulos Gradle e por testes de arquitetura com Konsist. O domínio é Kotlin puro, desenvolvido com TDD e testado com fakes em memória. As decisões estão em [`docs/adr`](docs/adr) e a linguagem do domínio em [`GLOSSARY.md`](GLOSSARY.md).

### Como compilar

```bash
./gradlew test assembleDebug
```

## License

[MIT](LICENSE)
