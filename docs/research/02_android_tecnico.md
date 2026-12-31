# 02 — Diseño técnico Android 14+ (sideload, sin root)

**Alcance:** app personal para un dispositivo con HyperOS 2.0 / Android 14 que detecta apps y superficies de vídeo corto, muestra una pausa a pantalla completa, mide uso y aplica escala de grises. Sin Play Store, sin root, sin INTERNET. Fecha de investigación: 2026-11-14.

## 0. Resumen ejecutivo

Arquitectura **event-driven con dos servicios**: un `AccessibilityService` que observa ventanas, detecta la superficie y aloja el overlay; y un `ForegroundService` `specialUse` que mantiene el proceso, reconcilia métricas y vigila el estado. La detección usa **IDs de vista y test tags**, con reglas versionadas y fallback “bloquear app completa”. El overlay es `TYPE_ACCESSIBILITY_OVERLAY`: no requiere `SYSTEM_ALERT_WINDOW`, es ventana de confianza y queda sobre las apps. No se lanzan activities desde background: es la principal fuente de fallos en Android 14.

Las métricas se calculan **reproduciendo `UsageEvents`** (no solo buckets diarios), con `ACTIVITY_RESUMED/PAUSED`, `SCREEN_INTERACTIVE/NON_INTERACTIVE`, `KEYGUARD_SHOWN/HIDDEN` y cierre de sesiones al apagar/bloquear. El gris se activa con `Settings.Secure` + `WRITE_SECURE_SETTINGS` por ADB. HyperOS exige autostart, batería sin restricciones, bloqueo en recientes y, si se puede, auto-reparación de accesibilidad.

## 1. Arquitectura recomendada

### 1.1 Módulos

| Módulo | Responsabilidad |
|---|---|
| `app` | UI Compose, onboarding, configuración, diagnóstico, export local |
| `core-model` / `core-data` | Reglas, detecciones, sesiones; Room + DataStore + logs rotados |
| `service-a11y` | `LockInAccessibilityService`, `ForegroundTracker`, `SurfaceDetector`, `OverlayController` |
| `service-monitor` | `MonitorService` (FGS), `UsageCollector`, `BootReceiver`, `WatchdogWorker` |
| `core-platform` | `GrayscaleController`, `PermissionChecker`, `OemCompat` |

Kotlin, coroutines/Flow, Hilt/Koin, `minSdk 34`, `compileSdk 35`, `targetSdk 34`. Target 34 evita las restricciones nuevas de Android 15 (BAL y FGS con overlay visible); si se sube a 35, revisar §7.

### 1.2 Flujo y máquina de estados

`IDLE → TARGET_FOREGROUND → DETECTING → PAUSE_SHOWN → COOLDOWN → IDLE`

- `ForegroundTracker` consume `TYPE_WINDOW_STATE_CHANGED` y `TYPE_WINDOWS_CHANGED`; obtiene paquete, activity y ventana activa.
- Si el paquete está configurado, `SurfaceDetector` evalúa reglas con debounce de 150–300 ms (la UI aún no está inflada al abrir).
- Si hay match, `OverlayController.show()` en el hilo principal; si no, no se toca la app.
- Al cambiar de paquete, apagar pantalla o perder la superficie durante >1,5 s, `hide()`.
- Tras cerrar la pausa, `COOLDOWN` de 8–10 s para evitar reaparición en bucle; se registra como “override”.

Un único overlay vivo; `show()`/`hide()` idempotentes y con `try/catch` de `BadTokenException`/`IllegalArgumentException`.

### 1.3 Decisiones clave

1. **No lanzar activities** desde background: el overlay es una ventana. Los ajustes se abren solo con toque del usuario o `PendingIntent` de notificación.
2. **Sin polling de 1 s**: accesibilidad es la fuente primaria; `UsageStats` reconcilia cada 5–15 min o al encender/apagar pantalla.
3. **Reglas como datos**: JSON en assets + overrides en DataStore, con `verifiedOn` y un “radar” de detección.
4. **Fallback por app**: `surfaces`, `whole_app` u `off`; política ante pantalla desconocida configurable (`allow` por defecto).
5. **Privacidad**: sin `INTERNET`, sin logs de texto, solo IDs/bounds y filtro de paquetes si es viable.

## 2. Permisos, manifest y configuración

### 2.1 Permisos

| Permiso | Concesión | Uso |
|---|---|---|
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | normal | FGS `specialUse` |
| `POST_NOTIFICATIONS` | runtime (API 33) | Notificación del FGS visible |
| `RECEIVE_BOOT_COMPLETED` | normal | Rearranque tras reboot |
| `PACKAGE_USAGE_STATS` | appop `GET_USAGE_STATS` | `UsageStatsManager` |
| `WRITE_SECURE_SETTINGS` | development, `pm grant` | Gris y auto-reparación |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | normal (intent) | Exención de batería |
| `SYSTEM_ALERT_WINDOW` | appop, **opcional** | Fallback `TYPE_APPLICATION_OVERLAY` |

