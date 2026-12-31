# Lock In — reglas R8. La mayoría de reglas necesarias vienen de Hilt, Room,
# Compose y kotlinx.serialization en sus consumer rules.
# Mantener el punto de entrada de la app y los servicios de accesibilidad.
-keep class com.raul.lockin.LockInApplication { *; }
-keep class com.raul.lockin.MainActivity { *; }
-keep class com.raul.lockin.a11y.** { *; }
-keep class com.raul.lockin.monitor.** { *; }
