# 04 · UX/UI y diseño de producto

**Tesis:** Lock In no compite por atención; la devuelve. Cada pantalla debe reducir carga cognitiva y aumentar agencia. Si un patrón solo funciona porque el usuario está cansado, culpable o asustado, no entra.

**Supuestos:** Android primero (accesibilidad + overlay opcional); en iOS, la pausa será un shield del sistema, no un overlay. Plan de 30 días, pausas configurables, panel y check-in diario.

## 1. Lecciones del mercado y de la evidencia

| Producto | Acierto | Límite | Lección |
|---|---|---|---|
| **one sec** | Pausa de 10 s con respiración; investigación publicada; datos en el dispositivo por defecto | Se mecaniza | La fricción breve y predecible funciona; la vuelta tras un abandono debe ser fácil |
| **ScreenZen** | Espera configurable y creciente; gratis; grupos de apps | Demasiadas reglas dispersan | Presets primero; la configuración profunda, después |
| **Opal** | Ritual, sesiones, estética cuidada, identidad | Deep Focus sin salida y paywall agresivo | El ritual suma; el bloqueo sin escape genera desconfianza |
| **Jomo** | Modos, widgets, planta que crece | Complejidad de reglas; iOS-only | Progreso visual opcional, nunca vergonzante |
| **Digital Wellbeing** | Neutral, datos, timers del sistema | Pasivo; mide pero no acompaña | Medir no basta: falta un plan y un momento de decisión |

- **Fricción:** one sec reporta ~57% menos uso; el estudio de CHI 2024 ve menos intentos y más aperturas intencionales, con abandonos y rebotes.
- **Implementation intentions (Gollwitzer):** los planes “si X, entonces Y” tienen efecto medio-grande; úsalos en onboarding y revisión.
- **Automonitoreo + feedback (Michie):** registrar y devolver información específica funciona; un número sin interpretación, no.
- **Hábito (Lally):** mediana ~66 días, rango amplio; 30 días es un arranque, no una transformación cerrada.
- **Autonomía (SDT):** el control externo erosiona la motivación; ofrece elección, no coerción.
- **“What the hell effect”:** romper una racha puede disparar el abandono; hay que diseñar la reparación.

## 2. Onboarding y permisos sin dark patterns

Principios: valor antes que permiso; un permiso por pantalla; “Ahora no” con el mismo peso; explicar qué vemos, qué no y qué pasa si deniegas; nunca imitar al sistema ni bloquear el atrás.

Secuencia (≤4 min):

1. Propuesta de valor: “Recupera tiempo sin borrar tus apps”. Sin cuenta; datos en el móvil.
2. Objetivo → preset. Pregunta “si-entonces”: “¿Cuándo suele pasarte? ¿Qué harás en vez de eso?”.
3. Acceso de uso: “para medir tu línea base”. Si deniega, modo observación.
4. Elegir 1–5 apps entre las sugeridas por uso (ninguna preseleccionada).
5. Demo simulada de la pausa de 10 s, sin permisos.
6. Overlay (opcional).
7. Accesibilidad, con divulgación destacada y consentimiento afirmativo.
8. Notificaciones (opcional) y “Comprobación de fiabilidad” (batería/OEM).

Anatomía: título llano; qué haremos/qué no; GIF de 5 s; “Abrir ajustes” + “Ahora no”; estado al volver.

| Permiso | Para qué | Si se deniega |
|---|---|---|
| Uso de apps | Medir tiempo y detectar apps | Panel manual; sin métricas automáticas |
| Overlay (opcional) | Pausa encima de otras apps | Pausa a pantalla completa; aviso |
| Accesibilidad | Detectar app en primer plano | Modo mínimo: solo UsageStats + panel |
| Notificaciones | Check-in y avisos | Solo in-app |
| Batería sin restricción | Evitar que el servicio muera | Diagnóstico OEM y aviso de fiabilidad |

**Checklist anti-dark-pattern:** sin consentimientos preseleccionados; sin “Aceptar todo” con “Gestionar” escondido; sin contadores ni escasez falsa; sin imitar al sistema; máximo 2 peticiones y luego solo Ajustes; sin culpa; no pedir accesibilidad antes de la demo; no ocultar el coste de denegar.

