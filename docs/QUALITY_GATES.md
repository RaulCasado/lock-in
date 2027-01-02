# Quality gates — Lock In

El producto es una app Android personal, sideloaded y sin `INTERNET`; este documento
fija los comandos y umbrales que debe cumplir y manda sobre el gate técnico.

## 1. Gate actual

```bash
./gradlew clean :app:assembleDebug :app:assembleDebugAndroidTest test lintDebug detekt spotlessCheck
./gradlew koverVerify koverHtmlReport
```

- `test` ejecuta los tests JVM de `:core-model`, `:core-domain`, `:core-data`,
  `:core-platform`, `:service-a11y`, `:service-monitor` y `:app`. No usar
  `testDebugUnitTest` como único gate: no ejecuta los módulos Kotlin/JVM.
- `lintDebug`: 0 errores. Los avisos de versiones (`NewerVersionAvailable`,
  `GradleDependency`, `AndroidGradlePluginVersion`) son esperables porque el catálogo
  fija versiones. `OldTargetApi` está desactivado porque `targetSdk 34` es intencional.
  Los 30 avisos de `:app` son solo de versiones; `:service-a11y` y `:service-monitor`
  no tienen avisos.
- `detekt`: `maxIssues: 0`.
- `spotlessCheck`: ktlint 1.8.0, sin violaciones.
- `koverVerify`: `:core-domain` ≥90 % líneas y ≥85 % ramas; `:core-data` ≥80 %
  líneas; global ≥75 % sobre la lógica medida.

## 2. Detekt, Spotless y build-logic

Se aplican Detekt 1.23.8 y Spotless 7.2.0 (ktlint 1.8.0) desde el `build.gradle.kts`
raíz a todos los subproyectos. No hay `build-logic/`: con ocho módulos,
la configuración raíz evita duplicación sin añadir un build incluido y mantiene el
catálogo como única fuente de versiones. Si el número de módulos crece o aparecen
variantes por módulo, se extraen conventions a `build-logic/` sin cambiar el gate.

Configuración:

- `detekt.yml`: reglas base + `maxIssues: 0`; se ajustan `LongMethod`,
  `LongParameterList`, `CyclomaticComplexMethod` y `TooManyFunctions` para
  Composables; `MagicNumber` desactivado (los tokens están en `core-designsystem`);
  `ForbiddenComment` prohíbe TODO/FIXME/STOPSHIP.
- `detekt-pure.yml`: `ForbiddenImport` de `android.*` y `androidx.*` en
  `:core-model` y `:core-domain`.
- `ArchitectureTest` en ambos módulos puros repite la comprobación en `test`.
- `.editorconfig`: 4 espacios, LF, 140 columnas, trailing commas, nombres de
  Composables permitidos.

## 3. Kover 0.9.11

