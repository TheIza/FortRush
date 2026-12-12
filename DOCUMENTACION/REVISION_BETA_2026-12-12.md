# Revisión de las pruebas de FortRush · 12/12/2026

## Petición y orden de prioridad

La usuaria probó la APK de main en dos dispositivos y pidió corregir los fallos por importancia. Las capturas y sus resultados son evidencia de la prueba manual; no equivalen a pruebas ejecutadas por el agente.

| Prioridad | Fallo o cambio solicitado | Resolución |
|---|---|---|
| 1 | Online mete a dos jugadores en cola, pero no los empareja | Los registros reales mostraron `queue-held-by-active-match`, fase `SUDDEN_DEATH`, dos jugadores esperando. Se corrigió el límite temporal que podía dejar la muerte súbita sin resultado y se añadió recuperación al intentar emparejar. La usuaria volvió a probar y confirmó que funciona. Se conserva una sola partida simultánea. |
| 2 | El cliente LAN queda pendiente de desplegar tropas | La espera de ticks del host ya no cancela una recepción del canal mediante un timeout externo. El cliente conserva las acciones pendientes mientras tiene conexión y reintenta con el mismo identificador hasta recibir respuesta. El host repite la confirmación sin repetir los efectos. Se añadieron trazas de resultado y prueba Android real por WebSocket. La causa exacta de cada atasco observado en los móviles no se capturó en Logcat; queda repetir esa situación en ambos dispositivos. |
| 3 | Movimiento online a trompicones | La presentación descartaba el historial si el salto temporal entre estados superaba 450 ms. Los registros de alarmas online mostraron intervalos próximos a un segundo. Ahora se conserva el historial y el margen de interpolación se adapta a la cadencia recibida. No se extrapolan tropas más allá de los estados confirmados. |
| 4 | Aviso técnico al intentar desplegar | Se retiró «El servidor está confirmando ese despliegue». El sombreado de disponibilidad informa visualmente; las validaciones del host se conservan. |
| 5 | No se distingue la recarga de las cartas | El motor envía los milisegundos de recarga por jugador y carta en los snapshots. Se dibuja un sector gris que disminuye hasta desaparecer. La falta de monedas o una acción pendiente también atenúan la carta. El filtro queda recortado a su marco. |
| 6 | El anfitrión no ve que el cliente se desconectó | Se muestra un aviso y cuenta atrás en el anfitrión. Es informativo: no congela la simulación ni bloquea sus cartas. El cliente continúa recibiendo el estado completo al reconectar. No se cambió la política de expiración ni se añadió migración de host. |
| 7 | Texto de reconexión menciona al anfitrión | En LAN: «Se ha perdido la conexión con el enemigo, reconectando…», con segundos restantes. La pérdida del servidor online mantiene su diagnóstico específico. |
| 8 | Muerte súbita poco visible y demasiado rápida | Cartel grande, velo rojo sobre la arena y presentación de seis segundos cuando ambos conservan muro. Los dos muros pierden la misma cantidad hasta que el más débil llega a cero. Se conservan el ganador por muro, el desempate por castillo, los controles bloqueados y la ausencia de combate en esa fase. Si un muro ya está destruido, se conserva la resolución inmediata existente. |
| 9 | Resultados muestran solo castillos | Se muestran, en líneas independientes, tu castillo, castillo enemigo, tu muro y muro enemigo, desde la perspectiva del jugador. |
| 10 | Añadir amigo no requiere permiso | Ahora el código envía una solicitud. El destinatario la acepta o deniega desde Amigos. Solo aceptar crea la amistad bilateral, en una transacción. Las amistades ya existentes se conservan. |
| 11 | Elegir cómo jugar con un amigo resulta confuso | Botón «Jugar juntos» y diálogo con «Misma Wi-Fi · Local» y «Por Internet · Online», cada uno con explicación. Ambos eligen la misma opción. No se deduce automáticamente que dos dispositivos pueden comunicarse por el mero hecho de tener Wi-Fi, ni se usa fallback online para LAN. |
| 12 | Cambió la pantalla de iniciar sesión | Restaurada desde su versión anterior del historial, manteniendo el mecanismo actual de acceso a Google/Firebase. |
| 13 | La pantalla del teléfono se apaga durante la app | La ventana principal mantiene la pantalla encendida mientras está visible, también en acceso, Inicio, navegación y partidas. No mantiene el teléfono despierto en segundo plano. |
| 14 | Demasiado texto mientras se busca | Modo, «Buscando rival», nombre, frase de búsqueda en la misma red si es Local y Cancelar. Se conserva un aviso breve tras 30 segundos y el aviso de incompatibilidad cuando corresponde. |
| 15 | Aparece «Controles bloqueados» antes de la partida | Retirado en todos los modos. El bloqueo real durante la cuenta atrás se conserva. |
| 16 | Aparece «Local» junto al enemigo | Retirada la etiqueta de modo del panel enemigo. |
| 17 | Mapa fugaz antes de la cuenta atrás online | Retirada la vista previa del mapa de la preparación. El cliente sigue decodificando y confirmando la geometría. |

