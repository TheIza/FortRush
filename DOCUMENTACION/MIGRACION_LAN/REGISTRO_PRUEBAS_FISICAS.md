# Registro de pruebas físicas LAN

**Fecha de reporte:** 27 de noviembre de 2026. Estos resultados los realizó e informó la usuaria; no son pruebas ejecutadas por Codex.

| Prueba | Resultado reportado | Estado |
|---|---|---|
| PC/emulador como host; móvil físico como cliente, mediante hotspot | Falla con `EHOSTUNREACH` | Fallida en topología emulador↔móvil; no concluye fallo entre dos teléfonos |
| Móvil físico como host; PC/emulador como cliente, mediante hotspot | Conexión funciona | Superada en esta dirección |
| QuickJS/motor comparado con Node en el móvil físico | Equivalencia exacta | Superada para los casos probados antes de ampliar la matriz |
| QuickJS/motor comparado con Node en el emulador | Equivalencia exacta | Superada para los casos probados antes de ampliar la matriz |
| Dos móviles físicos reales comunicándose entre sí | No disponible: solo hay un móvil físico | Pendiente obligatoria |

## Diagnóstico de EHOSTUNREACH

La explicación más probable es la topología virtual del Android Emulator, no una limitación de la arquitectura LAN para dos móviles. El emulador mantiene una subred virtual/NAT propia (habitualmente `10.0.2.0/24`); la dirección que NSD anuncia o resuelve para el host emulado puede ser privada al emulador y no enrutable desde el móvil conectado al hotspot. La ruta de salida inversa sí puede funcionar: el emulador inicia una conexión saliente al móvil/host físico a través de la red de la PC, mientras que un móvil físico no puede abrir espontáneamente una conexión entrante a una IP interna detrás del NAT del emulador. Android documenta la subred virtual, su aislamiento respecto de las interfaces externas y las limitaciones de firewall/red del emulador ([network address space](https://developer.android.com/studio/run/emulator-networking-address), [interconexión de emuladores](https://developer.android.com/studio/run/emulator-networking-interconnect)).

Esto encaja con la asimetría observada y con `EHOSTUNREACH` (el cliente no tiene ruta hacia el host anunciado). No está demostrado todavía porque no se registró la IP/puerto resueltos por NSD ni una captura de ruta. No se cambia la arquitectura de producción por un problema de emulación. El emulador sirve para tests lógicos/loopback y motor; no es un sustituto de dos móviles para anunciar un servicio LAN accesible desde hardware externo.

En el prototipo actual el móvil físico con Android 17 y target 37 debe tener concedido `ACCESS_LOCAL_NETWORK`; Android bloquea sockets y NSD de red local para apps que targetean API 37 sin ese permiso ([permiso de red local de Android](https://developer.android.com/privacy-and-security/local-network-permission?hl=en)). Sin evidencia de denegación, no se atribuye este `EHOSTUNREACH` al permiso.

## Conclusión provisional

La usuaria considera suficiente esta evidencia para avanzar **provisionalmente** con WebSockets, NSD y QuickJS. Se acepta como avance de diseño/prototipado, no como aceptación final de LAN. La prueba física entre dos teléfonos, en Wi‑Fi y hotspot, sigue siendo obligatoria antes de cerrar la fase y antes de dar el modo por estable.

## Próxima prueba física obligatoria

Cuando haya acceso a un segundo Android:

1. Los dos teléfonos a la misma Wi‑Fi, con permiso LAN concedido: uno anuncia/host, el otro cliente. Validar NSD, handshake, mensajes en ambos sentidos y partida de prueba futura.
2. Repetir con un hotspot móvil y sin salida a Internet (manteniendo la red Wi‑Fi del hotspot activa).
3. Invertir los roles de host/cliente en ambas redes.
4. Registrar modelo, Android/API, tipo de red, permission state, dirección resuelta por NSD, error completo, y éxito/fallo de cada dirección.
5. No ocultar la asimetría: ambos sentidos deben pasar para aceptar el transporte.

## 29/11/2026 · Matchmaking con router Wi-Fi

La usuaria probó FortRush-LAN-diagnostico-2 entre un teléfono Android y un emulador conectados por una red Wi-Fi de router. Los dos se descubrieron automáticamente, mostraron el apodo rival, completaron la cuenta atrás y llegaron a «Conexión preparada». Prueba superada para esa combinación. Queda pendiente la validación con dos teléfonos físicos, mediante hotspot y con la red local activa pero sin Internet.

## Pruebas manuales del combate LAN

Resultado informado por la usuaria sobre la APK de combate: **27 pruebas, 18 superadas y 9 fallidas**. La usuaria confirmó matchmaking, mapa, economía, despliegue, construcción y venta, ataques, victoria, derrota, rendición y muerte súbita. Los fallos descritos fueron cruce visible de muros intactos y desincronización (invitado lento, retraso de aproximadamente 2 s en seleccionar, relojes distintos, animación entrecortada y degradación al sumar entidades). La defensa con muchas torres se comunicó como observación de jugabilidad. El mensaje no incluía fichas individuales para las 27 ejecuciones, por lo que no se asignaron identificadores, resultados por caso ni redes o dispositivos específicos que no se reportaron.
