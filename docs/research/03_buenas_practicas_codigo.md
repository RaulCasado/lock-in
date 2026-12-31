# 03 — Buenas prácticas de código, arquitectura y calidad

**Alcance:** Lock In es una app Android personal, sideloaded, sin `INTERNET`, con `AccessibilityService`, un `ForegroundService` `specialUse`, overlay de pausa, `UsageStatsManager`, Room/DataStore y UI Compose. Este documento fija stack, estructura, arquitectura, tests y quality gates. Complementa `02_android_tecnico.md` y `04_ux_ui.md`.

**Fecha:** 2026-11-14. **Restricciones de partida:** JDK 17, Gradle 8.7, SDK 34/36, AGP 8.x.

## 0. Decisión ejecutiva: hay que romper una restricción

No existe una combinación válida de **Gradle 8.7 + compileSdk 36 + AGP 8.x**. AGP 8.6.1 es el máximo que corre con Gradle 8.7 y su API máxima es 35; `compileSdk 36` exige AGP 8.9.1+, que exige Gradle 8.11.1+. Además, Kotlin 2.2.21 solo está soportado hasta AGP 8.11.1; AGP 8.13 queda fuera de ese soporte pleno y empuja a Kotlin 2.3, con riesgo en KSP/Hilt/Detekt [8][9][22].

Recomiendo **Baseline A** (mantiene `targetSdk 34` por la decisión de producto de 02, pero compila contra 36). **Baseline B** es el fallback si Gradle 8.7 es innegociable.

| Pieza | A (recomendada) | B (Gradle 8.7) | Nota |
|---|---|---|---|
| JDK / Gradle / AGP | 17 / **8.13** / **8.11.1** | 17 / 8.7 / 8.6.1 | AGP 8.6.1 no pasa de API 35 |
| Kotlin / KSP | **2.2.21** / 2.2.21-2.0.5 | 2.1.21 / 2.1.21-2.0.2 | K2 + KSP2, sin kapt |
| compile / target / min | **36 / 34 / 34** | 35 / 34 / 34 | target 34 evita FGS/BAL de Android 15 |
| Compose | BOM **2026.06.01** (Compose 1.11.4, M3 1.4.0) | igual | última BOM sin compileSdk 37 (minAGP 8.6) |
| Activity / Core / Lifecycle | **1.13.0 / 1.18.0 / 2.10.0** | 1.10.1 / 1.16.0 / 2.9.4 | últimas compatibles con AGP 8.x |
| Navegación | **Nav3 1.2.1** + `lifecycle-viewmodel-navigation3` 2.10.0 | Navigation Compose 2.9.6 | Nav3 exige compileSdk 36 |
| Room / DataStore / WorkManager | **2.8.5 / 1.3.0 / 2.11.2** | 2.8.5 / 1.3.0 / 2.11.0 | Work solo watchdog/agregados |
| Hilt / AndroidX Hilt | **2.58 / 1.3.0** | 2.57.2 / 1.3.0 | 4 entry points justifican Hilt |
| Coroutines / Serialization / Immutable | 1.10.2 / 1.9.0 / 0.4.0 | 1.10.2 / 1.8.1 / 0.4.0 | flujos, claves Nav3, listas |
| Baseline / Macrobenchmark / Installer | 1.4.1 / 1.4.1 / 1.4.1 | igual | generar en dispositivo físico |
| Tests | JUnit4 4.13.2, Truth 1.4.5, Turbine 1.2.1, MockK 1.14.5, Robolectric 4.16.1, Espresso 3.7.0, ext:junit 1.3.0, Kover 0.9.1 | igual | fakes > mocks |
| Estático | Detekt 1.23.8, ktlint 1.8.0 vía Spotless, Android Lint | igual | una regla, una herramienta |

**`compileSdk 36` + `targetSdk 34`:** compilar contra 36 da AndroidX actual y APIs nuevas; target 34 conserva el comportamiento de Android 14 y evita las restricciones de FGS/BAL de 15. Documéntalo en un ADR y revisa cuando el matrix valide 35/36; implementa igualmente edge-to-edge y predictive back (`enableOnBackInvokedCallback=true`). AGP 8.11.1 es el techo totalmente soportado por Kotlin 2.2.21; 8.13.2 queda fuera de ese techo y añade riesgo en KSP/Hilt/Detekt.

