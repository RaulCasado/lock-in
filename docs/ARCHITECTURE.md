# Architecture

Module dependencies, event flow and decision records for [Lock In](../README.md). The dependency graph follows `settings.gradle.kts` and each module's `build.gradle.kts`.

```mermaid
graph TD
  app[":app"] --> core-model[":core-model"]
  app --> core-domain[":core-domain"]
  app --> core-data[":core-data"]
  app --> core-platform[":core-platform"]
  app --> service-a11y[":service-a11y"]
  app --> service-monitor[":service-monitor"]
  app --> core-designsystem[":core-designsystem"]

  core-domain --> core-model
  core-data --> core-model
  core-data --> core-domain
  core-data --> core-platform
  core-platform --> core-model
  core-platform --> core-domain
  service-a11y --> core-model
  service-a11y --> core-domain
  service-a11y --> core-data
  service-a11y --> core-platform
  service-a11y --> core-designsystem
  service-monitor --> core-model
  service-monitor --> core-domain
  service-monitor --> core-data
  service-monitor --> core-platform
```

## Modules

| Module | What it does | Why it is separate |
|---|---|---|
| `:core-model` | Pure Kotlin data models: app configuration, daily goals, metrics, check-in, weekly review, usage events, pause events, surface rules. | No Android imports, so the vocabulary is shared by every module and tested on the JVM without a device. |
| `:core-domain` | Pure Kotlin logic: `ScrollClosure`, `PausePolicy`, `BudgetTracker`, `ConfigHold`, `RuleEngine`, `UsageSessionizer`, `MetricsCalculator`, `CheckInValidator`, `AccessibilityRecovery`, `ReminderTimes`. | Pure JVM module depending only on `:core-model`. Detekt (`detekt-pure.yml`) and `ArchitectureTest` forbid `android.*` and `androidx.*` imports here. |
| `:core-data` | Room database, DAO and migrations, DataStore configuration and scroll state, repositories, idempotent usage importer, CSV/JSON export, pause events. | Isolates persistence and serialization behind `ConfigRepository`, `MetricsRepository`, `PauseEventRepository` and other interfaces; depends on `:core-model`, `:core-domain` and `:core-platform`. |
| `:core-platform` | Android adapters: `UsageStats` reader, permission and setup checks, `SecureSettings`/`GrayscaleController`, SAF file exporter, app info, locale, clock, dispatchers, protection status, accessibility probe/restarter and process-exit reader. | Keeps Android APIs behind small interfaces so domain and UI code can be tested without the framework. |
| `:core-designsystem` | Compose theme, colors, typography, motion and shared components such as buttons, bar chart bars and drag handles. | Has no project dependencies, so both `:app` and `:service-a11y` (the pause screen) can reuse the same visual system. |
| `:service-a11y` | `LockInAccessibilityService`, `EventRouter`, `ForegroundTracker`, `Prefilters`, `SurfaceDetector`, `PauseCoordinator`, `ScrollGate`, `BudgetGate`, `PauseActivity`, `PauseScreen`, `ActivityPausePresenter`, `OverlayController`, `OverlayAudio`. | Owns the accessibility lifecycle and the pause presentation; depends on model, domain, data, platform and design system. |
| `:service-monitor` | Foreground `MonitorService` (`specialUse`), `BootReceiver`, `WatchdogWorker`, `AccessibilityGuardian`, status and alert notifications. | Separates the long-running monitor and self-repair from the pause engine and UI; depends on model, domain, data and platform. |
| `:app` | Main Compose UI: onboarding, Today, Progress, Settings, protection banner, `HomeActivity`; Hilt wiring; WorkManager import and reminders; data export and reset. | The only application module; it depends on all other modules and is assembled into the APK. |

## Event path from opening an app to the pause

1. The launcher or `HomeActivity` opens an app. `LockInAccessibilityService.onAccessibilityEvent` forwards the event to `EventRouter.offer` without doing heavy work on the service thread.
2. `EventRouter` keeps a conflated channel, applies a trailing throttle and debounce to `TYPE_WINDOW_CONTENT_CHANGED` signals, and resolves the foreground on the main thread with `ForegroundTracker`. The tracker reads the active or focused `TYPE_APPLICATION` window rather than trusting the event package; it ignores Lock In's own UI, SystemUI and input methods, and clears the pause for launchers, dialers, alarms and Settings.
3. `PauseCoordinator.onForeground` looks up the app configuration (`appConfigFor`; default catalogue entries start disabled). It first runs `ScrollGate.check`, which updates the shared 10-minute shift, applies grayscale while scrolling is open, and returns a closure if the shift, daily limit or quiet hours are active. If the app is protected, it then checks for a lost or strict pause, an exit grace period, and `BudgetGate.state` for the per-app and shared leisure limits.
4. For a surface-mode app, `SurfaceDetector` reads the view IDs, classes, bounds, visibility and selected flags listed in `surface_rules.json` and runs `RuleEngine`. For a whole-app app, or when the fallback is enabled, the pause reason is `APP_OPEN`. `PausePolicy.decide` checks screen state, enabled flags, budget blocks and the 9-second cooldown, then returns a `PauseDecision.Show`.
5. `PauseCoordinator.present` asks `ActivityPausePresenter` to launch `PauseActivity` in a separate task with no transition animation. If the Activity cannot start, it falls back to the accessibility overlay in `OverlayController`. `OverlayAudio` holds transient audio focus and mutes the media stream while the pause is visible.
6. A button action returns through `PauseCoordinator.onOverlayAction`: "Close" sends `GLOBAL_ACTION_HOME` for a whole app, or sends Back inside the app for Reels/Shorts and tries to dismiss Picture-in-Picture. "Enter" or "Press and hold to enter" opens the 1–10 minute session picker; a chosen session is kept in `ChosenSessions` in the accessibility process and checked on each foreground event and on a 3-second scroll pulse. Pause events are written to Room.

## Decision records

- [ADR-002-navegacion.md](adr/ADR-002-navegacion.md) — tabs, local navigation state and BackHandler in the first stage.
- [ADR-006-usage-events-workmanager.md](adr/ADR-006-usage-events-workmanager.md) — replaying `UsageEvents` with WorkManager instead of daily buckets.
- [ADR-007-pantalla-de-pausa-propia.md](adr/ADR-007-pantalla-de-pausa-propia.md) — why the pause is a separate Activity with an overlay fallback.
- [ADR-008-proteccion-por-vivacidad.md](adr/ADR-008-proteccion-por-vivacidad.md) — measuring protection by a live service heartbeat, self-repair and user alerts.