## Causa comprobada del bloqueo online

Un avance podía comenzar en un instante no múltiplo del tick por una acción del jugador. Al cruzar los 240.000 ms, la muerte súbita empezaba, por ejemplo, en 240.037 ms. El tiempo máximo seguía limitado a duración normal más duración de la animación. En determinadas partidas empatadas nunca se alcanzaba el plazo relativo de muerte súbita; el estado quedaba ocupado indefinidamente.

Ahora el avance se corta exactamente en el final de la fase normal y se normaliza el inicio de muerte súbita al recuperar estados anteriores. La cola avanza y recupera una partida vencida antes de decidir que sigue ocupada. Se cubren desfases de 1, 37 y 99 ms y un estado legado detenido al final del reloj.

## Comprobaciones y límites

- Confirmado por la usuaria con la APK anterior: emparejamiento Local y apodos; mapa e inicio; mazo; muros; torres y destrucción; rendición; victoria y derrota por castillo; resolución por muro; modo solitario. La fluidez local mejoró, pero detectó el bloqueo de despliegues del cliente.
- Confirmado por la usuaria durante esta revisión, después del primer despliegue correctivo: Online encuentra rival y comienza la cuenta atrás.
- Prueba Android de transporte: Ktor CIO cliente y servidor por WebSocket real dentro del emulador, con el motor QuickJS. Despliegue del jugador 2, confirmación, repetición del mismo ID, segundo despliegue tras recarga, cobro exacto y rendición. No sustituye una prueba de NSD entre dos teléfonos.
- Pruebas del motor: final con tiempo no alineado, recuperación de estado legado, recargas independientes por jugador y mismo vencedor con presentación más lenta.
- Pruebas de Amigos: envío repetido no duplica solicitudes; antes de aceptar no hay amistad; solo el destinatario puede aceptar; denegar elimina la solicitud; aceptar crea ambos vínculos; repetir aceptación no duplica.
- Pruebas de presentación: búsqueda mínima, cuenta atrás sin texto técnico, aviso del rival desconectado sin impedir seleccionar cartas, recarga visible y retirada al terminar, muros en resultados y regresión de dibujo de tropas en ambas orientaciones.
- Pruebas de interpolación: estados separados un segundo siguen interpolándose; LAN conserva margen corto; el reloj de dibujo no retrocede por jitter; sin red no se inventan posiciones posteriores al último estado.

Los intervalos online próximos a un segundo introducen un compromiso: una ventana de dibujo mayor da movimiento continuo, pero presenta posiciones recibidas con retraso. No se ha aumentado la carga del servidor ni se declara eliminado todo el retraso de red. Falta comparar la fluidez y la respuesta a acciones en ambos móviles con esta APK.

