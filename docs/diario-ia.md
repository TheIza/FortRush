# FortRush — Diario de desarrollo con IA

## 19/12/2026 — Destello blanco al navegar

Petición: eliminar el fotograma blanco al pasar entre Cartas, Cofre y batalla sin afectar online o solitario. Codex revisó la composición de pantallas y la carga asíncrona de imágenes. Se decidió cubrir la ventana y la raíz con un color opaco y precargar los fondos de navegación, sin cambiar lógica de red ni combate. Compilación y tests unitarios Android completados. ADB permitió instalar y abrir el APK y capturar Cofre; aún falta comprobar una transición fotograma a fotograma y las partidas reales. No se atribuye a la usuaria ningún aprendizaje no comunicado.

## 18/11/2026 — Correcciones visuales y geometría de la arena

### Objetivo

Responder a la revisión visual de la arena: muralla continua de borde a borde, castillos más grandes, camino visible con variaciones y cuatro plataformas por jugador colocadas junto al camino en posiciones reflejadas.

### Herramientas

- Codex para inspeccionar y modificar Kotlin/Jetpack Compose, el generador Node.js y la documentación.
- ImageGen integrado para crear sprites separados de puerta intacta y puerta derrumbada, usando como referencias los sprites de piedra y puerta ya existentes.
- Gradle para compilar la APK de depuración.
- Node.js para comprobar la generación y validación geométrica de mapas.

### Decisiones

- Se conserva el arte existente de piedra y se dibuja de manera continua en toda la anchura. La puerta pasa a ser un sprite central independiente; al destruirla se abre solo el ancho del camino.
- Los castillos aumentan de tamaño y se dibujan detrás de la muralla.
- El generador del servidor elige cuatro huecos junto al recorrido del jugador y calcula los del rival con un giro exacto de 180°.
- La prueba con bot genera una muestra local aleatoria al abrirse. No se conecta al Worker y no valida partidas online.
- La geometría online sigue siendo responsabilidad del Worker. El código está actualizado en el repositorio, pero esta versión no se ha desplegado.

### Investigación, errores y ajustes

- La captura del modo bot mostraba siempre el mismo camino porque la muestra Android utilizaba una geometría fija.
- El primer ajuste del generador rechazó demasiados mapas por colisiones y límites de separación demasiado estrictos. Se revisaron las causas y se ajustaron la ruta, las distancias y la selección de huecos.
- Se comprobó la generación con 50 semillas: 50 mapas válidos y diferentes, cuatro huecos por jugador. Las cinco plantillas de respaldo también pasaron la validación.

### Comprobaciones realizadas

- `node --check server/cloudflare-poc/src/map-generator.mjs`: correcto.
- Generación de 50 mapas y validación geométrica: correcto.
- Validación de cinco mapas de respaldo: correcto.
- `:app:assembleDebug --offline --no-daemon`: correcto.
- `git diff --check`: sin errores de espacios; Git mostró solo avisos de conversión LF/CRLF en archivos que ya estaban modificados.

### Pendiente

- Instalar esta APK y revisar visualmente el resultado en un dispositivo.
- Desplegar el Worker actualizado para que las partidas online reciban el nuevo generador.
- Comprobar desde dos móviles que ambos reciben exactamente el mismo mapa.
- Las pruebas automáticas completas de `npm test` no se ejecutaron en esta sesión.
### Ajuste de las zonas de construcción y el sprite del muro — 18/11/2026

- Se añadieron franjas no construibles junto a la mitad del mapa y desde cada muro hacia el borde de ese lado. La validación considera el tamaño completo de la plataforma, no solo su centro; los huecos del rival se obtienen por giro de 180°.
- Se alineó la arena local con bot a las mismas zonas y se sustituyó su ubicación de respaldo para que tampoco coloque plataformas en esas franjas.
- Se añadió un límite superior a la distancia de cada plataforma respecto al camino: ahora debe quedar dentro de la banda invisible ampliada del camino, sin invadir el camino visible. El servidor y la muestra local usan el mismo intervalo.
- Al inspeccionar `muro_tramo.png` se encontró una sombra gris semitransparente dibujada bajo los bloques. Se generó `muro_tramo_limpio.png`, conservando las piedras y eliminando esa sombra exterior; la versión original se mantiene.
- La primera comprobación detectó que dos de las cinco plantillas anteriores ya no cumplían la nueva zona libre. Se sustituyeron por cinco plantillas deterministas que sí pasan la validación completa.
- `node --check` y la comprobación de 50 semillas pasaron: 50 mapas válidos y distintos, con cuatro espacios por jugador y zonas/simetría correctas; las cinco plantillas de respaldo también pasaron.
- `:app:assembleDebug --offline --no-daemon` terminó correctamente; se generó `app/build/outputs/apk/debug/app-debug.apk`.
- Pendiente de validar visualmente la APK en un dispositivo. El Worker actualizado tampoco está desplegado aún.

