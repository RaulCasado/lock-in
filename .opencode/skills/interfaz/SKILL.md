---
name: interfaz
description: Diseño visual y textos de Lock In en Compose. Úsala al tocar pantallas, tema o strings.
---
# Interfaz

Referencia: el launcher del usuario. Texto fino sobre pizarra oscura, mucho aire, sin iconos ni cajas. La app debe parecer parte de ese inicio.

## Visual
- Colores y tipografía salen de `MaterialTheme` o `LockInTheme.colors`. Ningún hex ni `sp` en las pantallas.
- Títulos y cifras grandes en Light; texto por debajo de 20 sp en Normal. Sin SemiBold ni Bold.
- Monocromo hueso. El coral (`error`) solo aparece cuando te has pasado de un límite o para borrar datos.
- Se separa con espacio. Sin tarjetas, bordes, sombras ni degradados; un divisor fino solo entre filas de una lista larga.
- Margen lateral de 24 dp, 40 dp entre secciones. Zona táctil mínima de 48 dp.
- Una idea principal por pantalla y una sola acción destacada.

## Textos
- Un texto se queda si sin él no sabrías qué hacer o qué significa un dato. Fuera lemas, tranquilizadores, explicaciones de cómo funciona por dentro y subtítulos que repiten el título.
- Español, frases cortas, tuteo. Nada de «línea base», «cobertura», «superficie», «preset», «presupuesto», «bounds» ni nombres de paquete.
- Los estados normales no se anuncian. Se dice lo que falta o lo que va mal, y qué hacer.
- Sin rayas largas, sin «no es X, es Y» y sin tríos de adjetivos.

## Interacción
- Ajustes es una lista corta: nombre y valor actual. El detalle se abre aparte.
- Editar ocurre donde tocas: el elemento abre su propio diálogo.
- Todo control tiene descripción para TalkBack y soporta letra al 200 %.