Los registros y las copias de restauración están en `staging/revision-pruebas-2026-12-12` del espacio de trabajo de Codex, fuera de Git. No se publican datos de cuentas ni registros de red completos.

## Archivos

- Android: `MainActivity.kt`, `LanBattleHost.kt`, `LanBattleGuest.kt`, `LanMatchmakingRepository.kt`, `MatchmakingRepository.kt`, `FriendDirectory.kt`, `NicknameRepository.kt`, `FortRushApp.kt`, `BattleArenaScreen.kt`, `ArenaMotionTimeline.kt`, `MatchmakingScreen.kt`, `FriendsScreen.kt` y `WelcomeScreen.kt`.
- Motor y Worker: `match-engine.mjs`, `match-balance.mjs`, `index.mjs`, `profile-api.mjs`; pruebas correspondientes y `app/tools/lan-engine.test.mjs`.
- Android tests: `LanClientActionTest.kt`, `ArenaMotionTimelineTest.kt`, `MatchmakingPresentationTest.kt`, `ArenaDestroyTowerTest.kt`.
- Documentación: este registro, `docs/protocolo.md`, `docs/especificacion.md`, `docs/progreso.md`, `docs/diario-ia.md` y `bitacora.md`.

## Repetir con la nueva APK en los dos móviles

1. Instalar la misma APK en ambos, conservando dos cuentas distintas.
2. Online: buscar, jugar hasta el final y comenzar otra partida. La cola debe quedar libre también después de muerte súbita.
3. Local: desplegar repetidamente las dos tropas de cada mazo desde ambos lados. Revisar recarga, monedas y que desaparezca el bloqueo pendiente sin mensajes técnicos.
4. Comparar movimiento y reloj online, primero con pocas tropas y después con varias tropas y torres.
5. Desconectar al cliente: aviso en los dos, anfitrión jugable, cliente sin acciones y resíncronización actual al volver. Repetir pérdida del anfitrión y plazo de 30 segundos del cliente.
6. Acabar con ambos muros vivos y vidas diferentes: cartel, filtro rojo, reducción visible, vencedor correcto y cuatro cifras de vida en resultados.
7. Solicitar amistad desde una cuenta nueva o que todavía no sea amiga; denegar, reenviar y aceptar desde la otra. Verificar que aparece en ambos directorios. Las amistades existentes no vuelven a generar solicitud.
8. «Jugar juntos»: los dos eligen Misma Wi-Fi; repetir eligiendo Internet. No mezclar opciones.
9. Comprobar la pantalla de acceso restaurada y dejar la app visible sin tocarla en Inicio, Cofre, Cartas, Amigos, Perfil y partida: la pantalla debe permanecer encendida. Al salir de la app se recupera el comportamiento normal de Android.

## Resultado final automatizado

- Compilación debug y APK de instrumentación: correctas.
- 80 pruebas Node del Worker/motor: superadas.
- 32 pruebas JVM Android: superadas.
- 6 pruebas Node del puente LAN: superadas.
- 11 casos instrumentados distintos: superados en ejecuciones dirigidas (dos de transporte/solitario y nueve de presentación/render/resultados). No se declara ejecutada la suite instrumentada completa del proyecto.
- La nueva prueba visual requirió corregir su reloj de animación, consultar el árbol no fusionado y suministrar saldo al escenario. Sin saldo se dibujaba correctamente el filtro de falta de monedas incluso al acabar la recarga; no era un fallo de la recarga de producción.
- Primer despliegue correctivo: e1537450-b8d0-4765-8b3f-59853d9cb922; la usuaria confirmó el emparejamiento online.
- Despliegue final de esta revisión: a8c7c9bc-288e-4187-bdce-bf2283e16a48. Salud pública comprobada: online-recovery-2026-12-12.1, balance fort-rush-2026-12-12.1.
- Permanecen pendientes las comprobaciones físicas de la lista anterior con la nueva APK. No se asigna un FPS ni una latencia medidos en los teléfonos porque no se han medido desde aquí.
