# FortRush — Protocolo de partida

Este documento describe los mensajes de emparejamiento, economía y combate del protocolo actual. El Worker es la autoridad: valida las acciones, simula la partida y decide el resultado.

## Entrada al modo online

En Inicio, activar «Online» y pulsar «Jugar» abre el WebSocket de Cloudflare. El Worker autentica cada conexión con Firebase y anuncia `onlineProtocol: 1` en `auth.ok`. Android envía `queue.join` con `requestId` y el `deck` de cuatro cartas guardado en el dispositivo. Si el servidor anuncia una versión anterior, Android pide actualizar el Worker.

El Worker admite un solo combate activo. Valida cuatro cartas distintas del catálogo, con al menos una tropa y una torre, y fija un mazo por cuenta al emparejar. Los clientes anteriores que omiten `deck` conservan el mazo inicial. Las acciones de construcción o despliegue fuera del mazo se rechazan con `CARD_NOT_IN_DECK`.

## Evento `game_start`

Cuando termina la cuenta atrás, el servidor envía el mismo mapa y balance a ambos jugadores. La mano y la vista de estado corresponden al destinatario:

```json
{
  "type": "game_start",
  "matchId": "id-de-partida",
  "deck": ["ariete", "exploradores", "frost_tower", "ballista_tower"],
  "map": {
    "seed": "semilla-generada-por-el-servidor",
    "width": 1000,
    "height": 1800,
    "path": {
      "points": [{ "x": 500, "y": 1740 }],
      "cumLen": [0],
      "totalLength": 1700,
      "width": 80
    },
    "slots": [],
    "meta": {},
    "wallGates": { "player1": { "x": 500, "y": 1548 }, "player2": { "x": 500, "y": 252 } },
    "castlePositions": { "player1": { "x": 500, "y": 1677.6 }, "player2": { "x": 500, "y": 122.4 } }
  },
  "balance": {
    "version": "fort-rush-2026-12-01.1",
    "match": { "durationMs": 240000, "suddenDeathDurationMs": 3000, "maxLivingTroopsPerPlayer": 20 },
    "economy": {
      "startingCoins": 150,
      "maximumCoins": 1000,
      "incomeBands": [
        { "fromElapsedMs": 0, "untilElapsedMs": 180000, "coinsPerSecond": 5 },
        { "fromElapsedMs": 180000, "untilElapsedMs": 240000, "coinsPerSecond": 10 }
      ],
      "wallBreakReward": { "attacker": 50, "defender": 30 }
    },
    "cards": { "troops": {}, "towers": {} },
    "structures": { "wallHealth": 250, "castleHealth": 200 }
  },
  "economy": {
    "startingCoins": 150,
    "incomePerSecond": 5,
    "startedAtServerMs": 1795380000000,
    "serverTimeMs": 1795380000000,
    "elapsedMatchMs": 0,
    "coinsSpent": 0,
    "coins": 150,
    "maximumCoins": 1000,
    "balanceVersion": "fort-rush-2026-12-01.1"
  },
  "state": {
    "sequence": 0,
    "phase": "IN_MATCH",
    "elapsedMatchMs": 0,
    "remainingMs": 240000,
    "player1": { "wallHealth": 250, "castleHealth": 200 },
    "player2": { "wallHealth": 250, "castleHealth": 200 },
    "troops": [], "towers": [], "projectiles": [], "result": null,
    "viewerPlayerNumber": 1
  }
}
```

El fragmento omite el detalle de las cartas y la geometría del mapa. El evento real incluye ambos completos. `viewerPlayerNumber` cambia entre destinatarios para que cada móvil sepa cuál es su lado; el resto de la geometría y estado compartido es el mismo.

## Identidad visible y resultado

`match.found.opponentNickname` contiene el apodo guardado en `Usuarios/{uid}.apodo` para el otro UID de la pareja. El Worker lo obtiene de Firestore con credenciales de servidor; no acepta el nombre enviado por el cliente como identidad.

