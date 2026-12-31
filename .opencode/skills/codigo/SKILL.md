---
name: codigo
description: Reglas anti-slop para escribir o refactorizar Kotlin en Lock In. Úsala siempre que toques código de producción.
---
# Código

Cada línea hay que mantenerla y probarla. Gana el diff que deja menos código con el mismo comportamiento y se lee igual o mejor.

## Quitar
- Código muerto. Antes de borrar, `grep -rn` del símbolo en todos los módulos, incluidos tests, manifest, proguard, `res/` y Hilt.
- `try/catch`, comprobaciones de null y valores por defecto para casos que el tipo ya impide.
- Interfaces con una sola implementación que ningún test sustituye, y capas que solo reenvían la llamada.
- Compatibilidad con código que ya no existe, alias y parámetros que todos los usos pasan igual.

## Agrupar y partir
- Extrae un helper cuando la misma regla aparece 3 veces, o 2 si divergir sería un bug. Tres líneas parecidas no bastan.
- Parte un archivo por responsabilidad, no por número de líneas. Si no sabes nombrar la pieza con su función, no la partas.
- Con 5 o más parámetros que viajan juntos, usa una `data class` con nombre del dominio. No aplica a composables con slots ni a constructores de Hilt.
- Complejidad alta: guard clauses, tabla de búsqueda o predicado con nombre. No la escondas en una línea ingeniosa.

## Arquitectura
Compose + ViewModel + repositorio: la pantalla pinta un `UiState` y emite acciones, el ViewModel decide, el dominio calcula en Kotlin puro. No añadas otra capa ni otro patrón.

## Límites
- Refactorizar no cambia comportamiento. Si ves un bug, anótalo en tu informe con ruta:línea; no lo arregles de paso.
- No toques archivos fuera de tu tarea, ni `gradle.properties`, firma o versiones.
- No subas umbrales de detekt, no uses `@Suppress` nuevos y no borres tests para que algo pase.