**JDK 17 y Robolectric:** Robolectric 4.16.1 soporta API 35 con JDK 17; API 36 exige JDK 21 (jars de Android 16 compilados con Java 21). En CI con JDK 17 usa `@Config(sdk = [35])`; para 36, un job con JDK 21.

## 1. Estructura: multi-módulo por componente, no por pantalla

Single-module es peor aquí: los servicios de accesibilidad y monitor no deben poder importar UI, y los tests de dominio deben correr en JVM sin Android. Pero copiar los ~30 módulos de Now in Android también es un error para un dev solo [7][23]. El punto medio son **8 módulos de producción**, cada uno con una razón de existir:

| Módulo | Responsabilidad |
|---|---|
| `:app` | UI Compose, navegación, onboarding, Hoy/Progreso/Ajustes, diagnóstico, export |
| `:core-model` | Kotlin puro: Phase, Rule, Detection, UsageEvent, Session, CheckIn, AppConfig |
| `:core-domain` | Kotlin puro: PhasePlanner, PausePolicy, UsageSessionizer, MetricsCalculator, ConfigValidator, Clock |
| `:core-data` | Room, DataStore, repositorios, importer idempotente, mappers |
| `:core-platform` | GrayscaleController, PermissionChecker, OemCompat, AndroidClock, notificaciones |
| `:core-designsystem` | tokens, tema, componentes Compose |
| `:service-a11y` | AccessibilityService, EventRouter, ForegroundTracker, RuleEngine, PauseCoordinator, OverlayController |
| `:service-monitor` | MonitorService (FGS specialUse), UsageCollector, BootReceiver, WatchdogWorker |
| `:core-testing` / `:baselineprofile` | fakes/fixtures; generación de perfiles |

Dependencias unidireccionales, verificadas por Detekt o un test de arquitectura:

```
app             -> designsystem, data, domain, platform, model, service-a11y, service-monitor
service-a11y    -> domain, data, platform, model
service-monitor -> domain, data, platform, model
core-data       -> domain, model, platform
core-domain     -> model
core-platform   -> model
core-model      -> (nada)
```

Nadie depende de `:app`; los servicios no dependen de UI; `core-model`/`core-domain` no importan `android.*`.

### 1.1 Árbol de paquetes

```
app/src/main/java/com/example/lockin/
├── LockInApplication.kt, MainActivity.kt
├── navigation/            LockInNavDisplay, NavKeys
├── ui/                    today/, progress/, settings/, onboarding/, diagnostics/
├── di/                    AppModule
└── export/                CsvExporter, ExportContract

core-model/src/main/kotlin/com/example/lockin/core/model/
├── plan/                  Phase, PhaseProgress, PhaseEvent, PlanConfig
├── rules/                 SurfaceRule, TargetApp, Detection, RuleSet
├── usage/                 UsageEvent, UsageSession, ScreenState, UsageCoverage
├── pause/                 PauseDecision, PauseOutcome, PauseReason
├── metrics/               DailyMetrics, MetricSnapshot, Constancy
├── checkin/               CheckIn, Mood, Urge
└── config/                AppConfig, Preset, ScheduleWindow, PauseConfig

core-domain/src/main/kotlin/com/example/lockin/core/domain/
├── plan/                  PhasePlanner, PhaseCriteria
├── pause/                 PausePolicy, CooldownPolicy
├── usage/                 UsageSessionizer, FirstHourCalculator, PreSleepCalculator
├── metrics/               MetricsCalculator, ConstancyCalculator
├── config/                ConfigValidator, PresetResolver
└── time/                  Clock, TimeProvider

core-data/src/main/kotlin/com/example/lockin/core/data/
├── db/                    LockInDatabase, dao/, entity/, migration/
├── datastore/             ConfigDataStore, RuleOverrideStore, LastImportStore
├── repository/            Usage, Pause, Metrics, Config, CheckIn
├── importer/              UsageEventImporter, UsageWindowPlanner
├── mapper/                UsageMappers, ConfigMappers
└── di/                    DataModule

service-a11y/src/main/java/com/example/lockin/a11y/
├── LockInAccessibilityService, EventRouter
├── foreground/            ForegroundTracker
├── detection/             SurfaceDetector, RuleEngine, NodeSnapshot
├── pause/                 PauseCoordinator
├── overlay/               OverlayController, PauseOverlayView, overlay_pause.xml
└── di/                    A11yModule

service-monitor/src/main/java/com/example/lockin/monitor/
├── MonitorService, UsageCollector, BootReceiver
├── watchdog/              WatchdogWorker, HeartbeatStore
└── di/                    MonitorModule
```

