# Checklist de un dispositivo con HyperOS 2.0

> **Pendiente de ejecutar.** El dispositivo físico está bloqueado y no se ha tocado. Esta matriz se ejecutará más adelante con autorización explícita. El AVD `Medium_Phone_API_36.1` solo valida la lógica y la UI, no el killer OEM.

## 1. Preparación

- [ ] Activar “Depuración USB (configuración de seguridad)” en Opciones de desarrollador.
- [ ] Instalar el APK debug firmado.
- [ ] Conceder `GET_USAGE_STATS` (appops/UI).
- [ ] Conceder `WRITE_SECURE_SETTINGS` por ADB.
- [ ] Activar Accesibilidad → Lock In (preservando otros servicios).
- [ ] Activar Autostart, Batería → Sin restricciones y candado en Recientes.
- [ ] **Tras cada reinstalación**, volver a permitir el Inicio automático: `adb install -r` lo deja
  en `ignore` (`adb shell appops get com.raul.lockin 10008`; arreglo:
  `adb shell appops set com.raul.lockin 10008 allow`). Mirar también el interruptor en la lista
  de Inicio automático: puede seguir apagado aunque el app-op diga `allow`. Sin él, una limpieza de memoria deja las
  pausas apagadas hasta abrir la app (ver ADR-008).
- [ ] `dumpsys deviceidle whitelist +com.raul.lockin` y `AUTO_START` best-effort.
- [ ] Verificar `dumpsys accessibility`, `appops get`, `settings get secure`.

## 2. Apps y superficies

| Escenario | Acción | Esperado | Resultado |
|---|---|---|---|
| TikTok activo | Abrir TikTok | Pausa <1 s, “Cerrar” sale, “Abrir igualmente” solo al acabar la cuenta atrás | [ ] |
| TikTok presupuesto 0 | Abrir TikTok; pulsar “Cerrar” | Overlay sin “Abrir igualmente”; vuelve al launcher; al reabrir, el bloqueo reaparece | [ ] |
| Instagram Reels | Abrir Reels desde tab, feed, Explore y perfil | Overlay; feed/perfil normal no | [ ] |
| Instagram Reels desde DM | Abrir Reel en mensaje | Overlay si el toggle DM está activo; documentar | [ ] |
| Instagram Stories | Abrir Historia | Overlay; no confundir con Reels | [ ] |
| YouTube Shorts | Abrir Shorts desde tab, Home, búsqueda y canal | Overlay; feed normal no | [ ] |
| YouTube estantería | Home con estantería de Shorts | No overlay | [ ] |
| X vídeo | Abrir vídeo full-screen desde timeline/post/búsqueda | Overlay; timeline/galería no | [ ] |
| App no configurada | Abrir | Nunca overlay | [ ] |
| Launcher/SystemUI/Ajustes/Teléfono/Alarma/Lock In | Abrir | Nunca overlay | [ ] |

## 3. Ventanas y ciclo de vida

- [ ] Rotación: overlay se redibuja sin tapar botones.
- [ ] Split-screen: ventana pequeña no se evalúa/bloquea.
- [ ] PiP: sin overlay sobre PiP; documentar falsos negativos/positivos.
- [ ] Pantalla off durante pausa: overlay se oculta; al volver se reevalúa.
- [ ] Keyguard/desbloqueo: no re-show a ciegas.
- [ ] Llamada/alarma: overlay se cancela o no aparece.
- [ ] Back/Home: overlay se retira; salida ≤2 toques.
- [ ] Reapertura <60 s: cooldown 8–10 s; reintervención si aplica.

## 4. Presupuestos

- [ ] `null`: sin límite.
- [ ] `0`: bloqueo total; “Cerrar” vuelve al launcher y al reabrir se mantiene el bloqueo.
- [ ] `>0`: aviso/bloqueo al agotar; reset a medianoche local.
- [ ] Cambio de día y DST: el contador vuelve a 0 según `LocalDate`.
- [ ] Pantalla off con presupuesto agotado: no se puede continuar.

## 5. Escala de grises

- [ ] Con TikTok o X delante: `accessibility_display_daltonizer=0`, `..._enabled=1`.
- [ ] Al salir del scroll: restaura los valores previos, incluida la corrección de color propia.
- [ ] Reels y Shorts en gris; Instagram normal, YouTube normal y juegos en color.
- [ ] Reinicio o fuerza de parada: el repaso de fondo devuelve el color.
- [ ] Sin `WRITE_SECURE_SETTINGS`: el cierre sigue funcionando, sin crash.
- [ ] HyperOS “corrección de color”/lectura no revierte el ajuste; documentar.

## 6. Fiabilidad

- [ ] Reboot: MonitorService y accesibilidad vuelven; notificación visible.
- [ ] Force-stop: la app avisa que no protege; no finge.
- [ ] Actualización de APK: `MY_PACKAGE_REPLACED` rearma.
- [ ] 72 h sin ANR/crash; batería aceptable.
- [ ] `dumpsys jobscheduler` muestra import 6 h y watchdog.
- [ ] `dumpsys accessibility` muestra el servicio en `Bound services`, no solo en `Enabled services`.
  Si está en `Crashed services`, Lock In debe mostrar «Las pausas no están funcionando» y
  repararlo sola en ~1 min (`adb shell am crash com.raul.lockin` lo reproduce).

## 7. Privacidad

- [ ] `aapt2 dump permissions` sin `INTERNET`.
- [ ] `allowBackup=false`, extracción total.
- [ ] Logs sin texto, títulos, mensajes ni contraseñas.
- [ ] Export CSV/JSON solo por acción del usuario.
- [ ] Calibración solo IDs/clases/bounds y export manual.
- [ ] Borrado de mediciones no reimporta datos previos.

## 8. Reversión

- [ ] Quitar Lock In de `enabled_accessibility_services` preservando otros.
- [ ] `settings put secure accessibility_display_daltonizer_enabled 0`.
- [ ] Revocar `WRITE_SECURE_SETTINGS` y `GET_USAGE_STATS`.
- [ ] Quitar whitelist de batería/Doze y `AUTO_START`.
- [ ] `adb uninstall com.raul.lockin`.
- [ ] Verificar que no queda el componente de accesibilidad ni el paquete.
