# Plan de migración y estabilización del modo LAN

> Actualización de estabilidad: la política de desconexión de este documento histórico se sustituye por la de ESTABILIDAD_LAN.md. El anfitrión continúa el combate cuando el invitado pierde la conexión, con 30 s de espera solo en el cliente.

**Estado (27/11/2026):** la usuaria considera superados provisionalmente WebSockets, NSD y QuickJS. El diseño de protocolo y matchmaking automático está autorizado. La implementación funcional LAN todavía no ha comenzado. La prueba entre dos móviles físicos sigue siendo obligatoria.

## Objetivo

Terminar primero una modalidad 1v1 local, jugable sin Internet cuando la sesión autenticada y los datos necesarios ya estén disponibles. Un teléfono será host autoritativo y el otro cliente, en la misma Wi‑Fi o punto de acceso. Cloudflare no interviene en búsqueda, combate, reloj ni tráfico de partida. No hay fallback automático a Internet.

## Límites confirmados

- Conservar Cloudflare, Firebase, Firestore y la API actual de cuenta/apodos. Cloudflare seguirá sirviendo al futuro online y a las funciones actuales; la sincronización de recompensas LAN será postpartida, nunca tráfico de la sesión.
- Mantener **Jugar**, la sala de espera y la interfaz; no añadir selector de modos.
- Reutilizar el motor/balance JavaScript existente con QuickJS si la paridad extendida continúa pasando; reutilizar mapas/modelos/UI donde tenga sentido. No duplicar ni alterar reglas.
- Matchmaking local indefinido; aviso informativo al pasar 30 s; timeouts solo para operaciones/reservas/carga individuales. Cancelación y segundo plano siguen las decisiones originales.
- Preparación: ambos dispositivos deben cargar y confirmar antes del inicio; conservar el límite confirmado de carga.
- Host mantiene el estado autoritativo en memoria; desconexión pausa todo y permite hasta 30 s de reconexión. Si Android mata el proceso y se pierde el estado, cancelar sin premio; sin migración de host ni persistencia de ticks.
- Resultado definitivo y recompensa pendiente se guardan de forma persistente y no se borran a los 30 s. Firestore no acepta escrituras arbitrarias desde el APK.
- Mantener cambios en rama `codex/`; preservar cambios locales y validar en cada puerta antes de avanzar.

## Fases y puntos de validación

### 0. Prototipos de riesgo — parcialmente superada

**Resultados reportados:** móvil físico host → emulador/PC cliente por hotspot funciona; emulador/PC host → móvil cliente falla con `EHOSTUNREACH`; QuickJS coincide con Node en móvil físico y emulador para los casos ejecutados originalmente. La causa probable del error es la ruta/NAT virtual del emulador; no cambiar arquitectura de producción por ello.

**Pendiente obligatorio:** dos móviles físicos, misma Wi‑Fi y hotspot, ambos sentidos. Solo hay un móvil físico disponible. Ver `REGISTRO_PRUEBAS_FISICAS.md`.

**Comprobaciones ahora:** matriz automática ampliada de seis escenarios deterministas Node↔QuickJS, determinismo repetido, APK Release e instrumentación emulador. Medir CPU/memoria en el móvil físico cuando sea posible.

**Puerta:** el avance actual es solo provisional. No declarar LAN estable ni cerrar aceptación antes de la prueba móvil↔móvil en ambos sentidos.

### 1. Diseño del protocolo y matchmaking — autorizado/en curso

Diseño en `PROTOCOLO_Y_MATCHMAKING.md`. Define anuncio NSD, búsqueda simultánea, compatibilidad, identidad separada, misma cuenta, elección automática de host por comparación canónica del ID aleatorio de instancia, reserva, handshake mutuo, mensajes y secuencias, snapshots/deltas, segundo plano y recuperación.

**Salida:** protocolo y matriz de estados revisados; la integración a producción permanece pendiente.

### 2. Integración de transporte y matchmaking LAN

