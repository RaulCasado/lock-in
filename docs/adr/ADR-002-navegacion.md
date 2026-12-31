# ADR-002 — Navegación de Etapa 1: pestañas + BackHandler

- **Fecha:** 2026-11-14
- **Estado:** aceptado para la navegación inicial con tres destinos y sin deep links.

## Contexto

La Etapa 1 solo tiene tres destinos de primer nivel (Hoy, Progreso, Ajustes) y un
onboarding lineal. No hay detalle de fase, configuración de app ni deep links.
Meter un `NavHost` ahora añadiría rutas, back stack y argumentos sin un caso de uso
que los justifique. El back del sistema debía volver a Hoy desde Progreso/Ajustes y
el onboarding debía conservar su paso al rotar.

## Decisión

- La navegación principal es estado local guardado con `rememberSaveable`:
  `MainTab` (TODAY, PROGRESS, SETTINGS) y `MainScaffoldContent`.
- `BackHandler(enabled = selectedTab != TODAY)` vuelve a Hoy desde Progreso y
  Ajustes. En Hoy, el back sigue saliendo de la Activity.
- El onboarding es un stepper de 7 pasos con estado `rememberSaveable` y su propio
  `BackHandler` para volver al paso anterior.
- `navigation-compose` permanece en el catálogo, pero no es dependencia de la app
  en Etapa 1: no se añade una librería sin rutas que la usen.

## Consecuencias

- El comportamiento de back es el esperado y está cubierto por
  `MainScaffoldBackTest`.
- El estado de pestaña sobrevive a rotación y muerte de proceso dentro de la
  Activity; no hay deep links todavía.
- En Etapa 2, cuando existan detalle de fase, configuración de app y deep links,
  se sustituye `MainScaffoldContent` por un `NavHost` con rutas `today`,
  `progress`, `settings` y `detail/*`. La migración no cambia los contratos de los
  ViewModels ni de los repositorios.
- Se revisa también si Nav3 está suficientemente estable; Navigation Compose 2.9.6
  se mantiene como opción por defecto.
