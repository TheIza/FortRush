# Migración del multijugador: diagnóstico y prototipos

**Fecha:** 27 de noviembre de 2026
**Estado (actualizado 27 de noviembre de 2026):** prototipos técnicos A y B completados en rama independiente. La migración completa NO ha comenzado. El producto tendrá modo LAN como prioridad y conservará Cloudflare para el modo online futuro y servicios actuales de cuenta/recompensas.

## Alcance y límites

Se autorizó probar en aislamiento el descubrimiento LAN/WebSocket y ejecutar el motor de combate JavaScript original en Android. No se cambió el código de la partida principal, la interfaz de juego, la simulación de producción, sus valores de balance ni el servicio Cloudflare. Este prototipo no implementa todavía matchmaking LAN, reconexión, partidas recuperables ni entrega de recompensas.

Se mantienen las decisiones originales del proyecto. En particular: si Android mata por completo el proceso host y se pierde el estado autoritativo, la partida se cancela sin monedas; solo se intentan 30 segundos de reconexión cuando el host aún conserva el estado en memoria. El resultado definitivo y la recompensa pendiente deben sobrevivir a esos 30 segundos y conservarse para recuperarlos después. La búsqueda de rival no caduca; al cumplir 30 segundos solo debe mostrarse un aviso, y los timeouts se limitan a una operación, conexión o reserva individual. La usuaria reportó ahora pruebas iniciales de hotspot y motor; el detalle y la limitación del emulador están en `DOCUMENTACION/MIGRACION_LAN/REGISTRO_PRUEBAS_FISICAS.md`.

## Estado de Git y preservación

- Rama de trabajo: `codex/lan-risk-prototypes`.
- Punto de partida: `2a7ed06` (`fix: limpiar panel de cartas y diagnosticar websocket`).
- Se creó el bundle local `staging/backups/fortrush-before-lan-prototypes-2026-11-27.bundle` antes de implementar el prototipo.
- Se preservaron fuera de los cambios de esta tarea las modificaciones locales que ya existían en `MatchmakingRepository.kt`, `docs/diario-ia.md` y `docs/progreso.md`, además de `.idea/deviceManager.xml` y `staging/`.
- No se deben añadir esas modificaciones preexistentes a un commit de este trabajo.

## Prototipo A — descubrimiento LAN y WebSocket

### Implementado

El módulo Android aislado `lan-prototype` ofrece botones para anunciarse como host, buscar un host, ejecutar la prueba del motor JS y detener la prueba LAN. El host publica un servicio DNS-SD `_fortrush._tcp.` con Android NSD; el cliente lo encuentra, resuelve la dirección y abre un WebSocket. Se intercambian mensajes de texto en ambos sentidos y se muestra el resultado. El servidor usa un puerto local asignado por el sistema.

El manifiesto aislado declara `INTERNET`, `CHANGE_WIFI_MULTICAST_STATE` y `ACCESS_LOCAL_NETWORK`. La última se solicita en tiempo de ejecución desde Android 17 / API 37. El bloqueo multicast se adquiere solo mientras se prueba LAN y se libera al detener o destruir la pantalla. No se redujo globalmente la seguridad de Android ni se añadió `usesCleartextTraffic`.

### Comprobado

- Compilación y empaquetado del módulo en variante Release.
- Prueba instrumentada en emulador API 37: handshake WebSocket y mensajes cliente→host y host→cliente.
- La APK Release más reciente se generó en `lan-prototype/build/outputs/apk/release/lan-prototype-release.apk` (4.584.530 bytes); incluye QuickJS y los dos módulos originales del motor.
- Pruebas instrumentadas actualizadas en emulador API 37 el 27/11: 3 pruebas, 0 fallos, 0 omitidas (2 de motor y 1 WebSocket); informe en `lan-prototype/build/reports/androidTests/connected/release/index.html`.

### Aún no comprobado

El emulador no sustituye dos teléfonos. Se reportó que emulador/PC como host y móvil físico como cliente falla con `EHOSTUNREACH`, mientras que invertir roles en el hotspot funciona. La causa probable es que el teléfono no tiene ruta a la IP privada/NAT que anuncia el host emulado; no prueba un defecto entre dos móviles. No se ha verificado todavía el transporte entre dos Android físicos. Tampoco se ha probado denegar el permiso en Android 17, reconexión, suspensión de pantalla, cambio de Wi‑Fi, firewall/aislamiento de clientes ni latencia bajo carga.

### Prueba física que debe hacerse

1. Instalar la APK aislada en dos teléfonos Android. Esta APK es solo de laboratorio y está firmada con clave debug; no distribuirla como APK final.
2. Conectar ambos a la misma Wi‑Fi. Abrir el prototipo en ambos y conceder acceso a dispositivos de la red local. En uno, pulsar **Anunciar esta partida**; en el otro, **Buscar anfitrión**. Los dos deben mostrar `PRUEBA COMPLETA: NSD + WebSocket bidireccional`.
3. Repetir con el router sin salida a Internet, manteniendo la Wi‑Fi local encendida.
4. Repetir usando el punto de acceso móvil de un teléfono y conectando el segundo. Desactivar los datos móviles si se quiere aislar Internet, sin apagar la Wi‑Fi que ofrece el punto de acceso.
5. Repetir denegando el permiso y luego concediéndolo desde Ajustes. Anotar modelo, versión Android, red usada y mensaje final.