Cuando hay un resultado, el servidor guarda en una transacción las dos estadísticas, las monedas persistentes de cada perfil y un documento idempotente en `ResultadosPartida/{matchId}`. La recompensa es +250 por victoria, +100 por empate y 0 por derrota. `match.result` y `state.result` incluyen `profileRewardCoins` y `profileRewardSettled`; si Firestore no está disponible, el resultado queda pendiente en el Durable Object y se vuelve a intentar sin duplicar la recompensa.

## Instantáneas de combate

`match.state` envía la instantánea autoritativa a ambos jugadores cada 250 ms durante el combate y también después de acciones aceptadas o rechazadas. Incluye `sequence`, fase, tiempo, vida de muros/castillos, tropas, torres, proyectiles y resultado. Cada tropa incluye `pathDistance`, su distancia autoritativa a lo largo del camino. Android interpola visualmente entre dos instantáneas sobre la geometría recibida; no decide movimiento, daño ni resultado.

`sequence` crece con cada `match.state` de la misma partida y se guarda en el Durable Object **antes de emitir el mensaje**. Los dos destinatarios reciben el mismo número. El contador debe sobrevivir a lecturas de almacenamiento y a la recreación del objeto; cambiar solo el objeto JavaScript después de `storage.put` no lo persiste. Android conserva el rechazo de estados anteriores y refresca el dibujo si cambia el contenido de un estado aceptado, aunque repita número, para tolerar servidores de la versión anterior.

Las fases principales son `IN_MATCH`, `SUDDEN_DEATH` y `FINISHED`. `remainingMs` llega a cero al comenzar la muerte súbita. `result` es `null` durante el juego y, al finalizar, incluye el ganador o `null` en caso de empate, motivo técnico, tiempo y vidas finales.

## Versión de balance

- Al emparejar, el servidor copia la configuración vigente dentro del estado de esa partida.
- `balance.version` identifica ese conjunto de reglas. Cambiar un valor de juego requiere actualizar la versión.
- `balance` contiene duración, muerte súbita, economía, valores aprobados de las cuatro cartas, vida de muro/castillo y recompensas por destruir el muro.
- `game_start` envía la misma configuración a los dos jugadores. `tower_built.economy.balanceVersion` debe coincidir con `balance.version`.
- Android usa los costes y el ingreso recibidos para presentar el estado. Solo el servidor decide saldo, coste, validación y resultado; valores enviados por el cliente no son autoridad.
- El generador toma del balance central el alcance de la Torre de flechas para puntuar `coverage` y publicar `map.meta.towerRange`; con el mapa lógico actual de 1000 unidades, el valor es 250. El alcance de la Torre de cañón permanece en su propio campo de balance y no se sustituye por este radio común del generador.
- El Worker ejecuta movimiento, combate de tropas, disparos de torres, daño a muro/castillo, monedas, temporizador y muerte súbita usando esta configuración versionada.

## Mapa

- `seed`: semilla generada en el servidor para esa partida.
- `width`, `height`: dimensiones lógicas; no son píxeles del dispositivo.
- `path.points`: puntos del camino en coordenadas lógicas.
- `path.cumLen` y `path.totalLength`: distancias acumuladas y longitud total del recorrido.
- `path.width`: ancho lógico del camino.
- `slots`: huecos de construcción vacíos, cuatro o cinco por jugador según la semilla. Se dibujan todos del mismo tamaño.
- `wallGates`, `castlePositions`: ubicación lógica de las puertas de muro y castillos.
- `meta`: métricas del generador, como arquetipo, puntuación y alcance geométrico.

Cada slot tiene esta forma:

```json
{
  "id": "p1-01",
  "x": 200,
  "y": 1300,
  "owner": "player1",
  "value": 5.5,
  "coverage": [[100, 240]]
}
```

`owner` es `player1` o `player2`. `coverage` contiene intervalos de distancia sobre el camino que caen dentro del alcance geométrico de una torre. `value` y `coverage` son datos del generador; no establecen daño ni otros valores de combate.

El Worker crea la semilla con `crypto.randomUUID()` al emparejar, no a partir de la identidad ni del lugar en la cola. El registro de servidor `match-map` incluye el ID de partida, esa semilla, el arquetipo elegido y si se usó un mapa de respaldo.

## Compatibilidad

El cliente ignora campos desconocidos en el objeto de slot para aceptar formatos anteriores. La selección del generador, la puntuación y el renderizado no distinguen unos huecos de otros.

