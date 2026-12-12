# Estabilidad del combate LAN

## Evidencia y alcance

La usuaria informó 27 pruebas manuales, con 18 superadas y 9 fallidas. El [registro físico](REGISTRO_PRUEBAS_FISICAS.md) conserva los casos y los síntomas que se describieron. Esta fase se trabajó en C:/Users/izarb/AndroidStudioProjects/FortRush, rama codex/lan-estabilidad. El punto de restauración está en C:/Users/izarb/Documents/ChatGPT/FortRush/staging/restauracion-pre-estabilidad-lan e incluye el bundle verificado, el diff previo y copias cotejadas de los archivos nuevos relevantes.

## Muro y sincronización

El motor ya limitaba el movimiento y aplicaba daño a un muro vivo. El error consistía en usar recorrido total menos distancia de contacto como punto de parada del jugador 1 y distancia de contacto para el jugador 2. Esos puntos caían después de cruzar las puertas visibles de los mapas LAN. El adaptador proyecta las puertas del mapa sobre la distancia recorrida y el motor usa ese mismo punto, con el margen de contacto existente, tanto para detenerse como para atacar. Los mapas históricos sin estaciones explícitas conservan el valor anterior. Se conservan daño, velocidad, intervalos, vida, alcance, coste, orientación y reglas de victoria. El cambio quedó en el código local, sin desplegar Cloudflare.

La arena interpola por distancia a lo largo del camino, de una posición confirmada a la siguiente y sin extrapolar al otro lado del muro. Una actualización que salta más de 300 ms se aplica directamente. El reloj presenta el último tiempo comunicado por el host y hasta 250 ms de proyección visual a partir de la recepción monotónica, sin simular reglas en el cliente. Antes, el temporizador visual se reiniciaba con cada snapshot.

## Carga y latencia

El host anterior esperaba el envío WebSocket dentro del bucle de juego. Si el invitado se atrasaba, el envío podía retrasar al host. Cada enlace de la versión nueva tiene su propio lector y escritor. Conserva un único estado pendiente y, cuando saltó estados, envía una instantánea completa en vez de un delta con base incorrecta. El motor sigue con objetivo de 100 ms y hay un snapshot programado cada diez estados. Los deltas llevan solo los campos de entidad que cambiaron. El anfitrión vincula las acciones remotas al enlace vigente y usa control de duplicados por actionId.

El invitado reconstruye los deltas fuera del hilo principal y aplica solo el estado visual más reciente que esté pendiente. Compose reutiliza el tablero estático y evita recalcular las posiciones de las torres si la lista no cambió. Las tropas se indexan por ID y la búsqueda de posición sobre el camino usa búsqueda binaria. El selector de cartas cambia estado local al tocarlo y solo el despliegue o la construcción posterior se envían al host. La tarjeta de torre conserva la pulsación larga para arrastrar.

Logcat FortRushLAN registra tiempos de QuickJS, tamaño y frecuencia de estados completos y parciales, tiempo de escritura local del WebSocket, tiempo de decodificación en el invitado y mayor intervalo observado entre recepciones. El tiempo de escritura no equivale a RTT. No se pudo medir en el teléfono de la usuaria la latencia de toque a fotograma, el RTT real de su Wi-Fi, el tiempo de GPU ni la contribución exacta de cada componente a los 2 s que observó.

## Desconexiones confirmadas

- Si el invitado pierde la red, el anfitrión conserva la simulación y puede jugar. Sus recursos, reloj, acciones y combate siguen avanzando con normalidad. El invitado corta y descarta acciones pendientes y muestra una cuenta atrás de 30 s desde la detección de pérdida de contacto con el anfitrión. Una tentativa fallida no reinicia el plazo.
- Si ambos se reencuentran con un host activo, el invitado recibe un snapshot actual, confirma su secuencia y pasa a un estado vigente antes de aceptar acciones. Si se acabó la partida, puede recuperar el resultado definitivo persistido usando su comprobante.
- Una pérdida de red del host no equivale a la muerte de su proceso. Si sigue ejecutándose mantiene el reloj, incluso si la interfaz está en segundo plano. Si Android lo suspende temporalmente, al reanudar se sincroniza el estado disponible en ese mismo proceso. Si el proceso muere, la simulación en curso no se puede reconstruir: el cliente cancela al vencer el plazo. Un resultado ya guardado sigue siendo recuperable. La recuperación usa la IP y el puerto anunciados o conocidos, por lo que un cambio de IP durante el corte puede impedir el reintento automático. No hay migración de host ni recompensas LAN.

## Análisis del balance

Se simularon tres mapas a 120 s, con el defensor ya fortificado, sin tropas defensoras, y 35 tropas atacantes que alternaron sus cartas. Sin torres, en cada mapa 32 tropas llegaron al muro, el muro cayó y el castillo quedó a 148/400. Con 3 torres de flechas llegaron 11 y el muro quedó a 314–364/500. Con 7 torres, en los tres mapas ninguna llegó y el muro quedó intacto. El resultado se reproduce sin red ni Compose. Es una prueba de defensa ya montada y oleadas separadas, no una estimación de cuán pronto un jugador puede permitirse siete torres.