### 19/11/2026 — Proximidad de las plataformas al camino

- Se definió una banda invisible alrededor del camino. Cada plataforma debe conservar una separación de `0.012` respecto al borde visible y su borde debe alcanzar la banda, que añade `0.025` al ancho del camino.
- La validación rechaza huecos fuera del intervalo de distancia permitido. Se aplica al generador online y a la muestra con bot.
- `node --test` pasó: 7 de 7 pruebas, incluida una que aleja un hueco del camino para comprobar que se rechaza. Las 200 semillas de variación y los cinco mapas de respaldo siguen siendo válidos.
- `:app:assembleDebug --offline --no-daemon` compiló correctamente el 19/11/2026.
- Pendiente: desplegar el Worker para partidas online e instalar la APK para revisar visualmente las plataformas y la muralla.

### 19/11/2026 — Corrección del cierre al abrir la partida con bot

- Logcat del emulador mostró que `makeDebugSlots` lanzaba `IllegalStateException` cuando la muestra aleatoria no encontraba cuatro candidatos.
- Se cambió el modo bot para usar cuatro huecos de respaldo junto al camino si el muestreo o el espaciado aleatorio no encuentran una combinación; el flujo ya no falla por esos `check`.
- `:app:assembleDebug --offline --no-daemon` compiló correctamente.
- `:app:installDebug --offline --no-daemon` instaló la versión corregida en el emulador conectado.
- Pendiente: pulsar **Partida con bot** en el emulador y confirmar que la arena abre sin cerrar la app.

## 24/11/2026 — Cierre del balance en el proyecto principal

### Objetivo y acciones
- Integrar el commit de balance en el repositorio AndroidStudioProjects\FortRush y en main, que es la rama conectada a Cloudflare.
- Centralizar la configuración por partida, alinear el radio de flechas y reflejarlo en game_start.
- Corregir el test JVM para que org.json use una implementación real, no el stub de Android.
- La usuaria confirmó con captura el despliegue Ready de main. GET /health devolvió status ok y matchBalanceVersion fort-rush-2026-11-23.1.

### Comprobaciones reales
- npm test: 33/33 pasaron.
- Al principio, seis tests Kotlin fallaron porque Android devuelve “not mocked” para org.json.JSONObject; esto también afectaba a los tests existentes del parser del mapa.
- Se añadió org.json:json:20260814 solo a testImplementation. :app:testDebugUnitTest terminó en BUILD SUCCESSFUL e incluyó compileDebugKotlin.
- No se probó todavía una partida manual con el APK actualizado ni un combate real.

### Resultado y siguiente paso
- El commit 901d2b0 se empujó a main y la usuaria confirmó que Cloudflare lo mostró Ready.
- El punto 05 queda verificado en contrato, servidor, parser Android y test JVM.
- Siguiente tarea: punto 06, pruebas explícitas de dos identidades y rechazo de identidad duplicada. No se han modificado todavía las reglas de combate.

## 24/11/2026 — Punto 06: dos identidades y creación de partida

### Objetivo y cambios
- Comprobar que dos UID diferentes producen una sola partida con un matchId común, y que una cuenta conectada no pueda abrir una segunda conexión.
- Se permitió inyectar el verificador de identidad en WebSocketProbe para los tests. La ejecución normal mantiene verifyFirebaseIdentity como valor por defecto.
- Se añadió matchmaking.test.mjs con un flujo de autenticación controlado, unión a cola, emparejamiento y rechazo de UID repetido.

### Comprobaciones reales
- node --check pasó en index.mjs y matchmaking.test.mjs.
- npm test: 35/35 pasaron, incluidas 1000 semillas, balance, perfil, torres e identidades.
- El test de identidad usa UIDs simulados; no valida un token real de Google ni sustituye la prueba manual con dos dispositivos.

### Siguiente paso
- El mapa del punto 07 ya tiene cobertura de 1.000 semillas; continuar con cola/cancelación, carga y cuenta atrás antes del combate.
- La primera mecánica de combate desplegable sigue siendo el punto 10.

