# Qué funciona de verdad: investigación y propuesta

**Fecha:** 27-12-2026. **Estado:** investigación cerrada; no hay nada programado.
La decisión vigente es cerrar todo el scroll 60 min tras 10 min compartidos de uso, con un tope de 3 turnos al día y cierre fijo de 21:00 a 09:00; Historias y juegos no cuentan.
Completa a `01_ciencia_doomscroll.md` y lo corrige donde se indica.

## 1. El problema

- Con un temporizador, se esperan los segundos y se vuelve a poner.
- Con una app en pausa, se le quita la pausa y se hace scroll.
- El gris global estorba en Firefox, Maps o WhatsApp, así que se acaba quitando.
- Todo eso falla justo cuando hay cansancio o aburrimiento.

Objetivo: que parar no dependa de decidir bien en ese momento.

### Los dos agujeros de Lock In hoy

1. **La sesión se puede renovar sin tope.** En el modo estricto, cada renovación pide esperar 20 s, mantener pulsado y elegir minutos, pero se puede repetir. En los modos suave y equilibrado, «Sí, seguir» vuelve a la rueda sin espera (`PauseCoordinator.kt`).
2. **Las reglas se aflojan al instante.** Quitar la pausa o subir un límite en Ajustes vale desde ese segundo (`AppPickerViewModel.kt`).

## 2. Cómo leer las pruebas

- **[Leído]**: he abierto el artículo y comprobado la cifra.
- **[Informe]**: lo aporta la búsqueda hecha con DeepSeek; no lo he contrastado con el original.
- Casi todos los estudios duran entre 1 y 12 semanas, con voluntarios que ya querían usar menos el móvil.

## 3. Qué dicen los estudios

### 3.1 La espera al abrir ayuda, pero no basta

| Estudio | Resultado |
|---|---|
| Hansen 2026, aleatorizado, 269 adolescentes, 4 semanas de intervención [Leído] | Espera de 6 s: −38 % de tiempo en redes y −59 % de aperturas, pero las sesiones que quedan duran un 44 % más. Solo invitar a reflexionar: sin cambio claro. Autores vinculados a one sec; no mide si el uso se fue a otro sitio. |
| LocknType 2019, 2 semanas [Leído] | Teclear 30 dígitos frena el 47,5 % de las aperturas, pero el tiempo en esas apps no baja de forma significativa. Las demás apps suben un 32 %. |
| Norwood 2026, 1.641 usuarios de one sec, 6 semanas [Leído] | Entre el 65 y el 70 % lo deja. Empezar con esperas cortas no lo evita. |

La espera filtra aperturas automáticas, pero quien la pasa se queda más rato. Un participante de LocknType lo explicaba así: «All I got is time… Why not do this 30 digital input?». Aburrido, esperar no cuesta nada.

### 3.2 El cierre reduce más que el aviso

**GoalKeeper 2019** (36 personas, una semana por versión) [Leído]:

| Versión | Cambio entre semana | La preferían |
|---|---|---|
| Aviso que se puede ignorar | −32 min/día (no significativo); el 92 % lo ignoraba | — |
| Cierres crecientes de 1, 5, 15, 30 y 60 min | −50 min/día | 52,8 % |
| Bloqueo hasta medianoche | −74 min/día | 13,9 % |

- La diferencia directa entre cierres crecientes y bloqueo total no llegó a ser significativa (p = .068).
- El bloqueo total generó más presión y frustración. Hubo quien esperaba a medianoche para seguir.

**«Can't Stop» 2026** (104 personas, 7 días, TikTok, Reels, Facebook y Shorts) [Leído]: tras 15 min, un aviso claro hace parar en 7 s de mediana; una molestia visual gradual, en 56 s. Los más impulsivos valoraron mejor el aviso claro. Un 13,7 % volvía antes de 5 min.

### 3.3 Las reglas deben aflojarse con retraso

**Allcott, Gentzkow y Song 2022** (unas 2.000 personas, 12 semanas) [Leído]: límites elegidos por cada uno, con **cambios que valen desde el día siguiente**. −22 min/día (16 %), y aún −19 al final. Es el resultado más sólido y duradero que he encontrado.

**HabitLab 2021** (registros de más de 8.000 usuarios) [Leído]: si se puede bajar la dificultad en el momento, la gente la baja. En la elección número 200, el 73 % elegía no tener ninguna intervención.

### 3.4 El uso se muda

- Limitar tres redes no redujo el tiempo digital total; subió la mensajería (Collis y Eggers 2022) [Informe].
- Restringir Instagram subió un 22,7 % otras redes (Aridor 2025) [Informe].

