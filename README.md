# FortRush

Juego Android de defensa de torres 1 contra 1 con cartas, desarrollado con Kotlin y Jetpack Compose. Cada partida comparte un camino aleatorio y simétrico, dos bases y cuatro o cinco huecos de torre por jugador.

## Jugar

- **Online:** activado inicialmente. Pulsa **Jugar** para buscar rival por Internet. El servicio admite una partida online simultánea.
- **Local:** desactiva Online y conecta los dos móviles a la misma Wi-Fi o punto de acceso. Ambos pulsan **Jugar**; no eligen manualmente anfitrión. Puede funcionar sin Internet si ya están disponibles la sesión y los datos de las cuentas.
- **Modo solitario:** juega contra **Enemigo bot** con el mismo motor y reglas de combate. Funciona sin otra persona y sin Internet. Las recompensas de perfil se confirman al sincronizar: victoria 250 monedas, empate 100 y derrota 0.
- **Amigos:** comparte tu código, acepta la solicitud y elige **Jugar juntos**. Ambos deben seleccionar la misma opción: misma Wi-Fi o Internet.

Es necesario instalar la misma APK en los dos dispositivos. La versión de entrega usa el protocolo LAN 6. El primer acceso a Google y la preparación del perfil requieren Internet.

## Durante la partida

Selecciona una tropa y toca el camino en tu mitad. Para construir, selecciona una torre y toca un hueco propio libre, o arrastra la carta hasta él. La recarga se muestra con un filtro gris radial. Toca una torre propia para destruirla y recuperar la devolución prevista.

El muro protege el castillo. Las tropas se detienen ante un muro vivo y lo atacan antes de poder atravesarlo. La partida dura cuatro minutos; si no termina por castillo destruido o rendición, se resuelve por muerte súbita. El motor decide el resultado.

El mazo tiene cuatro cartas elegidas del catálogo. Las monedas del perfil permiten abrir cofres y mejorar cartas; son distintas de las monedas disponibles dentro de cada batalla.

## Tecnología y comprobaciones

LAN y solitario ejecutan el motor JavaScript original en Android mediante QuickJS. Online usa Cloudflare Workers y Durable Objects. Firebase y Firestore mantienen identidad y progreso. No se utilizan servicios de pago.

La APK se entrega por separado. El registro de cierre distingue las pruebas automáticas, los resultados comunicados por la usuaria y lo pendiente de comprobar en dispositivos físicos.

- [Revisión de cierre y pruebas](DOCUMENTACION/CIERRE_ENTREGA_2026-12-12.md)
- [Bitácora de prompts y decisiones](bitacora.md)
- [Especificación del juego](docs/especificacion.md)
- [Progreso técnico](docs/progreso.md)
- [Protocolo de comunicación](docs/protocolo.md)

El proyecto apunta al Worker publicado por defecto. Las propiedades locales pueden sobrescribir las URLs durante el desarrollo; no se incluyen credenciales privadas de servidor.