## Economía de partida

Las monedas de la partida son independientes del saldo cosmético del perfil Firestore.

- Al comenzar (`game_start`), cada jugador recibe 150 monedas.
- El saldo máximo es 1000 monedas. Las recompensas por muro y la venta de torres podrán dejar el saldo por encima de ese máximo; el tope solo limita el ingreso pasivo.
- Desde 0 hasta 180 segundos se reciben 5 monedas por cada segundo completo. Desde 180 hasta 240 segundos se reciben 10 por segundo.
- El Worker aplica el ingreso de forma perezosa al validar una acción y conserva el saldo al último momento aplicado. Si se alcanza el máximo y después se gastan monedas, el ingreso puede continuar en segundos posteriores.
- `economy.coins` es el saldo autoritativo en `serverTimeMs`; `elapsedMatchMs` permite al cliente aproximar los segundos posteriores. `incomePerSecond` es la tasa vigente en esa instantánea y `maximumCoins` el límite del ingreso pasivo.
- El cliente comprueba que la versión de la instantánea coincide con la configuración de `game_start`. La interfaz aproxima el contador; las acciones siempre vuelven a validarse en el servidor.
- La construcción de torre tiene cooldown 0 según `balance.cards.towers`. El Worker ya no depende de una variable de entorno para ese valor.

## Construcción de torres

El cliente solicita una construcción con un identificador único por acción:

```json
{
  "type": "build_tower",
  "card": "arrow_tower",
  "slotId": "p1-01",
  "actionId": "uuid-de-la-accion"
}
```

Las cartas de torre y costes aceptados por el servidor salen de la versión guardada en la partida: `arrow_tower` cuesta 100 monedas y `cannon_tower` cuesta 130. El servidor identifica al jugador con el UID y número de jugador asociados a la conexión autenticada; no utiliza un número de jugador del payload. Valida la fase, el hueco y su propietario, ocupación, tipo de carta, cooldown y saldo antes de escribir el estado.

Si acepta, guarda la torre y el gasto en el Durable Object y envía `tower_built` a ambos jugadores. El evento contiene `actionId`, `slotId`, `ownerPlayerNumber`, `card` y una instantánea de economía. Si rechaza, envía `action_rejected` al solicitante con `actionId`, `slotId` y uno de estos motivos: `UNKNOWN_SLOT`, `NOT_YOUR_SLOT`, `SLOT_OCCUPIED`, `NOT_A_TOWER_CARD`, `NOT_ENOUGH_COINS`, `ON_COOLDOWN` o `INVALID_STATE`. Un identificador ya aceptado se ignora sin volver a gastar monedas ni crear otra torre.

Las solicitudes durante `COUNTDOWN` o `SUDDEN_DEATH` se rechazan como `INVALID_STATE`. El cooldown sale de la configuración de la carta y ahora vale cero. El test de cooldown cambia una copia de configuración para comprobar el rechazo; no modifica el balance desplegable.

La pantalla de arena permite seleccionar una carta de torre y tocar un hueco propio libre, o mantener la carta pulsada y arrastrarla. Al seleccionar una torre propia o arrastrar una carta se dibuja su alcance usando `rangeAsBoardWidth` de la versión de balance. `map.meta.towerRange` describe el alcance de flechas usado para puntuar el mapa. El servidor decide la selección del objetivo y el daño. La prueba visual en dispositivos todavía está pendiente.

## Tropas, venta y rendición

Despliegue de tropa:

```json
{ "type": "deploy_troop", "card": "espadachin", "position": 1000, "actionId": "uuid-de-la-accion" }
```

`position` es una distancia sobre el camino lógico. El servidor obtiene al jugador de la conexión autenticada y rechaza zonas inválidas, cartas incorrectas, falta de monedas, cooldown o exceso del límite sin cobrar. `troops_deployed` confirma la acción; `action_rejected` devuelve su motivo. Los golpes se aplican de forma simultánea. Al alcanzar el muro las tropas lo atacan; tras destruirlo, avanzan al castillo.

Venta de torre:

```json
{ "type": "sell_tower", "slotId": "p1-01", "actionId": "uuid-de-la-accion" }
```

