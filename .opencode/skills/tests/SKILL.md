---
name: tests
description: Cómo escribir y podar tests en Lock In. Úsala al tocar cualquier archivo de src/test o src/androidTest.
---
# Tests

Un test comprueba lo que ve quien usa la pieza desde su interfaz pública. Si se rompe al refactorizar sin cambiar el comportamiento, está mal.

## Escribir
- Nombre en forma de regla: `uso a la 1_15 cuenta para el dia nuevo`.
- El valor esperado se escribe a mano desde el caso («23:50 a 00:20 son 10 min y 20 min»). Nunca se calcula con la misma fórmula que el código.
- Reloj y zona horaria fijos. Nada de `now()`, `sleep` ni orden entre tests.
- Usa los fakes existentes de `testing/`. Un fake solo devuelve lo que el Android real puede devolver.
- Un bug se prueba primero en rojo: comprueba que el test falla sin el arreglo y dilo en el informe.

## Podar
- Borra tautologías, tests de getters o constantes y duplicados exactos.
- **Nunca borres ni debilites un test que cubra un commit `Fix`.** Si dudas, `git log -S'<nombre del test>' --oneline`.

## Terminar
Ejecuta solo los tests de tu módulo y pega en el informe la orden, el número de tests y el resultado. Cero tests ejecutados es un fallo.
