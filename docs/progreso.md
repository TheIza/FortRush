# Progreso de FortRush

## 19/12/2026 — Fondo durante la navegación

Se añadió un color opaco permanente a la raíz de la app y a la ventana Android, y se precargan en segundo plano los tres fondos de Inicio, Cartas y Perfil. Esto cubre el intervalo en que `gamePainterResource` aún devuelve transparencia. No se modificaron transporte, lógica de partidas ni servidor.

Comprobación real: `:app:assembleDebug :app:testDebugUnitTest` pasó y `git diff --check` no detectó errores. ADB respondió fuera del aislamiento: se instaló el APK, la actividad permaneció abierta y Cofre se dibujó correctamente. Una captura estática no acredita la ausencia de un destello de un fotograma; las partidas reales online/solitario siguen pendientes de comprobación manual.

Actualizado: 25/11/2026

## Repositorio y recuperación

- Proyecto de trabajo: C:\Users\izarb\AndroidStudioProjects\FortRush.
- Remoto: https://github.com/TheIza/FortRush.git.
- La usuaria pidió que los commits se hagan en `main`. El commit de combate `63ebc9c` está en `main`; la versión desplegada se verificó con `/health`.
- Se creó y verificó el bundle de recuperación C:\Users\izarb\Documents\ChatGPT\FortRush\staging\fortrush-main-before-balance-2026-11-24.bundle; contiene la referencia main anterior d612c9a. No se cambiaron local.properties, Firebase ni secretos.
- Antes del combate se creó y verificó `staging/fortrush-main-before-gameplay-v2-2026-11-24.bundle`; contiene la referencia `b0da81d` y el historial completo.
- El commit `63ebc9c` (`feat: implementar combate y sincronizar arena`) está en `main`. La consulta posterior a `/health` devolvió `status: ok`, `mapGeneratorVersion: v2` y `matchBalanceVersion: fort-rush-2026-11-24.1`; el Worker de combate está publicado.

## Tareas del plan

### 00 — Auditoría inicial
Estado: completada por revisión del repositorio y del Worker. El juego todavía no tiene simulación de combate.

### 01 — Copia recuperable
Estado: completada para la versión base d612c9a; bundle verificado antes de integrar balance en el proyecto AndroidStudio.

### 02 — Pruebas existentes y compilación Android
Estado: completada el 24/11/2026.
- npm test: 35/35 pasaron, incluida la suite de 1000 mapas y los dos tests de identidad del punto 06.
- :app:testDebugUnitTest: compilación y tests Kotlin completados correctamente después de añadir org.json solo a testImplementation.
- La biblioteca de tests es org.json:json:20260814; no forma parte de la app distribuida.

### 03 — Perfil, Google y apodos
Estado: parcial. Hay pruebas automatizadas del API, pero falta repetir en Android el flujo completo con cuenta nueva y existente.

### 04 — Viabilidad gratuita
Estado: parcial. Se consultó el plan Free y el Worker usa WebSocket hibernable; no hay aún simulación completa para medir el coste real de una partida de combate.

### 05 — Balance y protocolo
Estado: completada en código y despliegue inicial.
- El servidor conserva una versión de balance por partida y la entrega en game_start.
- `game_start` conserva el balance por partida. La consulta actual a `/health` confirma `fort-rush-2026-11-24.1` en el Worker desplegado.
- Node 35/35 y Android tests pasaron.
- Falta una prueba manual de una partida usando el APK actualizado.

### 06 — Dos identidades y creación de partida
Estado: completada mediante tests automatizados.
- Dos UID distintos crean una sola partida con dos jugadores numerados y ambos reciben el mismo matchId.
- Una segunda conexión autenticada con el UID ya conectado recibe ALREADY_CONNECTED y se cierra.
- El test sustituye el verificador de Firebase por una función controlada. No usa tokens reales ni reemplaza la validación JWT de producción.
- npm test: 35/35 pasaron.

### 07 — Mapa y huecos
Estado: completada por tests automatizados.
- La suite comprueba 1.000 semillas, siete huecos por lado, simetría, coberturas y mapas de respaldo.
- `npm test`: el test de 1.000 mapas pasó en la ejecución del 24/11/2026.

### 08 — Cola y cancelación
Estado: completada en código y tests automatizados.
- El emparejamiento toma a los dos primeros, conserva en cola a las personas siguientes mientras la partida está activa y actualiza sus posiciones.
- Una tercera conexión ya no se rechaza por superar el límite de dos; puede cancelar solo su propia espera.
- Test dirigido: un tercer jugador espera y cancela sin modificar la partida de los dos emparejados.

### 09 — Carga y cuenta atrás
Estado: completada en lógica del Worker y tests automatizados; falta prueba visual en dispositivos.
- La sala tiene un límite de carga de 30 segundos. Si solo una persona confirma carga, conserva su secuencia al volver a la cola; quien no cargó se retira.
- Dos confirmaciones inician la cuenta atrás compartida 3, 2, 1 y ambos reciben el mismo `game_start`.
- Los controles de juego todavía no aparecen durante carga/cuenta atrás. Las acciones de torre siguen rechazándose en fases distintas a `IN_MATCH`.
- `node --test matchmaking.test.mjs`: 5/5 pasaron; `npm test`: 38/38 pasaron el 24/11/2026.

## Estado actual — combate jugable en código (24/11/2026)

El punto 10–20 del plan tiene una primera implementación autoritativa en el Worker y una interfaz Android conectada. El commit `63ebc9c` está en `main` y `/health` confirma la versión `fort-rush-2026-11-24.1`. Esto confirma el despliegue del código, no una partida real de principio a fin.

- El servidor procesa despliegue de Espadachín y Escudero, movimiento sobre el camino, combate simultáneo, muros, castillos, torres de flechas y cañón, monedas, venta, rendición, temporizador y muerte súbita.
- Las acciones del jugador se identifican por la conexión autenticada; el servidor valida y guarda el estado del encuentro en el Durable Object. Las instantáneas llegan a ambos clientes.
- Android lee la instantánea inicial y las posteriores, muestra reloj, vidas, tropas y proyectiles; se puede seleccionar una tropa y tocar el camino en la mitad propia, construir/vender torres y rendirse con confirmación. La pantalla final permite volver a Inicio.
- El modo «prueba con bot» continúa siendo una vista local de mapa y construcción; no ejecuta esta nueva simulación. La prueba real es el emparejamiento online con dos UIDs.

### Comprobaciones de esta implementación

- `npm test`: 53/53 pasaron, incluida la generación de 1.000 mapas, economía, combate, resultados, venta, rendición, cola y balance versionado. No usa credenciales reales.
- `:app:compileDebugKotlin`: compilación correcta.
- `:app:testDebugUnitTest`: pruebas Kotlin correctas, incluidas lectura del snapshot, resultado empate y conversión de toques a distancia del camino.
- `:app:assembleDebug`: APK de depuración generada en `app/build/outputs/apk/debug/app-debug.apk`.
- La APK debug se compiló en `app/build/outputs/apk/debug/app-debug.apk` (112.271.030 bytes, 24/11/2026 20:51). `/health` confirma el Worker actualizado. Falta jugar una partida real con dos UIDs/dispositivos y revisar visualmente el flujo; no se ha probado la recuperación tras reinicio.
- El Worker no implementa recuperación de conexión de la app, abandono con plazo de 30 s, ni escritura persistente de estadísticas/recompensas de perfil. Si una conexión se corta, el cliente todavía no puede reanudar la partida automáticamente.

## Siguiente paso

Siguiente paso de beta: instalar la APK en dos dispositivos con dos cuentas distintas, iniciar emparejamiento, cargar la partida y comprobar despliegue de tropas, construcción/venta de torres, victoria/derrota y muerte súbita. La reconexión tras cortes y la recuperación tras reinicio siguen pendientes; no prometer continuidad ante esos fallos.

## Incidencia de emparejamiento — 25/11/2026