`PACKAGE_USAGE_STATS` y `WRITE_SECURE_SETTINGS` son protected: declararlas con `tools:ignore="ProtectedPermissions"` no las concede; hacen falta ADB/appops. Si se deniega `POST_NOTIFICATIONS`, el FGS sigue vivo pero su notificación no aparece en la bandeja (sí en el Task Manager) [6][7].

### 2.2 Manifest mínimo

```xml
<uses-permission android:name="android.permission.FOREGROUND_SERVICE"/>
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"/>
<uses-permission android:name="android.permission.POST_NOTIFICATIONS"/>
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED"/>
<uses-permission android:name="android.permission.PACKAGE_USAGE_STATS"
    tools:ignore="ProtectedPermissions"/>
<uses-permission android:name="android.permission.WRITE_SECURE_SETTINGS"
    tools:ignore="ProtectedPermissions"/>
<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"/>
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW"/><!-- opcional -->
<queries><intent>
  <action android:name="android.intent.action.MAIN"/>
  <category android:name="android.intent.category.LAUNCHER"/>
</intent></queries>
<service android:name=".monitor.MonitorService" android:exported="false"
    android:foregroundServiceType="specialUse">
  <property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
      android:value="monitorización local de tiempo de pantalla e intervenciones"/>
</service>
<service android:name=".a11y.LockInAccessibilityService" android:exported="true"
    android:label="@string/a11y_label"
    android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
  <intent-filter>
    <action android:name="android.accessibilityservice.AccessibilityService"/>
  </intent-filter>
  <meta-data android:name="android.accessibilityservice"
      android:resource="@xml/accessibility_service_config"/>
</service>
<receiver android:name=".boot.BootReceiver" android:exported="true">
  <intent-filter>
    <action android:name="android.intent.action.BOOT_COMPLETED"/>
    <action android:name="android.intent.action.MY_PACKAGE_REPLACED"/>
    <action android:name="android.intent.action.USER_UNLOCKED"/>
  </intent-filter>
</receiver>
```

El `specialUse` es el tipo correcto para “monitorización continua de uso e intervenciones”: no hay tipo específico y no requiere permiso runtime [1][2]. Android 14 permite arrancarlo desde `BOOT_COMPLETED`; Android 15 mantiene `specialUse` en la lista permitida, a diferencia de `dataSync`, `camera`, `mediaPlayback`, `phoneCall` y `mediaProjection` [3][4].

### 2.3 Configuración de accesibilidad

```xml
<accessibility-service
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowsChanged|typeWindowContentChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagReportViewIds|flagRetrieveInteractiveWindows|flagIncludeNotImportantViews"
    android:canRetrieveWindowContent="true"
    android:notificationTimeout="100"
    android:description="@string/a11y_description"/>
```

`flagReportViewIds` es obligatorio para `findAccessibilityNodeInfosByViewId`; `flagRetrieveInteractiveWindows` habilita `getWindows()`; `flagIncludeNotImportantViews` ayuda con Compose. Para BACK haría falta `canRequestFilterKeyEvents` + `flagRequestFilterKeyEvents`, pero **no es necesario** y solo un servicio puede filtrar teclas. El overlay usa `FLAG_NOT_FOCUSABLE` para no robar foco/IME; el gesto BACK llega a la app y el overlay se retira al cambiar de pantalla.

### 2.4 Notificación y FGS

Canal `IMPORTANCE_LOW`, `setOngoing(true)`, `setShowWhen(false)`, `setForegroundServiceBehavior(IMMEDIATE)` y `ServiceCompat.startForeground(..., FOREGROUND_SERVICE_TYPE_SPECIAL_USE)`. La notificación puede descartarse; no es indicador único. `BootReceiver` solo llama `ContextCompat.startForegroundService`; `MonitorService` hace `startForeground()` inmediato en `onStartCommand` y captura `ForegroundServiceStartNotAllowedException`/`SecurityException`.

**BAL:** Android 10+ restringe activities desde background y Android 14 exige opt-in en `PendingIntent`; esta app no lanza activities, solo usa `PendingIntent.getActivity` cuando el usuario toca una notificación. En target 35, la exención FGS por `SYSTEM_ALERT_WINDOW` exige overlay visible; no se usa SAW como muleta.

## 3. AccessibilityService: foreground, árbol y overlay

### 3.1 Detección de app en primer plano

No basta `event.getPackageName()`: en contenido puede ser null y en diálogos aparece el paquete del sistema. Estrategia:

1. En `TYPE_WINDOW_STATE_CHANGED`, usar `event.packageName` + `event.className`.
2. En `TYPE_WINDOWS_CHANGED`, elegir la ventana `isActive`/`isFocused` `TYPE_APPLICATION` de `getWindows()`; ignorar IME, `TYPE_SYSTEM` y `TYPE_ACCESSIBILITY_OVERLAY`.
3. Filtrar launcher, `com.android.systemui`, permission controllers, IME y la propia app.
4. En `onServiceConnected`, evaluar `rootInActiveWindow` y `getWindows()`: la app puede estar ya delante.
5. Reconciliar con `UsageStats` cada 5–15 min y en `SCREEN_ON`; accesibilidad manda en la UI, UsageStats en el histórico.

Objetivos: `com.instagram.android`, `com.google.android.youtube`, `com.twitter.android` (y `com.google.android.apps.youtube.music` solo para Samples).

### 3.2 Overlay

`TYPE_ACCESSIBILITY_OVERLAY` (2032, capa 31 en AOSP) está por encima de status bar (15) y navigation bar (24), y está marcado como *trusted overlay* por el sistema, por lo que no le afecta el bloqueo de toques no confiables de Android 12 [8][9]. No requiere `SYSTEM_ALERT_WINDOW`; se añade desde el contexto del servicio de accesibilidad [10].

```kotlin
val lp = WindowManager.LayoutParams(
    MATCH_PARENT, MATCH_PARENT,
    TYPE_ACCESSIBILITY_OVERLAY,
    FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_IN_SCREEN or
        FLAG_LAYOUT_NO_LIMITS or FLAG_FULLSCREEN,
    PixelFormat.TRANSLUCENT
).apply {
    gravity = Gravity.TOP or Gravity.START
    layoutInDisplayCutoutMode = LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    setFitInsetsTypes(0) // API 30+; cubre system bars
}
overlay.isClickable = true
overlay.setOnClickListener { /* consumir toques fuera de botones */ }
wm.addView(overlay, lp)
```

Detalles:

- **No focusable**: evita IME y mantiene `rootInActiveWindow` en la app de abajo; si fuera focusable, el árbol pasaría a ser el overlay.
- **Toques**: ventana tocable, sin `FLAG_NOT_TOUCHABLE`; el root consume lo que no sea botón y los `Button` siguen recibiendo.
- **Ciclo**: `removeViewImmediate` en `onUnbind`/`onDestroy`; ocultar en `ACTION_SCREEN_OFF`; reevaluar en `ACTION_USER_PRESENT`.
- **OEM/animación**: verificar en HyperOS que cubre status/nav bar; si no, scrim con insets. Alpha 0→1 en 120 ms, pre-inflado, primer frame <250 ms.
- **Fallback**: si `addView` falla, notificación heads-up + log.

**Límite:** Home y el gesto BACK no se bloquean de forma fiable sin device owner/kiosk. La pausa es una interrupción, no una cárcel; salir se registra.

## 4. Detección de superficies de vídeo corto

### 4.1 Señales y IDs conocidos

La regla de oro: **ID exacto + visibilidad + tamaño relativo a la ventana**, nunca texto localizado. Los IDs cambian entre versiones; se documentan como best-effort.

| App / superficie | Señales primarias | Evidencias / notas |
|---|---|---|
| Instagram Reels | `clips_viewer_view_pager` visible y alto ≥60% + (`clips_single_media_component` ≥60% **o** `clips_tab` seleccionado) | Verificado en IG 453.0.0.57.79 / Android 17; el pager puede existir con tamaño 0, hay que exigir tamaño y visibilidad [11][14] |
| Instagram Stories | `reel_viewer_root` (y variantes `reel_viewer_*`) visible a pantalla completa | En el código interno de IG “reel” = Stories y “clips” = Reels; señal no verificada en HyperOS 2.0 [12][13] |
| YouTube Shorts | `reel_watch_player` o `reel_player_page_container` con alto ≥60–80%; `reel_recycler` solo como señal débil | Verificado en YouTube 21.41/21.42; no usar `shorts_container`/`reel_recycler` solos porque aparecen en estanterías del feed [15][16][17] |
| X / Twitter vídeo full-screen | test tag `VideoTab` con alto ≥80% | X usa Compose y expone test tags como resource-id; verificado en X 12.38.1-prod.01; excluir `MediaGallery` y `PostDetail` [11] |
| YouTube Music Samples (opcional) | `reel_recycler` / `reel_watch_player` / `reel_player_page_container` ≥60% | Mismo componente que Shorts; excluir `player_page` ≥90% [11] |

Fragilidad: Instagram ofusca y rota IDs (Stories es lo más inestable); YouTube es multi-activity/fragment y el nombre de activity (`WatchWhileActivity`, `Shell$HomeActivity`) **no** distingue Shorts, solo el árbol; X puede cambiar test tags, y `VideoTab` requiere que la app exponga `testTagsAsResourceId`.