No bajar de 0.9.10: hasta esa versión, verificar varios módulos a la vez daba un
porcentaje distinto en cada ejecución (con el mismo código, entre 58,0 % y 75,2 %;
[#822](https://github.com/Kotlin/kotlinx-kover/issues/822)).

Plugin aplicado a `:core-model`, `:core-domain`, `:core-data`, `:service-a11y`,
`:service-monitor`, `:app` y a la raíz (agregado). `:core-platform` se cubre con
tests JVM/Robolectric y con la verificación de runtime en el AVD. Los informes por
módulo de servicios están disponibles aunque el umbral global se calcula sobre el
agregado.

| Ámbito | Líneas | Ramas |
|---|---:|---:|
| `:core-domain` | ≥90 % | ≥85 % |
| `:core-data` | ≥80 % | — |
| Global (model + domain + data + app + servicios) | ≥75 % | — |

Exclusiones justificadas:

- `MainActivity`, `LockInApplication`, `AndroidClock`, DI.
- UI Compose (`*Kt*`, `MainTab`, bienvenida): se verifica por tests
  instrumentados de comportamiento, no por líneas.
- Código generado por Room/Hilt/KSP (`*_Impl*`, `*_Factory`, `*HiltModules*`,
  `*LazyMapKey`, `Hilt_*`, `ComposableSingletons*`, paquete `di`,
  `hilt_aggregated_deps`).

Resultado de referencia (2026-12-27): global 75,2 % líneas, muy cerca del mínimo.
Informes en `build/reports/kover/html/index.html` y
`<módulo>/build/reports/kover/html/index.html`.

## 4. Tests instrumentados

Para no instalar nada en un dispositivo físico, el gate se ejecuta manualmente
contra `emulator-5554`:

```bash
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest

adb -s emulator-5554 install -r app/build/outputs/apk/debug/app-debug.apk
adb -s emulator-5554 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -r \
  com.raul.lockin.test/com.raul.lockin.SpanishAndroidJUnitRunner
```

En CI con un único dispositivo:

```bash
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest
```

Los tests usan `enableAccessibilityChecks()` y cubren onboarding claro/oscuro,
BackHandler de pestañas, dashboard con/sin permiso, filas de métricas, check-in
válido/inválido, gráfico de progreso, revisión semanal, ajustes, export, apps y
superficies, tono/mensajes, gris, calibración y acción de repetir semana.
Resultado de referencia (2026-12-27): **86/86**.

## 5. Privacidad

- Manifest sin `android.permission.INTERNET`, también en el manifest fusionado de
  release: lo comprueba `ReleaseManifestTest` (Robolectric en `:app`) al ejecutar
  `test`.
- `allowBackup="false"`, `fullBackupContent="false"`, `dataExtractionRules` excluye
  todo, `usesCleartextTraffic="false"`.
- Sin logs de texto de pantalla ni TODOs en fuentes.
- Comprobación del APK:

```bash
aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk
```

  Debe contener `PACKAGE_USAGE_STATS`, `RECEIVE_BOOT_COMPLETED`,
  `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS` y los permisos normales
  que añade WorkManager (`WAKE_LOCK`, `ACCESS_NETWORK_STATE`,
  `FOREGROUND_SERVICE`), pero **nunca `android.permission.INTERNET`**.
  `WRITE_SECURE_SETTINGS` es `signature|privileged` y solo se concede por ADB en
  el AVD; se revierte con `adb shell pm revoke com.raul.lockin android.permission.WRITE_SECURE_SETTINGS`
  y `adb shell settings put secure accessibility_display_daltonizer_enabled 0`.

- Room: `exportSchema=true`, esquemas en `core-data/schemas/`; migraciones
  aditivas y `MigrationTestHelper`. Nunca `fallbackToDestructiveMigration()`.

## 6. Reproducibilidad

- No hay `org.gradle.java.home` absoluto en `gradle.properties`.
- `gradle/gradle-daemon-jvm.properties` fija el daemon a la toolchain 17; Gradle
  la detecta con `JAVA_HOME` o las instalaciones locales. En una máquina nueva:

```bash
export JAVA_HOME=/ruta/a/jdk-17
./gradlew --version
```

- Todos los módulos usan `jvmToolchain(17)`.
- `gradle/libs.versions.toml` es la única fuente de versiones.

## 7. Mutation testing (PIT)

No está enganchado a `check`: es una orden aparte, con el plugin
`info.solidsoft.pitest` 1.19.0 sobre los módulos JVM puros.

```bash
./gradlew :core-domain:pitest :core-model:pitest
```

- Umbrales (`mutationThreshold` PIT): `:core-domain` 93 %, `:core-model` 64 %;
  si falla, el error indica la ruta del informe HTML.
- Informes sin fecha: `<módulo>/build/reports/pitest/index.html` y `mutations.xml`.
- `threads = 2`, `jvmArgs = "-Xmx1g"`, formato XML + HTML, JUnit 4.
- Exclusiones (solo código generado por Kotlin): `toString`, `hashCode` y `equals`
  de data classes; `copy*` y `component*` generados por data class; llamadas a
  `kotlin.jvm.internal.Intrinsics` (comprobaciones de nulos). No hay serializadores
  en `:core-model` ni `:core-domain`.
- Los mutantes equivalentes que quedan en el informe son código inlined de la
  stdlib (`count`/`any`/`all`/`sortedBy`), `confidence` sin lector, y decisiones
  de validación ya cubiertas por otra condición.

## 8. Guardarraíles

| Error | Regla | Dónde vive |
|---|---|---|
| Temporizador suelto (`delay`, `postDelayed`, `postAtTime`, `Thread.sleep`) | Solo lista permitida de archivo + constante con nombre, una línea por entrada | `GuardrailsTest#timers only use named constants from the allowed list` |
| `@Suppress` nuevo o sobrante | Lista actual por archivo; solo puede bajar | `GuardrailsTest#suppressions only shrink` |
| Comentario nuevo o con fecha/etapa/dossier en main | Tope por módulo igual al recuento y solo baja; solo rareza Android/HyperOS o regla que el código no expresa | `GuardrailsTest#comments in main stay within per module caps and name rules not dates` |
| `Color(0x`, `0xFF`, `.sp`, `Text("literal")` o hex/`sp` en layout de pantalla | Tokens de tema y `stringResource` | `GuardrailsTest#screens use theme tokens and string resources` |
| `catch` genérico con nombre distinto de `boundary` o excepción tragada sin `_` | `allowedExceptionNameRegex: 'boundary'` en `TooGenericExceptionCaught` y `'_'` en `SwallowedException`; `catch (boundary: Exception)` solo en el importador, el refresco del presupuesto y el enrutador de eventos, siempre con `reportFailure` y relanzando antes `CancellationException` | `detekt.yml` + `GuardrailsTest#detekt only exempts boundary catches and underscore swallows` |
| `INTERNET` o `allowBackup=true` en manifest fusionado de release | Falla al consultar `PackageManager` con Robolectric | `ReleaseManifestTest` en `:app`; lo ejecuta `test` |
| Reloj/zona fuera de `Clock` (`Local*/.now`, `Instant.now`, `System.currentTimeMillis`, `ZoneId.systemDefault`, `TimeZone.getDefault`) | Solo `AndroidClock.kt`; el resto usa `Clock` inyectado | `ArchitectureTest#production code reads time only through the injected clock` |