- La captura nueva muestra a la usuaria en la posición 2 de la cola, sin recibir partida. El perfil Android y el Worker usan el mismo proyecto Firebase y la ruta pública WebSocket acepta el protocolo desde una comprobación externa; el intento de prueba usó un token deliberadamente inválido, así que no valida la autenticación de una cuenta real.
- Revisión del código encontró una causa compatible con la sala atascada: la cola solo intentaba emparejar si no había una partida guardada. Un registro antiguo `IN_MATCH` de antes de la simulación, sin objeto de juego, podía quedar guardado y bloquear todas las parejas. También se detectó que la cuenta atrás se difundía a todos los sockets del Durable Object y que la desconexión durante la preparación podía borrar a jugadores que ya estaban esperando.
- Corrección local: reintentar el emparejamiento con colas de dos o más; retirar estados de partida antiguos irrecuperables; recuperar al jugador conectado cuando su rival desaparece durante carga/cuenta atrás y conservar el orden de la cola; enviar cuenta atrás solo a los dos sockets de esa partida; iniciar la siguiente pareja cuando termina la actual. La app conserva el error de autenticación/servidor recibido en vez de sustituirlo por un mensaje genérico de cierre.
- Pruebas del Worker: `npm test`, 58/58; pruebas dirigidas de cola y mapa, 25/25 y 10/10. Android: `:app:testDebugUnitTest` y `:app:assembleDebug` terminaron correctamente. La APK contiene el mensaje diagnóstico y se encuentra en la salida debug.
- Publicado en el Worker existente `round-king-86b7` mediante Wrangler; no se creó ningún servicio nuevo ni se cambió el plan. El GET público a `/health` confirmó `status: ok`, `matchmakingVersion: lifecycle-2026-11-25.1` y `matchBalanceVersion: fort-rush-2026-11-24.1`. ID de versión Cloudflare: `5e6491d1-4521-456e-be6f-1e669108e671`.
- El cambio quedó en `main` como commit `1cf8f02` (`fix: destrabar cola y aislar partidas`) y se empujó a GitHub. Tests: `npm test` 58/58; suite dirigida de cola y mapa 25/25; Android `:app:testDebugUnitTest` y `:app:assembleDebug` correctos.
- Pendiente de confirmación manual: dos cuentas reales deben cancelar la búsqueda atascada y volver a pulsar «Jugar». La prueba de handshake solo verificó el transporte con un token deliberadamente inválido; no se afirma todavía que dos jugadores reales hayan iniciado una partida.

## Cambios dentro de la partida — nombre, recompensas y fluidez (25/11/2026)

Estado: implementado en el árbol local de `main`; **todavía no desplegado en Cloudflare ni probado en dos móviles**.

