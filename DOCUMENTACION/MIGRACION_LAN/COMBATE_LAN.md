# Combate LAN · integración del 29/11/2026

> Registro de la primera integración. El comportamiento de pausa descrito aquí se sustituyó en la fase de estabilidad. La especificación vigente está en ESTABILIDAD_LAN.md y en los criterios de aceptación.

## Punto de partida

La prueba reportada por la usuaria con FortRush-LAN-diagnostico-2 se registró en REGISTRO_PRUEBAS_FISICAS.md. Entre el móvil físico y el emulador, con un router Wi-Fi, ambos descubrieron al rival, mostraron su apodo, completaron la cuenta atrás y llegaron a «Conexión preparada». Esto comprueba el matchmaking de aquella APK en esa red.

La integración y Gradle se ejecutaron en C:\Users\izarb\AndroidStudioProjects\FortRush, rama codex/lan-combate desde codex/lan-matchmaking-diagnostico (HEAD 8e3356f). El respaldo C:\Users\izarb\Documents\ChatGPT\FortRush\staging\restauracion-pre-combate-lan contiene base.bundle, cambios-locales.patch y los archivos nuevos de esta fase previa que ya estaban en app/src, DOCUMENTACION e .idea. Se verificó el bundle, se cotejaron los archivos copiados y se comprobó que no habían cambiado los archivos integrados antes de aplicar la edición. La carpeta de staging preexistente del proyecto se conservó en su lugar.

## Protocolo de batalla LAN v2

1. El host recibe la confirmación de reserva, genera la semilla y ejecuta el generador original dentro de QuickJS. Carga el mapa y envía battle.prepare con la geometría completa y el balance. El invitado valida ambos y responde battle.loaded. Entonces comienza la cuenta atrás.
2. Ktor mantiene el mismo WebSocket local. Solo el host ejecuta el reloj monotónico y la simulación, incluidas monedas, despliegue, torres, venta, proyectiles, muros, castillos, muerte súbita y rendición. Ambos jugadores pasan por el mismo despachador de acciones, con rol asociado a la conexión y recibo por actionId. El host reutiliza el motor y sus valores. La construcción quedó en el adaptador LAN porque el código anterior vivía en el Worker y dependía de almacenamiento y perfiles.
3. A los dos lados llegan snapshots para los modelos de arena existentes. El invitado recibe un snapshot completo de arranque, cada diez estados y al terminar. Entre ellos se envían deltas ordenados por baseSequence, con altas, cambios y bajas de entidades, y su propia economía. Si falta la base se solicita un snapshot. Intervalo objetivo de publicación local de 100 ms.
4. Al perder la conexión, el host congela el estado y bloquea acciones. Dentro de 30 segundos un invitado con el mismo matchId y token de sesión puede regresar a la misma dirección del anfitrión. Recibe un snapshot completo y confirma su secuencia antes de continuar. El plazo no se reinicia por reintentos del mismo corte. Si el proceso del host muere, se pierde la simulación en curso y se cancela.
5. El resultado definitivo se guarda de forma atómica en almacenamiento privado. El invitado conserva un comprobante para solicitarlo cuando el host vuelva a anunciarse en la misma IP y puerto. Una IP nueva puede impedir la recuperación automática; no se guarda una partida en curso ni se implementa sincronización de recompensas. El protocolo de partida no usa Firebase, Firestore ni Cloudflare.
6. La arena reutiliza los recursos y controles de FortRush. Una sesión con un apodo previamente visible en la caché de Firestore puede entrar al menú sin esperar a la API de perfiles. La primera identificación y el alta de apodo mantienen su flujo habitual.

## Archivos y pruebas