**Accesibilidad (Play):** declaración en la ficha, divulgación prominente, consentimiento afirmativo, política enlazada, `isAccessibilityTool=false` y APIs más estrechas. Riesgo: Android 17 bloquea apps no accesibilidad en Advanced Protection; degradar con elegancia, no depender de un permiso.

## 3. Carga cognitiva, revelación progresiva y configuración

- **3 pestañas:** Hoy, Progreso, Ajustes. El plan vive en Hoy como tarjeta de fase.
- **Hoy:** estado de protección (chips), check-in y fase actual. Tres módulos, no diez.
- **Una acción primaria por pantalla** y una decisión por paso. Hick: 4 chips máximo en la pausa; 7 filas por grupo en Ajustes.
- **Tres niveles:** superficie (preset) → detalle (tocar tarjeta) → avanzado (Ajustes > Avanzado).
- **Presets:** Suave / Equilibrado / Firme, cada uno con una línea de consecuencias. “Personalizar” es secundario.
- **Límites de v1:** 5 apps, 2 ventanas horarias, 1 modo estricto. Todo lo demás, avanzado.
- Mostrar el efecto antes de guardar: “Instagram se abrirá tras 20 s; podrás saltar manteniendo 3 s”.
- “Restablecer recomendado” siempre visible.
- **Configurar no es el objetivo:** setup <3 min; el ajuste fino, en la revisión semanal.
- Lenguaje: “pausa”, “apps”, “horario”, “racha”; no “allowlist”, “blocker”, “streak”.
- Reconocimiento > recuerdo: tarjetas de estado, no reglas mentales.

## 4. La pausa: el corazón del producto

| Elemento | Decisión |
|---|---|
| Duración | 10 s por defecto (un ciclo 4-2-4); 6/10/20; escalado +5 s hasta 45; “suave” 3 s |
| Fondo | Plano, oscuro o claro; sin icono de la app destino; sin rojo |
| Respiración | Círculo 160–220 dp; inhala 4, mantén 2, exhala 4; anillo de progreso |
| Copy | “Un momento.” / “Vas a abrir Instagram.” / “Inhala 4 · mantén 2 · exhala 4” |
| Decisión | Chips de intención; “Cerrar” visible desde el inicio; “Abrir igualmente” al terminar el ciclo |
| Salida | Siempre ≤2 toques; estricto: mantener 3 s + motivo; nunca bloqueo indefinido |
| Feedback | Háptico suave al inicio/fin; sin sonido por defecto |
| Accesibilidad | TalkBack anuncia estado, no cada segundo; reduce motion → estático; opción 3 s |

Reglas:

- No mostrar el icono de la app destino: evita el priming.
- Sin cuenta atrás numérica al principio; el tiempo se siente, no se vigila.
- Tras respirar: “¿Qué te trae aquí?” (Responder / Mirar un rato / Costumbre / Aburrimiento). Para el insight, no para juzgar.
- Si abre: banner 5 s con su intención (“Dijiste: responder a Marta”) y temporizador opcional de 10 min.
- Si cierra: confirmación mínima (“Hecho”).
- Reapertura <60 s: variante corta de 3 s; 3 aperturas en 10 min → pausa de 30 s.
- Enlace directo/notificación: “Ir al mensaje” en 1 toque, registrado como apertura intencional.
- Superficies internas (Reels, Shorts, historias): copy “Vas a abrir Reels”, no “Instagram”; salida “Volver al feed”.
- **Apps exentas por defecto:** teléfono, emergencias, banca/2FA, mapas, salud. Nunca bloquear una llamada.
- Si el overlay falla: respaldo a pantalla completa; si tampoco, banner y log. No fingir protección.
- Si el servicio muere: “Protección inactiva 2 h”, neutral, con arreglo.
- **Modo estricto:** solo con temporizador elegido por el usuario y salida visible (“Necesito salir”).
- **Ética:** fricción consentida y configurable; nada de “¿seguro que quieres perder tu progreso?” ni citas que avergüencen. El usuario ya sabe.
- **Métricas:** mostradas, completadas (esperaron), cerradas, abiertas, tiempo mediano de decisión y tasa de intención. No optimizar por “bloqueos”.

## 5. Dashboard y gráficos