- Integrar una biblioteca WebSocket mantenida en lugar del codec manual de laboratorio.
- NSD publica y descubre en paralelo sin hacer visibles datos personales en anuncios.
- Al pulsar Jugar se busca automáticamente; no pedir IP, código, host ni crear/unirse manualmente.
- Intentos concurrentes no reservan dos veces; cuatro jugadores pueden formar dos parejas, el impar sigue buscando, candidatos incompatibles se ignoran, fallo libera reserva y continúa.
- Host menor según ID canónico, fijo durante la partida; ambos confirman rol/partida.
- Cancelar durante espera retira el anuncio y sale; durante preparación se cancela ese intento y el otro vuelve a la búsqueda conservando su antigüedad local.
- Prueba: 2, 3 y 4 jugadores simulados y físicos; misma cuenta en dos dispositivos; versiones incompatibles; cancelación; segundo plano; redes restringidas.

**Puerta:** el matchmaking funciona varias veces seguidas entre dos móviles físicos, y casos automatizados cubren 4 jugadores sin contaminación cruzada de salas.

### 3. Inicio y motor autoritativo

- Host genera mapa/estado inicial y los envía completos; no arrancar recursos, temporizador ni combate hasta recibir READY de ambos.
- Host ejecuta motor compartido QuickJS; acciones host/cliente pasan por la misma validación y `actionId` idempotente.
- Cliente solo presenta estado. Añadir snapshots inicial, periódico y post-reconexión más deltas secuenciados; la frecuencia se mide, no se elige arbitrariamente.
- Gaps o baseSequence incorrecta solicitan snapshot y aplican resincronización atómicamente.
- Usar reloj monotónico del host. Interpolación visual separada del estado.

**Puerta:** paridad extendida, partida completa replicada, acciones repetidas/rechazadas, versiones compatibles y pruebas de secuencia.

### 4. Desconexiones y ciclo de vida

Pérdida efectiva de cualquiera pausa motor, monedas, combate y temporizador; bloquea y no encola acciones. Reconectar automáticamente al mismo `matchId`, validar participantes, restaurar snapshot, esperar ACK de ambos y reanudar dentro de 30 s. No ampliar el plazo. Si el host perdió proceso/estado, cancelar sin premio. En segundo plano aplicar reglas originales y cancelar búsqueda real, liberando NSD/socket. Sin migración de host.

**Puerta:** desconexiones host/cliente, pantalla bloqueada/cambio de app, reanudación/no reanudación y muerte de proceso probadas en dispositivos.

### 5. Resultados y recompensas pendientes

- Antes de comunicar final, persistir resultado definitivo; 30 s es el intento inmediato, no expiración.
- Guardar recibo por cuenta y `matchId` en almacenamiento local durable; retenerlo ante cierre, reinicio y falta de Internet hasta ACK.
- No gastar monedas pendientes. Partida cancelada por pérdida irrecuperable de estado no concede monedas.
- Reutilizar la transacción/ledger idempotente existente en el Worker detrás de una ruta autenticada nueva: esa ruta de recepción LAN no existe hoy.
- Validar participantes, sesión, contenido, idempotencia y política contra falsificación/colusión. Firebase Auth identifica quién sube el recibo, no prueba que una partida LAN ocurrió; definir política antes de acreditar. No abrir reglas de Firestore ni aceptar saldos escritos por el cliente.
- Sync posterior cuando vuelve Internet. Cloudflare no participa en la sesión LAN.

**Puerta:** offline→pendiente→reinicio→online→ACK; reintento, respuesta perdida y duplicado dejan un solo abono. Validación de seguridad y política de confianza aprobadas antes de habilitar monedas.

### 6. Estabilidad y aceptación

Pruebas de duración, red intermitente, routers/hotspots, permiso, diferentes Android, rendimiento del host, muchas tropas/torres, memoria/batería, recursos liberados y regresión visual. Todos los criterios de `CRITERIOS_ACEPTACION_MODO_LAN.md` deben tener evidencia. La validación dos móviles físicos no se sustituye con emulador.

### Futuro online (fuera de alcance)

Conservar Cloudflare existente. No desarrollar selector ni funciones online nuevas. Un plan de convivencia online separado requiere autorización después de estabilizar LAN.

## Prioridades con plazo limitado

Priorizar prueba física, búsqueda/handshake automático, partida completa con host autoritativo, acciones idempotentes, desconexión/reconexión, resultado durable y seguridad del saldo. Recortar cosmética/extras antes que pruebas reales y regresiones.