### 4.2 Algoritmo

```kotlin
fun detect(root: AccessibilityNodeInfo, pkg: String, win: Rect): Detection? {
    for (rule in rules[pkg].sortedByDescending { it.priority }) {
        if (rule.excludes.any { hit(root, pkg, it, win) }) continue
        val anyOk = rule.anyOf.isEmpty() ||
            rule.anyOf.any { hit(root, pkg, it, win) }
        if (rule.requires.all { hit(root, pkg, it, win) } && anyOk)
            return Detection(rule, confidence = 0.9)
    }
    return null
}

fun hit(root, pkg, spec, win): Boolean =
    root.findAccessibilityNodeInfosByViewId("$pkg:id/${spec.id}").any { n ->
        val b = Rect().also(n::getBoundsInScreen)
        n.isVisibleToUser && b.width() > 0 &&
        b.height() >= win.height() * spec.minHeight &&
        b.width() >= win.width() * (spec.minWidth ?: 0.5f)
    }
```

- `findAccessibilityNodeInfosByViewId` es nativo y rápido; úsalo primero. Fallback BFS solo si falla, con presupuesto de 10 ms / 200 nodos / profundidad 14 y prefijos conocidos (`clips_`, `reel_`).
- `win` es la ventana de la app, no `displayMetrics`; así funcionan split-screen, plegables y rotación. Recolectar snapshots (id, bounds, visible, selected, class) en main y evaluar en un `Executor`.
- Reintentar 2–3 veces a 300 ms si el árbol está vacío al abrir [18]. Prioridad: `whole_app` > `stories`/`reels` > `surface`; `exclude` siempre gana.

### 4.3 Evitar falsos positivos

| Riesgo | Mitigación |
|---|---|
| `clips_viewer_view_pager` con tamaño 0 | exigir `isVisibleToUser`, ancho/alto >0 y ratio ≥0.6 [14] |
| Estantería de Shorts en Home/Search | no usar `reel_recycler`/`shorts_container`/`shorts_shelf` como señal fuerte; exigir player con altura [16] |
| Stories confundidas con Reels | reglas separadas; en Reels excluir `reel_viewer_root`; en Stories exigir `reel_viewer_*` y no `clips_*` |
| Reel abierto desde DM | excluir `direct_inbox_action_bar`, `message_thread_container`, etc.; toggle “permitir reels de DM” [19] |
| Split-screen/PiP | ventana <60% de alto: no evaluar superficie ni bloquear |
| Transición de activity | gracia de 300–800 ms + 2 muestras; histéresis de salida 1,5 s |
| Cambio de versión | `versionCode` en la regla; si cambió, “no verificado” y conservador (permitir salvo `whole_app`) |

No leer texto (solo IDs/test tags), ignorar `packageName` nulo/ventanas de sistema/IME/propia app, no evaluar con pantalla apagada o keyguard, limitar `WINDOW_CONTENT_CHANGED` a 4/s y no apilar overlays.

### 4.4 Fallback a app completa

Tres modos: `off`, `surfaces`, `whole_app`. En `whole_app` se ignora la detección y se muestra pausa al entrar, con límite diario opcional. En `surfaces`, si no hay match no se bloquea; `strictUnknown` bloquea tras 2 s en pantalla desconocida. El modo debe ser visible en la UI y registrarse en el log de intervenciones.

## 5. Métricas con UsageStatsManager

### 5.1 APIs y eventos

`queryEvents(begin,end)` devuelve `UsageEvents` y requiere `PACKAGE_USAGE_STATS`; los eventos se guardan “unos días” (~7–10), hay que importar a diario [20]. `queryUsageStats(INTERVAL_DAILY,...)` agrega por calendario y expande al intervalo completo: útil para ranking, malo para límites que resetean a medianoche [20][21]. `queryEventStats` sirve para totales de pantalla, no para sesiones por app.

| Evento | Valor | Uso |
|---|---:|---|
| `ACTIVITY_RESUMED` | 1 | inicio de sesión (contador por actividad) |
| `ACTIVITY_PAUSED` / `ACTIVITY_STOPPED` | 2 / 23 | fin; puede no llegar si el proceso muere |
| `SCREEN_INTERACTIVE` / `SCREEN_NON_INTERACTIVE` | 15 / 16 | pantalla encendida / apagada-AOD |
| `KEYGUARD_SHOWN` / `KEYGUARD_HIDDEN` | 17 / 18 | bloqueo / desbloqueo |
| `DEVICE_SHUTDOWN` | 26 | cerrar sesiones abiertas |