**Regla:** feature-first en `:app` (`ui/today`, `ui/progress`), concepto-first en `core-model`/`core-domain` (`plan`, `usage`, `pause`), técnica-first solo en `core-data` (`db`, `datastore`, `repository`). Evita `ui/`, `domain/`, `data/` globales en la raíz: mezclan features y hacen que cada cambio toque tres carpetas.

**Cuándo extraer más módulos:** solo con un trigger medible: build incremental > 60 s, > 15k LOC, una segunda app reutiliza domain, o un equipo/agente distinto posee una feature. Nunca un módulo por pantalla. Si empiezas single-module, extrae primero `:core-model` + `:core-domain`: son los que más valor de test aportan.

## 2. Arquitectura y gestión de estado

Hay **dos pipelines** y no conviene forzarlos al mismo patrón:

1. **Detección → pausa:** evento de accesibilidad → `EventRouter` (Channel con `conflate`/throttle) → `ForegroundTracker` → `RuleEngine` puro → `PausePolicy`/`PauseCoordinator` (máquina de estados) → `OverlayController`.
2. **Métricas:** `UsageEvents` → `UsageSessionizer` puro → Room → `MetricsCalculator` puro → `StateFlow` de la UI.

**UI:** MVVM con UDF [1]: un `StateFlow<XUiState>` inmutable por pantalla, acciones por métodos, reducer puro solo en `PausePolicy`/`PhasePlanner`. Nada de framework MVI.

**Pausa y plan:** `PausePolicy.decide(...)` puro devuelve `Show/Delay/Suppress`; `Idle→Evaluating→Showing→Decision→Cooldown→Idle`. `PhasePlanner.advance(...)` puro: fases 0–4 por días activos, 3 inactivos pausan sin reset, avance confirmado, historial append-only.

**Verdad y config:** Room para eventos/sesiones/pausas/check-ins/fases; DataStore para config/overrides/lastImport. Recalcula agregados; el overlay es efímero. `AppConfig` inmutable y snapshot por pausa.

**Eventos UI:** redúcelos a estado, no `Channel` [6]: `userMessage: UiMessage?` + `onMessageShown()`. Un `Channel` solo dentro de servicios.

**Navegación y Compose:** Nav3 con `SnapshotStateList<NavKey>`, claves `@Serializable`, `NavDisplay` + `rememberViewModelStoreNavEntryDecorator`, `hiltViewModel()` y `NavigationBackHandler`. Pantallas stateless + `Route`, `@Immutable`, `ImmutableList`, estado y lambdas (no ViewModel); `SavedStateHandle` solo para UI efímera.

**Servicios y overlay:** `@AndroidEntryPoint`, scope propio, `onAccessibilityEvent` solo encola; reglas en `RuleEngine`. Overlay View/XML pre-inflado, un solo view, idempotente, main thread, `TYPE_ACCESSIBILITY_OVERLAY`, `FLAG_NOT_FOCUSABLE`, captura `BadTokenException`; p95 <250 ms.

**Errores y logs:** `Outcome<T>`/`LockInError` → `UiMessage(@StringRes)`; `try/catch` relanzando cancelación. `AppLogger` ring buffer, release solo warnings, sin texto de pantalla.

## 3. DI, persistencia, coroutines

**Hilt 2.58** (2.57.2 en Baseline B), sí. Cuatro entry points (Activity, AccessibilityService, FGS, BootReceiver/Worker) y ViewModels por pantalla; el coste se paga solo. Inyección por constructor; `@Binds` para interfaces; qualifiers `@IoDispatcher`, `@DefaultDispatcher`, `@ApplicationScope`; `@HiltWorker` + `HiltWorkerFactory`; `hiltViewModel()` desde `androidx.hilt:hilt-lifecycle-viewmodel-compose:1.3.0`. En tests, `HiltTestApplication` y `@UninstallModules`; el dominio se testea sin Hilt. La alternativa manual exigiría un service locator para servicios.