- **Jerarquía:** 1 métrica héroe, 3 secundarias, 1 gráfico. Nada más arriba.
- Héroe: “18% menos que tu base” + “12 h 40 min”; si es estimación, decirlo.
- **Comparar solo con uno mismo:** semana anterior y línea base. Nunca ranking social.
- **Gráfico:** barras de 7 días, línea base discontinua, hoy resaltado, marcadores de fase; tap → detalle. Sin tartas, sin 3D, máximo 5 series.
- Color: neutro para tiempo, acento para uso intencional, ámbar para noche; nunca rojo/verde moralizante.
- Día / Semana / Mes; Mes solo tras 14 días.
- Por app: tiempo, aperturas, pausas y tasa de “abrir igualmente”; orden por tiempo.
- **Insights:** uno por semana, específico (“tus aperturas se concentran entre 22:00 y 00:00”) y accionable.
- Sin “focus score” opaco.
- Accesibilidad: resumen textual, tabla, no depender del color.
- **Éxito:** no es usar Lock In, sino necesitarla menos; si logs y registro divergen, muestra ambos.

## 6. Registro diario (<2 min) y revisión semanal

**Check-in:**

- Tres preguntas: ánimo (5 caras), impulso (0–5), nota opcional con chips.
- ≤3 toques, <60 s, guardado automático, “Hoy no” sin castigo.
- Precarga: “Ya sabemos: 2 h 10 min, 14 aperturas, 9 pausas”. Solo preguntar lo subjetivo.
- Entradas: notificación a hora elegida, tarjeta en Hoy, widget. Una vez al día.
- Registro retroactivo 48 h; editar; cola offline.
- Copy: “¿Cómo ha ido hoy?” / “¿Tuviste ganas de abrir algo sin querer?” / “¿Qué te ayudó?”.
- Accesibilidad: áreas de 48 dp, sin teclado obligatorio, lector de pantalla.
- Sin datos automáticos: estimación manual, no bloqueo.

**Revisión semanal:**

- 5–7 min, 4 pantallas, domingo 19:00 (editable).
- 1) “Tu semana en una frase” + número; 2) “Lo que funcionó” con evidencia concreta; 3) “El patrón” (día/hora/app); 4) “Tu experimento”: un cambio y si sigues queriendo la meta; aceptar/editar/saltar.
- Semana mala: “Las semanas malas también son datos. ¿Qué se interpuso?”. Nunca “has fallado”.
- <4 días: “Aún es pronto” + reflexión manual.
- Guardar resumen; accesible desde Progreso; exportar opcional.
- Si coincide con transición de fase: revisión → ceremonia.

## 7. Plan de 30 días: fases y transiciones

Línea base: 7 días previos; los 30 empiezan en el día 1.

| Fase | Días | Objetivo | Mecánica nueva | Métrica |
|---|---|---|---|---|
| Pre · Línea base | −7–0 | Medir sin intervenir | Registro + 1–2 apps objetivo; si-entonces | Minutos, aperturas, primer uso |
| 1 · Fricción | 1–7 | Cortar automaticidad | Interstitial 10 s + “Salir”; sin presupuesto | % aperturas abandonadas |
| 2 · Presupuesto | 8–14 | Regular volumen | Límite autofijado; aviso 80/100%; agrupación | Minutos, cumplimiento |
| 3 · Contexto | 15–21 | Proteger sueño/mañana | Escala de grises nocturna, móvil fuera de cama, DND | Último uso, hora de dormir |
| 4 · Consolidación | 22–30 | Rutina | Revisión, ajuste, plan de recaída, racha flexible | Tendencia vs línea base |

- Cada fase: 1 objetivo, 1 práctica, 1 pregunta.
- **Transición:** cierre con 3 datos, “lo que viene” y Empezar / Quedarme / Repetir. Sin auto-avance.
- Avanza por **días activos**, no de calendario; 3 inactivos → “tu plan te espera”, no reset.
- Si no cumple el criterio: repetir, no bloquear.
- Saltar con advertencia (“puedes, pero perderás la práctica”).
- Plan de recaída: 3 contextos de riesgo + un “si-entonces” para cada uno.
- Escala de grises nocturna opcional (si el permiso está disponible), con aviso de contraste y salida fácil.
- Día 30: graduación + mantenimiento; sin paywall en el pico emocional.
- En Hoy, solo la fase actual y un teaser.
- Reversible sin perder datos.

## 8. Rachas y motivación sin vergüenza

