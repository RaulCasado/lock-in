# 05 · UX/UI — OneSec como referencia para Lock In

**Fecha:** 2026-11-14 · **Fuentes:** 13 capturas y volcados de `uiautomator` (no incluidos). **Densidad inferida:** 1080×2400 px a 2.75× → 393×873 dp; 44 px = 16 dp.

**Límites de la evidencia.** `24_breathing_text.png` es en realidad el diálogo de paywall; `29` y `30` son la misma pantalla; no hay capturas de onboarding, tema claro, motion ni errores. Los tamaños tipográficos son estimaciones desde cajas de texto (±2 sp).

**Regla.** Se copian patrones de interacción y jerarquía; no marca, textos, ilustraciones ni recursos. Los iconos de apps destino se cargan en runtime con `PackageManager` (uso nominativo); no se empaquetan logos de OneSec ni de terceros.

## 1. Tokens visuales observados

| Rol | Observado | Lectura |
|---|---|---|
| Fondo | `#17171C` base; `#131318` en ajustes; gradiente azul-lila en la cabecera del Resumen (`#4C4D62` → `#1E1E24`) | Gradiente ambiental, no estructural |
| Superficies | `#222228`–`#26262C`; elevada `#2C2C33`; nav `#2A2A31`–`#2D2D34` | Tarjetas tonales, sin sombra |
| Acento | `#C0C1FB` lavanda; sobre acento `#1B1B2E`; contenedor `#3C4276` | CTA, selección, gráficos, toggle |
| Texto | `#F4F1F2` / `#B9BAC4` / `#8A8B94` | Tres niveles; el terciario no siempre llega a AA |
| Bordes | Blanco 6–10 %, 1 px | Separa sin elevar |
| Tipografía | Sans geométrica humanista (tipo Google Sans/Inter): display 40, app bar 24, título 20, cuerpo 16, label 13, caption 12; pesos 400/500/600 | Jerarquía por tamaño, no por peso |
| Radios | Tarjeta 20–24; hero 28; hoja/diálogo 28; botón y chip full | Lenguaje muy redondeado |
| Espaciado | Base 4; gutter 16; padding 16–20; etiqueta→tarjeta 8; grupo→grupo 24–28 | Densidad media |
| Iconos | Línea 24 dp, trazo 1.75–2; círculos tintados de 48 dp por fila; iconos de app 24–32 | Color por categoría, no semántico |
| Tarjetas | Planas, tono + borde; listas agrupadas con divisores inset 16 | Sin elevación real |
| Bottom nav | 64 dp + inset; 4 ítems; icono 24 + label 12; pill 56×32 + label bold | Cuatro destinos, uno redundante |
| Gráficos | Barras 20–24 dp, extremos 100 % redondeados, un acento, sin rejilla, baseline 1 dp, ejes 12 | Legible; sin valores ni contexto |
| Botones y controles | Pill 52 dp; toggle 52×32; checkbox 24; radio-cards 3-up de 72 | Altura táctil generosa |

Paleta monocroma azulada + lavanda; el color se reserva para acento, iconos de fila y hero, y cuatro colores de icono compiten con él. La jerarquía es por tamaño (títulos de 40 sp en 400), lo que falla a 200 % de font scale. Casi ningún texto declara `content-desc` y los gráficos no tienen descripción textual. El hero es una imagen de malla teal→periwinkle, no tokenizada ni escalable a temas: Lock In no la replica.

## 2. Flujos analizados

| Flujo | Qué hace | Qué falla |
|---|---|---|
| **Resumen** | Hero clicable con prevenciones y tiempo; grid de apps + “Añadir”; banner de compartir; nav de 4 | Métricas sin comparación; “204 x” y “10,2 horas” no son lo mismo; banner comercial |
| **Personalizar** | Título 40 sp; upsell Pro; ajustes agrupados; filas con icono, subtítulo y chevron | Pro ocupa el primer viewport; grupos sin lógica; badges PRO/BETA; idioma mezclado |
| **Detalle de app** | Segmented “Estadísticas/Personalizar”; tarjetas; barras de 7 días; toggle, modo y reintervención | Jerarquía invertida (“1” pequeño, “3 minutos” grande); “Last week” en inglés |
| **Distracciones in-app** | Glow radial, ilustración, explicación, checklist por app (Reels, Stories, Shorts, X) | Párrafo centrado de 6 líneas; la flecha se solapa con el título; contenido bajo la cabecera sin scrim |
| **Modo de intervención** | Hoja casi completa; 3 radio-cards; preview; Save/Cancel | “Delayed” y “Always Ask” sin consecuencia; preview estático; sin cierre |
| **Reintervención** | Explicador de 3 teléfonos + lista de apps | No muestra el intervalo; se configura en otra pantalla |
| **Block** | Título/subtítulo, ilustración, dos CTAs | El relleno es “Schedule” y el outline “Start instant block”: prioridad invertida |
| **Permisos / paywall** | Fila de estado; diálogo Pro intersticial | Sin onboarding de permisos; paywall en el flujo de respiración |