**Room 2.8.5.** `usage_events` (crudo, deduplicado), `usage_sessions`, `pause_events`, `check_ins`, `phase_history`; índices `(packageName, timestamp)` y `(startedAt)`, unique index de idempotencia. `exportSchema = true`; migraciones aditivas con `autoMigrations`, renombrados con `Migration`; **nunca** `fallbackToDestructiveMigration()` en release. Tests con `MigrationTestHelper` y `room-testing`.

**DataStore 1.3.0.** Un único `DataStore<Preferences>` por proceso; `AppConfig` como JSON versionado (no 40 claves sueltas), `RuleOverrideStore` y `lastImportedTs`. `ReplaceFileCorruptionHandler` cae a defaults y emite evento visible; migra desde SharedPreferences si existe. No guardes secretos: es texto plano.

**Cifrado.** Línea base: FBE + sandbox + `allowBackup=false` + sin `INTERNET`. El historial de uso es sensible, pero el threat model es un dispositivo bloqueado y una app personal. Si añades export/backup o compartes el dispositivo, valora SQLCipher (`net.zetetic:sqlcipher-android:4.20.0`) con clave de Android Keystore; prueba 16 KB porque incluye `.so`. **No uses Jetpack Security Crypto**: deprecado desde 1.1.0 [2].

**Coroutines/Flow.** Inyecta dispatchers, `Clock` y `ZoneId`; `viewModelScope` para UI; scope de app con `SupervisorJob` para servicios; `stateIn(WhileSubscribed(5_000))`; `collectAsStateWithLifecycle`. Para ventanas de accesibilidad, `Channel(CONFLATED)` + `debounce`/`sample`; para ticks visuales, deriva del reloj, no acumules `delay(1_000)`. Nada de `GlobalScope`, `runBlocking`, `Dispatchers.IO` hardcodeado; relanza `CancellationException`.

**UsageStats.** Importador idempotente: ventanas solapadas, upsert por clave estable, `lastImportedTs`, importación al boot/abrir app/cada 6 h y margen de 60 s en Android 14 (02 §5.4). Guarda eventos crudos lo suficiente para recalcular; los agregados no son la verdad. Etiqueta “estimación” y muestra cobertura.

**Gris.** `GrayscaleController` con `Mutex`, valores previos persistidos y restauración al desactivar, al vencer la ventana y en boot; `WatchdogWorker` restaura si quedó activo. `SecurityException` se muestra como estado, no se silencia.

## 4. Build, R8 y baseline profiles

**Catálogo y conventions.** `gradle/libs.versions.toml` para todo; `build-logic/` con `lockin.android.application`, `.library`, `.compose`, `.hilt`, `lockin.jvm.library`. `buildSrc` es más simple, pero `build-logic` cachea mejor. Nada de versiones dinámicas (`+`, `SNAPSHOT`).

**Android base:** `compileSdk 36`, `minSdk 34`, `targetSdk 34`, `jvmToolchain(17)`, `buildFeatures.compose = true`, `buildConfig = true`, `namespace` por módulo, `applicationId = "com.example.lockin"` (cámbialo antes de firmar), `versionCode`/`versionName` desde una sola fuente (tag/CI). `androidResources.localeFilters += listOf("es", "en")`; `nonTransitiveRClass=true`; configuration/build cache on.

**Release:** `isMinifyEnabled = true`, `isShrinkResources = true`, R8 full mode, `debuggable = false`, signing desde `keystore.properties` (ignorado) o env/CI [16]. Guarda `mapping.txt` por release. Keep rules mínimas: Hilt, Room, Compose y kotlinx.serialization traen consumer rules; añade solo lo que falte y verifica con `assembleRelease` + smoke. Los componentes de manifest se conservan, pero pruébalo.

**Baseline profiles:** `:baselineprofile` con `androidx.baselineprofile` 1.4.1 y Macrobenchmark 1.4.1; `profileinstaller` en `:app` [15]. Genera startup + primer `show()` de pausa + cambio de tab; dispositivo físico, no emulador. Regenera cuando cambie el arranque o el overlay. Mide p95 de overlay con Perfetto/traces.

**APK:** `apksigner verify --print-certs`; `zipalign -c -P 16 -v 4`; si hay `.so` (SQLCipher), `check_elf_alignment.sh` y prueba en emulador 16 KB.

