# ADR-006 — Replay de `UsageEvents` + WorkManager para métricas

- **Fecha:** 2026-11-14
- **Estado:** aceptado
- **Contexto:** Etapa 2 debe medir seis métricas sin OneSec, sin Bienestar digital y sin `INTERNET`. `queryUsageStats(INTERVAL_DAILY)` agrega por calendario y expande el intervalo completo, por lo que no sirve para límites que resetean a medianoche ni para reconstruir sesiones. `UsageStatsManager.queryEvents` sí devuelve eventos con timestamp, pero Android 14 puede no entregar los últimos segundos y el historial se conserva pocos días.

## Decisión

1. La fuente de verdad son los **eventos crudos** (`queryEvents`), no los buckets diarios.
2. Se consulta `[last_import − 10 min, now − 60 s]`; el solapamiento y el índice único de Room hacen la importación idempotente.
3. `UsageSessionizer` reconstruye sesiones y `MetricsCalculator` calcula los seis agregados con `Instant` + `ZoneId` + `LocalDate`.
4. Room guarda eventos/sesiones 14 días y `daily_metrics` 400 días. Los agregados son recalculables mientras existan eventos.
5. La importación se dispara al abrir la app, al encender pantalla, en boot/package-update/unlock y cada 6 h con WorkManager.
6. `last_import_ts` solo avanza después de una transacción correcta. El borrado de mediciones deja un marcador `discard_before_ts` para que la ventana de solapamiento no reimporte datos borrados.
7. La UI etiqueta los datos como estimación y muestra cobertura/última importación.

## Consecuencias

- Ventana de hasta 60 s de retraso respecto al reloj de pared (`now − 60 s`).
- Si un OEM omite `SCREEN_*`, el cálculo usa la unión de sesiones en primer plano como cota inferior y lo etiqueta como estimación.
- WorkManager es best-effort: Doze/OEM puede retrasar el trabajo de 6 h; abrir la app y encender pantalla reducen el hueco.
- No se usan alarmas exactas ni polling; el consumo y la batería se mantienen acotados.
- La accesibilidad podrá aportar el presente en tiempo real, pero no sustituye al histórico de `UsageStats`.
- `pause_events` se añade con una migración v2→v3 cuando existan pausas/overlay; no se crea una tabla vacía antes.
- La detección real de PiP necesita la ventana/foco de accesibilidad; `pipPackages` es el gancho de pruebas.