- Métrica principal: **constancia** (días con check-in en los últimos 30), no racha binaria.
- Racha opcional con 2 días de gracia/mes, automáticos; nunca notificar “vas a perderla”.
- Si se rompe: “Racha en pausa, no perdida. 18 días siguen contando” + “¿Retomamos hoy?”.
- Celebrar proceso (“12 pausas”, “4 noches sin scroll”), no resultados absolutos (“salvaste 4 h”).
- Hitos 3/7/14/30 con celebración calma; sin confeti a pantalla completa.
- Sin leaderboards ni comparación social.
- “Modo sobrio” para ocultar toda gamificación.
- Copy: nunca “fracaso”, “castigo”, “perder”, “no vales”; sí “dato”, “patrón”, “elegir”, “retomar”.
- Lo que no se hace: push “¡Tu racha está en peligro!”, pantalla roja, reset a cero.

## 9. Notificaciones: tono y timing

- Cuatro canales: Check-in, Plan, Protección, Resumen. Interruptores granulares.
- Defaults: check-in 20:30; revisión domingo 19:00; fase al completar; protección solo si se activa; reactivación desactivada.
- Máximo 2/día; silencio 22:00–08:00; nunca durante pausa/focus; respetar DND.
- Hora elegida en onboarding (“¿cuándo tienes 2 minutos?”); adaptar tras 2 semanas.
- Copy sin urgencia:
  - “2 minutos para cerrar el día. ¿Cómo ha ido?”
  - “Has llegado a tus 30 min de Instagram. La pausa sigue hasta mañana.”
  - “Fase 2 lista: límites por horario. Cuando quieras.”
  - “Tu plan sigue aquí. ¿Retomamos con 2 minutos?” (máx. 1, luego parar).
- Prohibido: “¡No pierdas tu racha!”, “Te echamos de menos”, MAYÚSCULAS, emojis en protección, “última oportunidad”.
- Lo no urgente, al inbox; push solo si cambia algo.
- Medir descarte, opt-out y acción; si el opt-out supera el 5%, recortar.
- Reactivación: 1/semana tras 7 días, máximo 3, luego silencio.

## 10. Privacidad como UX

- **Local-first**; sin red por defecto; cuenta opcional; sin SDKs publicitarios; no se guarda texto, contenido, mensajes ni pulsaciones.
- Tarjeta en onboarding: “Qué usamos / dónde se queda / qué nunca hacemos”.
- Pantalla “Tus datos”: inventario, retención, exportar, borrar todo (inmediato; export previo opcional).
- Consentimiento granular; analítica opt-in y agregada; crash reports opt-out.
- Divulgación de accesibilidad separada, con “qué no hacemos” y enlace a la política.
- Política en dos capas: resumen de 1 min + detalle.
- Estado de permisos con “revocar” que abre Ajustes.
- Si es local, demostrarlo: badge “procesado en tu dispositivo” o auditoría.

## 11. Accesibilidad y dark mode

**Accesibilidad (WCAG 2.2 AA):**

- Contraste 4.5:1 en texto y 3:1 en UI y texto grande; foco visible.
- Escalado de fuente 200% sin truncar; diseños que refluyen; probar 1.3/1.5/2.0.
- Áreas táctiles ≥48 dp; alternativa a “mantener” (tap); nada de drag-only.
- Lector de pantalla: etiquetas, ayudas, orden, foco contenido; temporizadores anuncian estado, no pulsos; gráficos con resumen y tabla.
- Reduce motion: respiración estática, sin parallax ni autoplay; opción de pausar animación (WCAG 2.2.2).
- Cognitivo: lenguaje llano, una idea por pantalla, sin tiempos límite salvo la pausa; “pausa reducida 3 s” documentada.
- Auditivo: nada solo por audio; subtítulos.
- Probar con TalkBack/VoiceOver, deuteranopia, luz solar y usuarios con ADHD/ansiedad.
- La pausa también cumple: etiqueta “Pausa de 10 segundos. Cerrar o abrir igualmente”.

**Dark mode:**

- Por defecto, seguir al sistema; selector Auto/Claro/Oscuro.
- Evitar #000/#FFF: canvas #0E1116, surface #151A20, texto #E8EBEE; contraste ≥4.5.
- Elevación por superficie, no por sombra; bordes #2A323C.
- Acentos y gráficos con tokens propios (teal 400); probar contraste.
- Pantalla de inicio a juego (sin flash blanco), barras del sistema y teclado.
- Modo claro probado al sol; el dark no es “premium”, es una necesidad.

