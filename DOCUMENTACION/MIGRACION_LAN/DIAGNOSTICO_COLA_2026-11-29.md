# Diagnóstico del matchmaking LAN · 29/11/2026

## Causa de las posiciones

El proyecto de Android Studio estaba en `codex/lan-risk-prototypes`, en `8e3356f`. Su botón Jugar llamaba a `MatchmakingRepository.connect`. La conexión online envía `queue.join`; el Worker responde `queue.waiting` con un índice que Android muestra como posición. La implementación LAN de la entrega anterior quedó en el checkout separado `work/FortRush`. Se extrajo por ADB la APK 1.0 que estaba instalada en el emulador y se inspeccionaron sus DEX: contienen `queue.waiting` y carecen de `LanMatchmakingRepository`. Esto identifica el origen de las posiciones; no determina por qué el servicio online dejó ambas solicitudes esperando. El aviso a 30 segundos informado en la prueba no permite identificar por sí solo qué APK llevaba el móvil, que no estaba conectado a ADB.

## Ruta corregida

Jugar abre `LanMatchmakingRepository`, comprueba el permiso Android y levanta Ktor CIO en IPv4, puerto TCP 38471, ruta `/lan`. NSD anuncia y busca `_fortrush._tcp.`; tras detectar un servicio, resuelve dirección, puerto y atributos TXT antes de elegir anfitrión. El UUID menor recibe la conexión. Los intentos se alternan entre anuncios visibles sin resetear el tiempo de búsqueda. Una reserva entrante y una saliente comparten el mismo control de exclusión. El apodo se intercambia por WebSocket. La APK conserva el repositorio online y la API de perfiles, pero el acceso a la cola online ya no parte de Jugar.

El invitado envía `reserve`; se comprueba versión, identidad de cuenta y reserva exclusiva. Tras `reserve.accepted` y `reserve.confirm`, el anfitrión envía `match.committed`. Ambos confirman `player.ready`. El anfitrión envía `ready.both`, cuenta atrás 3–2–1 y `match.prepared`. La búsqueda, la negociación y la pantalla preparada no consultan Cloudflare. La carga de perfil puede seguir usando su API antes del matchmaking.

Se corrigió además una espera silenciosa de la primera versión LAN: intentaba leer el TXT en `onServiceFound` y descartaba el rival si el atributo no estaba presente. Ahora lo lee al resolver. También se retiraron valores cero no válidos de la configuración de timeout Ktor. Logcat registra inicio, red/IP/puerto, registro y resolución NSD, rol, tipo de mensaje, estados, rechazos y excepciones. No registra apodos, UID, tokens ni huellas de cuenta.

## Comprobaciones realizadas

- Build `assembleDebug` y suite `testDebugUnitTest`: 27 pruebas, 0 fallos. Incluye elección de host, reservas, rechazo de autoemparejamiento y WebSocket bidireccional en JVM.
- APK `1.0-lan-diagnostico-2`: firma APK v2 verificada, clase LAN y ruta de Jugar identificadas en DEX. Instalada con actualización sobre la versión anterior en el emulador Android API 37 conservando los datos.
- Emulador: Jugar mostró el permiso local. Tras concederlo, mostró búsqueda LAN sin posiciones. Logcat confirmó escucha CIO en 38471, inicio de descubrimiento y registro NSD.
- Prueba con el servidor Android real y un cliente WebSocket de prueba en el PC, conectado por reenvío ADB temporal. Pasaron reserva, confirmación, preparación bilateral, cuenta atrás 3, 2, 1 y estado Prepared. Esto comprueba el servidor en Android y el protocolo de anfitrión. No prueba descubrimiento mutuo ni conectividad directa móvil–emulador.
- La pantalla del emulador mostró CONEXIÓN PREPARADA y el apodo de prueba. Al volver a buscar sin rival, se vio el aviso pasados 30 segundos y Cancelar devolvió a Inicio.
- No se comprobó tráfico con una captura de paquetes. La ausencia de peticiones de matchmaking al Worker se comprobó siguiendo el punto de entrada hasta el repositorio LAN y observando la ruta iniciada en Logcat.

## Repetición con el móvil

Instalar la misma APK en ambos dispositivos, iniciar sesión con dos cuentas y pulsar Jugar. En Android Studio abrir Logcat y filtrar por `tag:FortRushLAN`, o ejecutar `adb -s SERIAL logcat -s FortRushLAN` para cada dispositivo disponible. Capturar desde Jugar hasta que se prepare o falle.

- Solo `nsd.registered` y `nsd.discovery.started`: el dispositivo se anuncia pero aún no ha visto un rival.
- `nsd.found` seguido de `nsd.resolve.failed`: se detectó el anuncio pero no se pudo resolver.
- `ws.connect` seguido de `EHOSTUNREACH`: registrar rol, dirección y puerto. Si el destino es el emulador, la red virtual puede impedir que el teléfono alcance esa IP. No se cambió la regla de elección del anfitrión.
- `state=Prepared`: se completó esta fase; queda pendiente validar la conexión automática entre dos móviles físicos.

Referencias: [Android NSD](https://developer.android.com/develop/connectivity/wifi/use-nsd) y [espacio de red del emulador](https://developer.android.com/studio/run/emulator-networking-address).
