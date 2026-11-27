# Plan de migración y estabilización del modo LAN

**Estado:** plan actualizado; migración funcional todavía no iniciada. Los prototipos A/B están aislados en `lan-prototype`. No modificar el modo online ni desplegar cambios de Cloudflare como parte del trabajo LAN.

## Objetivo

Terminar primero una modalidad 1v1 local, jugable sin Internet cuando la sesión autenticada y los datos necesarios ya estén disponibles. Un teléfono es host autoritativo; el otro se conecta en la misma Wi‑Fi o punto de acceso. Cloudflare no interviene en búsqueda, combate, reloj ni mensajes de la partida. No hay fallback automático a Internet.

## Límites fijos

- Conservar Cloudflare, Firebase, Firestore y la API de cuenta/apodos.
- Mantener el botón **Jugar** y la UI actual con orientación LAN; no agregar selector de modos.
- Reutilizar el motor JS y balance existentes si las pruebas QuickJS siguen siendo fiables; compartir modelos/componentes cuando evite duplicación real.
- No reescribir balance ni jugabilidad fuera de necesidades de transporte/host LAN.
- Host guarda la simulación autoritativa en memoria. Si el proceso host muere y el estado se pierde, cancelar la partida sin premio. Reconexión de 30 s solo mientras ese host y estado sobreviven.
- No escribir cada tick en almacenamiento. Sí persistir el resultado definitivo/recompensa pendiente en ambos clientes y conservarla más allá de 30 s hasta confirmación.
- Matchmaking sin límite total. Mostrar aviso a los 30 s sin cancelar ni reiniciar búsqueda; timeouts aplican a operaciones/conexiones/reservas individuales.
- Sin cambios de backend Firebase o reglas de seguridad sin autorización previa.

## Fases y puertas de entrada

### 0. Validar prototipos físicos (actual)
- Probar NSD + WebSocket en 2 Android reales: misma Wi‑Fi, Wi‑Fi sin Internet y hotspot.
- Probar permiso de red local concedido/denegado, cambios de pantalla y reconexión de transporte.
- Probar motor QuickJS en un teléfono real con varias trazas y medida de duración/memoria.
- **Salida:** informe con modelos/Android, pasos, resultado, logs y problemas. No avanzar si NSD o socket son inestables en una red objetivo.

### 1. Diseño de sesiones y protocolo LAN
- Separar el transporte LAN del cliente online existente; evitar modificarlo.
- Definir descubrimiento, creación/unión de sala, identidad, autoridad del host, protocolo versionado, mensajes duplicados, desconexión/reconexión y cierre.
- Definir qué información local cacheada permite abrir y jugar offline.
- Confirmar política para cancelar sin premio cuando se pierde el proceso host.
- **Salida:** protocolo y matriz de estados revisados antes de integrarlos en UI.

### 2. Host, descubrimiento y matchmaking local
- Integrar biblioteca WebSocket mantenida en lugar del codec manual de laboratorio.
- NSD anunciar/buscar anfitrión; jugador crea o se une de forma clara.
- Búsqueda continúa hasta cancelar; mensaje informativo a los 30 s no altera la cola.
- No llamadas Worker durante matchmaking LAN. Botón Jugar permanece y entra al flujo LAN.
- **Salida:** dos teléfonos completan varias sesiones solo en red local, incluido sin Internet.

### 3. Sesión y combate
- Host ejecuta el motor común; cliente envía acciones y recibe snapshots/eventos autoritativos.
- Sincronizar secuencias y reloj de forma que un paquete perdido/duplicado no aplique acciones dos veces.
- Medir la frecuencia y tamaño del tráfico; interpolar presentación en cliente sin cambiar decisiones de combate.
- Reconectar al mismo host durante 30 s si conserva estado; si se pierde proceso/estado, terminar sin premio.
- **Salida:** partida completa repetible con latencia, pérdida temporal y reconexión ensayadas.

### 4. Resultados y recompensas diferidas
- Guardar resultado final localmente de forma duradera, clave `matchId`; no eliminarlo al vencer 30 s.
- Estudiar/definir ruta autenticada de sincronización en el Worker existente que invoque la liquidación Firestore transaccional y ledger por partida.
- La API actual no expone una ruta LAN para resultados; `settleMatchProfiles` es interna. No aceptar escritura de saldo desde Android.
- Antes de liquidar, validar identidad, formato, jugador, resultado y política de recibos. Analizar explícitamente que clientes pueden falsificar o coludir en LAN: Firebase Auth prueba identidad, no que la partida ocurriera. No aprobar seguridad por el mero uso del ledger.
- Reintentar hasta ACK definitivo; ledger idempotente evita abonos repetidos si se perdió la respuesta de una transacción ya aplicada.
- **Salida:** prueba de offline→pendiente→online→liquidado, reintentos, respuesta perdida y resultado duplicado; saldo se abona una sola vez.

### 5. Estabilidad y aceptación LAN
- Prueba física prolongada en routers/hotspots y múltiples dispositivos; permiso denegado/recuperado; Wi‑Fi intermitente; host en background; proceso host terminado; app cliente reiniciada.
- Evaluar calentamiento, batería, memoria, coste de QuickJS y registros comprensibles.
- Completar criterios en `CRITERIOS_ACEPTACION_MODO_LAN.md` antes de declarar el modo LAN terminado.

### 6. Futuro online (fuera del alcance actual)

Cloudflare online se conserva sin modificaciones de esta migración. No desarrollar ahora selector, fallback ni nuevas funciones online. Tras estabilizar LAN, requerirá autorización y un plan propio de convivencia entre transportes.

## Prioridades si el plazo aprieta

Primero: conectar dos dispositivos, jugar de principio a fin, autoridad/acciones duplicadas, cancelación y reconexión, persistencia/recuperación segura de resultados y batería/red real. Recortar mejoras cosméticas y extras antes que validaciones de seguridad y pruebas físicas.
