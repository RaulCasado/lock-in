# Documentation index

Design notes, research and decisions for Lock In. The project README is the front page and user guide; this page lists the deeper documents.

## Guides

- [SCIENCE.md](SCIENCE.md) — full evidence, effect sizes and limits behind each mechanism.
- [SETUP.md](SETUP.md) — every permission, HyperOS/Xiaomi steps, release signing and the full troubleshooting table.
- [ARCHITECTURE.md](ARCHITECTURE.md) — module details, the event path from opening an app to the pause, and decision records.

## Quality and device checks

- [QUALITY_GATES.md](QUALITY_GATES.md) — build commands, Detekt, Spotless, Kover thresholds, mutation testing, guards and privacy checks.
- [HYPEROS_CHECKLIST.md](HYPEROS_CHECKLIST.md) — manual test matrix for HyperOS and a physical device.

## Architecture decisions

- [ADR-002-navegacion.md](adr/ADR-002-navegacion.md) — tabs, local navigation state and BackHandler in the first stage.
- [ADR-006-usage-events-workmanager.md](adr/ADR-006-usage-events-workmanager.md) — replaying `UsageEvents` with WorkManager instead of daily buckets.
- [ADR-007-pantalla-de-pausa-propia.md](adr/ADR-007-pantalla-de-pausa-propia.md) — why the pause is a separate Activity with an overlay fallback.
- [ADR-008-proteccion-por-vivacidad.md](adr/ADR-008-proteccion-por-vivacidad.md) — measuring protection by a live service heartbeat, self-repair and user alerts.

## Research

These are working research dossiers written during design; they are mostly in Spanish and are not medical advice.

- [01_ciencia_doomscroll.md](research/01_ciencia_doomscroll.md) — evidence on short video, doomscrolling, friction, budgets, grayscale, feedback and review.
- [02_android_tecnico.md](research/02_android_tecnico.md) — Android 14+ technical design: accessibility, overlays, usage metrics, grayscale and HyperOS.
- [03_buenas_practicas_codigo.md](research/03_buenas_practicas_codigo.md) — code practices used for the pure modules and tests.
- [04_ux_ui.md](research/04_ux_ui.md) — UX/UI notes and design principles.
- [05_ux_onesec.md](research/05_ux_onesec.md) — analysis of One Sec as an interaction reference.
- [06_que_funciona.md](research/06_que_funciona.md) — later evidence review behind the scroll closure, 24-hour delay and scoped grayscale.