**Patrones transversales**

- Dos cabeceras: app bar centrada de 24 sp en Resumen y títulos de 40 sp en el resto. En In-app el título se parte y la flecha queda entre líneas.
- Ajustes en tarjetas agrupadas, muy escaneables, pero con grupos sin lógica (un toggle aislado, luego dos filas).
- El segmented control mezcla consulta y edición; el guardado explícito con preview es la mejor decisión, pero el preview es estático.
- Localización inconsistente (“Last week”, “Intervention mode”) y métricas sin comparación; “1” y “3 minutos” con jerarquía invertida.
- Empty state con dos CTAs del mismo peso y sin estados de carga, error ni “protección inactiva”. Objetivos de 48 dp correctos, pero faltan `stateDescription`, resumen de gráficos y alternativas al color.

## 3. Copiar, adaptar, mejorar

**Copiar**

- Dark-first near-black con superficies tonales y acento único.
- Ajustes agrupados con fila icono / título / subtítulo / chevron.
- Segmented control “Resumen / Configurar” en el detalle de app.
- Checklist por app y superficie, con checkbox a la derecha.
- Guardado explícito con preview del efecto antes de aplicar.
- Barras de 7 días, un acento, sin rejilla, etiquetas de 12.
- Copy de intervención por superficie (“Vas a abrir Reels”), no por app.

**Adaptar**

- 4 pestañas → 3 (Hoy, Progreso, Ajustes). El plan vive en Hoy; su detalle se abre desde la tarjeta de fase. Una cuarta pestaña duplicaría Hoy.
- Botones pill → radio 16 dp; chips full. Menos “burbuja”, más producto de plan.
- Iconos de color por fila → un acento + semánticos; icono de app solo donde identifica una app.
- Título gigante → display 40 solo en hitos; cabeceras de 28.
- Hero con gradiente → tarjeta tonal con anillo de fase y un dato héroe; “204 x” → decisiones comparadas con la base y el día anterior.

**Mejorar**

- Una sola cabecera: top app bar de 64 dp con back de 48; large title colapsable con scrim al hacer scroll.
- Un CTA primario por pantalla; el secundario, texto.
- Cada opción con una línea de consecuencia; preview en vivo de la pausa.
- Idioma y formato únicos (es-ES, coma decimal, 24 h).
- Estado de protección visible y honesto (chip + último chequeo), también al fallar.
- Racha reparable sin castigo; “Hoy no” y edición hasta 48 h.
- Gráficos con resumen textual y tabla; sin paywall, badges PRO/BETA ni culpa.

## 4. Design system Lock In v0

**Principios:** una decisión por pantalla; la pausa es lo más importante; comparación solo con uno mismo; oscuro por defecto; fricción consentida y explicable; si no puede proteger, lo dice.

### 4.1 Color (dark-first)