El servidor solo permite vender una torre propia durante `IN_MATCH`, devuelve el 50 % del coste redondeado hacia abajo y libera el hueco. Al aceptar envía `tower_sold` y después `match.state`.

Rendición:

```json
{ "type": "match.surrender", "actionId": "uuid-de-la-accion" }
```

La acción se limita al juego normal. El Worker termina la partida y comunica el resultado a los dos jugadores mediante `match.state` y `match.result`. La pantalla final muestra victoria, derrota, empate o cancelación. La persistencia de resultado y recompensa es transaccional e idempotente.

## Reconexión durante una partida online

- Al detectar el cierre de una conexión, el Worker da 30 segundos a ese jugador y sigue simulando el combate. Los clientes actuales envían `match.presence` cada cinco segundos mientras reciben estado. Si no llega presencia durante 12 segundos, el Worker marca la conexión como perdida aunque el transporte siga abierto.
- Mientras la sesión de la app esté activa, Android bloquea las acciones, descarta las que tenía pendientes de confirmación y abre un WebSocket nuevo. Envía `auth` con el token Firebase y `resumeMatchId`. El Worker comprueba que la cuenta pertenece a esa partida y sustituye su conexión anterior. Devuelve `match.resumed` con posición del jugador, rival, mapa, mazo, economía y estado actual.
- Si expira un plazo con el rival conectado, se registra victoria del rival con `DISCONNECT_TIMEOUT`. Si ambos están fuera al vencer el primer plazo, el que aún está a tiempo puede volver y gana al regresar. Si ambos agotan su plazo, se cancela con `BOTH_DISCONNECTED`, sin estadísticas ni monedas. Si el combate concluye primero, el resultado del combate prevalece.
- Una reanudación fuera de plazo recibe el resultado definitivo si existe. Mientras siga pendiente recibe `RESULT_PENDING`. El Worker guarda los ocho últimos resultados para recuperarlos aunque ya haya empezado otra partida. `MATCH_NOT_AVAILABLE` se usa para una partida no disponible o ajena.

## Progresión del perfil

`GET /api/profile/me` incluye el objeto `progression` con saldo, copias, niveles, precio del cofre, calendario UTC y `upgradeCosts` en orden por nivel actual. `POST /api/profile/progression` recibe `action` (`daily`, `chest` o `upgrade`) y un `requestId`. Las mejoras envían también `card` y `expectedCopies`, el coste visible al confirmar. El Worker calcula el coste con el nivel guardado y rechaza una confirmación obsoleta. Devuelve el progreso confirmado, las copias obtenidas o las monedas reclamadas. El cliente conserva el identificador de una operación hasta recibir una respuesta válida. El Worker registra el recibo junto con el saldo y el inventario en una sola transacción.

Online lee los niveles de Firestore al emparejar. `queue.join` conserva el mazo y la identidad autenticada. Los niveles enviados por el cliente se ignoran. LAN usa el protocolo 5 con `cardLevels` en la reserva. El anfitrión acepta solo niveles enteros entre 1 y 5 para cartas del mazo y mantiene el estado del combate. Las operaciones de perfil quedan fuera del transporte LAN.


## Amigos y duelos directos

- `GET /api/profile/friends` devuelve `{ code, friends, requests, sent }`; las tres listas contienen `{ id, nickname }`. El código compartible tiene diez caracteres hexadecimales. `POST` con `{ code }` envía una solicitud y devuelve `{ friend, status: "PENDING" }` (o `FRIENDS` si ya eran amigos). No crea amistad por sí solo.
- El destinatario responde con `POST { action: "accept" | "decline", id }`. La identidad procede del token Firebase. Solo puede responder a una solicitud de su propia cuenta; aceptar crea ambos vínculos y limpia solicitudes en una transacción. Denegar limpia la solicitud y el envío pendiente. Repetir un envío o una aceptación no duplica datos. Las amistades existentes se conservan. Se mantienen los límites de listas y no se cambian reglas de Firestore.
- En Online, `auth.ok` anuncia `supportsFriends: true`. El duelo usa `queue.join` con `targetUid`. El Worker comprueba la amistad desde la identidad autenticada y empareja únicamente dos objetivos recíprocos. Las entradas sin objetivo se emparejan entre ellas. Se conserva el objetivo si se reencola a un jugador.
- En Local, cada dispositivo puede usar su directorio guardado. Android anuncia una etiqueta simétrica de pareja como atributo NSD `pair`, la envía como `friendPair` en la reserva y contrasta el identificador de cuenta del otro lado. El duelo LAN usa el mismo handshake de reserva y confirmación; usa el protocolo 6 y los campos de amistad son opcionales para la búsqueda general. El dispositivo host mantiene la autoridad de la partida. El emparejamiento LAN funciona con la lista ya sincronizada y una red compartida.