Limitar app por app invita a cambiar de app. Un ejemplo de cadena es WhatsApp → X → TikTok.

### 3.5 Quitar atractivo ayuda, como complemento

- El gris baja entre 20 y 50 min/día, pero no los desbloqueos (Dekker 2024, Zimmermann 2023) [Informe]. Se abandona mucho: a las 2 semanas solo lo mantenía el 38 % en Olson 2022 [Informe].
- No he encontrado ensayos del gris por app ni del desenfoque.

### 3.6 Teléfono tonto

- Quitar internet móvil dos semanas: de 314 a 161 min/día y mejor bienestar, pero solo el 25,5 % cumplió, y luego subió a 265 (Castelo 2025) [Informe].
- Un paquete con notificaciones fuera, apps fuera del inicio y gris: −57 frente a −11 min/día (Olson 2022) [Informe].
- No he encontrado ningún ensayo de lanzadores minimalistas. Es una idea razonable, no demostrada.

### 3.7 Lo que no merece la pena

- **Solo medir o avisar:** apenas cambia nada.
- **Límites que se ignoran:** en TikTok, ponerse un límite no obligatorio se asoció a más uso (Silverman 2025) [Informe].
- **Mensajes motivadores o duros:** el mensaje por sí solo no añadió efecto (Grüning 2023) [Informe].
- **«La voluntad se gasta»:** dos réplicas grandes dan un efecto casi nulo [Informe].

## 4. Qué se cuenta importa más que cuánto

Contar los minutos seguidos de una sola app deja el camino libre para saltar a otra. Por eso el límite suma todo el scroll junto.

**No hay ensayo que pruebe un cierre de 1-2 h tras 10 min.** Se apoya en los estudios de cierres; hay que comprobarlo con el uso.

## 5. Propuesta

### 5.1 El cierre (el corazón de la app)

1. Todas las apps marcadas «Cuenta como ocio» comparten **10 minutos**.
2. Al gastarlos, **todo el ocio se cierra 60 minutos**. No hay «seguir», ni rueda, ni prórroga.
3. Los minutos vuelven tras el cierre, o tras el mismo tiempo sin abrir ocio. Salir a los 9 min y volver no los recarga.
4. El último minuto se avisa, para cerrar un mensaje o un vídeo.
5. El resto del móvil sigue normal: llamadas, WhatsApp, mapas, banco, música, cámara.
6. Configurable: 5-30 min de uso y 30-120 min de cierre.

### 5.2 Dejar, quitar, añadir y no hacer

**Dejar:** la pausa de 10 s sin atajos, el bloqueo de Reels, Shorts e Historias, el interruptor «Cuenta como ocio» y el límite diario como tope final.

**Quitar:**
- La rueda de minutos y «¿Seguro que quieres seguir?» en las apps de ocio.
- El gris global, sustituido por gris por app.

**Añadir:**
- El cierre.
- Reglas asimétricas: endurecer vale al instante; aflojar, al día siguiente.
- Gris, y quizá desenfoque, solo dentro del ocio.
- Modo «teléfono tonto»: ocio cerrado durante unas horas elegidas.
- Más adelante, una pantalla de inicio propia, solo texto.

**No hacer:** más estadísticas, rachas o mensajes; bloqueo hasta medianoche por defecto; detección de scroll como base (se le escapan los vídeos que se ven sin tocar); contraseña de compromiso en la primera versión.

### 5.3 Cómo, a grandes rasgos

| Pieza | Dónde | Nota |
|---|---|---|
| Regla del cierre | `core-domain`, lógica pura con tests | Debe sobrevivir a reinicios y a cambios de hora |
| Aplicarlo | `PauseCoordinator` | Ya sabe qué app está delante y volver al inicio |
| Cambios con retraso | `core-data` y Ajustes | Guardar el valor pendiente y desde cuándo vale |
| Gris por app | `GrayscaleController` | Usa el mismo ajuste que DetoxDroid; hay que restaurarlo siempre al salir |

Orden: cierre y reglas con retraso → gris por app → modo → inicio propio.

### 5.4 Riesgos

- **Desactivar la accesibilidad o desinstalar** sigue siendo posible. No es una cárcel.
- **El navegador:** X o TikTok por web escapan si Firefox no cuenta como ocio.
- **Partidas a medias** en los juegos.
- **Cansancio de la herramienta:** si estorba donde no debe, se quita. Por eso nunca toca lo esencial.

### 5.5 Cómo sabremos si funciona

Dos semanas de uso. Se mira: minutos totales de ocio, minutos en apps que no cuentan (por si el uso se muda) y veces que se desactivó. Si el ocio no baja con claridad, se cambia la regla.