## 12. Estados vacíos, error y loading

- **Vacío:** qué aparecerá, por qué importa, 1 CTA. “Aún no hay pausas. Activa la protección y aquí verás cada elección.”
- **Loading:** esqueleto <1 s; progreso >3 s; caché con “Actualizado hace 2 h”; límite de 10 s → error.
- **Error:** qué pasó, qué hacer, conservar datos, reintentar. Sin códigos solos.
- **Permiso revocado:** banner “Protección en pausa” + arreglar; no bloquear.
- **Servicio muerto:** diagnóstico OEM (Xiaomi Autostart, Samsung sleeping apps, Huawei protected apps).
- **Offline:** “Sin conexión. Tus datos se guardan en el móvil”; sincronizar después.
- **Parcial:** “Datos incompletos (3 de 7 días)” y gris en el gráfico.

## 13. Principios visuales

- **Tipografía:** sans legible (Inter, Public Sans, Source Sans 3), 400/500/600; números tabulares; body 16–17 sp; line-height 1.5.
- **Espaciado:** base 4; 8/12/16/24/32/48/64; márgenes 20–24; ritmo constante; el espacio es calma.
- **Color:** 80% neutro, 15% acento, 5% semántico; acento teal; ámbar para atención; rojo solo error; nunca rojo/verde para juzgar conducta.
- **Motion:** 120–320 ms, ease-out; respiración 4-2-4; sin rebotes; reduce motion siempre.
- **Iconos:** 24 px, trazo 2 px, redondeados; siempre con label.
- **Ilustración:** abstracta, sin caras, con variante dark.
- **Tono:** adulto, calmado, “tú”, sin exclamaciones, sin emojis en flujos críticos, sin “deberías”.

## 14. Design system inicial

**Roles de color**

| Rol | Light | Dark | Uso |
|---|---|---|---|
| canvas | #F7F8F7 | #0E1116 | Fondo |
| surface | #FFFFFF | #151A20 | Tarjetas |
| surface-raised | #FFFFFF | #1C232B | Sheets |
| border | #E2E6E9 | #2A323C | Separadores decorativos |
| border-strong | #7A8794 | #5C6A78 | Inputs, foco (3:1) |
| text-primary | #14181C | #E8EBEE | Títulos |
| text-secondary | #4A5560 | #A7B0BA | Cuerpo |
| text-tertiary | #5F6B78 | #7D8792 | Metadatos |
| accent | #0F766E | #2DD4BF | CTA, foco |
| accent-subtle | #E6F4F1 | #123B38 | Fondos |
| warning | #B45309 | #FBBF24 | Atención |
| danger | #B91C1C | #F87171 | Error |
| success | #15803D | #4ADE80 | Confirmación |

Todos los pares texto/fondo cumplen ≥4.5:1; border-strong, ≥3:1.

**Type scale**

| Token | Size/line | Weight | Uso |
|---|---|---|---|
| display | 32/40 | 600 | Hito, día 30 |
| h1 | 28/36 | 600 | Título de pantalla |
| h2 | 22/30 | 600 | Sección |
| h3 | 18/26 | 600 | Tarjeta |
| body-lg | 17/26 | 400 | Párrafo |
| body | 16/24 | 400 | Base |
| label | 14/20 | 500 | Botones, chips |
| caption | 12/16 | 400 | Metadatos |

**Espaciado, radio y motion:** space 4/8/12/16/24/32/48/64; radius 8/12/20/full; motion 120/200/320 ms; respiración 4 s inhala / 2 s mantén / 4 s exhala; elevación 0/1/2 (en dark, superficie).

**Componentes**

| Componente | Notas |
|---|---|
| Button | primary/secondary/ghost/destructive; 48 dp; loading/disabled |
| Card | surface + border; tap target completo |
| StatTile | número tabular + delta + label |
| ProgressRing | pausa y constancia; label accesible |
| BarChart | 7 días, baseline, tap, tabla |
| SegmentedControl | Día/Semana/Mes |
| Toggle | fila completa, estado textual |
| Slider | valor visible, pasos |
| Chip | selección única/múltiple; 48 dp |
| BottomSheet | check-in; drag + cerrar; focus trap |
| PauseOverlay | spec §4; reduce motion |
| PermissionRow | estado + CTA + ayuda |
| PhaseCard | fase actual + teaser |
| EmptyState | icono + 1 frase + CTA |
| Banner | offline/permiso; se puede cerrar |
| Skeleton | igual al diseño |
| Toast | deshacer 10 s; no para errores críticos |

