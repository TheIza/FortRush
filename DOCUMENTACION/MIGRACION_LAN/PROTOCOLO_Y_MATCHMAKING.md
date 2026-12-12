# Diseño propuesto: protocolo LAN y matchmaking automático

> Actualización de estabilidad: la política de desconexión de este documento histórico se sustituye por la de ESTABILIDAD_LAN.md. El anfitrión continúa el combate cuando el invitado pierde la conexión, con 30 s de espera solo en el cliente.

**Estado:** diseño de la siguiente fase, autorizado el 27/11/2026. Aún no está integrado en FortRush. La validación entre dos móviles físicos sigue siendo un requisito obligatorio antes de considerar viable definitivamente el transporte.

## 1. Alcance y principios

- Mantener un único botón **Jugar** y la sala de espera existente. El jugador no elige crear/unirse ni selecciona al host.
- Este diseño cubre exclusivamente la partida LAN. No solicita a Cloudflare que busque rivales, arbitre, mida el tiempo o transporte estado de combate. No existe fallback automático.
- Mantener intactos los servicios Cloudflare/Firebase actuales; reservar Cloudflare online para el futuro y para la sincronización posterior de recompensas cuando haya Internet.
- El host es autoritativo, pero sus decisiones se procesan mediante las mismas validaciones del motor que las del cliente.
- Reutilizar `match-engine.mjs`, `match-balance.mjs`, el generador/mapa y modelos/render donde encajen. La capa de red LAN queda separada del transporte online actual.
- No prometer protección antitrampas competitiva: un dispositivo de un jugador como host puede manipularse.

## 2. Identidades y descubrimiento NSD

Cada instalación mantiene un `installationId` aleatorio y cada intento de búsqueda crea un `playerInstanceId` aleatorio, canónico y único. Son distintos del UID de Firebase y no se derivan del reloj, nivel, batería ni dirección IP. Si se detecta colisión, se descarta el intento y se genera otro identificador.

Al pulsar **Jugar**, la app:

1. comprueba que el usuario dispone de una sesión previamente válida y de los datos que necesita para entrar sin Internet;
2. solicita el permiso de red local cuando corresponda a la versión/target Android;
3. anuncia un servicio DNS-SD FortRush y busca pares compatibles simultáneamente;
4. ignora sus propios anuncios, duplicados, caducados y versiones incompatibles;
5. conserva una búsqueda indefinida, excepto Cancelar, paso real a segundo plano o pérdida de requisitos locales. A los 30 segundos muestra un aviso informativo sin reiniciar la búsqueda.

El anuncio NSD contiene solo lo mínimo para localizar el socket y filtrar compatibilidad: protocolo, versión y capacidades no sensibles. Nunca publica UID, apodo, token Firebase, credenciales ni estado de partida. Los nombres de servicio no son identificadores de cuenta.

Al abrir el canal directo, el handshake intercambia las versiones necesarias, `playerInstanceId`, un identificador de instalación y una huella de cuenta limitada a esa sesión para impedir emparejar una cuenta consigo misma. No transmite un token Firebase. La huella no demuestra la identidad frente a un cliente malicioso: sin un verificador confiable disponible offline solo evita duplicar accidentalmente una cuenta. No se deben registrar UID, tokens o huellas en logs.

## 3. Emparejamiento y elección automática del host

No hay servidor central ni orden global de llegada. Por ello, “primero disponible” significa mejor candidato compatible observado localmente; se preserva el tiempo/posición local de búsqueda tras intentos fallidos, pero no se ofrece FIFO global entre teléfonos.

Para un par compatible:

1. Ambos comparan el UUID canónico `playerInstanceId` con el mismo criterio byte a byte. El menor es host; el otro es cliente. No se usa hora ni una elección configurable.
2. Solo el menor inicia la reserva, evitando propuestas cruzadas. El anfitrión hace transición atómica local `SEARCHING → RESERVED`; no acepta otra reserva simultánea.
3. Envía `match.propose` con `matchId` aleatorio, ambos IDs de instancia, host/client, versiones y nonce. El otro verifica que él mismo y la otra instancia siguen libres, responde `match.accept` o rechaza.
4. El host envía `match.commit`; ambos confirman el mismo `matchId` y rol antes de dejar de anunciarse como disponibles.
5. Si falla handshake, versión, aceptación o reserva individual, se liberan socket y anuncio de esa tentativa y se continúa buscando. No se cancela la búsqueda global.

En una red con cuatro jugadores compatibles se pueden crear dos pares independientes. Cada instancia reservada sale temporalmente de descubrimiento. Un sobrante impar sigue esperando. No se reclama un orden global estricto. Para dos dispositivos con el mismo UID de cuenta, se rechaza el par y ambos siguen buscando.

Las reservas, sockets y preparación usan timeouts individuales acotados. El límite confirmado de carga es 30 segundos. Esto no introduce un tiempo límite a la búsqueda.