## Cofres sin conexión · 11/12/2026

GET /api/profile/offline-chests, autenticado, devuelve tickets con requestId y loot. El servidor genera y guarda los resultados mediante una transacción en Usuarios.cofresOffline. Preparar aperturas no cobra monedas. Se preparan al menos ocho y hasta 128 según el saldo disponible. Android conserva esos datos junto con el perfil confirmado y las compras pendientes por UID en un único registro persistente.

Al abrir, el cliente comprueba el saldo guardado, pone la compra en la cola y presenta las cinco cartas. Al recuperar Internet envía POST /api/profile/progression con action chest y el requestId preparado. El servidor utiliza sus propias cartas guardadas, valida el saldo y confirma el cobro y el recibo en una transacción. Repetir el identificador devuelve el recibo existente. La confirmación elimina la compra pendiente y vuelve a aplicar el resto sobre el perfil confirmado.

El servidor conserva la autoridad sobre saldos y copias. Una compra que entra en conflicto con saldo gastado desde otro equipo se revierte localmente tras obtener el perfil confirmado. La primera preparación y la reposición de aperturas requieren Internet. Las reglas de Firestore se conservan.


## Estado de cartas y presentación · 12/12/2026

Los snapshots incluyen `troopCooldownRemainingMs: { "1": { carta: milisegundos }, "2": { carta: milisegundos } }`. Los valores proceden del motor y el cliente reduce solo su representación visual desde la recepción. La duración total sale de `balance.cards.troops[carta].cooldownMs`. El cliente nunca decide si el despliegue es aceptado por el host.

En LAN, `battle.receipt` confirma el `actionId`. Si falta la confirmación mientras hay conexión, el cliente reenvía el mismo ID una vez por segundo; el host conserva la respuesta y no repite los efectos. Al desconectarse se descartan envíos pendientes; la reconexión usa un snapshot completo, sin reproducir acciones antiguas.

La muerte súbita con dos muros vivos presenta su comparación durante seis segundos. Ambos pierden la misma cantidad hasta que se agota el de menor vida; el ganador y los desempates siguen siendo los de la comparación previa. El motor termina exactamente en el límite incluso si recibió acciones en tiempos no múltiplos de su tick.


## Entrega · 12/12/2026: latido y recompensas solitarias

En LAN, el host envía `battle.ping` y el cliente responde `battle.pong`, conservando `matchId`. Si no recibe respuesta en cuatro segundos, el host cierra ese enlace y emite el aviso local de pérdida del rival; sigue simulando. La tarea cliente de recuperación se conserva cuando Android pierde Wi-Fi. Protocolo 6 impide mezclar versiones anteriores sin este latido.

`POST /api/solo/result` requiere un token Firebase válido. Envía `{matchId, seed, deck, levels, balanceVersion, commands}`; no envía una recompensa fiable ni un ganador fiable. El Worker autentica y un objeto separado reconstruye la secuencia mediante `lan-engine.mjs`, contrastando decisiones del bot y niveles contra el perfil. Los registros incompletos, versiones incompatibles y alteraciones se rechazan. El tamaño y número de comandos están limitados.

`ResultadosSolitario` guarda el identificador de cuenta/partida, la huella y el premio en la misma transacción que el saldo de `Usuarios`. Repetir el mismo registro devuelve la confirmación sin sumar dos veces; un conflicto se rechaza. La respuesta contiene `coinsAwarded` y `progression`. El cliente conserva el registro hasta actualizar su caché con la respuesta y confirmar la operación. Las partidas LAN no usan este endpoint y no se añade recompensa LAN.