| Token Compose | Hex | Uso |
|---|---|---|
| `background` | `#0C0E0D` | Fondo; near-black con tinte verde, evita el smear del negro puro |
| `surface` | `#151815` | Tarjetas y listas |
| `surfaceElevated` | `#1D211D` | Hojas, controles, filas activas |
| `surfaceHigh` | `#262B26` | Diálogos, nav, elementos sobre elevado |
| `outline` | `#FFFFFF14` | Bordes de 1 dp |
| `outlineStrong` | `#FFFFFF26` | Inputs, botón secundario |
| `textPrimary` | `#F2F4EF` | Títulos y valores |
| `textSecondary` | `#A7AEA3` | Cuerpo y subtítulos (>7:1) |
| `textTertiary` | `#8A927F` | Metadatos no esenciales (~4,6:1) |
| `accent` | `#D8F26B` | CTA, anillo, barra activa |
| `onAccent` | `#12160A` | Texto/icono sobre acento (>13:1) |
| `accentContainer` | `#2B3317` | Chip seleccionado |
| `onAccentContainer` | `#E6F7A6` | Texto sobre contenedor |
| `success` / `warning` / `danger` | `#6FDFA8` / `#F2C063` / `#F07A6E` | Servicio activo / presupuesto 80 % / error; nunca “has fallado” |
| `chart1/2/3` | acento / `#8AB4F8` / `#C7A6FF` | Series; máximo 3 |
| `scrim` | `#000000` 48 % | Hojas y diálogos |

Tema claro: fondo `#F6F7F2`, superficie `#FFFFFF`, texto `#14170F`, `accentInk #55630A` (el citrón no se usa como texto sobre claro). El citrón señala compromiso, no alarma; nunca va solo: forma + texto.

### 4.2 Tipografía

Una familia: sans del sistema (Roboto) con cifras tabulares (`tnum`); Inter (OFL) si se empaqueta. Pesos 400/500/600; sin 700 ni all-caps salvo badges.

| Rol | Tamaño/línea | Peso | Uso |
|---|---|---|---|
| Display | 40/44 | 600 | Hito de fase, día 30 |
| Headline | 28/34 | 600 | Título de pantalla |
| Title | 22/28 | 600 | Título de tarjeta/hoja |
| Section | 17/24 | 600 | Cabecera de grupo |
| Body | 16/24 | 400 | Texto principal |
| Body small | 14/20 | 400 | Subtítulos |
| Label | 13/18 | 500 | Botones, chips |
| Caption | 12/16 | 500 | Ejes, metadatos |
| Metric | 36/40 | 600 tnum | Dato héroe |

Máximo 2 líneas en títulos; cuerpo de 45–70 caracteres; sin alturas fijas; probar 200 %.

### 4.3 Espaciado, radios, elevación

- **Espaciado (base 4):** 4 / 8 / 12 / 16 / 20 / 24 / 32 / 40 / 48 / 64. Gutter 20, padding 20, título→contenido 12, grupo→grupo 28.
- **Radios:** 8 (badges/inputs), 12 (tarjetas pequeñas), 16 (botones), 20 (tarjetas), 28 (hero, hoja, diálogo), full (chips, toggle).
- **Elevación:** 0–3 por tono + borde de 1 dp; sin sombras en oscuro. Hoja/diálogo con scrim 48 %. En claro, sombras de 0/1/2 dp.

### 4.4 Componentes

| Componente | Especificación | Estados / notas |
|---|---|---|
| `Card` | `surface`, radio 20, padding 20 | Press tonal; sin sombra |
| `PhaseCard` | Radio 28, padding 24, anillo 96, día/fase | Activa, repetir, completada |
| `Button` | Alto 52, radio 16; primario acento, secundario outline, ghost texto | Disabled 38 % |
| `Chip/Pill` | Alto 32, radio full, label 13; target 48 | Seleccionado `accentContainer` |
| `Toggle` | 52×32, thumb 24, track acento; target 48 | `stateDescription` |
| `Checkbox` | 24, borde 2, fill acento | Fila entera clicable; target 56 |
| `RadioCard` | 72, icono + label + consecuencia | 3 apiladas; borde 2 al seleccionar |
| `SegmentedControl` | Alto 44, track `surfaceElevated` | Seleccionado acento + texto oscuro |
| `BottomNav` | 64 + inset, 3 ítems, icono 24, label 12 | Pill 56×32 |
| `ProgressRing` | 160–200, trazo 10, track blanco 10 % | Semántica con valor y meta |
| `BarChart` | 7 barras de 20, gap 12, radio superior 4 | Tap → detalle; resumen textual |
| `Dialog/Sheet` | Radio 28, padding 24; sheet máx. 92 % + handle | Footer sticky; scrim 48 % |
| `ListRow` | 56–72, icono 40, título 16, subtítulo 14 | Chevron, check o estado |
| `BlockScreen` | Pantalla completa, anillo 200, sin icono de app | Pausa, presupuesto, reintervención |