## 5. UI: rendimiento, accesibilidad, edge-to-edge, tema, idioma, permisos

**Rendimiento Compose.** UiState estable, `ImmutableList`, `key` y `contentType` en listas, `derivedStateOf` solo para derivaciones caras/frecuentes, reads diferidos en modifiers (`offset { }`, `drawBehind { }`), nada de escrituras hacia atrás. Aísla el texto del temporizador para no recomponer la pantalla cada segundo. `Modifier.Node` para modifiers custom; evita `Modifier.composed` en hot paths. Mide con Layout Inspector y Macrobenchmark.

**Accesibilidad.** 48 dp, contraste 4.5:1, `contentDescription`/`stateDescription`/`Role`, no depender del color. En la pausa, TalkBack anuncia el estado una vez (“Pausa, 10 segundos”), no cada segundo; `liveRegion` solo en cambios de fase. Respeta “reducir movimiento” y fuente 200%. Tests con `ui-test-junit4-accessibility` (API 34+, no Robolectric) y `enableAccessibilityChecks()` [3]; complementa con TalkBack manual en HyperOS.

**Edge-to-edge.** `enableEdgeToEdge()` en `MainActivity`; `Scaffold` con `contentWindowInsets`; `safeDrawingPadding()`/`navigationBarsPadding()`/`imePadding()`; nunca `fitsSystemWindows=true` ni alturas hardcodeadas. Aunque target 34 no lo impone, hazlo ya: el overlay usa `setFitInsetsTypes(0)` y la app debe verse bien con gestos, 3 botones, cutout y rotación.

**Tema.** Material3 con esquemas de marca light/dark + dynamic color en Android 12+, toggle en Ajustes; el overlay usa recursos XML propios, no dynamic color, para ser predecible y rápido. Nada de hex en features; todo en `core-designsystem`. Prueba contraste en ambos temas.

**Localización.** Español primario + inglés; `values/strings.xml` y `values-es/strings.xml`; `plurals` para “pausas”, “días”, “apps”; `stringResource` con args, nunca concatenación. Fechas/números con `DateTimeFormatter`/`NumberFormat` y `Locale`/`ZoneId` inyectados. `LocaleManager` (API 33+, minSdk 34) con `localeConfig` para idioma por app. RTL con `start/end`; prueba pseudo-locale y fuente 200%.

**Permisos.** Accesibilidad (ajuste especial, no runtime; divulgación y consentimiento), Usage Access (appop), notificaciones (runtime 33+), overlay (el de accesibilidad no necesita `SYSTEM_ALERT_WINDOW`; el fallback sí), batería (intent a ajustes), `WRITE_SECURE_SETTINGS` (ADB; restricted settings). `SetupChecker` muestra el estado real y botones a ajustes; nunca bloquees el back ni simules protección. `isAccessibilityTool=false`, sin dark patterns (04 §2).

## 6. Privacidad y seguridad

- Manifest: **sin `INTERNET`**; `allowBackup="false"`, `dataExtractionRules` que excluye todo, `fullBackupContent="false"`, `usesCleartextTraffic="false"`; `exported` explícito. Servicio de accesibilidad `exported=true` **solo** con `android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"`; receiver de boot `exported=true` solo para broadcasts protegidos. Sin `QUERY_ALL_PACKAGES`; `<queries>` mínimo.
- Overlay: `TYPE_ACCESSIBILITY_OVERLAY` (trusted), no focusable, no captura texto, un solo view, sin `FLAG_SECURE` salvo necesidad; consume toques fuera de botones; evita tapjacking. `PendingIntent` siempre `FLAG_IMMUTABLE`.
- Datos: el historial de uso es sensible; no loguees texto/títulos; paquetes solo en debug o agregados; consentimiento explícito para accesibilidad; borrado total y export solo por acción del usuario (SAF, sin permiso de almacenamiento).
- Gris: guarda/restaura valores previos; `Mutex`; restauración en timeout/boot/watchdog; `SecurityException` visible.
- Firma: keystore fuera del repo, backup offline, `keystore.properties` en `.gitignore`, secretos en CI; `apksigner verify` como gate. Perder la clave obliga a desinstalar para actualizar.
- Supply chain: versiones fijadas, Renovate/Dependabot agrupado, revisión de deps nuevas, sin analytics/ads/crash con red; `dependency-analysis` para deps muertas. `allowBackup=false` no impide todos los D2D de algunos OEM; `dataExtractionRules` ayuda, documéntalo.

