# ADR-008 — La protección se mide por lo que funciona, no por lo que está configurado

- **Estado:** aceptado
- **Contexto:** durante varios días ninguna app registrada mostró la pausa,
  y la notificación decía «Protección activa».

## Qué pasó

1. **Limpieza de memoria.** La limpieza de memoria de HyperOS (`OneKeyClean`: la X de Recientes o el
   limpiador de Seguridad) mató el proceso de Lock In. `dumpsys activity exit-info` lo registra
   como `reason=13 (OTHER KILLS BY SYSTEM) description=OneKeyClean`.
2. **El monitor volvió, la accesibilidad no.** `MonitorService` es `START_STICKY` y Android lo
   relanzó en un proceso nuevo. El servicio de accesibilidad no: Android lo marcó como
   *crashed* (`dumpsys accessibility` → `Crashed services`, `Bound services:{}`,
   `accessibility_enabled=0`) y no reenlaza un servicio así hasta que su entrada en
   `enabled_accessibility_services` se quita y se vuelve a poner. Los servicios de otras apps quedaron igual.
3. **Nadie se enteró.** `ProtectionStatusProvider` y `SetupChecker` solo miraban si Lock In
   estaba **en la lista** del ajuste. Seguía en la lista, así que todo decía «activo».
4. **Inicio automático.** Una reinstalación dejó el **Inicio automático** de HyperOS
   (`appops` `MIUIOP(10008)`) en `ignore`: la reinstalación lo resetea. Sin él, HyperOS no deja
   que el sistema relance los servicios de la app tras una limpieza. Comprobado: tras
   `adb install -r`, 10008 volvió a `ignore`.

## Decisión

- **`AccessibilityState` = {RUNNING, STOPPED, DISABLED}.** RUNNING exige un latido en proceso
  (`AccessibilityHeartbeat`), que `EventRouter` marca en `onServiceConnected` y borra al
  desenlazarse. Un proceso nuevo arranca sin latido. «En la lista pero sin latido» es STOPPED,
  nunca RUNNING. `ProtectionLevel.ACTIVE` solo con RUNNING.
- **Un único lector del ajuste.** Solo `AccessibilityControl.kt` lee o escribe
  `ENABLED_ACCESSIBILITY_SERVICES`; `ArchitectureTest` falla si otro fichero de producción lo
  nombra. Los dos ficheros que causaron el fallo lo habrían hecho saltar.
- **Autorreparación (`AccessibilityGuardian` + `AccessibilityRecovery`).** Cada minuto (monitor)
  y cada 6 h (watchdog): si STOPPED dura más de 20 s y hay `WRITE_SECURE_SETTINGS`, quita y
  vuelve a poner la entrada de Lock In (1,5 s entre escrituras), conservando las de
  otras apps. Como mucho 3 veces por incidente, separadas 2 min. DISABLED nunca se reactiva:
  lo apagó el usuario.
- **Avisar al usuario.** Si no se puede reparar (sin permiso, o 3 intentos sin éxito, o
  DISABLED): notificación `lockin_alerts` (alta, una por incidente, se retira al volver a
  RUNNING). En la app, un aviso encima de todas las pestañas con qué pasa, **cuándo y por qué
  cerró Android Lock In** (`getHistoricalProcessExitReasons`), «Reactivar ahora», «Abrir
  accesibilidad» y, en dispositivos Xiaomi, «Abrir Inicio automático». La notificación fija dice «Android
  detuvo el servicio de pausas» en vez de «Protección activa». Ajustes muestra
  Activo / Detenido por Android / Desactivado.

## Consecuencias

- Si el proceso no vuelve (HyperOS sin Inicio automático), no hay código de Lock In que pueda
  actuar: la reparación llega al abrir la app (el monitor arranca y repara en ~1 min) o con el
  watchdog. Por eso el aviso pide Inicio automático y el candado en Recientes.
- Verificado en un dispositivo con HyperOS con `am crash com.raul.lockin` (el mismo estado
  *crashed* que en el incidente descrito): al abrir Lock In salió el aviso con la hora del cierre; sin tocar
  nada, el servicio volvió a estar enlazado a los ~60 s, el aviso desapareció y TikTok volvió a
  mostrar la pausa. «Reactivar ahora» lo reparó en menos de 5 s.
- Tests que fijan el caso: `AccessibilityStateTest`, `AccessibilityRecoveryTest`,
  `ProtectionStatusProviderTest` («listed in the settings but not connected is degraded»),
  `AccessibilityControlTest` (conserva los servicios de otras apps, no reactiva lo apagado), `EventRouterTest`
  (latido y nombre real de la clase), `AccessibilityGuardianTest` (el cierre por limpieza de memoria),
  `MonitorNotificationFactoryTest`, `ProtectionViewModelTest` y `ArchitectureTest`.