## 24/11/2026 — Puntos 08 y 09: cola, cancelación y carga

### Objetivo y cambios
- Permitir que más de dos jugadores mantengan una espera ordenada mientras una partida está activa.
- Añadir límite de 30 segundos para confirmar la carga del mapa. Si solo un jugador llegó a cargar, regresa a la cola con su secuencia anterior; el otro queda fuera de esa búsqueda.
- Ampliar los tests de emparejamiento y preparación del Worker.

### Investigación
- Se revisaron las páginas oficiales vigentes de [límites de Durable Objects](https://developers.cloudflare.com/durable-objects/platform/limits/) y [precios del plan gratuito](https://developers.cloudflare.com/durable-objects/platform/pricing/). El Worker sigue configurado con una clase Durable Object SQLite; no se activó facturación ni se cambió de plan.

### Comprobaciones reales
- `node --check` pasó para `index.mjs` y `matchmaking.test.mjs`.
- `node --test matchmaking.test.mjs`: 5/5 pasaron, incluidos tercer jugador en espera, cancelación aislada, timeout, secuencia preservada y `game_start` compartido.
- Tras añadir estos casos, `npm test`: 38/38 pasaron; incluye los 1.000 mapas y las pruebas de perfil, economía, construcción y preparación de partida.
- No se han probado todavía estos flujos en móviles reales.

### Siguiente paso
- Repetir la suite completa, registrar el resultado y empezar la simulación autoritativa de tropas y combate.
- La medición de cuota/carga de una partida de cuatro minutos sigue pendiente; las cuotas del plan Free no equivalen a una garantía de disponibilidad.
## 24/11/2026 — Punto 10–20: primera partida jugable

### Objetivo y trabajo realizado
- Continuar desde `main` después de las tareas de balance, mapas, cola y carga.
- Implementar en el Worker la simulación determinista por paso fijo: despliegue de Espadachín/Escudero, movimiento por distancia del camino, enfrentamientos simultáneos, torres, proyectiles, muro/castillo, economía, venta, rendición, temporizador y muerte súbita.
- Conectar Android con las instantáneas de combate del Worker, el despliegue de tropas en el camino, los estados de muros/castillos y la pantalla de resultado.
- Documentar mensajes nuevos en `docs/protocolo.md` y registrar lo pendiente sin dar por probada una partida real.

### Decisiones y correcciones
- Se conservó el balance que ya estaba aprobado y versionado; no se inventaron costes o estadísticas nuevos.
- En una prueba falló la comparación literal de los mensajes `game_start`, porque `viewerPlayerNumber` debe ser distinto para cada cliente. Se corrigió el test para comparar el contenido compartido y verificar por separado el número local.
- Android usa spritesheets existentes para dibujar las tropas y elige el punto más cercano del camino dentro de la zona válida del jugador. La validación definitiva sigue en el Worker.

### Comprobaciones reales
- `npm test`: 53/53 tests pasaron; incluye 1000 mapas, combate, torres, monedas, muro, muerte súbita, cola, carga y API de perfil simulada.
- `:app:compileDebugKotlin`: correcto.
- `:app:testDebugUnitTest`: correcto, incluidos parseo de snapshot/resultado y conversión de toque a posición de camino.
- `:app:assembleDebug`: correcto; generó `app/build/outputs/apk/debug/app-debug.apk`.
- Tras el push a `main`, el GET público a `/health` respondió `status: ok`, `mapGeneratorVersion: v2` y `matchBalanceVersion: fort-rush-2026-11-24.1`; esto confirma que el Worker publicado sirve la versión de combate. No se ha probado una partida en dos móviles ni con credenciales Firebase auténticas.

### Pendiente
- Instalar la APK en dos dispositivos con UIDs distintos y probar una partida completa; el despliegue se verificó mediante `/health`.
- La reconexión tras corte, persistencia del resultado/recompensa del perfil y prueba de reinicio de Durable Object siguen pendientes.
- Aprendizaje personal: pendiente de que la usuaria lo redacte o confirme.

## 25/11/2026 — Emparejamiento detenido en posición 2

### Objetivo y hallazgos
- Resolver la captura en que la app mostraba posición 2 y no encontraba rival. La usuaria confirmó que dos dispositivos seguían en «Conectando» y luego fallaban; una segunda captura mostró que sí llegaban a la cola.
- La comprobación desde el entorno confirmó que la ruta `/ws` acepta el handshake público y que la APK apunta al mismo host Cloudflare y al mismo Firebase project ID que el Worker. La comprobación de handshake usó una credencial falsa y solo valida transporte, no identidad.
- La revisión del flujo encontró que el Worker no volvía a llamar a `pairQueue` con un Durable Object que guardaba un estado viejo de partida, y que no aislaba `match.countdown` por partida. También podía perder el orden de espera al cerrarse un socket durante la carga.

### Cambios y pruebas reales
- El Worker ahora intenta emparejar si ya hay dos entradas, limpia registros antiguos de partidas sin simulación, recupera al jugador conectado durante una cancelación previa al inicio y conserva el orden de quienes esperaban detrás. Cuenta atrás e inicio se envían solo a la pareja correspondiente; el emparejamiento continúa tras acabar una partida.
- Android mantiene el primer rechazo del servidor (por ejemplo, cuenta repetida o token inválido) en vez de reemplazarlo con un error genérico de cierre y muestra el código HTTP o tipo de excepción cuando corresponda.
- `npm test`: 58/58 pasaron. Suite dirigida de cola y mapa: 25/25; `node --test matchmaking.test.mjs`: 10/10 después del último ajuste. `:app:testDebugUnitTest` y `:app:assembleDebug` terminaron con `BUILD SUCCESSFUL`.
- Commit `1cf8f02` (`fix: destrabar cola y aislar partidas`) está en `main` y fue empujado a GitHub. El Worker existente `round-king-86b7` se desplegó con Wrangler, sin crear servicios nuevos ni cambiar el plan. `/health` confirmó `status: ok`, `matchmakingVersion: lifecycle-2026-11-25.1`, `matchBalanceVersion: fort-rush-2026-11-24.1`; versión Cloudflare `5e6491d1-4521-456e-be6f-1e669108e671`.
- La comprobación pública de WebSocket usó un token deliberadamente inválido: valida handshake y transporte, no inicio de sesión real ni emparejamiento entre dos cuentas. La prueba real con dos cuentas sigue pendiente; no se atribuye con certeza un estado concreto de producción sin observarlo.

### Pendiente
- En ambos móviles, cancelar la búsqueda atascada y volver a pulsar «Jugar» para validar emparejamiento real entre los dos UID. No hace falta reinstalar para recibir el arreglo del Worker. Si vuelve a fallar, registrar el mensaje que muestre la app y revisar los eventos nuevos del Worker.
## 25/11/2026 — Panel de partida, recompensa y movimiento

### Objetivo y cambios locales
- Mostrar el apodo real de la cuenta emparejada y resolver el saldo de perfil faltante al final de partida.
- Ampliar el avatar de la otra persona y hacer más legibles las vidas de muro y castillo de ambos lados; los números pasan a 11 sp y las barras a 9 dp.
- Reducir los saltos de movimiento sin cambiar las reglas: las instantáneas del servidor pasan de 1 s a 250 ms; Android interpola posiciones con la distancia recibida sobre el camino y anima proyectiles entre actualizaciones.
- Guardar resultado, contadores y monedas de perfil en una transacción Firestore. El ledger por `matchId` protege contra duplicados; el Durable Object conserva y reintenta operaciones pendientes.
- Añadir a la lista futura la selección de avatares desde Usuario.

### Decisiones
- Se usaron los valores ya documentados: 250 monedas por victoria, 100 por empate y 0 por derrota. El saldo del perfil sigue separado de las monedas temporales de batalla.
- No se aceptan apodos del payload Android como identidad: el Worker consulta los apodos asociados a los UID autenticados.
- El intervalo de 250 ms implica unas 960 alarmas en una partida máxima de cuatro minutos. Se conservará Cloudflare Workers Free, sin activar facturación. La documentación oficial consultada indica 100.000 solicitudes diarias de Durable Objects en Free, incluidas alarmas; superar el límite gratuito rechaza operaciones.

### Comprobaciones reales y límites
- `node --check` pasó para `index.mjs`, `profile-api.mjs` y `match-engine.mjs`.
- `wrangler deploy --dry-run` empaquetó correctamente el Worker y terminó sin desplegarlo.
- `:app:compileDebugKotlin --offline` había terminado con `BUILD SUCCESSFUL` antes del último ajuste visual de 6 a 9 dp. La compilación posterior se detuvo antes de compilar por `AccessDeniedException` en `.gradle/9.6.0/fileHashes.lock`; no da un resultado sobre Kotlin.
- `git diff --check` pasó. No se ejecutaron tests automáticos ni una prueba multijugador real. Los cambios siguen locales en `main`; el Worker publicado sigue en la versión anterior hasta ejecutar las pruebas y desplegar.
# 25/11/2026 — revisión del despliegue de tropas

- Petición: revisar por qué al elegir una tropa y tocar el camino no aparecía, resolverlo sin tocar lo demás y separar un poco más las barras de vida del borde.
- Revisión de código: el modo bot rechazaba el callback de despliegue y su mapa no incluía longitudes acumuladas; por eso el detector de camino no encontraba ninguna posición. La ruta online sí envía la acción al Worker.
- Cambio: completar los datos de longitud del mapa local; en modo bot, cobrar el coste local y mostrar una formación visual estática; fuera de la zona verde, mostrar una indicación. La simulación online y sus valores no cambian. El medidor de vida reserva 4 dp inferiores.
- Comprobación realizada: Worker 58/58; Android `testDebugUnitTest` y `assembleDebug` exitosos; 5/5 pruebas del destino de tropas. Queda pendiente la revisión visual manual con la APK y probar el despliegue online desde dos cuentas.
- Publicación: commit `524e613` empujado a `main`. Tras esperar el build, `/health` devolvió `matchmakingVersion: profile-rewards-2026-11-25.1`; no se afirma que el apodo real se haya comprobado manualmente en una partida.

# 25/11/2026 — tropas invisibles en la partida online

- Petición: investigar por qué las tropas dañan el muro/castillo pero no se ven.
- Revisión: el Worker incluye en `match.state` las coordenadas normalizadas de cada tropa; Android analiza la lista. Los sprites PNG existen, son transparentes y el Canvas los decodifica.
- Cambio local: el cliente usa las coordenadas visuales `x/y` enviadas por el servidor e interpola entre snapshots; antes reconstruía la posición desde `pathDistance`. Se dio prioridad explícita al Canvas dinámico. No se tocaron daño, movimiento, cartas ni balance.
- La APK compiló correctamente; la comprobación visual final requiere instalarla y jugar online. El cambio está en un commit descriptivo local de `main`, todavía sin push; se documentará el resultado real cuando la usuaria lo pruebe.

# 25/11/2026 — error ALREADY_CONNECTED al buscar partida

- La captura mostraba `ALREADY_CONNECTED`: el mismo UID ya tenía un WebSocket abierto.
- La revisión detectó que «Volver a buscar» solicitaba cerrar el socket y empezaba otra conexión inmediatamente. Se hizo que el reintento espere el callback de cierre del WebSocket (máximo 3 segundos) y que, si no llega, pida cerrar la app y abrirla de nuevo.
- El mensaje para cuentas duplicadas ahora explica que se cierre la app en el otro móvil/emulador y que los dos jugadores usen cuentas distintas.
- La APK compiló correctamente con `:app:assembleDebug --offline`. No se ejecutaron tests ni se probó aún el caso con dos móviles/cuentas; se debe verificar después de instalar la APK.

# 26/11/2026 — regresión de tropas invisibles reproducida y corregida

- Petición: «Las tropas siguen sin mostrarse; la primera vez que se implementaron funcionaban». Herramientas: Codex, Git, Node Test Runner, Gradle, ADB, pruebas de Compose y Wrangler; sin agentes adicionales ni servicios nuevos.
- Investigación: comparación del render original con el commit de interpolación. El Canvas se actualizaba por `sequence`, pero el Worker incrementaba ese contador después de guardar. El almacenamiento simulado de las pruebas devolvía referencias al mismo objeto, por lo que ocultaba la pérdida del contador al serializar.
- Reformulación respecto al intento anterior: cambiar `pathDistance` por coordenadas `x/y` y elevar el Canvas no abordaba el estado congelado. Se buscó primero una reproducción que fallara: `[1, 1, 1]` con `[0, 3, 3]` tropas y una prueba de píxeles del Canvas que no encontraba al espadachín en las dos vistas.
- Decisión: persistir contador y estado antes de publicar, y hacer que Android refresque contenido cambiado aunque reciba un número repetido. Se conservan combate, balance, mapas y sprites. Las pruebas usan copias serializadas de los valores para representar el almacenamiento del Durable Object.
- Resultado local: Worker **59/59**; Android **21 pruebas unitarias sin fallos**; APK debug y de instrumentación generadas. Las dos pruebas visuales de aparición/movimiento/retirada pasaron en el emulador, en ejecuciones separadas. Se inspeccionaron las capturas de los sprites. Un timeout de captura y un bloqueo de arranque del proceso de pruebas requirieron repetir la comprobación del primer jugador; no se presentan esos intentos como aprobados.
- Publicación: Worker existente, versión `ca23226b-424c-485f-a340-6939ffddd087`; GET público `/health` devuelve `snapshot-sequence-2026-11-26.1` y `status: ok`. La versión anterior y el bundle recuperable están registrados en `docs/progreso.md`; planes y configuración de servicios sin cambios.
- Evidencia guardada fuera de Git en `C:/Users/izarb/Documents/ChatGPT/FortRush/staging/troop-render-2026-11-26/`. Próxima validación: dos usuarios reales despliegan Espadachín y Escudero en una partida online nueva. No se afirma haber ejecutado esa partida durante esta tarea.
- Aprendizaje personal de la usuaria: pendiente de que lo redacte o confirme; no se atribuye una conclusión de la IA como aprendizaje suyo.

# 26/11/2026 — bloqueo físico del muro y fluidez visual

- Petición: impedir que las tropas atraviesen un muro intacto, ampliar el tramo de piedra sin ampliar la puerta, corregir el fondo gris y reducir los tirones sin aumentar mensajes del servidor.
- Revisión: `simulateNormalStep` solo comprobaba la llegada al extremo para infligir daño, pero no limitaba la posición. `drawContinuousWall` pintaba además un rectángulo gris detrás del PNG transparente. El movimiento Android se detenía en 1.0 al terminar cada interpolación de 250 ms.
- Cambios: límite autoritativo detrás del muro, sin cambio de balance; eliminación del fondo opaco y aumento del tramo con proporción del asset; extrapolación visual máxima de 25 % entre snapshots, sin tráfico adicional.
- Pruebas: Worker 59/59 y Android unit tests/build correctos. La prueba de combate confirma que la posición no pasa el muro y que se siguen aplicando los golpes. Falta probar manualmente una partida autenticada real después del despliegue.

# 26/11/2026 — panel inferior y fallo de apertura WebSocket

- Petición: ocultar los mensajes de selección encima de las cartas y revisar el error de emparejamiento `IOException`.
- Cambio Android: `ArenaCardHand` recibe `message = null`, dejando el espacio inferior para monedas, barras y cartas. El callback de WebSocket conserva ahora el mensaje de la excepción o el código HTTP en lugar de reducirlo siempre a la palabra `IOException`.
- Comprobación de infraestructura: el endpoint público respondió al handshake WebSocket desde Node y devolvió `AUTH_INVALID` con un token deliberadamente falso; eso valida transporte y ruta, no una sesión Firebase real. La URL de compilación local sigue siendo el Worker Cloudflare.
- `:app:testDebugUnitTest` y `:app:assembleDebug --offline` terminaron correctamente. Falta repetir el flujo con dos cuentas y la APK nueva para capturar el diagnóstico real si vuelve a fallar.

# 26/11/2026 — EOF al iniciar el socket de emparejamiento

- La nueva captura mostró `EOFException`, un cierre del canal antes de completar la autenticación. El Worker siguió respondiendo correctamente a la comprobación externa del WebSocket.
- Cambio: renovar el ID token de Firebase (`getIdToken(true)`) antes de cada conexión y traducir cierres tempranos a un mensaje comprensible. No se modifica el servidor ni se almacenan tokens.
- Compilación y tests Android correctos. Pendiente: probar la APK nueva en el móvil y, si falla otra vez, registrar el mensaje actualizado.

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

La solicitud limita online a una partida simultánea para la entrega académica. Se conectó el transporte existente al interruptor de Inicio. Se adaptaron `HomeScreen.kt`, `MatchmakingScreen.kt`, `BattleArenaScreen.kt`, `FortRushApp.kt` y `MatchmakingRepository.kt` para seleccionar e indicar el modo y usar el mazo real.

Se comparten la definición del mazo en `match-balance.mjs` y la proyección de las puertas en `match-engine.mjs`. Online conserva su transporte y sus snapshots, y el adaptador LAN conserva su protocolo. `index.mjs` valida y devuelve el mazo individual, y mantiene el Durable Object existente. El primer intento de las pruebas de muros reveló que daban por hecho un punto de llegada junto al castillo. Las pruebas se ajustaron a la geometría real de la puerta. La primera consulta por accesibilidad del interruptor se ajustó para localizarlo por su descripción.

Compilación debug, 62 tests Node del servidor, 5 del adaptador LAN, 28 unitarios y 14 instrumentados superados. El Worker activo anuncia `fort-rush-2026-12-01.2`, la misma versión que Android. Se verificó la sesión y la cola pública desde la APK. Se conserva el respaldo de archivos, el identificador de despliegue anterior y la APK probada en `staging/online-2026-12-01` del espacio de trabajo.

## 11/12/2026 — Verificación de la reconexión

La especificación fijaba 30 segundos por jugador. El caso de dos plazos distintos se resolvió conservando el plazo del segundo jugador, incluso cuando el primero ya expiró. Si el segundo vuelve a tiempo, gana si el combate seguía abierto. Si tampoco vuelve, se cancela. Se añadió presencia de aplicación para detectar conexiones WebSocket que se quedan abiertas tras un corte silencioso.

`reconnection.test.mjs` cubre regreso autenticado, reemplazo de conexión, identidad ajena, vencimiento, dos plazos, cancelación sin recompensa, prioridad del resultado normal y pérdida silenciosa. `OnlineReconnectUiTest.kt` comprueba la transición de la pantalla de espera a la arena y la presentación de una cancelación. Los registros y la prueba con dos WebSockets se guardaron en `staging/reconexion-online-2026-12-11`.

## 11/12/2026 — Regalos diarios, cofres y niveles

La solicitud da un uso a las monedas del perfil y pide que las cartas mejoradas afecten al combate en los tres modos. Se mantuvo la autoridad del Worker sobre el saldo y la colección con una transacción de Firestore para cada operación y un identificador de recibo reutilizable en reintentos. Para no aplicar los niveles de un jugador al rival, se fijó un mapa de niveles por jugador al empezar la partida y se ajustó el daño y la vida en el motor compartido. El servicio online carga los niveles desde las cuentas de Firebase. El protocolo LAN pasó a versión 5 y acota los niveles que acepta de su invitado.

En Android se añadió el inicio con regalo, la pestaña con cofre animado y la ficha con copias, barra, nivel y ganancia de cada estadística. Las pruebas de cuenta simulan Firestore. Se comprobó que dos solicitudes concurrentes del mismo cofre producen un solo cargo, que un cambio de apodo conserva los campos del perfil y que el servidor rechaza niveles declarados por el cliente online al cargar la partida.

## 11/12/2026 — Revisión visual de cofres y cartas

Las capturas mostraban la ficha con poco protagonismo para la carta y los premios separados del cofre. Se dio espacio a la ilustración, se acercaron las bonificaciones al valor base y se agruparon el cofre y las cinco cartas. El dibujo del cofre sigue usando la misma variable de apertura para mover la tapa y mostrar los premios cuando está abierta. La prueba de progresión comprueba que Cofre ocupa la primera posición y que se muestran cinco copias al abrir.

## 11/12/2026 — Costes incrementales y Exploradores

Se interpretó «primer lvl, 5 cartas» como el coste para pasar del nivel inicial 1 al nivel 2. Se preservaron niveles y copias existentes. Las pruebas verifican los cuatro costes y que una confirmación con un precio anterior no consume copias. Se reprodujo el problema de la carta de la derecha en la APK anterior. El área de toque de un hueco se comprobaba antes que el camino y podía interceptar el despliegue. Se dio prioridad al camino válido mientras hay una tropa seleccionada.


## 11/12/2026 — Auditoría del bot y acceso a Amigos

Se auditó el Campo de entrenamiento antes de implementar Amigos. El bot ganó una partida de observación en el emulador. Las capturas mostraron avance por el camino y detención de la primera oleada al atacar el muro. QuickJS confirmó el contacto y el avance de Exploradores y Ariete. La animación de unidades usa un recorte fijo y la estrategia del bot se puede quedar esperando una torre que no puede pagar. Se registraron estos hallazgos sin corregir el bot. La prueba de recreación no pudo completarse por espera de Compose.

La usuaria solicitó añadir amigos por código y abrir duelos Online o Local. Después situó Amigos en el antiguo botón de configuración de Inicio y pidió que el alta apareciera en un botón. La pantalla usa el fondo y los colores existentes. El alta es recíproca y los dos jugadores se eligen mutuamente para jugar. El Worker se publicó y el formulario fue comprobado en el emulador con el rechazo del código propio. Falta validar los duelos con dos cuentas en dispositivos distintos.


## 11/12/2026 — Golpes visibles y bot con alternativas

Tras la auditoría, la usuaria autorizó corregir las tropas que parecían inmóviles al atacar y el turno que se quedaba esperando una torre. El motor marca el golpe real y la arena representa el movimiento breve y el destello con los sprites existentes. La prueba instrumentada confirmó que a 50 monedas el bot envía Exploradores y que sigue construyendo cuando dispone de saldo. En el emulador se capturó un golpe contra el muro. La partida pasiva terminó en derrota tras 110,1 s de observación y volvió a Inicio en el mismo proceso, con el saldo del perfil igual y sin nuevos cierres fatales registrados.


## 11/12/2026 — Pruebas de alta y duelo entre amigos

La usuaria solicitó completar la comprobación de Amigos con dos cuentas. Las pruebas del Worker cubrieron el alta recíproca y una partida Online completa con perfiles de prueba. En dos emuladores se confirmó el duelo Local real por NSD y WebSocket con identidades de diagnóstico. La primera conexión se encontró con un emulador adicional con IP duplicada; al aislarlo se completó la sesión y se restauró su Wi-Fi. Se mantuvo pendiente la comprobación desde la interfaz con dos sesiones reales porque Firebase rechazó crear una cuenta temporal y faltaba el segundo inicio de sesión.


## 11/12/2026 — Vista del cofre de madera

La usuaria aportó una referencia con cinta de título, marco dorado, pedestal y foco. Se adaptó la vista con dibujo nativo en Compose para reutilizar la animación existente y presentar el precio y las recompensas en el mismo panel visual. Se comprobó el cofre en el emulador y se verificó la apertura con recompensas simuladas.


## 11/12/2026 — Cofre sin cinta

Se retiró la cinta «Cofre de madera · Nivel 1» de ProgressionScreen.kt por indicación de la usuaria. La APK debug compiló y se instaló en el emulador.


## 11/12/2026 — Animación y posición del contador del cofre

Se ajustó la transición de la tapa y se coordinó con la entrada de las cartas. El contador de cinco cartas quedó fuera del marco, debajo de Abrir. Se verificó su posición en el emulador y se probó la apertura con recompensas simuladas.


## 11/12/2026 — Resultado de partida y colocación visual de torres

El modo entrenamiento pasó a llamarse «Modo 1 jugador», con «Enemigo bot» en el HUD. Separamos los valores de vida en el resultado. Las capturas mostraban sprites con márgenes distintos y una torre posterior tapando una más cercana. El render usa recortes visibles con altura común y pinta en orden de profundidad según el lado del jugador. La comprobación combinó pruebas instrumentadas y una partida en el emulador finalizada por rendición.


## 11/12/2026 — Modo solitario

La usuaria pidió renombrar «Modo 1 jugador» a «Modo solitario». Se actualizaron el botón de Inicio, la preparación de partida, la etiqueta del HUD y las referencias de las pruebas de interfaz.


## 11/12/2026 — Huella de torres y aperturas offline

El centrado anterior usaba el rectángulo completo de la torre. La usuaria precisó que debía centrarse su base. Se corrigió el anclaje y se subieron las ilustraciones de torre de la mano para dejar su base dentro del marco.

El requisito de cofres offline sustituyó la obligación previa de conexión en cada apertura. Se añadió un almacén persistente con aperturas preparadas por el servidor y compras que se confirman después con su identificador. Se probaron persistencia, repetición de respuestas y apertura de interfaz con las radios apagadas. La comprobación de cuenta real quedó pendiente por el DNS del emulador y se distinguió de las pruebas con datos preparados.


## 11/12/2026 — DNS del emulador y dos aperturas reales

La prueba anterior con datos preparados se amplió a la cuenta activa del emulador. La resolución de nombres funcionaba en Windows y en la conexión móvil simulada, pero fallaba en la Wi-Fi virtual. Se reinició la red compartida y se utilizó el DNS del router. Tras el arranque completo se resolvieron Google y Cloudflare y la app pudo descargar las aperturas.

Se comprobó una apertura offline con reinicio y otra dejando la app abierta. Ambas se confirmaron al recuperar Internet, con un gasto total de 300 monedas y diez copias en el perfil. El contador visual de apertura corrige el caso de premios idénticos y la escucha de conectividad evita depender de volver al menú para sincronizar.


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