`SCREEN_INTERACTIVE` **no** significa “desbloqueado”; `ACTIVITY_RESUMED` **no** prueba uso humano [22].

### 5.2 Reconstrucción de sesiones

Contador por paquete, no pares ingenuos (una app puede tener varias activities):

```kotlin
when (e.eventType) {
  ACTIVITY_RESUMED -> {
      val count = active[e.pkg] ?: 0
      if (count == 0) start[e.pkg] = e.timeStamp
      active[e.pkg] = count + 1
  }
  ACTIVITY_PAUSED, ACTIVITY_STOPPED -> {
      val left = ((active[e.pkg] ?: 0) - 1).coerceAtLeast(0)
      active[e.pkg] = left
      if (left == 0) close(e.pkg, e.timeStamp)
  }
  SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, DEVICE_SHUTDOWN -> closeAll(e.timeStamp)
}
```

- Clip a `[begin,end)`; si queda abierta, cerrar en `min(now,end)` y marcarla “live”.
- Cerrar al apagar/bloquear evita que una app “resumed” tras el keyguard infle el uso.
- Ignorar `systemui`, launchers y la propia app para “tiempo de pantalla”; en el listado, solo apps de usuario.
- Multi-window/PiP: puede haber dos apps `RESUMED`; usar la ventana superior de accesibilidad y excluir PiP (<20% de área o sin foco) para evitar doble conteo.

### 5.3 Métricas pedidas

| Métrica | Cálculo |
|---|---|
| Tiempo de pantalla | suma de intervalos `SCREEN_INTERACTIVE → SCREEN_NON_INTERACTIVE`; si falta el cierre, usar `PowerManager.isInteractive` al consultar |
| Desbloqueos | transiciones `KEYGUARD_SHOWN → KEYGUARD_HIDDEN`; deduplicar <1 s; si falta `SHOWN`, contar `KEYGUARD_HIDDEN` solo si había pantalla interactiva previa |
| Tiempo por app | sesiones reconstruidas, recortadas a pantalla interactiva y no keyguard |
| Primera hora | primer `KEYGUARD_HIDDEN` del día local; suma de uso en `[t, t+60 min)`; si no hubo desbloqueo, 0 |
| Pre-sueño | en `[20:00, 08:00]`, buscar el hueco de pantalla apagada ≥3 h más largo; inicio = “sleep onset”; sumar uso en `[onset−90 min, onset)` |

“Primera hora” se define desde el primer desbloqueo, no desde medianoche; el usuario puede configurar 60/90/120 min. “Pre-sueño” es configurable (ventana y minutos) para turnos de noche; sin configuración, el algoritmo anterior es solo una estimación.

### 5.4 Precisión y rarezas

- **Android 14**: hay reportes de que `queryEvents` no devuelve los eventos más recientes (se ve el launcher en vez de YouTube). Workaround: `end = now − 60 s`, accesibilidad para el presente y reconciliación posterior [23][24].
- Devuelve `null` si el usuario no está desbloqueado (Android 11+); comprobar `UserManager.isUserUnlocked`.
- Retención corta: si el móvil está apagado días, se pierden eventos; importar al boot, al abrir y cada 6 h (WorkManager).
- Zonas/DST: guardar UTC y calcular el día con `LocalDate`/`ZoneId`; nunca `millis/86400000`.
- Work profile/multi-usuario no soportado; etiquetar todo como “estimación”, comparar con Digital Wellbeing y mostrar cobertura.

## 6. Escala de grises

Claves `Settings.Secure`: `accessibility_display_daltonizer` = `0` (monocromía), `11/12/13` otras correcciones; `accessibility_display_daltonizer_enabled` = `1/0`.

```kotlin
val cr = context.contentResolver
val prev = Settings.Secure.getInt(cr, "accessibility_display_daltonizer", -1)
val prevOn = Settings.Secure.getInt(cr, "accessibility_display_daltonizer_enabled", 0)
Settings.Secure.putInt(cr, "accessibility_display_daltonizer", 0)
Settings.Secure.putInt(cr, "accessibility_display_daltonizer_enabled", 1)
```

- Requiere `WRITE_SECURE_SETTINGS`; sin él, `SecurityException` (capturar y mostrar estado).
- Guardar/restaurar los valores previos al desactivar, al acabar la ventana y en `onDestroy`; un `WatchdogWorker` restaura si la app muere con gris activo.
- HyperOS: “corrección de color”/“modo lectura” pueden solaparse; probar que no lo revierte. Si el OEM ignora la clave no hay API alternativa sin root; documentarlo.
- No usar overlay gris: no tiñe otras apps y rompe contraste.

## 7. HyperOS 2.0: fiabilidad

HyperOS añade capas propietarias sobre Android 14. Lo que funciona en AOSP no basta.