- app/build.gradle.kts empaqueta QuickJS 1.0.18 y copia los módulos originales. assets/lan/lan-engine.mjs adapta el motor; LanBattleHost.kt, LanBattleGuest.kt y LanResultStore.kt gestionan sincronización, sesión y resultado. LanMatchmakingRepository.kt lleva el emparejamiento existente a la partida.
- FortRushApp.kt enlaza la arena, las acciones y el ciclo de vida. BattleArenaScreen.kt conserva los controles y gráficos y congela la presentación durante pausa y final LAN.
- app/tools/lan-engine.test.mjs valida la capa JS. app/tools/lan-android-smoke.mjs permite reproducir la prueba contra la APK. LanBattleDeltaTest.kt comprueba secuencia y altas, cambios y bajas.

## Validación física pendiente

1. Instalar 1.0-lan-combate-1 en ambos equipos. Entrar con cuentas distintas y pulsar Jugar. Comprobar apodos, cuenta atrás, mapa equivalente y siete huecos por lado desde la perspectiva de cada jugador.
2. Desde los dos equipos, desplegar ambas cartas de tropa, construir flechas y cañón y vender una torre propia. Comparar coste, vida, animaciones, movimiento, disparos e impactos. Jugar una vez hasta destruir un castillo y otra hasta muerte súbita. Probar rendición y comprobar el ganador contrario en ambas pantallas.
3. Cortar Wi-Fi o pasar al segundo plano durante la partida y regresar antes de 30 segundos. Comprobar congelación de reloj y monedas y que las tropas se retoman en la misma posición. Repetir dejando vencer 30 segundos y cerrando el proceso del host; comprobar cancelación. Enviar Logcat filtrado por FortRushLAN si falla.
4. Repetir en dos móviles físicos con el router, mediante hotspot y con ambos perfiles ya cargados pero sin Internet. Registrar tiempos QuickJS map y QuickJS tick durante combate intenso en un móvil real. No contar el reenvío ADB como prueba de red física.

## Resultados de verificación de 1.0-lan-combate-1

- Android Gradle: testDebugUnitTest y assembleDebug completados desde el proyecto Android Studio. 28 pruebas aprobadas de 28.
- Adaptador LAN en Node: 3 de 3. Se cubrieron ambas posiciones, construcción y venta, coste y duplicados, cambios incrementales, rendición, muerte súbita y victoria por destrucción del castillo.
- Regresión de módulos originales y Worker en local: 59 de 59, incluidas 1000 semillas, economía, movimientos, tropas, torres, impactos y finales. La suite no desplegó ni modificó servicios.
- APK: firma debug comprobada e instalación con actualización sobre el emulador API 37. Se verificó byte por byte que incluye match-engine.mjs, match-balance.mjs, shared-map.mjs y map-v2.mjs originales, y se comprobó la presencia de la biblioteca nativa QuickJS para ARM64 y x86_64. SHA-256 de la APK entregada: 664DB8C36C044C0C21A7C56846ED208F9D2122A78B29D474E830C5106B5D49D2.
- Prueba Android desde Jugar: con el emulador como host y Node como invitado mediante reenvío temporal ADB, se recibieron mapa, balance y cuenta atrás 3, 2, 1. El invitado construyó y desplegó, repitió una construcción sin doble cargo, perdió el socket, volvió con snapshot y secuencia confirmados, pidió resincronización y se rindió. Se comprobaron 125 tramas de estado, 109 deltas consecutivos, resultado coherente en ambas puntas y recuperación del resultado persistido mediante otra conexión. La arena Android mostró «¡Victoria!» y el saldo final permaneció en 215.
- En una segunda sesión se cortó el socket del invitado sin volver a conectar. Android mostró la pausa y la cancelación tras vencer los 30 segundos.
- Rendimiento de esa misma prueba: mapa generado en 1268,8 ms. Primer bloque de 100 actualizaciones de QuickJS, puente y serialización: media 3,71 ms, máximo 26,03 ms. Segundo bloque de 25: media 3,29 ms, máximo 15,46 ms. La muestra, con pocas unidades, no mide saturación en hardware real.
- Aún falta probar el cliente Android real en esta APK, la partida física completa, las dos direcciones de host, hotspot, modo sin Internet y las transiciones de segundo plano. La prueba ADB no reemplaza esas comprobaciones.