## 6. DetoxDroid

Código leído, versión `ffce15a` (GPLv3). No hay ningún estudio que mida su eficacia.

| Función | Decisión | Motivo |
|---|---|---|
| Cierre tras scroll (aviso a los 3 min, cierre de 10) | Adaptar la idea | El nuestro cuenta tiempo entre apps y cierra más rato |
| Gris por app | Tomar la idea | Resuelve el problema del gris global |
| Desenfoque y velo | Probar después | Sin ensayos; el desenfoque se apaga con el ahorro de batería |
| Freno de emergencia (30 min a 8 h, 10 min para anularlo) | Tomar la idea | Es la base del modo «teléfono tonto» |
| Reloj a prueba de cambios de hora | Tomar la idea | Sin esto, cambiar la hora abre el cierre |
| Webs por dominio | Más adelante | Tapa el hueco del navegador |
| Contraseña de compromiso | No por ahora | El retraso de un día cubre buena parte con menos riesgo |
| Botón de pausa de 3 min | No | Por defecto se puede repetir sin espera |

## 7. Usar un inicio de terceros

- Código leído: unas 6.100 líneas, GPLv3, hecho con vistas; Lock In usa Compose. Fusionarlo sería mantener dos apps en una.
- Pide `INTERNET`, que Lock In evita a propósito.
- **Mejor:** un inicio propio pequeño: hora, unas pocas apps en texto y dos gestos laterales. Ventaja real: el ocio desaparece de la lista durante el cierre.

**Licencia:** copiar código GPLv3 obliga a publicar Lock In bajo GPLv3 solo si se distribuye. Para uso privado no obliga. Reimplementar ideas con código propio evita el problema. No es asesoría legal.

## 8. El texto de partida, revisado

| Afirmación | Veredicto |
|---|---|
| Medir no sirve por sí solo | De acuerdo |
| Los temporizadores blandos son débiles | De acuerdo |
| El gris da −20 a −50 min/día, con 38 % de adherencia | Correcto; el 38 % es de un estudio de 51 personas |
| La fricción previa es muy eficaz | A medias: baja aperturas; sobre el tiempo hay resultados opuestos |
| El corte solo vale con 30-60 min de cierre real | Plausible; no he encontrado ensayo de ese intervalo |
| Combinar medidas es lo más sólido | A medias: Olson probó 70 personas; Allcott, unas 2.000 durante 12 semanas |
| «Brain Drain» (tener el móvil cerca resta capacidad) | No se sostiene en réplicas posteriores [Informe] |

## 9. Lo que queda sin comprobar

- El efecto de cada espera (0, 2, 5 o 20 min) en Allcott: los autores lo dejaron para otro artículo que no he localizado.
- Las cifras marcadas [Informe].
- Dos de las diez búsquedas (el inicio de terceros y el repaso del texto de partida) llegaron al tope de tiempo sin informe. Esas secciones salen de leer el código y los artículos.
- El ensayo danés tiene también un informe oficial (DCCA 2025), con una cifra algo menor: −36 % en vez de −38 % [Informe].

## Fuentes principales

- Hansen 2026: https://osf.io/download/ruvp3
- Norwood 2026: https://osf.io/download/9eq3x
- GoalKeeper 2019: https://ic.kaist.ac.kr/files/papers/kim2019goalkeeper.pdf
- LocknType 2019: https://ic.kaist.ac.kr/files/papers/kim2019lockntype.pdf
- Can't Stop 2026: https://arxiv.org/abs/2607.15818
- Allcott 2022: https://web.stanford.edu/~gentzkow/research/DigitalAddiction.pdf
- HabitLab 2021: https://arxiv.org/abs/2101.11743
- Castelo 2025: https://pmc.ncbi.nlm.nih.gov/articles/PMC11834938/
- Olson 2022: https://pmc.ncbi.nlm.nih.gov/articles/PMC9112639/
- Collis y Eggers 2022: https://pmc.ncbi.nlm.nih.gov/articles/PMC9401146/
- Aridor 2025: https://onlinelibrary.wiley.com/doi/10.1111/1756-2171.70001
- Grüning 2023: https://pmc.ncbi.nlm.nih.gov/articles/PMC9974409/
- Zimmermann 2023: https://doi.org/10.1089/cyber.2022.0027
- Dekker 2024: https://pure.uva.nl/ws/files/227312734/Is_life_brighter_when_your_phone_is_not.pdf
- Silverman 2025: https://papers.ssrn.com/sol3/papers.cfm?abstract_id=4381779
- DetoxDroid: https://github.com/flxapps/DetoxDroid
