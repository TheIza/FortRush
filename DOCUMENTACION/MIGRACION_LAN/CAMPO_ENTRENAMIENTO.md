# Campo de entrenamiento

En Inicio, pulsa **Campo de entrenamiento**. Android prepara un mapa aleatorio y abre la misma arena y el mismo motor QuickJS del 1 contra 1. El bot decide qué carta usar y el motor valida sus acciones como jugador 2. Usa Exploradores, Ariete, Torre de escarcha y Balista con sus propias monedas. El jugador puede desplegar, construir, vender, rendirse o jugar hasta que termine la batalla. Puedes salir con Atrás. Entrenar no requiere un segundo dispositivo y no modifica las monedas o las estadísticas del perfil.

## Qué se puede comprobar en el emulador

- Alterna ambas cartas de tropa y comprueba selección, despliegue en la mitad propia, movimiento, combate y vida.
- Deja avanzar a tropas de ambos lados hasta el muro rival. Comprueba que atacan delante de la puerta mientras el muro tenga vida y que pasan al castillo tras destruirlo.
- Construye ambas torres, comprueba su alcance, ataques y proyectiles, y vende una. Compara el coste y la devolución con el saldo de batalla.
- Deja que se acumulen unidades para observar la fluidez local. Comprueba el reloj, la muerte súbita, la victoria o derrota y la rendición. Estos son escenarios que habilita el modo, no resultados de pruebas físicas.

## Pendientes de la fase de estabilidad LAN

- Jugar con la misma APK en ambos equipos y medir la respuesta real del invitado al seleccionar cartas. Comparar su animación, el reloj y la coherencia del estado con el anfitrión cuando ambos lados se acercan al máximo de 20 tropas y 7 torres por jugador.
- Medir en el segundo dispositivo el tiempo de toque a fotograma, la renderización, el RTT de la Wi-Fi y la recepción y decodificación de snapshots y deltas. Los valores instrumentados de la fase anterior corresponden al emulador y no cierran el incidente de los 2 s.
- Cortar solo la conexión del invitado. Comprobar que el host sigue jugando, que el invitado ve un único plazo de 30 s y que vuelve al estado actual sin ejecutar acciones antiguas. Repetir cuando el host termina la partida durante el corte y recuperar su resultado.
- Separar la pérdida de red del host, la suspensión temporal y la muerte del proceso. Comprobar la cuenta atrás, la cancelación cuando corresponda y que las partidas ya finalizadas conservan su resultado. Un cambio de IP puede impedir la recuperación automática.
- Repetir en dos móviles físicos por Wi-Fi de router, hotspot y sin Internet con el perfil ya cargado. Probar ambos roles. El entrenamiento cubre la batalla local. Las mediciones y validaciones de red siguen en la lista física.

## Integración

El menú y el flujo de estado se actualizan en HomeScreen.kt, MatchmakingScreen.kt y FortRushApp.kt. LanTrainingSession.kt proporciona la sesión y el rival local. LanBattleHost.kt reutiliza su bucle sin enlace WebSocket y entrega a la misma arena los estados y recibos del motor. El código fuente del motor JavaScript y los valores de balance se conservan.

## Verificado el 30/11/2026

Se generó el APK debug desde el proyecto de Android Studio, rama codex/campo-entrenamiento, con punto de restauración verificado en staging/restauracion-pre-entrenamiento de la carpeta de trabajo de Codex. Android JVM 28/28. La prueba instrumentada LanTrainingSessionTest pasó en el emulador API 37. Comprobó tropas y torres en ambos bandos, venta de una torre y derrota del jugador al rendirse. Desde el menú de la app instalada se abrió la arena, el reloj avanzó, el bot derribó el muro y redujo la vida del castillo a 286/400 durante la observación. El acceso Jugar para las pruebas con un segundo jugador sigue disponible.

La regresión de Jugar LAN pasó con la APK 1.0-campo-entrenamiento-1 como host Android y un invitado de prueba por ADB: 125 tramas, 109 deltas, reconexión con estado actualizado y resultado recuperado del almacenamiento. Esta comprobación no sustituye la latencia ni la conexión entre dos dispositivos Android.


## 11/12/2026 — Golpes visibles y continuidad del bot

Cuando el motor confirma un golpe, la tropa hace un avance visual breve y aparece un destello delante de ella. Al atacar un muro intacto, la base circular y la vida siguen en el punto de contacto. Para observarlo, abre Campo de entrenamiento y deja llegar la primera oleada a tu puerta.

Si en una decisión el bot tiene una torre prevista pero no puede pagarla, intenta enviar una tropa asequible. La prueba instrumentada comprobó el despliegue de Exploradores con 50 monedas, una espera con 39 y la construcción cuando había 110. La partida pasiva terminó en derrota tras 110,1 s de observación y volvió a Inicio en el mismo proceso, con el saldo del perfil igual y sin nuevos cierres fatales registrados.