Reglas: estados default/pressed/focus/disabled/loading/error; mayúscula inicial; nunca solo un icono en acciones destructivas; focus ring 2 px.

## 15. Cinco flujos clave y edge cases

**1. Primera vez y permisos** — llegar a la primera protección en <4 min sin coacción.
Pasos: bienvenida → objetivo → acceso de uso → elegir apps → demo → overlay → accesibilidad → notificaciones → Hoy.
Edge cases: deniega uso → modo observación; revoca → banner + estado; sideload → “restricted settings” con guía; OEM mata el servicio → diagnóstico; MDM → modo panel; iOS → shield del sistema.

**2. Pausa diaria** — interrumpir el automático y devolver una elección.
Pasos: abrir app → overlay 10 s → respirar → chips → Cerrar/Abrir → banner de intención → volver.
Edge cases: llamada entrante → cancelar pausa; enlace directo → “Ir al mensaje”; 2FA/banco → app exenta; overlay bloqueado → respaldo; reapertura rápida → variante corta; TalkBack → foco en Cerrar; reduce motion → estático.

**3. Check-in diario** — registrar en <60 s.
Pasos: notificación/tarjeta → sheet de 3 pasos → guardar → confirmación con constancia.
Edge cases: día perdido → backfill 48 h; offline → cola local; interrupción → borrador; “Hoy no” → sin penalización; duplicado → editar; datos caídos → estimación.

**4. Revisión semanal** — convertir datos en un experimento.
Pasos: tarjeta domingo → 4 pantallas → aceptar/editar experimento → guardar.
Edge cases: <4 días → “aún es pronto” + reflexión; semana mala → copy compasivo; salta → reprogramar sin insistir; coincide con fase → revisión y ceremonia; datos parciales → etiquetar; exportar → PDF/imagen opcional.

**5. Transición de fase / día 30** — cerrar con agencia, sin auto-avance.
Pasos: cierre → 3 datos → “lo que viene” → Empezar/Quedarme/Repetir → nueva mecánica → Hoy.
Edge cases: no cumple criterio → repetir; 3+ días inactivos → plan en pausa; quiere saltar → advertencia; recaída → rescate de 1 pantalla; suscripción termina → no retirar protecciones; desinstala → restaurar backup; día 30 → mantenimiento, sin paywall.

## 16. Validación

Test con 8–10 personas (ADHD, ansiedad, baja visión). Métricas: primera protección, permisos, pausas completadas/saltadas, check-ins, retención a 4 semanas y opt-out.

## Referencias

- Grüning, D. J., Riedel, F., & Lorenz-Spreen, P. (2023). Directing smartphone use through the self-nudge app one sec. *PNAS*, 120(8), e2213114120.
- Haliburton, L. et al. (2024). A Longitudinal In-the-Wild Investigation of Design Frictions to Prevent Smartphone Overuse. *CHI '24*.
- Lally, P. et al. (2010). How are habits formed. *European Journal of Social Psychology*, 40(6), 998–1009.
- Gollwitzer, P. M. (1999). Implementation intentions. *American Psychologist*, 54(7), 493–503.
- Michie, S. et al. (2013). Behaviour change technique taxonomy v1. *Annals of Behavioral Medicine*, 46(1), 81–95.
- Deci, E. L., & Ryan, R. M. (2000). The “what” and “why” of goal pursuits. *Psychological Inquiry*, 11(4), 227–268.
- Neff, K. D. (2003). Self-compassion. *Self and Identity*, 2(2), 85–101.
- W3C (2023). *WCAG 2.2*. https://www.w3.org/TR/WCAG22/
- Google Play (2025). *Permissions and APIs that Access Sensitive Information*. https://support.google.com/googleplay/android-developer/answer/16558241
- Android Developers. *Create an accessibility service*. https://developer.android.com/guide/topics/ui/accessibility/service
- Apple HIG. *Motion, Dark Mode, Accessibility*. https://developer.apple.com/design/human-interface-guidelines