Una torre de flechas produce 8 de daño cada 0,7 s, con alcance del 25 % del tablero. Siete pueden sumar hasta 80 de daño bruto por segundo si comparten cobertura. El espadachín tiene 60 de vida y el escudero 110. El cañón hace 20 cada 2 s y puede multiplicar su impacto frente a grupos. La superposición de alcance, la cadencia de oleadas y la persistencia de torres explican el bloqueo en el experimento. Se recomienda comparar primero oleadas agrupadas y mapas con distinta superposición de alcance. Como opciones futuras que requieren autorización, evaluar tropas de asedio o una habilidad que abra paso y ajustar alcance, velocidad o coste de defensas solo tras comparar partidas reales.

## Archivos y pasos de prueba

- Colisión y cálculo: match-engine.mjs, lan-engine.mjs. Transporte, reconexión y métricas: LanBattleHost.kt, LanBattleGuest.kt, LanMatchmakingRepository.kt y versión LAN en LanMatchProtocol.kt. Arena y reloj: BattleArenaScreen.kt y FortRushApp.kt.
- Pruebas reproducibles en app/tools: lan-engine.test.mjs, lan-android-smoke.mjs, lan-load-benchmark.mjs y lan-defense-analysis.mjs. Instrumentación de carga LanQuickJsLoadTest y regresión de deltas LanBattleDeltaTest.
- Instalar la misma APK en los dos equipos. Probar primero con espada y escudero ante el muro de cada lado, después subir a 20 tropas y 7 torres por jugador. Observar el reloj, seleccionar cartas con el otro equipo activo y grabar el momento del toque si persiste el retraso. Cortar solo la red del invitado, jugar en el host y volver antes de 30 s para contrastar monedas y posición actual. Repetir agotando el plazo, con el host suspendido, y con su proceso destruido, separando estos resultados de un cierre posterior a una victoria. Probar con dos móviles físicos, hotspot y sin Internet con los perfiles ya preparados.
## Mediciones antes y después

Se instalaron ambas APK en el mismo emulador Android API 37 x86_64. LanQuickJsLoadTest usó exactamente la misma semilla y un fixture de carga con entidades en movimiento, hasta 20 tropas y 7 torres por equipo, con 20 ticks de calentamiento y 200 muestras por fila. Los tiempos incluyen puente QuickJS, simulación, snapshots, JSON y lectura en Kotlin. No incluyen red o renderizado.

| Tropas / torres totales | Media anterior → nueva | P95 anterior → nueva | Máximo anterior → nuevo | Delta medio anterior → nuevo | Snapshot completo medio |
|---|---:|---:|---:|---:|---:|
| 2 / 0 | 1,12 → 0,88 ms | 1,90 → 1,42 ms | 3,92 → 11,83 ms | 656 → 530 B | 793 B |
| 20 / 6 | 4,62 → 3,14 ms | 7,00 → 3,82 ms | 40,59 → 46,57 ms | 3594 → 2226 B | 4105 B |
| 40 / 14 | 16,64 → 7,01 ms | 41,22 → 18,87 ms | 72,81 → 65,97 ms | 7297 → 4561 B | 8253 B |

Los picos varían entre ejecuciones. En carga máxima la media cayó un 58 % y el tamaño del delta un 37 %. La repetición del benchmark en Node, con 50 ticks de calentamiento y 500 muestras, dio una media de 0,308 → 0,121 ms para 40/14. No es comparable en términos absolutos con Android. No se redujeron entidades ni animaciones.

En una partida con Android como host y un invitado Node a través de ADB se vieron 125 tramas, 109 deltas, avance del reloj del host durante un corte de 1,2 s, reconexión por snapshot y resultado por rendición recuperado del almacenamiento. Android mostró victoria. Para una ventana de 100 estados en ese recorrido, se midieron 12 completos, 88 deltas, 74324 bytes, 1094 bytes como mayor paquete y 3,90 ms de media de la escritura WebSocket. La ventana y el tamaño corresponden a una batalla ligera, no al máximo sintético ni a la Wi-Fi de la prueba personal.

- En otra partida, el invitado cerró el socket y no se reconectó. Desde la interfaz del anfitrión fue posible seguir en la arena, abrir y confirmar Rendirse y ver Derrota. La primera extracción de la jerarquía UI no devolvió raíz; se repitió con la variante comprimida de UI Automator y se comprobó el resultado.
- Regresiones ejecutadas: 28/28 Android JVM, 4/4 adaptador LAN incluidas puertas de los dos bandos, 59/59 motor, mapa y Worker local, y la prueba instrumentada de carga en cada APK.
- APK debug instalada y firma comprobada. Versión 1.0-lan-estabilidad-1. SHA-256 DC6862A2A1A99478B0C432D10087606C5130CC47D43B8DE4993C76DD49A5724A.