**Iconografía:** línea de 24 dp, trazo 1.75, relleno solo en selección. Glifos genéricos (play, grid, cámara), nunca logos; el icono de app se carga del sistema. Ilustraciones abstractas de “bucle/candado”, 2 colores + acento, 120–160 dp.

## 5. Cinco flujos clave

### F1 · Onboarding y permisos

Objetivo: llegar a Hoy en <4 min, un permiso por pantalla y “Ahora no” con el mismo peso.

1. Bienvenida: promesa, datos locales, sin cuenta.
2. Línea base: Usage Access; si deniega, modo manual.
3. Elegir 1–5 apps por uso, ninguna preseleccionada, con buscador.
4. Demo de pausa de 10 s sin permisos (opción 3 s).
5. Overlay opcional; explicar el fallback a pantalla completa.
6. Accesibilidad con divulgación y consentimiento afirmativo; si deniega, modo mínimo.
7. Fiabilidad (batería/OEM, test) + notificaciones opcional → Hoy.

**Estados:** comprobación inline; concedido / denegado / no aplica; error + reintentar; al volver de Ajustes, revalidar en `ON_RESUME`.

**Edge cases:** denegación permanente, servicio muerto, rotación, font 200 %, TalkBack, back por paso, sin apps de ocio, Android 17. Nunca simular diálogos del sistema ni preseleccionar.

### F2 · Dashboard del plan de 30 días

Orden: saludo/fecha → chip de protección (Activa / Inactiva / último chequeo) → `PhaseCard` (Día 12/30, Fase 2, metas, anillo) → 3 métricas (pantalla, desbloqueos, pausas) → CTA de check-in → barras de 7 días.

**Estados:** día 0 (empezar/explorar); activo; semana repetida; día 30 (mantener/repetir); sin datos (skeleton 300 ms → causa); obsoleto >6 h (hora); cambio de fase (hoja); check-in perdido (neutro, 48 h).

**Error:** Room → reintentar; UsageStats no disponible → manual explicado; DST → recalcular y avisar una vez.

**A11y:** `PhaseCard` como un nodo; “Ver tabla”; headings; unidades leídas (“2 horas 10 minutos”).

### F3 · Registro diario de 2 minutos

Entrada: tarjeta en Hoy o notificación de las 22:00 con deep link.

Pantalla: métricas automáticas read-only (“2 h 10 min, 14 aperturas, 9 pausas”) → ánimo en 5 caras → impulso 0–5 con stepper −/+ → nota con chips + texto (máx. 280) → Guardar sticky.

**Estados:** vacío, cargando, guardando, guardado (+ Editar), error (borrador + reintentar), ya hecho, retro ≤48 h, omitido (“Hoy no”, sin rojo).

**Edge cases:** doble tap, back guarda, muerte de proceso, cambio de día (fecha de apertura), 200 % font, TalkBack en caras, reduce motion. ≤3 toques, ≤60 s; confirmación de 800 ms sin confeti.

### F4 · Configurar app y superficie

Asistente: 1) app (buscador, uso, instaladas; máx. 5) → 2) preset Suave / Equilibrado / Firme con consecuencias → 3) superficies (app completa + Reels / Historias / Shorts / vídeo X; “Detectar sección”) → 4) pausa y presupuesto (10 s, 40 min) → 5) mensaje con preview real → Guardar.

**Estados:** skeleton; sin permiso (CTA); app desinstalada (disabled); selector desconocido (warning + fallback); conflicto de horario; sin resultados; guardando; guardado + “Probar pausa”.

**Edge cases:** label cambiado, work profile no soportado, presupuesto 0 = bloqueo total, varias reglas, apps del sistema exentas, límite 5, target 48, TalkBack “Reels, no seleccionado”.

**Regla:** no guardar sin mostrar el efecto; “Restablecer recomendado” visible.

**A11y:** checkbox con `stateDescription`; preview navegable con TalkBack; no depender solo del color.

### F5 · Pausa y bloqueo

Máquina: detectar app/superficie → overlay <300 ms → anillo 4-2-4 (10 s) → decisión.