| Problema | Evidencia | Mitigación |
|---|---|---|
| Autostart bloquea receivers | Ajuste propietario; el receiver no arranca tras reboot | Activarlo a mano; `cmd appops set PKG AUTO_START allow` es best-effort (op 10008), verificar con `appops get` [25][26] |
| Battery saver congela | “No restrictions” por app; Doze whitelist | `dumpsys deviceidle whitelist +PKG`; `am set-standby-bucket PKG active`; “Sin restricciones” suele requerir UI [26][27] |
| Ultra battery saver / accesibilidad off | HyperOS fuerza `force-stop` (`LockScreenClean`) y Android borra el servicio al force-stop | Evitar ultra saver; auto-reparar `enabled_accessibility_services` al arrancar/abrir; tras force-stop no se puede ejecutar nada [28] |
| “Ventanas emergentes en segundo plano” | Permiso MIUI para overlays | Activar en “Otros permisos” si se usa `TYPE_APPLICATION_OVERLAY`; el de accesibilidad normalmente no lo necesita, verificar |
| `settings put secure` falla | MIUI exige “Depuración USB (seguridad)” | Activarla en Opciones de desarrollador |
| Appops/whitelist no persisten; icono oculto rompe batería | Reportes HyperOS | Reaplicar en `BootReceiver`, verificar tras reboot y no ocultar el icono |

Checklist: Autostart ON; Batería → Sin restricciones; Recientes → candado; Otros permisos → ventanas emergentes si aplica; Depuración USB (seguridad). Tras reiniciar: `dumpsys accessibility`, `appops get`, `dumpsys deviceidle whitelist`.

## 8. Rendimiento, batería y privacidad

- **Eventos**: `WINDOW_CONTENT_CHANGED` puede llegar a decenas/s. Filtrar por paquete antes de tocar el árbol, throttle 4/s; árbol completo solo en `WINDOW_STATE_CHANGED` y, en contenido, ≤1/s.
- **Presupuesto**: walk ≤10 ms, ≤200 nodos, profundidad ≤14; snapshots inmutables; no retener `AccessibilityNodeInfo` (recycle en API <33).
- **Overlay/FGS**: pre-inflar y evitar Compose en el camino caliente (p95 <250 ms); sin wake locks; `KEEP_SCREEN_ON` solo durante la pausa.
- **UsageStats**: cada 5–15 min y en screen on/off; agregación diaria cada 6 h. Memoria <60 MB, logs ring buffer 1–2 MB, sin bitmaps/texto.
- **Privacidad**: sin `INTERNET`, `allowBackup="false"`, `dataExtractionRules` que excluyan todo; logs solo IDs/bounds/paquetes; consentimiento explícito y borrado total. Limitar `packageNames` reduce lo entregado, pero pierde el evento del launcher para ocultar el overlay; valorar launcher + system UI + objetivos.

## 9. Test en dispositivo físico

Un emulador no valida HyperOS ni el killer OEM. Mínimo: un Pixel/stock Android 14 y un dispositivo con HyperOS 2.0 real.

Matriz:

| Escenario | Esperado |
|---|---|
| Reels/Stories desde tab, feed, Explore, perfil, DM | overlay solo donde corresponda; DM permitido si el toggle está off |
| Shorts desde tab, Home, búsqueda, canal, deep link | overlay; no bloquear feed normal |
| X vídeo full-screen desde timeline/post/búsqueda | overlay; timeline y galería normales |
| Feed, comentarios, búsqueda, perfil | nunca overlay |
| Rotación, split-screen, PiP, plegable | sin overlay en ventana pequeña; reevaluar al volver |
| Pantalla off/on, keyguard, llamada, alarma | overlay oculto; no re-show a ciegas |
| Reboot, update, force-stop, ultra saver, 72 h | servicio vuelve/se avisa; sin ANR/crash; CPU/batería aceptables |

Herramientas: `uiautomator dump` para IDs (pausar el vídeo si falla), `dumpsys window`, `dumpsys accessibility`, `logcat`, `screenrecord`, Perfetto, `gfxinfo`, `batterystats`. Para métricas, comparar un día con Digital Wellbeing y registro manual; probar cambio de hora/zona y medianoche. En debug, inyectar `Clock` y eventos sintéticos; no cambiar la hora del dispositivo.

## 10. Comandos ADB

Sustituir `com.example.lockin` y `.a11y.LockInAccessibilityService` por los reales.

### 10.1 Conceder