## 7. Pirámide de tests y plan concreto

| Nivel | % | Qué cubre | Herramientas |
|---|---:|---|---|
| JVM puro | 70 | PhasePlanner, PausePolicy, ConfigValidator, UsageSessionizer, MetricsCalculator, mappers, ViewModels | JUnit4, Truth, Turbine, coroutines-test |
| Robolectric | 20 | DAO, migraciones Room, DataStore, recursos/locale, inflado del overlay | Robolectric 4.16.1 (`sdk=35`), room-testing |
| Instrumentado | 10 | Compose UI, accesibilidad, permisos/setup, process death, smoke de servicios | Compose UI test, Espresso, `ui-test-junit4-accessibility`, Macrobenchmark |
| Manual | — | HyperOS, overlay real, 72 h, batería, OEM killer | dispositivo físico + 02 §9 |

**Fakes primero.** `FakeUsageRepository`, `FakeConfigRepository`, `FakeClock`, `FakeOverlayController`, `FakeGrayscale`, `UsageEventFixtures` (Reels, Shorts, feed, DM, Stories, screen off, keyguard). MockK solo en fronteras del framework; nunca para modelos. Fixtures de árboles de accesibilidad sanitizados (IDs/bounds, sin texto).

### 7.1 Fases (`PhasePlannerTest`)

- `día 0 → fase 0`; `3 días activos + criterio → propone fase 1`, sin avance hasta confirmar.
- `3 días inactivos → pausa`, no reset; al volver, continúa.
- `skip/repeat/revert` registran evento, no borran métricas ni reescriben historial.
- `día 30 → graduación` solo con criterio; sin auto-avance.
- DST, reloj hacia atrás y check-in parcial no alteran días ni duplican fase.
- `phaseHistory` append-only e idempotente.

### 7.2 Config (`ConfigValidatorTest` + `ConfigDataStoreTest`)

- Defaults: Equilibrado, 10 s, 3 apps, 2 ventanas; `pauseDuration` 3..45 o error de campo.
- Ventanas solapadas rechazadas; `22:00–06:00` válido; orden inválido rechazado.
- Allowlist no target; paquete inexistente warning; `strictMode` exige timer y salida.
- JSON corrupto → defaults + `ConfigReset`, sin crash; migración v1→v2 conserva datos.
- Escritura concurrente atómica; pausa activa usa snapshot.
- `PresetResolver` produce config válida para cada preset; enum desconocido → default con cobertura.

### 7.3 Métricas y sesiones (`UsageSessionizerTest`, `MetricsCalculatorTest`)

- Varias activities: contador por paquete; screen-off/keyguard/shutdown cierran todo.
- Sesión abierta se recorta y marca `live`; duplicados/out-of-order se deduplican; import solapado no duplica.
- Medianoche por inicio; `ZoneId`; DST 23/25 h sin negativos; multiventana/PiP <20% no cuenta.
- `queryEvents` vacío o permiso denegado → vacío, sin crash; 10k eventos <100 ms.
- Pausa: dedupe <1 s, cooldown 8–10 s, 3 aperturas/10 min → 30 s, escalado +5 s hasta 45; screen-off → `cancelled`.
- Constancia: check-ins/días; 2 días de gracia/mes; racha rota no se pierde.
- Primera hora: sin unlock → 0; 60/90/120; DST.
- Pre-sueño: hueco ≥3 h; onset−90 min; turno nocturno.
- Dashboard: empty; <4 días; 0/0 → 0; baseline; sin división por cero.

### 7.4 ViewModel y UI

- `Loading→Content`/`PermissionMissing→Setup`; error setea `userMessage`, `onMessageShown()` limpia y no reemite.
- `WhileSubscribed` cancela ticker a 5 s; `SavedStateHandle` restaura tab/paso, no historial.
- Compose: estados vacío/datos, validación, diálogo de salida, TalkBack/48 dp, dark/light, 200%, RTL, edge-to-edge.
- Overlay View (Robolectric): infla, mide, ≥48 dp, recursos, sin texto hardcodeado.