Copy: “Un momento.” / “Vas a abrir TikTok.” / “Inhala 4 · mantén 2 · exhala 4”. “Volver” activo desde el inicio. “Abrir igualmente” a los 6 s; estricto: mantener 3 s + motivo. Si abre: gracia 60 s + banner con intención + timer de 10 min. Presupuesto: “Has usado tus 40 min de hoy”, alternativas, salida. Reintervención 15/30/60 min: 3 s; 3 aperturas/10 min → 30 s.

**Variantes:** normal, delayed, always ask, estricto, presupuesto, superficie, reintervención, emergencia exenta, fallo de overlay, pantalla apagada, rotación, llamada.

**Error:** overlay denegado → Activity; ambas fallan → notificación + banner honesto; nunca fingir.

**A11y:** reduce motion → anillo estático + “10 s”; TalkBack inicio/fin, no cada segundo; botones ≥48; sin icono de app; 200 %; hápticos off; salida ≤2 toques.

## 6. Inventario de pantallas v1 y prioridad

| Prioridad | Pantalla | Notas |
|---|---|---|
| P0 | Onboarding (7 pasos) | Incluye demo y permisos |
| P0 | Hoy / Dashboard | Fase, métricas, check-in |
| P0 | Check-in (hoja) | 3 preguntas, autosave |
| P0 | Pausa / Bloqueo | Normal, presupuesto, error |
| P0 | Ajustes (home) | Protección, permisos, apps |
| P0 | Permisos / Fiabilidad | Estado + test de servicio |
| P0 | Design system + estados | Skeleton, empty, error, banner |
| P1 | Detalle del plan | 30 días, fases, metas |
| P1 | Progreso | 7 días, comparación, tabla |
| P1 | Detalle de app | Stats + config (segmented) |
| P1 | Superficies | Checklist + calibración |
| P1 | Configurar pausa | Duración, modo, gracia |
| P1 | Mensajes | Biblioteca por tono + preview |
| P1 | Reintervención | Intervalo y estado |
| P1 | Exportar | CSV/JSON local |
| P2 | Calibración de selectores | Solo debug/avanzado |
| P2 | Revisión semanal | Domingo, 5 min |
| P2 | Gris programado | Horario y estado |
| P2 | Widget | Hoy + check-in |
| P2 | Acerca de / privacidad | Sin cuenta, sin red |

## 7. Motion, hápticos y accesibilidad

**Motion.** 100/160/220/320 ms. Easing estándar `(0.2,0,0,1)`, enfatizado `(0.05,0.7,0.1,1)`, salida `(0.3,0,0.8,0.15)`. Respiración 4-2-4 guiada por progreso, no por frames.

Reglas: ninguna entrada >320 ms en bloqueo; “Volver” visible durante la animación; sin confeti ni parallax; anillo con spring; barras con stagger de 20 ms; reduce motion → fade de 120 ms y anillo estático; respetar `ANIMATOR_DURATION_SCALE`.

**Hápticos.** `CLOCK_TICK` en chips, `CONFIRM` al guardar, `LONG_PRESS` al mantener, `REJECT` en error. 30–60 de amplitud, 10–20 ms; tick por fase opcional y off; respetar sistema + ajuste propio; nunca único feedback.

**Accesibilidad.** 4.5:1 / 3:1; targets de 48; font 200 % sin alturas fijas; TalkBack con `heading`, `stateDescription`, `liveRegion` y acciones; gráficos con resumen + tabla; color nunca solo; foco ordenado; errores anunciados; sin límites de tiempo; reduce motion; probar Switch Access; strings externalizados.

## 8. Riesgos de usabilidad y decisiones abiertas

1. **Fatiga de intervención.** La pausa repetida se mecaniza y el usuario acaba pulsando “abrir igualmente” o desactivando el servicio. Mitigación: duración variable, gracia, intención, ajuste semanal y medir “abrir igualmente”, no “bloqueos”.
2. **Permisos frágiles.** En HyperOS el servicio muere o el overlay se deniega y la protección desaparece en silencio; el usuario cree estar protegido. Mitigación: chip de estado, último chequeo, test de fiabilidad, fallback y aviso honesto.
3. **Complejidad de configuración.** Apps × superficies × presupuestos × horarios desborda. Mitigación: presets, 3 niveles, máximo 5 apps, preview y una acción primaria por pantalla.

**Abierto:** citrón vs ámbar; 3 vs 4 pestañas; plan como pantalla o sheet; estricto en v1; cuánto mostrar si la protección está inactiva.