## 4. Preparación e inicio

- El host genera el mapa compartido y el estado inicial autoritativo. Envía geometría completa, seed/versión para diagnóstico y configuración fijada; el cliente dibuja la geometría recibida, no la regenera.
- Ambos validan `matchId`, estructura, mapa, versión del protocolo, motor y balance y responden `game.ready` solo cuando pueden cargar.
- Hasta recibir ambos READY, no avanza el motor, temporizador ni economía.
- Si uno no carga o abandona antes de empezar, se cancela la preparación de ese intento. El no cancelador vuelve a buscar conservando su antigüedad/posición local; quien canceló sale de la búsqueda. Nunca se inicia el juego con solo un READY.
- Tras dos READY, host manda `game.start` con la base temporal del reloj del host y la fase/countdown requerida por reglas actuales. No sincronizar relojes de pared de los móviles.

## 5. Sobre de mensajes y versiones

Todo mensaje de partida usa JSON UTF-8 con límite de tamaño revisado antes de parsear:

```json
{
  "protocolVersion": 1,
  "matchId": "uuid",
  "messageId": "uuid",
  "sequence": 12,
  "type": "game.action",
  "payload": {}
}
```

`matchId`, `messageId` y secuencia se validan antes de mutar estado. Secuencias son crecientes por emisor/conexión. Un duplicado se ignora o devuelve el resultado anterior por `actionId`; un mensaje viejo, futuro fuera de ventana o de otra partida no altera el estado. El host es el único que emite snapshots/resultado autoritativos. Mensajes inválidos no cierran otra partida ni bloquean el hilo principal; se limita tamaño, frecuencia y cola pendiente.

Mensajes previstos (nombres de diseño, no API implementada):

| Etapa | Host → cliente | Cliente → host |
|---|---|---|
| Handshake | `match.propose`, `match.commit`, `match.reject` | `match.accept`, `match.reject` |
| Carga | `game.prepare` (mapa + estado inicial completo), `game.cancel` | `game.ready`, `game.load_failed` |
| Juego | `game.start`, `game.snapshot`, `game.delta`, `game.action_result`, `game.pause`, `game.resume`, `game.finish`, `game.cancel` | `game.action`, `connection.heartbeat`, `game.resync_request`, `game.resync_ack` |
| Resultado | recibo final/recompensa y confirmación de sincronización posterior | ACK de snapshot/resultado cuando corresponda |

`protocolVersion`, `engineVersion` y `balance.version` se comparan antes de entrar. Versión incompatible produce rechazo claro y reanuda búsqueda; no se intenta usar reglas aproximadas.

## 6. Autoridad, reloj y sincronización

- El host llama al motor existente usando un reloj monotónico local. El dispositivo cliente no determina movimientos, daño, monedas, ataques, temporizador o ganador.
- Las dos interfaces envían intenciones (`game.action`) con `actionId`; el host comprueba UID asociado a la sesión, jugador/rol, fase, zona, coste, propiedad, límites y duplicados. Las acciones locales del host pasan por el mismo validador.
- Enviar un snapshot completo antes de jugar. Durante partida preferir deltas ordenados y coalescidos; emitir snapshots completos periódicos y tras reconectar/resincronizar. La frecuencia se medirá con tráfico real; no se copia a ciegas el intervalo online ni se inventa un ritmo.
- `baseSequence` en cada delta debe coincidir con la última secuencia aplicada. Si falta una secuencia, se pide snapshot, se pausa la aplicación de deltas inconsistentes y se aplica el snapshot atómicamente.
- Animación/interpolación es local y no predice efectos lógicos ni modifica el estado. No encolar acciones durante una pausa.

## 7. Desconexión, segundo plano y cierre

- Una pérdida efectiva de cualquiera de los sockets pausa motor, economía, cuenta atrás y acciones inmediatamente en el host; ambos muestran reconexión y plazo de 30 segundos. Heartbeats detectan desconexión, con intervalos pendientes de medir.
- Una llamada/recreación de Activity no equivale por sí sola a abandono; si la app pasa realmente a segundo plano durante búsqueda, cancela la búsqueda y libera NSD/socket/reserva. Durante partida, aplicar la pausa/reconexión confirmada.
- Reconexión válida exige mismo `matchId`, participante y estado de host. Host envía snapshot completo; ambos ACK sincronía; solo entonces reanuda el reloj congelado. Intentos no reinician ni amplían 30 s.
- No hay transferencia del host. Si Android mata el proceso del host y se pierde el estado autoritativo, se cancela la partida sin monedas. No se persisten ticks para reconstruirla.
- Una partida ya finalizada es distinta: el host conserva el resultado final antes de difundirlo; el intento inmediato de entrega puede durar 30 s, pero el recibo/recompensa pendiente se retiene persistentemente para reintento/recuperación. No se borra al vencer el plazo.

## 8. Recompensas offline y frontera Cloudflare