Si falla solo en una red, revisar si el router impide comunicación entre clientes. El prototipo no decide aún cómo guiar al usuario ante ese bloqueo.

### Evaluación

NSD + sockets locales es viable en el emulador Release y no requiere Internet para el transporte. En API 37 el permiso local requiere una decisión de producto y explicación visible al usuario. El WebSocket escrito a mano sirve para demostrar el flujo, pero **no debe convertirse en transporte de producción**: faltan fragmentación completa, ping/pong y control robusto de cierre, autenticación, límites/colas, timeouts coordinados, ciclo de vida y reconexión. Para producción se recomienda una biblioteca mantenida de WebSocket (por ejemplo, OkHttp) y NSD para descubrir anfitriones, sujeto a prueba física y a definir autorización del host.

## Prototipo B — motor JavaScript en Android

### Implementado

El prototipo empaqueta `match-engine.mjs` y `match-balance.mjs` directamente desde `server/cloudflare-poc/src` durante la compilación; no mantiene copias manuales. QuickJS-KT carga los módulos ES, se comunica con Kotlin mediante funciones de puente y ejecuta un caso determinista de equivalencia. QuickJS no ofrece `structuredClone` en este entorno, por lo que la prueba define un reemplazo JSON para el estado de juego serializable que se usa en el fixture.

### Comprobado

- La APK Release contiene `libquickjs.so` para `arm64-v8a`, `armeabi-v7a`, `x86` y `x86_64`.
- Contiene ambos módulos originales y los archivos de caso/resultado de paridad.
- La prueba instrumentada compara JSON exacto Node/QuickJS para seis trazas deterministas: tropas y flechas, cañón/área/proyectiles, rotura de muro y recompensa, empate de muerte súbita, duplicados/acción inválida/venta y rendición. La ejecución Release del 27/11 pasó: los seis JSON coinciden exactamente y repetir toda la matriz en QuickJS produce el mismo JSON.
- `:lan-prototype:connectedReleaseAndroidTest` y `:lan-prototype:assembleRelease` terminaron con `BUILD SUCCESSFUL` en emulador API 37.

### Límites

La paridad automatizada cubre seis escenarios, no todas las acciones, fases, reglas ni miles de semillas. No se midieron tiempo de ticks, memoria, consumo ni tamaño diferencial en teléfonos reales de gama baja. Aún hay que revisar con más casos los recursos JavaScript usados por el motor y el comportamiento del puente cuando el estado se serializa repetidamente. QuickJS-KT reduce el coste de portar reglas y evita dos implementaciones divergentes, pero es una dependencia pequeña con mantenimiento concentrado; su estabilidad y compatibilidad futura deben vigilarse. La APK de laboratorio demuestra empaquetado Release, no constituye una evaluación completa de publicación ni endurecimiento.

### Recomendación provisional

Mantener el motor en JavaScript dentro de QuickJS para el siguiente prototipo de integración, porque ya se ejecutó en Android Release con paridad exacta en el caso probado y conserva una sola fuente de reglas. Antes de adoptarlo en la migración completa: ampliar pruebas diferenciales deterministas para acciones/fases y fallos, medir varios minutos de simulación en teléfonos físicos y revisar mantenimiento/licencias/ABI de la dependencia. Si aparece inestabilidad o coste de rendimiento, preparar una migración a Kotlin con pruebas diferenciales que compare cada evento y estado con el motor JS. **No se ha migrado el motor a Kotlin.**

## Modos de juego y servicios: decisión actualizada

FortRush conservará dos modalidades a largo plazo: **LAN local** y **online**. El trabajo actual se limita al modo LAN; Cloudflare no se elimina, no se modifica y no participa en matchmaking, combate, temporizadores ni sincronización de la sesión LAN. No habrá fallback automático de LAN a Cloudflare. El botón Jugar y la interfaz existentes quedan orientados al modo local; no se añade selector de modalidades ahora.

El modo online futuro conservará la infraestructura Cloudflare existente. Firebase, Firestore y la API actual de perfiles/apodos también se conservan.

La app `NicknameRepository` usa Worker para leer el perfil, comprobar disponibilidad y guardar/cambiar apodos. Firestore deja que un usuario autenticado lea únicamente su documento `Usuarios/{uid}` y bloquea escrituras de clientes, la colección `Apodos` y los demás accesos. La API usa credencial de servicio solo en backend. No abrir reglas ni escribir saldos desde Android.

### Recompensas LAN offline: reutilización posible y límite de seguridad

La liquidación actual es `settleMatchProfiles` en `profile-api.mjs`, llamada desde el Durable Object de una partida online. **No existe hoy una ruta HTTP pública para sincronizar el resultado de una partida LAN.** La función existente hace una transacción Firestore que actualiza perfiles y crea `ResultadosPartida/{matchId}`; ese ledger hace idempotente un reintento. La cola online `pendingMatchRewards` se guarda en el Durable Object y se reintenta con alarmas.

