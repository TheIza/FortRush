# Criterios de aceptación — modo local LAN

**Objetivo de este documento:** condiciones que deben cumplirse antes de llamar terminado al modo LAN. El prototipo de laboratorio actual no cumple todavía este conjunto; varios criterios requieren implementación y pruebas físicas.

**Avance reportado (27/11/2026):** se considera provisionalmente viable avanzar con NSD, WebSockets y QuickJS. El motor tiene seis trazas deterministas comparadas Node↔QuickJS en Release y el loopback WebSocket pasó en emulador. PC/emulador host→móvil cliente falló EHOSTUNREACH; al invertir roles funcionó. La prueba dos móviles físicos sigue pendiente obligatoria; por tanto los criterios LAN físicos no se marcan como superados.

## A. Red local y aislamiento

- [ ] Dos dispositivos Android compatibles se descubren mediante NSD en la misma Wi‑Fi.
- [ ] Funciona conectado a un punto de acceso móvil, con tráfico local y sin depender de salida a Internet.
- [ ] Si hay sesión y datos necesarios disponibles, se puede iniciar y terminar una partida con Internet desconectado.
- [ ] La app solicita y explica el permiso de red local requerido por la versión de Android; denegarlo muestra una explicación/reintento claro, no un crash.
- [ ] La búsqueda LAN usa solo transporte local. No llama a Cloudflare para matchmaking/combate ni cambia automáticamente al online si LAN falla.
- [ ] Router con aislamiento de clientes, permiso denegado y redes incompatibles producen estado explicativo y cancelable.
- [ ] Probar en al menos dos versiones/modelos Android disponibles y registrar el resultado. El emulador, por sí solo, no satisface esta condición.

## B. Emparejamiento y sesión

- [ ] El botón **Jugar** conduce al modo LAN; no aparece un selector de modalidades en este alcance.
- [ ] Un jugador puede ser host y otro unirse; identidades/jugadores no se mezclan con otras sesiones.
- [ ] La búsqueda no vence ni se reinicia por cumplir 30 s; aparece un aviso informativo y Cancelar sigue funcionando.
- [ ] Una acción válida produce el mismo resultado autoritativo para ambos dispositivos; mensajes repetidos no duplican acciones.
- [ ] Solo el host ejecuta decisiones de combate, temporizador, victoria y resultado. El cliente dibuja/suaviza estados sin cambiar reglas.
- [ ] Al perder al invitado, el host sigue avanzando reloj, monedas, tropas, ataques y resultado, y puede ejecutar sus propias acciones.
- [ ] El invitado muestra que perdió contacto con el anfitrión y un único plazo de 30 s desde la detección, sin reinicio por cada intento. Se bloquean y descartan acciones pendientes.
- [ ] Si el host conserva el estado, la reconexión entrega el snapshot actual completo, confirmado por secuencia. El host conserva la autoridad.
- [ ] Si vence el plazo o se pierde el estado autoritativo, el invitado cancela sin recompensas. Si ya hay resultado definitivo, se conserva y se recupera por el canal local cuando canjea su comprobante.
- [ ] Un corte de red y un proceso anfitrión destruido se prueban por separado. No hay migración de host ni segunda simulación autoritativa.
- [ ] Con muro intacto, ambos bandos se detienen ante la puerta dibujada y la dañan. Tras destruirla pueden alcanzar el castillo.
- [ ] Seleccionar cartas responde localmente, y una partida a 40 tropas y 14 torres sigue mostrando tiempos y entidades coherentes en ambos equipos. Registrar tiempos de motor, tamaño de paquetes, latencia visual y condiciones del dispositivo.
- [ ] Si Android elimina el proceso host y se pierde el estado, la partida se cancela y nadie gana monedas. No se finge recuperación del combate.
- [ ] No se guarda la simulación completa por tick ni se promete reanudar después de la muerte del host.

## C. Motor, rendimiento y consistencia

- [ ] QuickJS ejecuta los módulos de motor y balance compartidos; no hay una segunda implementación de las reglas.
- [ ] Pruebas diferenciales comparan resultados/eventos Android y Node para casos de tropas, torres, monedas, temporizador, muerte súbita, victoria/empate y acciones inválidas.
- [ ] La misma semilla/estado/acciones produce el mismo resultado serializado en Android y Node para los casos cubiertos.
- [ ] Medir en dispositivo real el tiempo de simulación, memoria, estabilidad y consumo durante partidas prolongadas; fijar umbrales antes de cerrar este criterio.
- [ ] Interpolación/presentación cliente no altera el estado autoritativo ni el balance.

## D. Resultados y monedas

- [ ] El resultado final y la recompensa pendiente quedan guardados en almacenamiento local duradero con un `matchId` estable.
- [ ] El plazo de 30 s es solo el intento inmediato de entrega; el registro pendiente no se borra al cumplirlo, reiniciar la app ni quedarse sin Internet.
- [ ] La sincronización se ejecuta después de la partida cuando vuelve Internet y usa la infraestructura Cloudflare conservada; Cloudflare no participa en la sesión LAN.
- [ ] Firestore sigue bloqueando escrituras directas del cliente y no se incluyen credenciales administrativas en la APK.
- [ ] El Worker valida Firebase Auth, esquema, participantes, resultado y su política contra abuso antes de usar la transacción existente.
- [ ] `ResultadosPartida/{matchId}`/ledger hace idempotente el reintento: una respuesta perdida seguida de reenvío no abona monedas dos veces.
- [ ] Pruebas: ambos dispositivos sincronizan, solo uno vuelve a tener Internet, reintento, resultado duplicado, UID no participante, contenido malformado, y Firestore caído.
- [ ] La política sobre resultados LAN falsificados/colusión queda explícita. Dos clientes offline no pueden demostrar al servidor que el combate ocurrió; Firebase Auth solo prueba la identidad. No declarar recompensas LAN seguras hasta resolver esta limitación.

## E. Convivencia y alcance

- [ ] El código/configuración online Cloudflare, Firebase, Firestore, perfiles y apodos se conserva.
- [ ] LAN y online usan transportes separados; componentes y motor se comparten donde sea seguro, sin abstraer/refactorizar de más.
- [ ] No hay fallback automático LAN→Cloudflare ni dependencia de red externa para matchmaking, combate, temporizador o snapshots LAN.
- [ ] No se cambian UI, balance o jugabilidad fuera de los cambios necesarios para LAN.
- [ ] No se incorpora selector de modalidades ni nuevas funcionalidades online.
- [ ] La documentación registra pruebas reales, dispositivos/redes, errores, decisiones y limitaciones; no se marca como probado lo que no se ejecutó.