- Se sustituyó el nombre de prueba «Rival de prueba» por el apodo leído por el servidor desde `Usuarios/{uid}.apodo`. Si Firestore no responde en la búsqueda, el juego puede continuar con el texto genérico «Jugador» y el Worker registra el error sin exponer credenciales.
- Al terminar una partida, el Worker acredita en Firestore 250 monedas persistentes al ganador, 100 a cada jugador en empate y 0 al derrotado. Actualiza también partidas completadas/victorias/derrotas/empates. La operación actualiza ambos perfiles y crea `ResultadosPartida/{matchId}` en una transacción; ese documento hace seguros los reintentos. Si Firestore falla, el Durable Object conserva un resultado pendiente y programa nuevos intentos.
- El panel de la arena muestra un avatar de castillo más grande y medidores separados para muro y castillo de ambos jugadores; los números pasan a 11 sp y las barras a 9 dp. La selección de avatar en el menú Usuario quedó anotada como trabajo futuro en `docs/mejoras-pendientes.txt`.
- La causa técnica del salto visual era la cadencia de un segundo de las instantáneas. El Worker ahora programa 250 ms durante combate y Android interpola tropas sobre la distancia real del camino y anima proyectiles entre instantáneas. No se modificó daño, movimiento, balance ni reglas de combate.
- El nuevo ritmo requiere aproximadamente 960 invocaciones de alarma por partida máxima de cuatro minutos. La cuota oficial vigente de Durable Objects Free es 100.000 solicitudes diarias e incluye alarmas; al superar el límite del plan gratis, Cloudflare rechaza operaciones en vez de cobrarlas. Esto reduce el margen teórico a unas 100 partidas máximas al día antes de contar las demás solicitudes. Fuentes: [límites de Workers](https://developers.cloudflare.com/workers/platform/limits/) y [precios de Durable Objects](https://developers.cloudflare.com/durable-objects/platform/pricing/).
- Copia recuperable previa a esta tarea verificada: `C:\Users\izarb\Documents\ChatGPT\FortRush\staging\fortrush-before-match-result-ui-2026-11-25.bundle`.
- Comprobado antes del retoque final de legibilidad: `node --check` en los tres módulos del servidor, `wrangler deploy --dry-run` (empaquetado correcto, sin desplegar), `git diff --check` y `:app:compileDebugKotlin --offline` (`BUILD SUCCESSFUL`). Tras aumentar las barras de 6 a 9 dp, `git diff --check` volvió a pasar; el intento de recompilar el checkout real se detuvo antes de compilar por `AccessDeniedException` al archivo `.gradle/9.6.0/fileHashes.lock`. No es un error Kotlin. No se ejecutó la suite de tests ni una prueba con cuentas reales.
- Pendiente: revisar transacciones con tests automatizados y credenciales simuladas; desplegar Worker; probar victoria por juego, victoria por rendición, empate, actualización del saldo del perfil, y comprobar la fluidez en dos dispositivos. El APK instalado no recibe el render interpolado hasta compilar e instalar esta versión Android.

## 25/11/2026 — despliegue de tropas y margen de las barras

### Diagnóstico y cambios
- La prueba con bot no podía aceptar toques del camino porque `createDebugBotMap()` no rellenaba `pathCumulativeLengths` ni `pathTotalLength`, campos necesarios para convertir el toque en distancia sobre la ruta. El detector devolvía `null` antes de llamar al despliegue.
- El modo bot ahora coloca y dibuja localmente el grupo visual de la carta, comprueba su zona y monedas y muestra que es una vista de prueba sin combate. No envía acciones al Worker ni altera su simulación. La partida online conserva el envío autoritativo `deploy_troop`.
- Al tocar fuera del tramo verde con una tropa seleccionada, la arena explica dónde tocar. `ArenaLifeMeter` ahora aplica su `Modifier` recibido y deja 4 dp debajo del contenido.
- El nombre «Rival de prueba» aún estaba en `origin/main` al empezar esta tarea. El commit `524e613` ya está en `origin/main`; tras el push, una primera consulta aún mostró la versión anterior y, 30 segundos después, `/health` confirmó `matchmakingVersion: profile-rewards-2026-11-25.1`. Cloudflare sí desplegó el commit de `main`.

### Comprobaciones reales
- Worker: `npm test`, 58/58 pasaron. Las pruebas incluyen despliegue autenticado, grupo completo, validación de posiciones, monedas y sincronización; la corrección también hace que el test de `/health` compare la versión con la constante activa.
- Android: `:app:testDebugUnitTest` y `:app:assembleDebug` terminaron con `BUILD SUCCESSFUL`. La suite específica de destino de tropas tiene 5/5 pruebas, incluida la del mapa bot con longitud acumulada y toque válido.
- El endpoint público `/health` devolvió `status: ok`, `matchmakingVersion: profile-rewards-2026-11-25.1` y `matchBalanceVersion: fort-rush-2026-11-24.1` después de completarse el despliegue de GitHub a Cloudflare. Esto verifica la versión publicada, no que se haya jugado aún con dos perfiles reales.
- `git diff --check`: correcto. No se ha probado aún el gesto manual en un emulador/dispositivo ni una partida entre dos cuentas; la APK se compila, pero requiere instalarse para verificar visualmente el cambio.

## 25/11/2026 — tropas invisibles en partidas online

- Diagnóstico del flujo: el Worker genera posiciones normalizadas `x/y` para cada tropa y las incluye en `match.state`; Android las analiza y el Canvas las dibuja. Los PNG de espadachín y escudero existen, tienen transparencia y se cargan en el Canvas. No se modificó la simulación ni los valores de combate.
- Cambio local: el dibujo online ahora interpola las coordenadas `x/y` autoritativas que envía el servidor, en vez de volver a calcularlas en Android con `pathDistance`; el Canvas de tropas y proyectiles recibe prioridad de dibujo explícita (`zIndex`).
- Backup antes de editar: `staging/backups/fortrush-before-online-troop-render-2026-11-25.bundle`, verificado con `git bundle verify`.
- Comprobación: `:app:assembleDebug --offline` terminó con `BUILD SUCCESSFUL`; APK generada en `app/build/outputs/apk/debug/app-debug.apk`. No se ejecutaron tests automáticos. El cambio quedó en un commit descriptivo local en `main`; todavía no se ha empujado. Sigue pendiente instalar esta APK y confirmar visualmente las tropas en una partida online.

## 25/11/2026 — reintento de emparejamiento con conexión anterior

- La captura mostró `ALREADY_CONNECTED`. El Worker rechaza correctamente dos sockets abiertos con el mismo UID. Android, al pulsar «Volver a buscar», cerraba el socket anterior y abría otro sin esperar el cierre remoto, lo que podía provocar el rechazo.
- Cambio local: Android entrega la conexión al estado de la app al autenticarse; el reintento espera hasta 3 segundos a que el WebSocket cierre antes de abrir uno nuevo. Si no logra cerrarlo, lo explica en pantalla. El error `ALREADY_CONNECTED` ahora indica que hay que cerrar FortRush en el otro dispositivo y que cada jugador necesita su propia cuenta.
- Backup: `staging/backups/fortrush-before-socket-retry-fix-2026-11-25.bundle`, verificado con `git bundle verify`.
- Comprobación: `:app:assembleDebug --offline` terminó con `BUILD SUCCESSFUL`. No se ejecutaron tests automáticos, no se cambió el Worker ni se ha probado con dos cuentas/dispositivos. La APK nueva debe probarse para confirmar el reintento.

## 26/11/2026 — causa reproducida de las tropas invisibles

### Causa y corrección
- Se comparó la primera arena jugable (`63ebc9c`) con la interpolación añadida en `e8a970f`. El Worker incrementaba `nextSnapshotSequence` después de guardar la partida, sin persistir el nuevo contador. Al leer de nuevo el almacenamiento, volvía a enviar `sequence: 1` aunque hubiera cambiado la lista de tropas. Android actualizaba el Canvas solo cuando cambiaba ese número; las barras leían el estado recibido directamente. Esto explica que hubiera daño y cambios de vida sin tropas visibles.
- Reproducción anterior al arreglo: instantáneas con secuencias `[1, 1, 1]`, cantidades de tropas `[0, 3, 3]` y contador guardado `0`. El test nuevo falló con esos valores. La prueba del Canvas anterior también falló desde ambas perspectivas porque no aparecía el espadachín. La modificación anterior de coordenadas y prioridad de dibujo no corregía esta causa.
- `server/cloudflare-poc/src/index.mjs`: guardar el contador junto al estado antes de emitir `match.state`, esperando la escritura. La alarma conserva una sola escritura de partida por actualización; no aumenta su frecuencia. No se modificó `match-engine.mjs`, el balance, los mapas ni los recursos gráficos.
- `app/src/main/java/org/TheIza/fortrush/ui/Screen/BattleArenaScreen.kt`: refrescar la interpolación al cambiar el contenido recibido, incluso si un servidor anterior repite el número; mantener la interpolación y la autoridad del servidor. Etiqueta del Canvas para comprobar sus píxeles.
- `server/cloudflare-poc/gameplay.test.mjs`: el almacenamiento simulado ahora copia valores como el almacenamiento real, en lugar de conservar referencias que ocultaban el fallo. Añadida comprobación del contador después de leer almacenamiento y recrear el objeto.
- `app/src/androidTest/java/org/TheIza/fortrush/ui/BattleTroopVisibilityTest.kt`: comprobar aparición, movimiento y retirada de Espadachín y Escudero en el Canvas online, desde los dos jugadores, incluso con números de instantánea repetidos. Usa estados controlados y un mapa de prueba; no equivale a una partida real con Firebase.
- `docs/protocolo.md`: documentado el contador persistente y la compatibilidad del cliente.

### Comprobaciones reales
- Worker: `npm test`, **59/59**. La regresión ahora recibe `[1, 2, 3]` en ambos clientes, conserva las tres tropas y comprueba su avance y el contador persistido.
- Android: APK debug y APK de instrumentación generadas; **21 pruebas unitarias sin fallos**, comprobadas en los XML de `testDebugUnitTest`.
- Emulador `Medium_Phone_API_37.0`: ambas pruebas visuales pasaron, verificando píxeles al crear, mover y retirar tropas. La vista del segundo jugador pasó en la primera ejecución corregida; la del primero se completó después en una ejecución individual. Se produjeron un timeout de captura y un bloqueo al iniciar el proceso de instrumentación entre intentos; no se cuentan como ejecuciones exitosas.
- Capturas de aparición y movimiento inspeccionadas visualmente: sprites de ambas cartas visibles. Evidencia local (XML anterior y ocho PNG posteriores): `C:/Users/izarb/Documents/ChatGPT/FortRush/staging/troop-render-2026-11-26/`.
- `git diff --check`: correcto antes de publicar.

### Publicación, recuperación y siguiente prueba
- Publicado con Wrangler 4.164.0 en el Worker existente. Versión: `ca23226b-424c-485f-a340-6939ffddd087`. `/health` confirmó `status: ok`, `matchmakingVersion: snapshot-sequence-2026-11-26.1`, `profileApiConfigured: true` y el mismo balance `fort-rush-2026-11-24.1`.
- No se cambiaron planes, facturación, bindings ni migraciones. La corrección del servidor también beneficia a APK anteriores; la APK nueva incluye la protección adicional de Android.
- Backup previo verificado: `C:/Users/izarb/Documents/ChatGPT/FortRush/staging/backups/fortrush-before-snapshot-sequence-2026-11-26.bundle`, con el historial hasta `29e8881`. Versión pública anterior: `eea07df0-6c15-4106-9aa3-2ee37ac3c487` (`profile-rewards-2026-11-25.1`), disponible para revertir código con Wrangler. Revertir código no revierte datos de partidas o perfiles.
- Siguiente comprobación pendiente: iniciar una partida online nueva con dos cuentas reales y desplegar ambas cartas. Las comprobaciones realizadas cubren lógica del Worker, almacenamiento simulado, dibujo real en emulador y versión pública; no se ha jugado una partida autenticada completa en dos dispositivos durante esta tarea.

## 26/11/2026 — muro bloquea tropas y retoque visual de la arena

- La simulación dejaba avanzar a una tropa hasta el extremo del camino aunque el muro defensor siguiera con vida. Ahora el servidor fija su posición justo detrás del muro y la tropa continúa atacándolo desde allí. Cuando el muro llega a cero, la regla existente permite que avance hacia el castillo. No se cambiaron daño, vida, tiempos ni economía.
- La causa del halo gris era el `drawRect` de fondo de `drawContinuousWall`, no la puerta. Se eliminó ese rectángulo y el tramo PNG transparente de piedra pasó a dibujarse con su proporción real y mayor altura. La puerta mantiene su tamaño y sus dos estados.
- Para suavizar los tirones se añadió una extrapolación visual limitada al 25 % del último intervalo entre instantáneas. Solo afecta al Canvas Android; el servidor sigue siendo autoritativo y no recibe más mensajes.

### Comprobaciones reales
- Worker: `npm test`, **59/59** pasaron, incluida la prueba de que una tropa permanece detrás del muro entre golpes.
- Android: `:app:testDebugUnitTest` y `:app:assembleDebug --offline` terminaron con `BUILD SUCCESSFUL`.
- `git diff --check`: correcto. No se ha ejecutado todavía una partida autenticada real de dos cuentas con el nuevo APK.
- Pendiente después de desplegar: comprobar en una partida real que el muro se ve sin halo, que las tropas quedan detrás antes de romperlo y que el movimiento se percibe continuo.

## 26/11/2026 — limpieza del panel inferior y diagnóstico de conexión

- El panel inferior de la arena ya no muestra mensajes como «Torre de flechas seleccionada…». Conserva únicamente monedas, ingreso, las dos barras de vida y las cartas, como se pidió. La guía sigue disponible para accesibilidad y los controles no cambian.
- El error de emparejamiento mostrado como `IOException` se revisó junto con la URL efectiva de `local.properties`, que apunta al Worker Cloudflare. Una comprobación externa del WebSocket abrió `wss://round-king-86b7.izarbelanuza06.workers.dev/ws` y recibió la respuesta esperada del servidor ante un token de prueba inválido; esto confirma que el endpoint está activo, sin usar credenciales reales.
- Android ahora incluye el mensaje concreto de la excepción o de la respuesta HTTP en el reintento, para distinguir red local, cierre del socket y rechazo del servidor. No se incorporan credenciales ni se cambia la autoridad del servidor.

### Comprobaciones reales
- `:app:testDebugUnitTest` y `:app:assembleDebug --offline`: `BUILD SUCCESSFUL`.
- No se afirma todavía una partida real de dos cuentas con esta APK. Si el error reaparece, el nuevo texto permitirá identificar el motivo exacto en el siguiente intento.

## 26/11/2026 — renovación de sesión antes del WebSocket

- La usuaria recibió `EOFException` al abrir el emparejamiento. El endpoint público continúa aceptando el handshake desde fuera; el cierre ocurre durante el arranque del socket Android, antes de `auth.ok`.
- Android ahora solicita `getIdToken(true)` antes de abrir el WebSocket, evitando usar una credencial Firebase almacenada que haya caducado. Los cierres `closed`/`EOFException` se muestran como «El servidor cerró la conexión antes de autenticar la sesión».
- `:app:testDebugUnitTest` y `:app:assembleDebug --offline`: `BUILD SUCCESSFUL`. Falta comprobarlo con la APK instalada en el móvil real.

## 29/11/2026 — Diagnóstico de posiciones de cola al probar LAN

La APK 1.0 instalada en el emulador solo incluía el matchmaking online. Se conectó Jugar al repositorio LAN en una base tomada del proyecto Android Studio y se corrigió la resolución NSD previa a leer TXT. Nueva APK 1.0-lan-diagnostico-2, firma verificada. Suite JVM Android 27/27, permiso, escucha CIO y registro NSD vistos en emulador API 37. Un cliente de prueba por ADB completó el handshake hasta Prepared. Pendiente descubrimiento mutuo y conexión directa con el móvil. Véanse las trazas en DOCUMENTACION/MIGRACION_LAN/DIAGNOSTICO_COLA_2026-11-29.md. No se avanzó el combate.

## 29/11/2026 — Combate LAN con QuickJS

La usuaria confirmó el matchmaking de la APK anterior entre móvil y emulador por Wi-Fi de router. Se integró la batalla LAN v2 en el proyecto de Android Studio, rama codex/lan-combate, con respaldo verificado de la base y los cambios locales. Archivos principales: app/build.gradle.kts, assets/lan/lan-engine.mjs, LanBattleHost.kt, LanBattleGuest.kt, LanResultStore.kt, LanMatchmakingRepository.kt, FortRushApp.kt y BattleArenaScreen.kt. La APK firmada se genera desde esa misma copia. Pruebas reales: 28/28 en Android JVM, 3/3 en el adaptador y 59/59 de regresión Node. En emulador, el host terminó una batalla vía ADB y guardó y devolvió el resultado. El fallo inicial de Gradle se corrigió usando el directorio generado concreto para los assets, y se resolvió QuickJS con la misma versión del prototipo. El saldo visual se congeló al finalizar y se comprobó en la compilación final. Pendiente validar dos APK en red física, hotspot, modo sin Internet y rendimiento real. Detalles en DOCUMENTACION/MIGRACION_LAN/COMBATE_LAN.md.

## Estabilidad LAN · muros, sincronización y desconexiones

Registro de la usuaria: 27 pruebas manuales, 18 superadas y 9 fallidas. En codex/lan-estabilidad se corrigió la parada frente a la puerta real, se acotó la interpolación y se separó la simulación del envío. Se aplicó el nuevo comportamiento de desconexión: el anfitrión continúa y el invitado se resincroniza con el estado actual dentro de su plazo. Pruebas 28/28 Android, 4/4 LAN y 59/59 motor/Worker. En instrumentación Android con 40 tropas y 14 torres, el tick medio bajó de 16,64 a 7,01 ms; los deltas medios de 7297 a 4561 bytes. Se generó la APK 1.0-lan-estabilidad-1. Archivos, alcance, metodología, análisis de defensa y pendientes en DOCUMENTACION/MIGRACION_LAN/ESTABILIDAD_LAN.md.

## 30/11/2026 — Campo de entrenamiento

La prueba visual del menú se sustituyó por una batalla local contra un bot. HomeScreen.kt y MatchmakingScreen.kt muestran el nuevo acceso y preparación; FortRushApp.kt dirige las acciones y los resultados a la arena habitual; LanTrainingSession.kt escoge acciones para el rival y LanBattleHost.kt reutiliza el mismo bucle QuickJS sin socket. La prueba Android LanTrainingSessionTest ejecutó despliegue y construcción en ambos lados, venta y rendición (1/1). Se compiló la app principal y pasaron las 28 pruebas JVM. En el emulador, al entrar por Inicio se vio el reloj, el bot derribó el muro y dañó el castillo. Lista separada de comprobaciones de red y del segundo dispositivo en DOCUMENTACION/MIGRACION_LAN/CAMPO_ENTRENAMIENTO.md.

## 30/11/2026 — Ajustes de arena y menús

`BattleArenaScreen.kt`, `LanBattleHost.kt` y `LanTrainingSession.kt` corrigen el dibujo repetido y la presentación de los estados; se ajustó el dibujo de murallas y la acción directa de destruir torres. `CardCatalog.kt` y `ProfileScreen.kt` corrigen los costes y el recorte del retrato. Compilación debug, 28 pruebas JVM y 4 pruebas instrumentadas superadas. En entrenamiento el p50 de fotograma bajó de 300 a 32 ms. 1.000 mapas distintos sobre 1.000, cinco formas y cero respaldos. Partida LAN completa con anfitrión Android emulado y cliente WebSocket de pruebas. Queda comprobar la fluidez del invitado Android y rendimiento visual a carga máxima. Detalles en DOCUMENTACION/MIGRACION_LAN/AJUSTES_ARENA.md.

## 30/11/2026 — Vida de estructuras y margen del panel rival

`BattleArenaScreen.kt` respeta el margen de la barra de estado de Android y muestra los máximos de vida que proporciona `MatchBalanceConfig` en ambos paneles. `match-balance.mjs` fija 250 de muro y 200 de castillo para nuevas partidas con la versión `fort-rush-2026-11-30.1`, compartida por el anfitrión LAN y el entrenamiento. Daño e intervalos de las tropas conservados. Se actualizaron la especificación, el ejemplo de protocolo y las pruebas del motor y de entrenamiento. Pasaron 59 pruebas Node, 4 del adaptador LAN y 28 pruebas unitarias Android. Compilación debug completada. Despliegue de Cloudflare fuera del alcance.
En el emulador se verificó el panel separado de la barra de estado y ambos bandos con 250/250 de muro y 200/200 de castillo al empezar. Pasaron 4 pruebas instrumentadas.

## 30/11/2026 — Paneles con escudo y capa del castillo

`FortRushDialogPanel.kt` conserva la proporción del escudo y los remates, enmascara el brillo del PNG y centra el contenido en el área interior. `MatchmakingScreen.kt` y los tres diálogos de `NicknameDialog.kt` usan el mismo marco. `BattleArenaScreen.kt` dibuja el castillo propio por delante de las puertas con las coordenadas y tamaño existentes, en ambas orientaciones. Compilación debug y 28 pruebas unitarias Android superadas. Se verificaron visualmente la cuenta atrás de entrenamiento y el solapamiento del castillo propio en el emulador.

## 30/11/2026 — Rediseño del botón Jugar

`FortRushVisuals.kt` dibuja el botón principal en Compose con esquinas recortadas, relieve dorado y desplazamiento al pulsar. `HomeScreen.kt` lo centra y limita a 284 dp de ancho. Compilación debug y 28 pruebas unitarias superadas. Se revisó el botón en Inicio en el emulador y se verificó que al pulsarlo abre la búsqueda LAN.

## 01/12/2026 — Franja de despliegue y bitácora

`BattleArenaScreen.kt` resalta en rojo la franja central y todo el camino del rival al seleccionar una tropa. El tramo propio permanece en verde. Compilación debug y 28 pruebas unitarias superadas. Se verificó la franja en el emulador desde Campo de entrenamiento. Se añadió `bitacora.md` en la raíz con los prompts, sus fechas de referencia y los resultados documentados.

## 01/12/2026 — Mantenimiento de la bitácora

La usuaria pidió actualizar la bitácora con cada mejora. Se incorporó el requisito a AGENTS.md y se registró la decisión en bitacora.md.

## 01/12/2026 — Caminos distintos y cuatro o cinco huecos

`map-v2.mjs` genera casi recto, recto con curva central, zeta diagonal, doble S y horquilla, con geometría propia y variación por semilla. Cada partida asigna 4 o 5 huecos por jugador, elegidos junto al recorrido y rotados 180° para el rival. Las familias estrechas tienen mínimos de ancho y longitud propios. Las validaciones de curva, separación, puerta, límites y simetría siguen aplicándose. Se actualizó el visor `debug-map.html`, la estadística y las pruebas de mapa, LAN y carga. `npm run map:stats` midió 1.000 caminos distintos, 0 respaldos y 0 fallos. Las cinco formas representaron entre el 18 % y el 22,8 %. Hubo 527 partidas de cuatro huecos por lado y 473 de cinco. Al agrupar coordenadas en celdas de 30 unidades hubo de 106 a 174 disposiciones por familia. Margen mínimo 35,27 dp para un tablero de 320 dp. Compilación debug y 4 pruebas del adaptador LAN superadas. Pendiente de beta de estrategia y dificultad con un segundo jugador.
Validación final: 59 pruebas Node y dos de instrumentación Android superadas. En el emulador se comprobó combate de entrenamiento y carga con 40 tropas y 10 torres. El visor generó 12 ejemplos válidos con al menos dos por familia. El paquete debug se instaló en el emulador. La copia de recuperación incluye la APK anterior y los archivos previos a esta fase.

## 01/12/2026 — Cierre de Destruir al tocar fuera y revisión de jugabilidad

`BattleArenaScreen.kt` limpia la selección de una torre al tocar el camino o una zona libre. `ArenaDestroyTowerTest.kt` comprueba ambos toques, que no se vende al cerrar y que al reabrir basta una pulsación de Destruir. Compilación debug y prueba de instrumentación superadas en el emulador.

En el motor de Node se probó una semilla por cada una de las cinco familias nuevas, con la defensa ya equipada con sus 4 o 5 torres de flechas y sin tropas defensoras. En 120 s, a intervalos alternos de 9 s, ningún muro recibió daño. En las mismas condiciones, enviando el espadachín tres segundos después del escudero en cada pareja de oleadas, cuatro muros conservaron 250 puntos y el del mapa casi recto quedó en 240. El ensayo mide una defensa ya montada. Falta comparar la estrategia en partidas reales, con las torres construidas con monedas durante la partida. Se sugirió reforzar el papel de escolta del escudero para probar un contraataque coordinado. El balance no se modificó.

## 01/12/2026 — Escudo contra flechas y fichas de cartas

`match-balance.mjs` fija un 30 % de reducción para cada flecha recibida por un escudero. El cañón sigue aplicando daño completo y se conserva la defensa probabilística contra la espada. El balance compartido pasa a `fort-rush-2026-12-01.1`. `CardsScreen.kt` abre una ficha al tocar una carta y `CardCatalog.kt` toma los valores del mismo balance JavaScript empaquetado con el combate. Los detalles muestran coste, ataque, vida, poder, alcance para torres y contra qué es fuerte la carta. Las torres no tienen puntos de vida en el motor actual.

Pasaron 13 pruebas de motor y balance, 4 del adaptador LAN, 28 unitarias de Android y 2 instrumentadas en el emulador. La instrumentación abre y cierra las cuatro fichas, comprueba los datos mostrados y juega una sesión de entrenamiento. En el ensayo de cinco mapas y 120 s con la defensa ya construida, los ataques coordinados pasaron de derribar 0 muros a derribar 2, en casi recto y zeta diagonal. Los tres mapas con cinco torres de flechas mantuvieron el muro intacto. Queda la beta con ambos jugadores construyendo durante la partida.

## 01/12/2026 — Escudo de FortRush, fondo azul y navegación inferior

Se adaptó el escudo aportado por la usuaria al PNG transparente `app/src/main/res/drawable-nodpi/fort_rush_crest.png`. En el editor de imágenes integrado se pidió conservar la torre, el escudo azul, el borde dorado, las banderas y la flecha con sus destellos, retirando el fondo blanco exterior. Los recursos de Android incorporan el icono adaptativo y una variante compatible con Android anterior a API 26. `WelcomeScreen.kt` presenta el escudo y el botón de acceso con Google conserva su acción. `HomeScreen.kt` integra el escudo en la cabecera. `FortRushVisuals.kt` dibuja el fondo azul de los menús y `FortRushBottomBar.kt` presenta tres pestañas etiquetadas con realce dorado para la activa. Inicio, Cartas y Perfil reservan el espacio de la barra y el margen de navegación del sistema.

APK debug instalada. Pasaron 28 pruebas unitarias y tres instrumentadas, incluidas la acción de la bienvenida, la selección de pestañas y las fichas. Se abrieron las tres pantallas principales desde la barra real del emulador y se revisaron las capturas. No se inició otra sesión de Google ni se desplegó el código.

## 01/12/2026 — Restauración del fondo verde y retirada del logo de Inicio

Se restauraron los PNG originales de Inicio, Cartas, Perfil y emparejamiento con el mismo escalado. Los tres archivos de fondo coinciden byte a byte con los del historial. La bienvenida usa el mismo fondo verde de Inicio y mantiene el escudo nuevo. Se retiró el escudo de la cabecera de Inicio. El icono de Android y la barra inferior de pestañas se conservan.

Compilación debug instalada en el emulador. Se revisó visualmente Inicio con su fondo verde y sin escudo en la cabecera. Pasaron 28 pruebas unitarias y tres instrumentadas de bienvenida, navegación y fichas de cartas.

## 01/12/2026 — Ocho cartas y mazo de cuatro

Se añadieron Ariete, Exploradores, Torre de escarcha y Balista al catálogo y a la arena, con PNG transparentes inspirados en las tropas y torres existentes. El editor integrado recibió el encargo de producir una hoja de cuatro sprites aislados, con los contornos, proporciones y sombreado de las referencias de FortRush. Los recursos finales están en `drawable-nodpi` y la mano reutiliza su marco habitual.

`CardsScreen.kt`, `CardCatalog.kt` y `FortRushApp.kt` permiten sustituir cartas y guardar por cuenta un mazo local de cuatro, con una tropa y una torre como mínimo. Se añade el mazo al protocolo 4. `LanBattleHost.kt` y `lan-engine.mjs` validan ambos mazos y rechazan acciones que usen cartas fuera del mazo del participante. El bot usa las cuatro cartas nuevas. `match-engine.mjs` aplica el daño de asedio, la velocidad de Exploradores, la ralentización no acumulable y el daño adicional de Balista contra Ariete. Balance inicial `fort-rush-2026-12-01.2`, documentado en la especificación.

Compilación debug y 28 pruebas unitarias Android. Cuatro pruebas instrumentadas comprobaron editar, impedir guardar un mazo incompleto, mostrar solo las cuatro cartas elegidas, abrir fichas y jugar contra el bot. Cinco tests del adaptador LAN y los casos de combate de las nuevas cartas pasaron en Node. Una partida con anfitrión Android emulado y cliente WebSocket aceptó su mazo propio, construyó la Torre de escarcha, desplegó Exploradores, se resincronizó y recuperó el resultado. Se guardó la APK previa y una copia verificada de los archivos afectados. Queda ajustar el balance en beta y probar la misma compilación entre dos móviles.
La suite completa Node terminó con 61 pruebas superadas y se revisó el catálogo visualmente en el emulador.

## 01/12/2026 — Guardado automático del mazo válido

La usuaria informó que al entrar en Campo de entrenamiento aparecía el mazo anterior y que los cambios desaparecían al volver al menú. El editor solo guardaba al pulsar un botón separado y el emulador todavía carecía del archivo de mazos guardados. `CardsScreen.kt` confirma cada edición válida de cuatro cartas sin pulsación adicional e indica «Guardado». Si la edición queda incompleta, conserva el último mazo válido para jugar. `MatchDeck.kt` conserva la persistencia local por cuenta y `FortRushApp.kt` sigue fijando ese mazo al arrancar una partida.

Compilación debug y 28 pruebas unitarias. Cuatro pruebas instrumentadas superadas en el emulador. Se sustituyó Espadachín por Ariete en una cuenta de prueba, se volvió a leer su mazo guardado, se comprobó la mano y se regresó al editor. Una sesión real contra el bot desplegó Exploradores desde un mazo personalizado.

## 01/12/2026 — Auditoría de estabilidad y preparación online

112 casos ejecutados. 112 superados, 0 fallidos y 0 omitidos. Se verificaron los resultados de Node, Android unitario, Android instrumentado y recorridos en la APK debug. La muestra de mapas produjo 1.000 geometrías distintas, cinco familias y cero respaldos. El informe conserva el resultado individual, las mediciones de QuickJS y las comprobaciones físicas pendientes.

El Worker respondió HTTP 200 con un balance anterior al de Android. Antes de una beta online, hay que desplegar versiones compatibles, separar emparejamiento y partidas simultáneas, validar ambos mazos y comprobar reconexiones y recompensas. Se conservan LAN y Campo de entrenamiento. Esta fase modificó solo la documentación y no desplegó infraestructura.

[Informe y matriz de pruebas](../DOCUMENTACION/QA_2026-12-01.md)

## 01/12/2026 — Selector Online y paridad con LAN

Inicio muestra un interruptor «Online» y la modalidad que abrirá «Jugar». La búsqueda distingue red local y cola de Cloudflare. La arena indica Local, Online o Entrenamiento. El campo de entrenamiento sigue disponible en ambos estados del interruptor.

Android envía al Worker el mazo guardado y espera confirmación en `game_start`. En el servidor, ambos modos comparten validación del mazo, mapa, balance, simulación y cálculo de la posición de las puertas. Se corrigió el uso del mazo inicial y la confirmación visual de Escarcha y Balista en online. La cola, el límite de una partida y la infraestructura de cuentas se conservan.

Despliegue directo de `round-king-86b7` con Wrangler, versión `8cf67ecc-ad54-490f-94b9-7dcb37003467`. La ruta de salud devolvió el protocolo publicado `online-decks-2026-12-01.1`, el mapa `v2` y el balance `fort-rush-2026-12-01.2`. Se guardó la versión anterior como punto de restauración.

Pasaron 62 casos de Node del servidor, 5 del adaptador LAN, 28 unitarios de Android y 14 instrumentados. La APK entró en la cola autenticada del Worker y pudo cancelarla, abrió el bot con Online activado y buscó en LAN al apagarlo. Pendientes el duelo completo online con dos cuentas y la comprobación acordada de reconexión, resultado y recompensas.

## 11/12/2026 — Reconexión online

Se adaptaron `index.mjs`, `match-engine.mjs`, `MatchmakingRepository.kt`, `FortRushApp.kt` y `BattleArenaScreen.kt`. El Worker comprueba la pertenencia a la partida con la identidad de Firebase, aplica los plazos individuales de 30 segundos y mantiene la simulación. Android bloquea los controles mientras recupera el estado. Si ninguno vuelve a tiempo se cancela sin recompensa. Se conserva el resultado normal si el combate termina primero.

Pasaron 70 pruebas del Worker, incluidas 8 de reconexión, y 5 del motor LAN. Una prueba con dos conexiones WebSocket reales contra el código del Worker en local comprobó el corte abrupto, la continuidad del rival, la recuperación de tropas y economía, una construcción posterior, la rendición y la consulta del resultado. Esa prueba usa identidades simuladas. El duelo entre dos cuentas reales desde redes diferentes queda pendiente, incluido el abono en Firebase.

La APK debug compiló. Pasaron 28 pruebas JVM y 16 en Android Emulator, incluidas las dos nuevas de recuperación y cancelación. Cloudflare sirve `online-resume-2026-12-11.1` en la versión `3bc71857-9619-4317-86dc-c681207049da`, con el balance vigente. La APK entró en la cola autenticada del Worker publicado y pudo cancelarla. El entrenamiento abrió con Online activado y la búsqueda LAN volvió a Inicio al cancelar. Quedó guardado el despliegue anterior como punto de restauración.

## 11/12/2026 — Regalos, cofres y mejoras

Se añadió la progresión en `progression.mjs`, `profile-api.mjs` y la pestaña Android `ProgressionScreen.kt`. `FortRushApp.kt` presenta el regalo en la primera apertura de Inicio. `CardsScreen.kt` muestra copias, niveles y bonificaciones junto a las estadísticas base. El motor compartido aplica los niveles de cada jugador. LAN usa el protocolo 5 y ambas instalaciones deben actualizarse para jugar entre sí.

Pasaron 75 pruebas del Worker y seis del motor LAN. Entre ellas se verificaron el ciclo de siete regalos, la acumulación de copias, una mejora, el rechazo de niveles inválidos y una apertura simultánea con el mismo identificador que solo descontó 150 monedas. El emparejamiento probado cargó los niveles del perfil y descartó los que declaraba el cliente. Firestore se simuló en las pruebas que modifican el saldo.

Cloudflare sirve `online-card-levels-2026-12-11.1` en la versión `9fc4c52a-cb28-4460-8928-1d1f37e7936c`. Se conservó la versión anterior como punto de restauración y no se cambiaron las reglas de Firestore.

La APK debug compiló y se instaló. Pasaron 28 pruebas JVM y 19 en el emulador, incluidas las de calendario, animación y entrega visual de cinco copias, barra de copia y bonificación. En entrenamiento, los Exploradores del jugador a nivel 2 aparecieron con 41 de vida máxima.

Con el Worker publicado, el emulador mostró el regalo automáticamente, la pestaña Cofre a 150 monedas y el progreso de Cartas. La APK entró en la cola online. En una partida LAN con el emulador como anfitrión, los Exploradores del invitado a nivel 2 conservaron 41 de vida máxima. Se comprobaron también reconexión y recuperación del resultado. Quedan por probar una compra y una mejora con una cuenta real y un duelo online de dos cuentas con niveles distintos.

## 11/12/2026 — Ficha de carta y vista del cofre

`CardsScreen.kt` presenta la ilustración y el nombre arriba, las bonificaciones al lado de cada estadística y el progreso de copias en una barra continua. `ProgressionScreen.kt` dibuja el cofre con madera, metal y una cerradura trabajada, conserva la apertura animada y acerca los premios al cofre. Se retiró el mensaje de acumulación y se conservaron los avisos de error o saldo insuficiente. `FortRushBottomBar.kt` pone Cofre al principio.

La APK debug compiló y pasó 11 pruebas instrumentadas de progresión, cartas y navegación. En el emulador se revisaron las capturas del cofre y de la ficha real de Balista de nivel 2. La apertura se probó con cinco copias simuladas.

## 11/12/2026 — Costes por nivel y despliegue de tropas

`progression.mjs` fija 5, 10, 15 y 20 copias. `ProfileProgression.kt` y `CardsScreen.kt` muestran el coste de la próxima mejora. `profile-api.mjs` valida el coste confirmado contra el nivel guardado antes de debitar las copias, incluso si la carta cambió desde otro dispositivo.

`BattleArenaScreen.kt` da prioridad a un toque válido del camino al seleccionar tropa y muestra avisos breves dentro de la arena cuando una acción falla. El arrastre de torres usa las comprobaciones vigentes al soltar. En la APK anterior se reprodujo el fallo con Exploradores en la cuarta posición y un toque dentro del área de un hueco.

La misma prueba pasó con la APK corregida en ambas orientaciones del tablero. Pasaron 75 casos del Worker, 28 de Android JVM y 10 instrumentados. Se publicó `online-card-levels-2026-12-11.2` y la Balista del perfil real mostró `Nivel 2 · 11/10` sin aplicar la mejora.


## 11/12/2026 — Amigos y auditoría del Campo de entrenamiento

- Inicio sustituye el engranaje por el icono de una persona. `HomeScreen.kt`, `FortRushApp.kt` y `FriendsScreen.kt` enlazan el directorio, el botón **Añadir amigo** y los duelos **Online** o **Local**. Ambos jugadores eligen al otro y el mismo modo.
- `NicknameRepository.kt` y `FriendDirectory.kt` cargan el código y guardan una copia de la lista por cuenta para duelos LAN sin Internet. `MatchmakingRepository.kt` y `MatchmakingScreen.kt` envían y muestran el objetivo online. `LanMatchmakingRepository.kt` y `LanMatchProtocol.kt` comprueban la pareja en descubrimiento y reserva. `nav_amigos.xml` contiene el nuevo icono.
- En el Worker, `src/profile-api.mjs` registra el código y la amistad recíproca en Firestore. `src/index.mjs` valida la amistad y exige búsqueda recíproca con una única partida online simultánea. `profile-api.test.mjs` verifica el alta idempotente, los códigos inválidos y la separación de la cola general.
- Verificación de Amigos: 75 pruebas del Worker y 28 pruebas JVM de Android superadas. Se compiló e instaló la APK debug en el emulador. Desde Inicio se abrió Amigos, Cloudflare devolvió el código y el formulario recibió el rechazo del código propio. La versión publicada del Worker es `online-friends-2026-12-11.1`, comprobada en `/health`. Pendiente: añadir un amigo real y completar un duelo dirigido Online y otro Local con dos cuentas y dispositivos.
- Auditoría del entrenamiento: una partida pasiva completa en el emulador confirmó que el bot avanza, ataca el muro y puede destruir el castillo. Se verificaron 6 pruebas instrumentadas y 6 pruebas del motor LAN. Una prueba de recreación quedó inconclusa por espera de Compose. La vista del ataque mantiene un fotograma fijo y el bot puede dejar de enviar tropas al reservar monedas para una torre. Queda pendiente reproducir la inmovilidad concreta comunicada por el usuario y acordar las correcciones. El código del bot quedó intacto.


## 11/12/2026 — Golpes visibles y despliegues del bot

- `LanTrainingSession.kt` conserva la cadencia y alternancia de decisiones. Si la torre prevista cuesta más que el saldo, prueba la tropa preferida y luego otra tropa asequible. Si no alcanza para ninguna, espera hasta la siguiente decisión.
- `match-engine.mjs` incluye en cada tropa la marca del último ataque real. `MatchmakingRepository.kt` la lee de forma opcional y `BattleArenaScreen.kt` dibuja una embestida y un destello breves en la dirección del ataque. El marcador, la barra de vida y la posición autoritativa se mantienen en el punto de contacto. Costes, daño y frecuencia de ataque se conservan.
- `match-engine.test.mjs` comprueba la ausencia de marca durante la marcha y su aparición en el asedio. `LanTrainingSessionTest.kt` verifica la alternativa con 50 monedas, la espera sin fondos, la construcción con 110 y la recepción de un golpe real de QuickJS durante una partida.
- 18 pruebas del motor Node, 28 de Android JVM y 1 instrumentada superadas. Se compiló la APK debug y se observó en el emulador la animación frente a la puerta. La partida pasiva terminó en derrota tras 110,1 s de observación y volvió a Inicio en el mismo proceso, con el saldo del perfil igual y sin nuevos cierres fatales registrados. Esta fase se comprobó en Campo de entrenamiento.


## 11/12/2026 — Verificación de Amigos

- Alta por código: dos perfiles de prueba en Firestore simulado aparecen en ambas listas tras una sola alta. Se verificaron repetición idempotente, rechazo de código propio y separación de la búsqueda general.
- Local: dos Android emulados con identidades de prueba se descubrieron por NSD, confirmaron la reserva y recibieron el mismo identificador de partida, la cuenta atrás completa, tropas de ambos lados y la victoria/derrota correspondientes al rendirse uno. 2/2 ejecuciones instrumentadas en la prueba final. Con un invitado por WebSocket de diagnóstico se confirmó además el rechazo de una pareja incorrecta.
- Online: dos perfiles de prueba completaron el flujo del código del Worker en Node con Firestore simulado. Vieron el mismo mapa, desplegaron por ambos lados y recibieron el resultado tras rendición. Pasaron 18 pruebas de regresión de perfiles y partidas. El endpoint público de salud confirmó `online-friends-2026-12-11.1`.
- Incidencia de pruebas: dos instancias del mismo AVD tenían la misma dirección Wi-Fi (`10.0.2.16`). En un intento inicial entre dos AVD con IP diferentes se detectó por NSD al anfitrión, pero su WebSocket devolvía `Connection refused` mientras el tercer emulador duplicado seguía activo. Con la Wi-Fi del duplicado aislada temporalmente se completó el duelo. Restauré esa Wi-Fi al terminar.
- Pendiente: alta y partidas a través de la pantalla Amigos con dos sesiones de Google reales. La segunda sesión requiere inicio de sesión y Firebase rechazó la creación de una cuenta temporal (`ADMIN_ONLY_OPERATION`). Queda también la prueba Local entre dispositivos físicos.

Se actualizaron la bitácora, el progreso y el diario. La prueba Android temporal se retiró del árbol tras compilarla y se conservaron el código de diagnóstico y los registros en la carpeta de pruebas local.


## 11/12/2026 — Rediseño del cofre de madera

`ProgressionScreen.kt` dibuja el marco ornamentado, la cinta, el foco, el pedestal y los nuevos detalles de madera y latón. El indicador de cinco cartas ocupa el mismo espacio que los premios al abrir. El botón conserva el precio del servidor y los estados de carga y error.

APK debug compilada e instalada en el emulador habitual. El cofre cerrado y el precio de 150 monedas se revisaron en la app. Pasaron 4 pruebas instrumentadas de progresión en el emulador de diagnóstico, entre ellas la apertura que revela cinco copias simuladas.


## 11/12/2026 — Cofre sin cinta

Se retiró la cinta «Cofre de madera · Nivel 1» de ProgressionScreen.kt por indicación de la usuaria. La APK debug compiló y se instaló en el emulador.


## 11/12/2026 — Apertura del cofre y cantidad de cartas

`ProgressionScreen.kt` sincroniza el movimiento de la tapa con la entrada escalonada de los premios y actualiza la animación desde el dibujo del cofre y las capas de las cartas. El indicador «×5 cartas» se desplazó debajo de Abrir. `ProgressionUiTest.kt` verifica esa posición y la aparición de cinco recompensas simuladas. APK debug compilada e instalada en el emulador habitual, donde se revisó el contador. Pasaron 4 pruebas instrumentadas.


## 11/12/2026 — Modo 1 jugador, resultado y dibujo de torres

`HomeScreen.kt`, `MatchmakingScreen.kt` y `FortRushApp.kt` muestran «Modo 1 jugador» y «Enemigo bot». `BattleArenaScreen.kt` separa la vida de cada castillo en el resultado. También dibuja las torres fuera de la capa estática limitada a 720 px, recorta los márgenes transparentes de los sprites de equipo, conserva su proporción con una altura común y centra cada imagen visible sobre su hueco. El orden de abajo a arriba en profundidad se calcula tras orientar el mapa, para que las torres de la parte inferior se pinten delante.

APK debug compilada e instalada en el emulador. Pasaron 9 pruebas instrumentadas, incluidas las dos orientaciones, los tres resultados y la regresión del aviso de reconexión. En una partida contra el bot se confirmó el HUD y el resultado por rendición: «Derrota», «Tu castillo: 144» y «Castillo enemigo: 200».


## 11/12/2026 — Modo solitario

La usuaria pidió renombrar «Modo 1 jugador» a «Modo solitario». Se actualizaron el botón de Inicio, la preparación de partida, la etiqueta del HUD y las referencias de las pruebas de interfaz.


## 11/12/2026 — Bases de torres y cofres offline

- `BattleArenaScreen.kt` ancla las imágenes por la base al centro del hueco y sube 8 dp las ilustraciones de las cartas de torre. Se revisaron las cuatro clases en las dos orientaciones del mapa.
- `OfflineChestStore.kt` conserva atómicamente por cuenta el perfil confirmado, las aperturas preparadas y la cola de compras pendientes. `FortRushApp.kt` permite abrir sin esperar la red, descuenta el coste local y reenvía las compras con su identificador original al recuperar Internet. `NicknameRepository.kt` obtiene las aperturas preparadas y transforma el error de Firebase al obtener el token en un aviso legible. `ProgressionScreen.kt` indica la preparación inicial cuando aún no hay datos guardados.
- `profile-api.mjs` emite las aperturas mediante una transacción de Firestore y confirma sus cartas y coste en la operación idempotente existente. La API valida el saldo confirmado. Una compra rechazada por saldo cambiado desde otro equipo revierte las copias provisionales.
- Pruebas superadas: 6 del servidor, 9 instrumentadas de regresión, 1 vista de torres desde ambos jugadores y 1 prueba de interfaz con Wi-Fi y datos apagados. Las pruebas verifican persistencia tras recrear el almacén, cinco cartas, descuento de 150 y reintentos sin duplicados. Se conservaron `OfflineChestTest.kt` y `OfflineChestUiTest.kt`. La vista temporal de torres se retiró tras compilarla.
- La APK debug compiló y se instaló. Worker publicado en la versión `01ecac37-1613-42e6-ac34-eecc962a7aeb`, con restauración previa guardada.
- Pendiente: sincronización real desde el emulador habitual, donde falló la resolución DNS. Las pruebas del servidor emplearon Firestore simulado y la apertura de interfaz sin red empleó datos preparados de prueba. La cuenta real no llegó a gastar monedas en esta comprobación.


## 11/12/2026 — Verificación real de cofres y animación repetida

- Se resolvió el fallo de la Wi-Fi virtual reiniciando la red compartida de los emuladores y usando el DNS del router en el arranque. Se verificaron resolución y alcance de Google y del Worker. Se conservaron los datos de la cuenta.
- `FortRushApp.kt` incrementa `chestOpeningId` en cada compra y observa los cambios de conectividad para sincronizar al recuperar Internet. `ProgressionScreen.kt` utiliza `Animatable` y reinicia la transición con el identificador de apertura. `ProgressionUiTest.kt` comprueba dos aperturas seguidas con cinco cartas idénticas.
- Compilación debug superada. Siete pruebas instrumentadas superadas en la revisión de la animación y del almacén offline.
- Prueba real 1: cuenta del emulador, 150 monedas, Wi-Fi y datos apagados, cinco cartas visibles y compra persistida. Se reinició la app y se restauró la conexión. El servidor confirmó el mismo inventario y saldo de 2.000, desde 2.150 iniciales.
- Prueba real 2: otra apertura offline de 150 monedas con la app abierta. Al recuperar Internet se sincronizó automáticamente, con cinco copias adicionales, saldo final de 1.850 y cero compras pendientes. Se comparó cada carta recibida contra el perfil confirmado. No hubo cobros ni copias duplicadas.
- Queda resuelta la comprobación de cuenta real pendiente de la tarea de cofres offline. Evidencias locales guardadas en `cofres-dns-y-reapertura-2026-12-11`, con registros de las dos pruebas y perfiles antes, pendientes y sincronizados. Esos datos de cuenta se conservan fuera del repositorio.


## 12/12/2026 — Preparación de la entrega en main

La usuaria solicitó guardar y subir a main todos los cambios actuales del juego para comenzar la comprobación de funcionamiento. Se prepararon el código Android y del Worker, los recursos, las pruebas y la documentación acumulados. Se conservó un punto de restauración con el historial Git, un parche y una copia de los archivos preparados. Las copias de trabajo, los datos de las cuentas, los APK y la selección local del emulador se mantienen fuera del commit. Se añadieron exclusiones para staging y el estado del gestor de dispositivos.

Comprobaciones previas superadas: compilación debug, 28 pruebas JVM de Android, 75 pruebas del Worker y 6 del motor LAN. Las aperturas offline con la cuenta real y su sincronización ya estaban verificadas en la entrada del 11/12.

La validación de entrega sigue incluyendo partidas completas en dos móviles físicos, pruebas de Amigos desde dos cuentas reales, cancelación y reconexión en Local y Online. Estos casos permanecen identificados en el progreso y en los registros de pruebas.


## 12/12/2026 — Correcciones tras la beta en dos dispositivos

La usuaria confirmó combate Local, muros, torres, finales y modo solitario, y comunicó bloqueo del cliente al desplegar, exceso de texto, peticiones de interfaz y cola online detenida. El registro real mostró una partida SUDDEN_DEATH que bloqueaba las dos entradas de cola. Se corrigieron el cruce no alineado del final de partida y la recuperación del lobby. Tras publicarlo, la usuaria confirmó que Online vuelve a emparejar. También pidió retirar la vista previa previa a la cuenta atrás y mejorar la fluidez.

El cliente LAN reintenta acciones pendientes con su mismo ID, y el host usa un timeout de selección que no cancela recepciones de acciones. Hay recarga radial gris basada en el estado del motor, interpolación adaptable al intervalo online, aviso de desconexión del rival al anfitrión sin congelarlo, muros en resultados y presentación de muerte súbita más lenta. Se restauró la bienvenida antigua, se mantiene la pantalla encendida en primer plano y se simplificaron búsqueda y etiquetas. Amigos incorpora solicitudes con aceptación/denegación y Jugar juntos con opciones explicadas de misma Wi-Fi o Internet; se conservan las amistades existentes.

Comprobaciones: compilación debug, 80 pruebas del servidor, 32 JVM, 6 del puente Node LAN y 11 casos instrumentados distintos en ejecuciones dirigidas. La prueba Android real por WebSocket verifica despliegues del jugador 2, confirmaciones, doble envío sin doble cobro y rendición. La mejora de interpolación está probada con estados separados un segundo, pero falta medir y comparar su fluidez en ambos teléfonos. Las nuevas solicitudes de amistad todavía requieren repetir aceptación/denegación con dos cuentas reales desde la APK nueva.

Worker final publicado: a8c7c9bc-288e-4187-bdce-bf2283e16a48. La salud pública anuncia online-recovery-2026-12-12.1. Copia de restauración previa y evidencias privadas fuera de Git. Se conserva la modificación local de selección del emulador. Lista completa, archivos y pruebas pendientes en DOCUMENTACION/REVISION_BETA_2026-12-12.md.


## 12/12/2026 — Segunda beta y cierre para la entrega del 13/12

La usuaria confirmó el funcionamiento online, amigos, finales, muros, torres, filtros de cartas, acceso y pantalla despierta. Solicitó corregir lentitud entre pestañas, bloqueo breve de tropas cerca del muro y detección de desconexión en ambos dispositivos; pidió Online como modo inicial y monedas en solitario. Después indicó que entrega mañana y pidió revisar toda la app sin añadir funciones grandes.

Se comparten imágenes originales desde una caché y se decodifican fuera de la interfaz; navegar deja de volver a preparar cofres por red. Se corrigió el reloj negativo que podía bloquear una carta lista. Online arranca activado. El latido LAN detecta a un cliente silencioso sin depender solo del cierre TCP, y perder Wi-Fi ya no cancela la tarea de reconexión de una sesión preparada. Se conserva el combate autoritativo activo y no se muestran roles. Protocolo LAN 6: actualizar ambos móviles.

Solitario conserva un registro completo al terminar y sincroniza una recompensa calculada por el servidor tras reconstruir el combate con el motor compartido. Se aplican 250/100/0 monedas por victoria/empate/derrota. Se verifican niveles, decisiones del bot y duplicados; la cola persiste offline. No se alteran estadísticas online, reglas de Firestore ni balance de combate. El saldo se confirma al recuperar Internet.

Pruebas: 83 del servidor, 34 JVM, 6 del puente LAN y 38 casos instrumentados distintos superados entre la pasada completa y las repeticiones dirigidas. La primera pasada encontró tres pruebas con expectativas o firmas desactualizadas; se corrigieron y repitieron. Se verificó una grabación auténtica de QuickJS con Node. Pruebas reales Ktor: cliente silencioso, anfitrión que sigue desplegando, reconexión a estado actual y descarte de acciones antiguas. La caché mantuvo resolución 1080x2400; medición aislada: unos 101 ms por decodificación frente a 4,85 ms por acceso compartido en el emulador, sin atribuir esa cifra a FPS de teléfonos.

Servicio de recompensas publicado en 4d5baf1e-32fd-4a44-a9fe-52327e0d8fa0; salud correcta y resultado sin autenticación rechazado con 401. El abono se comprobó con Firestore simulado; queda una victoria solitaria remunerada real y la comprobación mínima de la APK nueva en los dos móviles. Las desconexiones físicas superiores a 30 segundos siguen pendientes según la usuaria. Copia de restauración y evidencias privadas en segunda-beta-2026-12-12, fuera de Git.

Se añadió una guía breve en README.md y el informe DOCUMENTACION/CIERRE_ENTREGA_2026-12-12.md con mediciones, limitaciones y mejoras pequeñas propuestas, sin implementarlas. Para la entrega se recomienda no ampliar el juego y repetir solo las comprobaciones críticas restantes.

Cierre adicional: el valor predeterminado de API en Gradle apunta al Worker publicado, conservando las propiedades locales existentes; se evita que una copia nueva del repositorio use el antiguo servidor local del emulador.

## 16/12/2026 — Icono Android definitivo

Prompt resumido: usar el escudo verde con torres azul/roja y rayo como ICONO del juego porque la APK anterior conservaba el antiguo.

Se incorpora la imagen original sin modificar y se conectan los recursos del launcher normal, redondo y adaptativo. El fondo del icono es verde y el primer plano respeta el margen de la máscara adaptativa. Se conserva el resto de imágenes de la interfaz.

Archivos: app/src/main/res/drawable-nodpi/fort_rush_launcher_art.png, drawable/fort_rush_launcher.xml, drawable/fort_rush_icon_foreground.xml, drawable-v26/fort_rush_launcher.xml y values/fort_rush_launcher_colors.xml. Manifest mantiene icon y roundIcon apuntando al recurso actualizado.

Comprobación real: :app:assembleDebug --offline terminó correctamente. APK independiente: FortRush-icono-nuevo-debug.apk, SHA256 D51750DDE477AFE4E80248833F7A41E69190107E09984A2271FE82D121ADBFA0. La primera instalación de comprobación se rechazó porque el emulador todavía estaba arrancando; pendiente validar la instalación y la máscara en móviles físicos. No se repiten pruebas de combate por tratarse de recursos de icono. Backup previo: staging/icono-y-fotos-2026-12-16/antes.bundle y local.patch, fuera del repositorio. Se preserva .idea/deploymentTargetSelector.xml sin incluirlo en el commit.

## 16/12/2026 — Capturas en el documento de presentación

Petición: insertar las fotos en el Google Doc de FortRush, sin cursor ni bordes azules. Se actualizó el documento existente 1fJxneMxx9asO-nPm1jW0uLBcm_FWIuLPUBtXnkdbkIs conservando su texto: logo de portada, Inicio, cartas y cofre, dos caminos distintos, despliegue de tropas, torre construida, ataque al muro, resultado y comparación de menús. Hay nueve objetos de imagen; varias composiciones reúnen dos capturas.

Las capturas actuales se obtuvieron directamente del emulador mediante ADB; también se utilizaron capturas anteriores de pruebas para el cofre, los golpes al muro y la evolución. No se modificó código de la aplicación para producirlas. La captura de Windows no devolvió Android Studio y se descartó sin subirla. Siguen pendientes los espacios de Android Studio, muerte súbita y una foto real de dos móviles físicos; no se sustituyeron por imágenes inventadas.

Verificación: lectura de los objetos insertados y exportación PDF. Se corrigieron dos saltos causados por la altura de las imágenes y se revisaron visualmente las diez páginas: portada 1, índice 2, apartados 3–10. Evidencias y PDF en staging/icono-y-fotos-2026-12-16, fuera de Git. No se cambió la APK ni se validó multijugador mediante estas capturas.

## 16/12/2026 — Preguntas de evaluación sobre la IA

Petición: comprobar si la presentación responde a cinco preguntas sobre herramientas de IA, idea inicial, prompts y respuestas, investigación tecnológica propia y revisión de primeros resultados. La idea y los fallos estaban descritos parcialmente; se añadió la sección 6 con cinco respuestas explícitas, en las páginas 11–13 del mismo Google Doc. Se conservaron las ediciones previas de la persona autora.

Se incluyeron fragmentos auténticos de prompts y resultados resumidos, sin inventar respuestas literales ni presentar la bitácora como una exportación completa del chat. La persona autora confirmó que investigó Cloudflare al buscar una alternativa al tiempo de reactivación de Render tras inactividad y revisó la información de sus servicios gratuitos. Se recoge como experiencia comunicada el 16/12, sin asignar una fecha no respaldada a esa investigación; se habla de cuotas de uso, no de tokens de IA.

Comprobación real: lectura de las cinco respuestas insertadas, ausencia del marcador pendiente sobre investigación personal, exportación PDF y revisión visual de las páginas 11–13. La presentación tiene 13 páginas. No se modificaron código ni APK. Evidencias privadas: staging/icono-y-fotos-2026-12-16/documento-preguntas-ia.pdf y revision-preguntas.png, fuera de Git.
