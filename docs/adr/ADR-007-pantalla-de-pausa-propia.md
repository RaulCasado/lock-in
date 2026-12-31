# ADR-007 — Pantalla de pausa propia (Activity) en vez de overlay

- **Estado:** aceptado
- **Contexto:** en un dispositivo con HyperOS (Android 14) la pausa se veía con parpadeos, a veces se cerraba sola (incluso al ir a elegir el tiempo) y al subir o bajar el volumen se reiniciaba. La pausa era una ventana `TYPE_ACCESSIBILITY_OVERLAY` puesta encima de la app.

## Causas encontradas

1. **Panel de volumen de HyperOS.** `com.miui.misound` abre una ventana que el servicio tomaba como «app en primer plano». Al cerrarse, la app bloqueada «volvía a entrar» y la pausa se reiniciaba. `ForegroundTracker` resuelve ahora la app desde la ventana `TYPE_APPLICATION` activa o enfocada (`service.windows`), no desde el paquete del evento.
2. **Modo Firme sustituía el bloqueo por presupuesto.** Con cada evento, `PauseCoordinator` cambiaba un bloqueo de presupuesto por una pausa de «mantén pulsado». La pantalla se cerraba y se volvía a abrir (parpadeo y animación de tarea), y además ofrecía una forma de abrir la app pasado el límite diario. Ahora solo se sustituye una pausa que se pueda saltar con un toque; un bloqueo de presupuesto se queda como está.
3. **Un `hide()` tardío cerraba el selector de tiempo.** `hide()` se llamaba desde un hilo de trabajo y llegaba al hilo principal *después* del `show()` siguiente, que va por `Dispatchers.Main` con mensajes asíncronos que adelantan a los síncronos. Resultado: el selector se cerraba y reaparecía. `ActivityPausePresenter` numera las llamadas y descarta un `hide()` más antiguo que el último `show()`.
4. **Se perdía el último evento de contenido de una ráfaga.** El throttle de `EventRouter` descartaba el evento final, así que la detección de Reels/Shorts llegaba tarde. Ahora el throttle procesa el último evento (*trailing*): la latencia de detección baja de ~550–700 ms a ~200–500 ms.

## Decisión

- La pausa es una **Activity propia** (`PauseActivity`, Compose, `singleInstance`, `taskAffinity` separada, `excludeFromRecents`, tema con ventana de arranque oscura y sin animación de apertura). Tapa la app de debajo en vez de flotar sobre ella: el sistema le da foco, Atrás, volumen e IME sin pelearse con la app.
- El overlay se mantiene solo como **respaldo** si la Activity no puede abrirse.
- El cierre se aplaza 120 ms (`HIDE_GRACE_MS`): si llega otro `show()` en ese margen, la pantalla se reutiliza en el sitio en vez de cerrarse y reabrirse.
- «Cerrar» en una superficie (Reels, Shorts, Historias) hace **Atrás dentro de la app**; en app completa vuelve al launcher.

## Consecuencias

- La app bloqueada puede verse ~0,2–0,5 s antes de que la pausa la tape: es el tiempo de detección y de arranque de la Activity.
- `uiautomator dump` no ve la `PauseActivity`; para pruebas por ADB hay que usar capturas y `dumpsys activity activities`.
- Verificado en un dispositivo con HyperOS: un solo lanzamiento por pausa, el volumen no la reinicia, pausa → selector sin cierre, «Mejor no» y «Salir de Reels» vuelven al feed de Instagram, «Cerrar TikTok» vuelve al inicio del móvil.