Plan, todavía no implementado: cada dispositivo conservará en almacenamiento persistente local el resultado final/recompensa pendiente con un `matchId` estable. Se conserva hasta que el backend confirme la liquidación; 30 segundos solo es el intento inmediato, no el plazo de borrado. Cuando vuelve Internet, se usaría una ruta autenticada nueva o ampliada en el Worker para validar la identidad Firebase, validar el esquema/participantes, y llamar a la liquidación transaccional existente. Los reintentos con el mismo `matchId` deben devolver el ledger previo y nunca sumar monedas dos veces. La sincronización es posterior a la partida y no conecta Cloudflare con el tráfico LAN activo.

Un resultado creado offline por un host Android no se puede verificar criptográficamente solo por tener Firebase Auth: la identidad valida quién presenta la solicitud, no que el combate declarado haya ocurrido. No se debe enviar una afirmación unilateral del host a un endpoint privilegiado como si fuera confiable. Antes de implementar recompensas LAN habrá que fijar una política de confianza/validación (por ejemplo, coincidencia de recibos enviados por ambos jugadores y límites contra abuso) y documentar el riesgo residual de colusión. Las reglas de Firestore permanecen cerradas. No se ha añadido endpoint ni cambiado Firebase.
## Resultados físicos iniciales reportados el 27/11/2026

- PC/emulador host → móvil físico cliente, hotspot: `EHOSTUNREACH` (fallo en una topología que incluye emulador).
- Móvil físico host → PC/emulador cliente, hotspot: funcionó.
- Motor JS frente a Node: equivalencia exacta en el móvil físico y en el emulador para los casos ejecutados entonces.
- Solo hay un móvil físico disponible; la prueba móvil↔móvil sigue pendiente y es obligatoria.
- Diagnóstico probable: NAT/red virtual del emulador hace que el host emulado no sea direccionable desde el móvil. Esta hipótesis y fuentes oficiales de Android están detalladas en `DOCUMENTACION/MIGRACION_LAN/REGISTRO_PRUEBAS_FISICAS.md`. No se cambió la arquitectura para acomodar el emulador.

## Errores encontrados y correcciones durante el prototipo

- QuickJS no tenía `structuredClone`; la primera paridad no pudo ejecutar el motor sin compatibilidad adicional. Se añadió un clon JSON limitado al estado serializable del fixture y se comprobó igualdad exacta.
- Al quitar permisos de manifiesto que no se usaban, se eliminó accidentalmente el cierre `>` de una etiqueta; Gradle detectó el XML inválido. Se restauró el manifiesto mínimo y se volvió a compilar.
- La primera compilación offline de Release no tenía una dependencia de Android Lint descargada. Se resolvió permitiendo a Gradle obtener ese artefacto y después el build Release y las pruebas terminaron correctamente.
- El puente ESM→Kotlin requirió emitir explícitamente el resultado de JavaScript a través de una función enlazada; la prueba final cubre ese camino.

## Plan actualizado después de los prototipos

1. Ejecutar las pruebas físicas A pendientes en dos Android: misma Wi‑Fi, misma red sin salida a Internet y punto de acceso. Registrar versiones, permisos, resultado y fallos. No dar por validado LAN solo por el emulador.
2. Ampliar la paridad del prototipo B con trazas deterministas de acciones/fases y medir tiempo/memoria en un teléfono real. Reutilizar motor y balance comunes; no duplicar las reglas.
3. Definir la separación mínima de transporte: LAN (NSD + WebSocket local) para búsqueda/sesión local y Cloudflare intacto para online futuro. Sin selector, fallback online, ni llamada de Cloudflare durante una partida LAN.
4. Diseñar LAN: host autoritativo; búsqueda indefinida con aviso informativo a los 30 s; reconexión de 30 s solo si el host aún vive y mantiene estado; al morir el proceso host se cancela sin premio. No persistir cada tick.
5. Diseñar resultado LAN persistente en cada dispositivo y sincronización tardía. Reutilizar el ledger/transacción `settleMatchProfiles` detrás de una ruta segura aún inexistente; decidir cómo validar resultados offline y colusión antes de aceptar monedas. Mantener Cloudflare para API de sincronización y modo online, y Firestore cerrado a escrituras cliente.
6. Revisar estimación y alcance para terminar, estabilizar y probar LAN primero; no iniciar modo online ni nuevas funcionalidades hasta que LAN cumpla sus criterios de aceptación y la usuaria autorice el siguiente bloque.
## Decisiones originales preservadas

Este informe no sustituye ni reduce los requisitos del prompt inicial de migración (incluidas sus 30 decisiones), las especificaciones de juego ni las reglas confirmadas en la conversación. En particular, matchmaking indefinido, mensaje informativo a los 30 segundos, resultados/recompensas recuperables, sin persistencia de cada tick de combate, y no retirar Cloudflare siguen vigentes. Los prototipos no implementan esos comportamientos.