**JUnit4 es el default** (instrumentados y Robolectric lo exigen); JUnit5 solo en `:core-domain` puro con `useJUnitPlatform()`, sin mezclar engines en un módulo.

**Cobertura:** `:core-domain` ≥90% líneas y ≥85% ramas; `:core-data` ≥80%; global ≥75%. Excluye generado (Hilt, Room, `BuildConfig`, `R`). Sin gate de cobertura en Compose UI: se testea por comportamiento.

## 8. Análisis estático, CI y documentación

**Estático.** Android Lint con `abortOnError=true`, `checkReleaseBuilds=true`, sin baseline nueva salvo deuda justificada; Detekt 1.23.8 con `complexity`, `potential-bugs` y `coroutines`; ktlint 1.8.0 vía Spotless para formato. Una sola herramienta por regla (no actives `formatting` en Detekt si usas ktlint). Prohíbe imports de `android.*` en `core-model`/`core-domain` con Detekt o un test de arquitectura.

**CI (GitHub Actions, JDK 17 Temurin).** Cache de Gradle, configuration cache, `--parallel`. En PR: `./gradlew assembleDebug testDebugUnitTest lintDebug detekt spotlessCheck`. En main/nightly: `assembleRelease`, `lintRelease`, instrumentados en API 34 y 36 (`ReactiveCircus/android-emulator-runner`), informes como artefactos. Baseline profile y Macrobenchmark en dispositivo físico, nightly/manual; no en emulador compartido. Release: tag → build firmado → `apksigner`/`zipalign` → instalar en HyperOS → smoke 02 §9 → archivar mapping/APK.

**Documentación.** `README.md` (qué es, build, sideload, firma, versiones), `docs/architecture.md` (capas, UDF, estados), `docs/adr/` (multi-módulo, Hilt, Room+DataStore, cifrado, target 34, Nav3), `docs/quality-gates.md`, `docs/release-checklist.md`, `CHANGELOG.md`, README por módulo, KDoc en APIs públicas. ADR = contexto/decisión/consecuencias, no ensayo.

### 8.1 Los 5 quality gates

1. **Build + tests JVM/Robolectric:** `assembleDebug`, unit tests de domain/data/app, migraciones Room y DataStore; cobertura domain ≥90%/85% y global ≥75%.
2. **Estático:** Lint 0 errores, Detekt 0 issues, formato limpio; `lintRelease` también; sin supresiones nuevas sin justificar.
3. **UI + accesibilidad instrumentada:** API 34 y 36; Hoy/Progreso/Ajustes, onboarding, validación, process death, TalkBack/`enableAccessibilityChecks`, 200% font, RTL, dark/light, edge-to-edge.
4. **Release hardening:** R8 full, APK firmado, `apksigner verify`, `zipalign -P 16`, baseline profile instalado, mapping archivado, tamaño/arranque en presupuesto, smoke en dispositivo.
5. **Dispositivo + rendimiento:** HyperOS 2.0 real + stock Android 14; overlay p95 <250 ms, arranque Macrobenchmark, 72 h sin ANR/crash, batería aceptable; docs/ADR y catálogo actualizados.

## 9. Anti-patrones que evitar

