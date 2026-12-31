---
name: comentarios
description: Qué comentarios sobreviven en Lock In. Úsala al escribir, revisar o limpiar código.
---
# Comentarios

Por defecto, ninguno. Un comentario no se comprueba: caduca y el siguiente agente lo toma por verdad.

Prueba: si lo borro, ¿alguien rompería algo que ni el código, ni los nombres, ni un test le avisan? Si la respuesta es no, bórralo.

**Se queda**, en una frase: una rareza de Android, HyperOS o una librería; una restricción de seguridad o legal; un orden obligatorio que no se ve en el código.

**Se borra**: lo que repite el código, KDoc que parafrasea el nombre, separadores de sección, referencias a etapas, dossiers, tickets o fechas, historia de cambios, código comentado, TODO sin dueño y justificaciones de un parche.

Si explica *qué* hace un bloque, renombra o extrae una función. Si afirma una regla («viene en ms»), ponla en el tipo, el nombre o un test.

Las directivas (`@Suppress`, `noinspection`, reglas de proguard) no son comentarios: no se tocan.
