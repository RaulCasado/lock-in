# Reglas de memoria en este equipo (leer antes de lanzar builds o el emulador)

Este equipo tiene 14 GB de RAM útil y 8 GB de swap. Trabaja con menos memoria:

## Emulador
- **No uses `-gpu swiftshader_indirect`** (render por CPU: lento y compite con Gradle).
  Usa `-gpu host` (con KVM funciona). Si falla, `-gpu auto` o `-gpu angle_indirect`,
  y deja constancia del error. Añade `-cores 4` (no 6) y `-no-snapshot-save`.
- El AVD `Medium_Phone` ya tiene `hw.ramSize=2048`: no lo subas.
- Un solo emulador a la vez: comprueba `pgrep -a qemu-system` antes de lanzar otro.
- Ciérralo cuando no lo uses: `adb emu kill`.

## Gradle
- `gradle.properties` ya limita la memoria (`-Xmx3g`, metaspace 512m, `kotlin.daemon.jvmargs=-Xmx2g`,
  `org.gradle.workers.max=4`). No subas esos valores sin motivo. Si un build falla con
  `OutOfMemoryError`, prueba `-Xmx3500m` y avisa al usuario.
- Antes de cada build mira `free -m`; si "disponible" < 3000 MB, para y avisa al usuario.
- No lances dos builds de Gradle a la vez. Al terminar una tanda: `./gradlew --stop`.
- No encadenes `clean` si no hace falta. Ejecuta por separado `lint`, `detekt`, `kover` y los
  tests instrumentados; no los mezcles en un solo comando.

## Si algo muere con "Killed"
Es memoria: no reintentes igual. Comprueba `journalctl -k | grep -i oom`, reduce y avisa.
Todo lo que se lanza desde una terminal tiene un tope de 10 GB.