- **Polling de UsageStats cada segundo** o `queryUsageStats` para límites que resetean a medianoche; replay de eventos + importación cada 6 h.
- **Guardar solo buckets diarios**: impide corregir DST, medianoche o eventos tardíos. Guarda eventos/sesiones y recalcula.
- **Sessionizer ingenuo por pares**: una app con varias activities duplica tiempo; contador por paquete y cierre en screen-off/keyguard/shutdown.
- **`System.currentTimeMillis()/86400000`** para “día local”; usa `Instant` + `ZoneId` + `LocalDate`.
- **Trabajo pesado en `onAccessibilityEvent`**, retener `AccessibilityNodeInfo`, leer texto o recorrer el árbol sin presupuesto; encola y evalúa con límites.
- **Múltiples overlays**, `show()` no idempotente, añadir vistas desde background, no capturar `BadTokenException`, usar Compose en el camino caliente.
- **Lanzar activities desde background**; usa overlay/notificación con `PendingIntent` y respeta BAL.
- **FGS sin tipo `specialUse`**, sin permiso, sin `startForeground()` a tiempo o sin capturar `ForegroundServiceStartNotAllowedException`.
- **WorkManager/AlarmManager para tiempo real**; WorkManager solo watchdog/agregados.
- **Gris sin guardar/restaurar** el valor previo, sin `Mutex` o sin watchdog; deja el dispositivo gris.
- **Ocultar fallos de servicio**: sin heartbeat/watchdog, el usuario cree que está protegido.
- **Logs con texto de pantalla, títulos o cuentas**; backups activos; `INTERNET` “por si acaso”.
- **`QUERY_ALL_PACKAGES`**, `<queries>` amplio, receiver exportado sin necesidad, servicio de accesibilidad sin `BIND_ACCESSIBILITY_SERVICE`.
- **Jetpack Security Crypto** (deprecado), clave SQLCipher hardcodeada, `fallbackToDestructiveMigration()`.
- **ViewModel con `Context`/`AndroidViewModel`**, estado mutable expuesto, `MutableStateFlow` público, eventos por `Channel` hacia Compose.
- **God ViewModel** o lógica de negocio en composables; servicios con reglas en vez de `RuleEngine` puro.
- **`GlobalScope`, `runBlocking`, dispatchers hardcodeados, `runCatching` que se come `CancellationException`**.
- **Listas sin `key`/`contentType`**, `Modifier.composed` en hot path, escrituras hacia atrás, recomponer toda la pantalla por un tick.
- **Deps dinámicas**, catálogo ausente, un módulo por pantalla, paquetes globales `ui/domain/data`.
- **Solo testear en emulador**, no probar release/R8, no probar HyperOS, no medir overlay.
- **Suprimir Lint/Detekt en bloque**, baseline como basurero, obsesión por 100% cobertura o tests de implementación.

## 10. Fuentes

1. Android Developers, *Architecture recommendations*: https://developer.android.com/topic/architecture/recommendations
2. Android Developers, *Security releases* (Security Crypto deprecado): https://developer.android.com/jetpack/androidx/releases/security
3. Android Developers, *Testing accessibility in Compose*: https://developer.android.com/develop/ui/compose/accessibility/testing
4. Android Developers, *Compose performance best practices*: https://developer.android.com/develop/ui/compose/performance/bestpractices
5. Android Developers, *Guide to app architecture*: https://developer.android.com/topic/architecture
6. Android Developers, *UI events* (no Channel para ViewModel): https://developer.android.com/topic/architecture/ui-layer/events
7. Android Developers, *Modularization guide*: https://developer.android.com/topic/modularization
8. Android Developers, *AGP 8.13 release notes*: https://developer.android.com/build/releases/agp-8-13-0-release-notes
9. Android Developers, *AGP compatibility table*: https://developer.android.com/build/releases/gradle-plugin
10. Android Developers, *Compose BOM mapping*: https://developer.android.com/develop/ui/compose/bom/bom-mapping
11. Android Developers, *Navigation 3 releases*: https://developer.android.com/jetpack/androidx/releases/navigation3
12. Android Developers, *Room migrations*: https://developer.android.com/training/data-storage/room/migrating-db-versions
13. Android Developers, *DataStore*: https://developer.android.com/topic/libraries/architecture/datastore
14. Android Developers, *Hilt*: https://developer.android.com/training/dependency-injection/hilt-android
15. Android Developers, *Baseline profiles*: https://developer.android.com/topic/performance/baselineprofiles/overview
16. Android Developers, *R8*: https://developer.android.com/build/shrink-code
17. Robolectric, *Compatibility table* (API 36 exige JDK 21): https://robolectric.org/compatibility_table/
18. Android Developers, *Android 16 behavior changes*: https://developer.android.com/about/versions/16/behavior-changes-16
19. Android Developers, *16 KB page sizes*: https://developer.android.com/guide/practices/page-sizes
20. Android Developers, *Backup*: https://developer.android.com/identity/data/autobackup
21. Android Developers, *Permissions*: https://developer.android.com/training/permissions/requesting
22. Kotlin, *Gradle compatibility* (Kotlin 2.2.21 → AGP 8.11.1): https://kotlinlang.org/docs/gradle-configure-project.html
23. Now in Android: https://github.com/android/nowinandroid
24. Turbine: https://github.com/cashapp/turbine
25. Detekt: https://detekt.dev