```bash
adb install -r -g app-debug.apk
adb shell pm grant com.example.lockin android.permission.POST_NOTIFICATIONS
adb shell pm grant com.example.lockin android.permission.WRITE_SECURE_SETTINGS
adb shell appops set com.example.lockin GET_USAGE_STATS allow
adb shell appops set com.example.lockin ACCESS_RESTRICTED_SETTINGS allow
adb shell appops set com.example.lockin SYSTEM_ALERT_WINDOW allow  # solo fallback

CUR=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')
if [ -z "$CUR" ] || [ "$CUR" = "null" ]; then
  NEW="com.example.lockin/com.example.lockin.a11y.LockInAccessibilityService"
else
  NEW="$CUR:com.example.lockin/com.example.lockin.a11y.LockInAccessibilityService"
fi
adb shell settings put secure enabled_accessibility_services "$NEW"
adb shell settings put secure accessibility_enabled 1

adb shell dumpsys deviceidle whitelist +com.example.lockin
adb shell cmd appops set com.example.lockin RUN_ANY_IN_BACKGROUND allow
adb shell cmd appops set com.example.lockin RUN_IN_BACKGROUND allow
adb shell am set-standby-bucket com.example.lockin active
adb shell cmd appops set com.example.lockin AUTO_START allow  # MIUI best-effort
```

En HyperOS, activar antes “Depuración USB (configuración de seguridad)” o `settings put secure` puede fallar. `ACCESS_RESTRICTED_SETTINGS` es el workaround para apps sideloaded en Android 13+; la vía oficial es Ajustes → Apps → app → ⋮ → “Permitir ajustes restringidos” [29][30].

### 10.2 Revertir

```bash
adb shell pm revoke com.example.lockin android.permission.WRITE_SECURE_SETTINGS
adb shell pm revoke com.example.lockin android.permission.POST_NOTIFICATIONS
adb shell appops set com.example.lockin GET_USAGE_STATS default
adb shell appops set com.example.lockin ACCESS_RESTRICTED_SETTINGS default
adb shell appops set com.example.lockin SYSTEM_ALERT_WINDOW default
adb shell dumpsys deviceidle whitelist -com.example.lockin
adb shell cmd appops set com.example.lockin RUN_ANY_IN_BACKGROUND default
adb shell cmd appops set com.example.lockin RUN_IN_BACKGROUND default
adb shell am set-standby-bucket com.example.lockin rare
adb shell cmd appops set com.example.lockin AUTO_START default

CUR=$(adb shell settings get secure enabled_accessibility_services | tr -d '\r')
REM=$(printf '%s' "$CUR" | tr ':' '\n' | grep -v '^com\.example\.lockin/' | paste -sd: -)
if [ -n "$REM" ]; then
  adb shell settings put secure enabled_accessibility_services "$REM"
else
  adb shell settings delete secure enabled_accessibility_services
  adb shell settings put secure accessibility_enabled 0
fi
adb shell settings put secure accessibility_display_daltonizer_enabled 0
adb uninstall com.example.lockin
```

No ejecutar `settings put secure enabled_accessibility_services ""` sin comprobar: desactiva **todos** los servicios. Tras desinstalar, verificar que el componente no quede en la lista.

### 10.3 Diagnóstico

```bash
adb shell dumpsys accessibility | grep -A8 -i lockin
adb shell settings get secure enabled_accessibility_services
adb shell settings get secure accessibility_enabled
adb shell appops get com.example.lockin
adb shell dumpsys deviceidle whitelist | grep lockin
adb shell dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'
adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml
adb logcat -c && adb logcat | grep -iE 'lockin|AccessibilityService|FATAL'
```

## 11. Matriz de riesgos

| # | Riesgo | Prob. | Impacto | Mitigación | Residual |
|---|---|---|---|---|---|
| 1 | Cambian IDs/UI de IG/YouTube/X | Alta | Alto | Reglas versionadas, multi-señal, radar, fallback whole-app, `verifiedOn` | Medio |
| 2 | HyperOS mata/desactiva el servicio | Alta | Alto | Autostart, sin restricciones, lock, boot receiver, auto-reparación | Medio |
| 3 | Falsos positivos (DM, feed, Stories) | Media | Alto | exclusiones, tamaño/visibilidad, histéresis, modo conservador | Medio |
| 4 | Overlay no aparece o no cubre | Media | Alto | a11y overlay, test HyperOS, insets, fallback notificación | Medio |
| 5 | UsageStats inexacto/incompleto | Alta | Medio | eventos + accesibilidad, lag 60 s, agregados, etiqueta “estimación” | Medio |
| 6 | FGS/BAL bloqueado tras update a Android 15 | Media | Alto | target 34, specialUse, no activities, catch exceptions | Bajo-Medio |
| 7 | Restricted settings/grants perdidos | Media | Medio | checklist, appops, re-grant documentado | Bajo |
| 8 | Gris ignorado por OEM | Baja | Medio | probar, guardar/restaurar, aviso claro | Bajo |
| 9 | Privacidad (a11y lee pantalla) | Media | Alto | sin INTERNET, filtro, no texto, consentimiento | Bajo |
| 10 | ToS de las apps | Baja | Medio | uso personal, sin redistribuir contenido | Bajo |

