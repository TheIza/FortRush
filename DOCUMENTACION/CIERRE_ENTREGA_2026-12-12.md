# FortRush · Revisión de cierre para la entrega

Fecha: 12/12/2026. La usuaria indica que entrega el trabajo mañana, 13/12/2026. Se priorizan correcciones concretas y las funciones ya solicitadas; no se añaden nuevas modalidades, tropas ni cambios de balance.

## Resultados manuales recibidos

La usuaria confirmó en dos móviles: emparejamiento online y segunda partida consecutiva; apodos y cuenta atrás; despliegues online sin cobros duplicados; movimiento y temporizador online con varias tropas/torres; emparejamiento local; filtro radial de recarga y falta de monedas; construcción y destrucción de torres; tropas detenidas ante muros; rendición, victoria/derrota y muerte súbita; cuatro vidas en resultados; solicitudes aceptadas y denegadas; jugar con amigos en Local y Online; modo solitario; pantalla despierta; acceso antiguo restaurado.

Fallos pendientes comunicados: lentitud del menú al cambiar de pestaña, bloqueo breve de tropas cerca del muro y aviso de desconexión que solo aparecía en uno de los móviles. Pidió Online inicialmente activado y monedas en solitario.

## Correcciones aplicadas

1. **Menú y pestañas.** Las imágenes originales se decodifican en IO y se comparten mediante una caché con límite de memoria. Cambiar de pestaña no vuelve a decodificar una imagen que sigue en caché. Se conserva la resolución original y las vistas previas de Android Studio. La preparación de cofres por red deja de depender de cada cambio de pestaña.
2. **Modo inicial.** Online se activa en una nueva instancia de la app. El jugador puede desactivarlo para jugar Local durante esa sesión. Modo solitario sigue siendo independiente.
3. **Despliegue de tropas.** Un snapshot podía llegar después del último refresco del reloj de la interfaz. Comparar una recarga cero con una edad negativa bloqueaba una carta lista hasta el siguiente refresco. El toque ahora usa el tiempo actual y una edad no negativa. No se añadió ninguna prohibición cerca del muro ni se modificó la zona válida del motor.
4. **Desconexión.** Se añadió latido de aplicación y respuesta en ambos sentidos. El host detecta la ausencia de respuesta en unos cuatro segundos; el cliente conserva su detección de falta de mensajes y reconexión. Al perder Wi-Fi, una sesión preparada deja de cancelar la tarea que debe reconectarla: cierra el enlace y entra en recuperación. El combate autoritativo continúa según lo acordado, con aviso en ambos lados y sin mostrar roles al jugador. El cliente no reproduce acciones antiguas al volver. No se cambia el plazo de 30 segundos, ni se implementa migración de host.
5. **Solitario con monedas.** Se aplican las recompensas existentes: victoria 250, empate 100, derrota 0. No se modifican las estadísticas de partidas online. El móvil conserva un registro de comandos del motor al terminar; queda persistido antes de mostrar el resultado y se envía al recuperar conexión. El servidor reconstruye la partida con el motor compartido, contrasta decisiones del bot y niveles disponibles, calcula el premio y lo abona mediante un recibo transaccional. No acepta una cantidad de monedas ni un ganador declarados por Android. Reintentar el mismo resultado no vuelve a cobrar ni a abonar.

El motor LAN común pasó a `server/cloudflare-poc/src/lan-engine.mjs` y Gradle lo empaqueta en Android junto al motor y balance originales. No hay dos implementaciones del combate. La reconstrucción del servidor se usa después de terminar para verificar el premio; la partida solitaria continúa ejecutándose en Android y funciona sin Internet. El saldo del perfil se confirma al sincronizar, no se inventa un saldo remoto mientras el móvil está desconectado.

LAN usa protocolo **6**: es necesario instalar la APK nueva en los dos móviles. No se toca la elección del host, NSD, las reservas ni el botón de Jugar con amigos.

## Pruebas ejecutadas realmente

