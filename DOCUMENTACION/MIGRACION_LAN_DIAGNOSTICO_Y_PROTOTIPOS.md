# Migración del multijugador: diagnóstico y prototipos

**Fecha:** 27 de noviembre de 2026
**Estado:** prototipos técnicos A y B completados en rama independiente. Migración completa NO iniciada. Cloudflare sigue intacto.

## Alcance y límites

Se autorizó probar en aislamiento el descubrimiento LAN/WebSocket y ejecutar el motor de combate JavaScript original en Android. No se cambió el código de la partida principal, la interfaz de juego, la simulación de producción, sus valores de balance ni el servicio Cloudflare. Este prototipo no implementa todavía matchmaking LAN, reconexión, partidas recuperables ni entrega de recompensas.

Se mantienen las decisiones originales del proyecto. En particular: si Android mata por completo el proceso host y se pierde el estado autoritativo, la partida se cancela sin monedas; solo se intentan 30 segundos de reconexión cuando el host aún conserva el estado en memoria. El resultado definitivo y la recompensa pendiente deben sobrevivir a esos 30 segundos y conservarse para recuperarlos después. La búsqueda de rival no caduca; al cumplir 30 segundos solo debe mostrarse un aviso, y los timeouts se limitan a una operación, conexión o reserva individual.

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
- La APK de pruebas Release se generó en `lan-prototype/build/outputs/apk/release/lan-prototype-release.apk` (4.582.406 bytes); el APK incluye QuickJS y los dos módulos originales del motor.
- Prueba instrumentada: 2 pruebas, 0 fallos, 0 omitidas; informe en `lan-prototype/build/reports/androidTests/connected/release/index.html`.

### Aún no comprobado

El emulador no sustituye dos teléfonos. No se ha verificado descubrimiento NSD ni tráfico entre dispositivos físicos, sin Internet, en router doméstico ni usando el punto de acceso móvil. Tampoco se ha probado denegar el permiso en Android 17, reconexión, suspensión de pantalla, cambio de Wi‑Fi, firewall/aislamiento de clientes ni latencia bajo carga.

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
- La prueba instrumentada compara el JSON exacto del motor original ejecutado por Node con el resultado en QuickJS Android para el fixture determinista actual: coincidencia exacta.
- `:lan-prototype:connectedReleaseAndroidTest` y `:lan-prototype:assembleRelease` terminaron con `BUILD SUCCESSFUL` en emulador API 37.

### Límites

La paridad cubre un fixture de traza, no todas las acciones, fases, reglas ni miles de semillas. No se midieron tiempo de ticks, memoria, consumo ni tamaño diferencial en teléfonos reales de gama baja. Aún hay que revisar con más casos los recursos JavaScript usados por el motor y el comportamiento del puente cuando el estado se serializa repetidamente. QuickJS-KT reduce el coste de portar reglas y evita dos implementaciones divergentes, pero es una dependencia pequeña con mantenimiento concentrado; su estabilidad y compatibilidad futura deben vigilarse. La APK de laboratorio demuestra empaquetado Release, no constituye una evaluación completa de publicación ni endurecimiento.

### Recomendación provisional

Mantener el motor en JavaScript dentro de QuickJS para el siguiente prototipo de integración, porque ya se ejecutó en Android Release con paridad exacta en el caso probado y conserva una sola fuente de reglas. Antes de adoptarlo en la migración completa: ampliar pruebas diferenciales deterministas para acciones/fases y fallos, medir varios minutos de simulación en teléfonos físicos y revisar mantenimiento/licencias/ABI de la dependencia. Si aparece inestabilidad o coste de rendimiento, preparar una migración a Kotlin con pruebas diferenciales que compare cada evento y estado con el motor JS. **No se ha migrado el motor a Kotlin.**

## Dependencias actuales de Cloudflare, Firebase y Firestore

Cloudflare sigue siendo una dependencia operativa de producción. La app `NicknameRepository` usa Worker para leer el perfil, comprobar disponibilidad y guardar/cambiar apodos. El Worker también carga nombres de rivales, gestiona matchmaking/partidas, registra resultados y liquida recompensas.

`firestore.rules` permite que un usuario autenticado lea únicamente su propio documento `Usuarios/{uid}`; bloquea escrituras de clientes y bloquea la colección `Apodos` y cualquier otro acceso. La API de Cloudflare verifica Firebase Auth y usa una credencial privada de servicio fuera del APK para realizar operaciones privilegiadas. La reserva de apodos y la actualización de monedas/resultados se protegen con transacciones Firestore; un ledger por partida permite que una repetición no duplique las recompensas. La cola de recompensas pendiente también se conserva en el almacenamiento del Durable Object y se reintenta mediante alarmas; Firestore conserva el ledger/resultado de liquidación.

Por lo tanto, quitar Cloudflare ahora dejaría sin backend seguro el registro/cambio de apodo y la concesión de recompensas. No se deben reemplazar por escrituras directas desde Android ni abrir reglas de Firestore: el cliente podría apropiarse de apodos o falsificar monedas/progreso. Una alternativa requeriría elegir y configurar un backend confiable compatible con el requisito de coste cero, o rediseñar funciones. No se hicieron esos cambios ni se modificaron las reglas. Cualquier cambio importante de infraestructura Firebase debe aprobarse antes de implementarlo. Cloudflare no se elimina en esta etapa.

## Errores encontrados y correcciones durante el prototipo

- QuickJS no tenía `structuredClone`; la primera paridad no pudo ejecutar el motor sin compatibilidad adicional. Se añadió un clon JSON limitado al estado serializable del fixture y se comprobó igualdad exacta.
- Al quitar permisos de manifiesto que no se usaban, se eliminó accidentalmente el cierre `>` de una etiqueta; Gradle detectó el XML inválido. Se restauró el manifiesto mínimo y se volvió a compilar.
- La primera compilación offline de Release no tenía una dependencia de Android Lint descargada. Se resolvió permitiendo a Gradle obtener ese artefacto y después el build Release y las pruebas terminaron correctamente.
- El puente ESM→Kotlin requirió emitir explícitamente el resultado de JavaScript a través de una función enlazada; la prueba final cubre ese camino.

## Plan actualizado después de los prototipos

1. **Ahora: prueba física A** en dos Android, primero misma Wi‑Fi, luego red local sin Internet y punto de acceso. No integrar hasta conocer esos resultados.
2. **Ahora: ampliar prototipo B** con una matriz de fixtures de combate deterministas y medir uso/tiempo en teléfono físico; no alterar el motor original.
3. **Diseño de arquitectura tras las pruebas:** precisar host/cliente, autoridad y desconexiones, identidad LAN, retorno a partida en 30 segundos si el host vive, cancelación sin premio al morir el proceso host, sincronización/reloj y estado de resultados pendientes persistente.
4. **Resolver el límite Firebase/Cloudflare antes de portar funcionalidades de perfil y recompensas.** Proponer una opción sin coste y sus límites; pedir autorización si exige cambios importantes en Firebase. Mantener Firestore protegido.
5. Solo después de revisar los resultados y recibir autorización explícita, planificar migración completa, por incrementos y con pruebas de regresión. La app de producción permanece intacta hasta entonces.

## Decisiones originales preservadas

Este informe no sustituye ni reduce los requisitos del prompt inicial de migración (incluidas sus 30 decisiones), las especificaciones de juego ni las reglas confirmadas en la conversación. En particular, matchmaking indefinido, mensaje informativo a los 30 segundos, resultados/recompensas recuperables, sin persistencia de cada tick de combate, y no retirar Cloudflare siguen vigentes. Los prototipos no implementan esos comportamientos.