**Top 5:** (1) drift de IDs, (2) killer/desactivación HyperOS, (3) falsos positivos, (4) overlay no visible, (5) métricas incompletas.

## 12. Recomendaciones de código

- `EventRouter` con `Flow` y `debounce`; nada pesado en `onAccessibilityEvent`. `RuleEngine` puro con fixtures JSON sanitizados (feed, DM, Stories, shelf, gallery).
- `OverlayController` con estado explícito y un solo `View`; `show()`/`hide()` en main; `onUnbind` limpia.
- `UsageRepository` idempotente (`lastImportedTs`, upsert por `pkg/startTs`); `GrayscaleController` con `Mutex` y restauración persistida.
- `SetupChecker` con estado real (accesibilidad, usage, notificaciones, batería, overlay) y comandos ADB copiables; `DebugRadar` con paquete/activity, IDs, regla y latencia.
- `OemCompat` por `MANUFACTURER/BRAND` y HyperOS (`ro.mi.os.version.*`/`Build.DISPLAY`), sin hardcodear solo `xiaomi`.
- `SelfHeal` **opt-in**: añadir el componente a `enabled_accessibility_services` solo si el usuario lo activó y hay `WRITE_SECURE_SETTINGS`; nunca silencioso. `WatchdogWorker` cada 6 h avisa/restaura gris.
- Tests de sesiones con eventos sintéticos: varias activities, screen off, keyguard, DST, medianoche, sesión abierta.
- Sin `QUERY_ALL_PACKAGES` (usar `<queries>`); sin `AlarmManager` exacto ni WorkManager para tiempo real (solo agregados/watchdog).

## 13. Fuentes

1. FGS types: https://developer.android.com/develop/background-work/services/fgs/service-types
2. FGS obligatorios en 14: https://developer.android.com/about/versions/14/changes/fgs-types-required
3. Restricciones FGS background: https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
4. Cambios Android 15: https://developer.android.com/about/versions/15/behavior-changes-15
5. Accessibility service: https://developer.android.com/guide/topics/ui/accessibility/service
6. Permiso de notificaciones: https://developer.android.com/develop/ui/views/notifications/notification-permission
7. Cambios Android 13: https://developer.android.com/about/versions/13/behavior-changes-13
8. Capas AOSP: https://android.googlesource.com/platform/frameworks/base/+/master/services/core/java/com/android/server/policy/WindowManagerPolicy.java
9. `isTrustedOverlay`: https://android.googlesource.com/platform/frameworks/native/+/refs/heads/pie-qpr1-s2-release/services/inputflinger/InputWindow.cpp
10. Codelab a11y overlay: https://codelabs.developers.google.com/codelabs/developing-android-a11y-service
11. Reglas StopScroll: https://github.com/StormberryAS/StopScroll/blob/main/rules/screen-rules.json
12. “reel” = Stories, “clips” = Reels: https://medium.com/@thoratom1104/reverse-engineering-instagram-to-fix-my-screen-time-0f3d00117138
13. Unscroll IDs: https://github.com/broisnees/phone
14. Scrolless PR #69: https://github.com/duartebarbosadev/Scrolless/pull/69
15. ShortsBlocker PR #14: https://github.com/undisputedP/ShortsBlocker/pull/14
16. Argus: https://vivekjutture.hashnode.dev/argus
17. Feedcut: https://github.com/Yxonyx/feedcut
18. Shorts inconsistente: https://stackoverflow.com/questions/79400328/
19. Reel_block: https://github.com/madirewolf/Reel_block
20. UsageStatsManager: https://developer.android.com/reference/android/app/usage/UsageStatsManager
21. Replay de UsageEvents: https://dev.to/tryreclaim/daily-app-limits-on-android-replaying-usageevents-instead-of-trusting-the-daily-buckets-3hc8
22. Pitfalls de UsageStats: https://zekastra.com/forensic/library/android-usage-stats/
23. Bug Android 14: https://stackoverflow.com/questions/77410929/
24. Truncado histórico: https://gitlab.e.foundation/e/os/android_frameworks_base/-/commit/8a0a614f451050d736215b8852743d0c4168f0f7
25. OEM power: https://apkpad.com/override-oem-power-management-shell-commands/
26. Monik: https://github.com/vovaxa55/monik
27. Checklist HyperOS: https://www.reddit.com/r/Xiaomi/comments/onv31u/
28. HyperOS a11y fix: https://github.com/chkndrp/hyperos-accessibility-fix
29. Restricted settings: https://support.google.com/android/answer/12623953
30. Appop restricted: https://gitlab.com/fdroid/fdroidclient/-/work_items/2680