- 83 casos del servidor: motor, mapas, economía, matchmaking, amigos, reconexión, perfil, cofres, progresión y verificación solitaria. Superados.
- 34 casos JVM Android: superados. Incluyen el reloj de recarga adelantado respecto a la interfaz, el límite de recarga y la interpolación online.
- 6 casos Node del puente LAN: superados.
- Se ejecutó la suite instrumentada completa de la app. La primera pasada tuvo tres fallos: una prueba nueva devolvía un entero en lugar de `Unit` y dos pruebas antiguas seguían exigiendo los textos retirados de acceso/cola. Corregidas esas pruebas, se repitieron sus clases y las nuevas comprobaciones de entrega: diez casos dirigidos superados. Entre las ejecuciones quedaron **38 casos instrumentados distintos superados**, no se presenta la primera pasada como totalmente verde.
- El cliente silencioso mantiene abierto el WebSocket pero deja de responder: el host muestra aviso, sigue avanzando tiempo y puede desplegar tropas después de detectarlo.
- Se corta un enlace real Ktor, se despliega desde el host durante la desconexión y se recupera mediante un snapshot actual. El cliente ve esas tropas y no ejecuta una acción antigua que se introdujo antes de reconectar.
- Se extrajo una grabación de QuickJS de una partida solitaria Android y el verificador Node la reconstruyó correctamente. Las pruebas del perfil verifican abono de una victoria, reintento sin duplicados, rechazo de conflicto y derrota sin premio.
- La cola de resultados solitarios persiste al recrear su almacén, no duplica el mismo ID y elimina lo confirmado.

Las pruebas instrumentadas emplean cuentas/datos de prueba locales. El abono de monedas se ha probado contra el emulador de Firestore del test, no se declara comprobada una victoria remunerada con la cuenta real de la usuaria.

## Mediciones

Medición aislada en el emulador, imagen de fondo original de 1080 × 2400:

- Cinco decodificaciones: 506,16 ms en total, unos 101,23 ms por acceso.
- Cien accesos a la misma imagen compartida: 485,25 ms en total, unos 4,85 ms por acceso, incluyendo el cambio de hilo de la función de carga.
- Se verificó que se reutiliza el mismo objeto bitmap y conserva sus dimensiones. No es una medición de FPS ni de latencia de pestañas en los teléfonos.

Prueba QuickJS sintética en el mismo emulador (200 muestras por carga):

| Tropas totales | Torres totales | Tick medio | P95 | Máximo |
|---:|---:|---:|---:|---:|
| 2 | 0 | 0,72 ms | 1,32 ms | 2,06 ms |
| 20 | 6 | 2,37 ms | 3,62 ms | 12,58 ms |
| 40 | 10 | 18,11 ms | 60,13 ms | 138,31 ms |

La carga máxima conserva 20 tropas por jugador. Los picos del emulador no se atribuyen automáticamente a los móviles físicos. No se redujeron tropas, animaciones ni calidad para mejorar estas cifras.

## Estado del servicio y de Git

Servidor de recompensas publicado: **4d5baf1e-32fd-4a44-a9fe-52327e0d8fa0**. Salud pública correcta; enviar un resultado sin autenticación devuelve 401. Se conservan Cloudflare, Firebase y Firestore; no se cambian reglas ni planes de pago. La validación solitaria usa un objeto separado del lobby online y no amplía el número de partidas online simultáneas.

Se trabaja en la copia de Android Studio y en main, como pidió la usuaria. Copia de restauración y registros en `staging/segunda-beta-2026-12-12` del espacio de Codex, fuera de Git. Se conserva el ajuste local previo del emulador.

## Comprobación mínima pendiente en los dos móviles

1. Instalar la APK final en ambos. Comprobar Online activado al abrir.
2. Cambiar varias veces entre Inicio, Cofre, Cartas y Perfil: reacción y aspecto correctos.
3. Local: desplegar inmediatamente al seleccionar una tropa, también cerca del muro propio y desde los dos móviles.
4. Desconectar uno unos segundos: aviso en los dos, combate autoritativo activo y recuperación del estado actual al volver. Repetir desconectando el otro móvil. No hace falta identificar ni mostrar los roles.
5. Ganar una partida solitaria con Internet y comprobar +250 monedas y persistencia al volver a Inicio/reabrir. Una partida terminada offline debe quedar pendiente y sincronizar al volver Internet, sin duplicados.

Queda pendiente repetir desconexiones superiores a 30 segundos en dispositivos físicos, tal como indicó la usuaria. También conviene comprobar una partida solitaria terminada después de enviar la app al fondo: el verificador limita los huecos grandes entre ticks y no se declara validado ese escenario.

## Mejoras pequeñas propuestas, no implementadas

- Aplicar el nuevo icono elegido por la usuaria, manteniendo el fondo verde.
- Mostrar la versión instalada dentro de Perfil, útil para distinguir APK durante la presentación.
- Añadir un pequeño indicador de solicitudes nuevas en el botón Amigos.

No son necesarias para ampliar la jugabilidad de la entrega. Con el plazo indicado, se recomienda no añadir nuevas tropas, modos, habilidades ni sistemas; priorizar la prueba mínima anterior y conservar capturas de la partida y el resultado.

Corrección de entrega adicional: la URL predeterminada de compilación pasa del servidor local del emulador al Worker publicado. Se mantienen los overrides de local.properties, sin modificar ese archivo ni incluir secretos. Así una copia nueva del repositorio no apunta por defecto a localhost.