El transporte LAN no llama a Cloudflare mientras se busca o juega. Sin embargo, la configuración de perfil/recompensas no se reemplaza por escrituras directas a Firestore desde el APK.

Tras finalizar una partida con sesión de Internet ausente, cada cliente conserva el resultado/recibo pendiente de forma persistente ligado a cuenta y `matchId`. Al volver Internet, se podrá usar el Worker existente como backend de sincronización postpartida y reutilizar la transacción/ledger idempotente. La ruta HTTP de carga LAN aún no existe. Debe diseñarse con Firebase Auth, participantes permitidos, esquema, estado y ledger verificados antes de desplegar; un resultado enviado por un host Android no prueba que se jugó. La política de doble confirmación y el riesgo residual de colusión quedan como punto de validación obligatorio antes de habilitar el abono. Cloudflare permanece para esto y para el futuro online, nunca como fallback de la sesión LAN.

## 9. Casos y puntos de validación del matchmaking

1. Dos jugadores pulsan Jugar a la vez → solo una propuesta determinista; mismo matchId/roles/host.
2. Cuatro jugadores → dos emparejamientos aislados; ningún socket, estado o secuencia cruza matchIds.
3. Tres jugadores → un par inicia carga y el sobrante continúa; después busca un rival libre.
4. Misma cuenta en dos dispositivos → rechazo antes de la preparación.
5. Cancelación durante búsqueda → se retira su NSD/socket; el otro no pierde su antigüedad por un intento fallido.
6. Cancelación/abandono durante carga → preparación se cancela; el otro reanuda búsqueda. Carga no excede el límite confirmado.
7. NSD duplicado/obsoleto o dos intentos simultáneos → no se reserva dos veces; el perdedor libera reserva y sigue buscando.
8. Versiones diferentes → rechazo claro y búsqueda continúa.
9. Más de 30 segundos sin rival → sigue en búsqueda y solo muestra aviso.
10. Paso real a segundo plano en búsqueda → cancela y limpia recursos.
11. Cliente pierde red y vuelve a los 30 s → host pausa, snapshot completo y reanudación solo tras ambos ACK.
12. Host pierde red y vuelve mientras conserva memoria → mismo proceso/host reanuda; si el proceso murió, cancelación sin premio.
13. Internet se apaga pero LAN sigue activa → la partida no pausa; API de perfil no interfiere durante juego.
14. Recompensa queda pendiente y se reinicia app → resultado persiste y sincroniza más tarde; reenvío no duplica saldo.

Estos son escenarios de diseño. Solo se marcarán ejecutados cuando se hayan probado con dispositivos o tests que realmente los representen.

## 10. Decisiones heredadas que este diseño conserva

Conserva las 30 decisiones/requisitos del prompt original y sus correcciones: dos jugadores; Jugar único; sin IP/código/selección de host; matchmaking local indefinido; aviso a 30 s; reservas y confirmación mutua; host menor por comparación canónica; host fijo; dos pares en grupos de cuatro; versiones compatibles; mapa generado por host; espera de ambos; motor/balance y jugabilidad conservados; snapshots completos iniciales/periódicos/reconexión y deltas; estado base/sequence validado; frecuencia medida; pausa total de 30 s ante desconexión; sin acciones en cola; reanudar con snapshot; muerte del proceso host cancela sin premio; segundo plano según reglas; rendición actual conservada; Firebase/Firestore para cuenta y datos duraderos sin usarlo en tiempo real; resultado/recompensas offline persistentes e idempotentes; monedas pendientes sin gastar; no duplicar recompensa; sin transferencia de host; límites de seguridad básicos; rendimiento comprobado; limpiar recursos antes de nueva partida; rama de trabajo, cambios locales preservados, backup y commits por fase; documentación y pruebas manuales; sin modificar estética/balance/funciones ajenas; validación física imprescindible; Cloudflare conservado según el cambio del 27/11/2026.

## Estado de implementación

Solo existe el prototipo aislado `lan-prototype`: NSD/WebSocket funciona en su prueba de loopback del emulador, y QuickJS pasó una matriz automatizada de seis trazas tras la ampliación del 27/11/2026. El matchmaking automático y este protocolo siguen siendo diseño y están pendientes de aprobación/implementación por fases. La prueba definitiva entre dos móviles físicos sigue pendiente obligatoria.

## Protocolo 4 · Mazo de combate

El mensaje `reserve` incluye el campo `deck`, una lista ordenada de cuatro IDs del invitado. El host valida IDs conocidos, ausencia de duplicados y al menos una tropa y una torre. El host fija su propio mazo al empezar la búsqueda. `battle.prepare` incluye ambos mazos en orden host, invitado. El motor conserva una copia para toda la partida y rechaza despliegue o construcción fuera del mazo del jugador que envió la acción mediante `CARD_NOT_IN_DECK`, antes de cobrar o modificar unidades. La reconexión conserva el mismo mazo. Las APK anteriores usan un protocolo incompatible.
