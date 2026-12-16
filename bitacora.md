# FortRush · Bitácora de desarrollo con IA

**Actualizada el 16 de diciembre de 2026.**

FortRush es un juego Android de defensa de torres 1v1 con cartas. Los dos jugadores comparten un camino generado para cada partida. En LAN, uno de los dispositivos ejecuta la simulación autoritativa con el motor JavaScript original. El interruptor **Online** elige si **Jugar** busca en Internet o en la red local. **Modo solitario** permite jugar contra **Enemigo bot**.

Esta bitácora recoge los prompts con una decisión, un requisito o un resultado de pruebas. Los mensajes de continuidad se agrupan con su tarea. Las fechas proceden de los adjuntos, el diario técnico y el historial de Git. Cuando solo consta la fecha del trabajo o de su documentación, se indica como fecha de referencia. Los resúmenes están parafraseados salvo los fragmentos entre comillas.

## 12–20 de noviembre · Proyecto, arena y generación de mapas

| Fecha de referencia | Prompt o decisión de la usuaria | Trabajo y evidencia |
| --- | --- | --- |
| 12/11/2026 | El documento de planificación v0.8 definía el proyecto. El archivo original se aportó el 23/11 para actualizarlo. | Inicio del proyecto Android en `6ed56c5`. |
| 13–17/11/2026 | La base de trabajo incorporó pantallas, perfil, apodo y emparejamiento autenticado. No consta la fecha de cada prompt de esta etapa. | Primeras pantallas y navegación. Perfil y apodos en `db5138a`. Integración de Cloudflare el 17/11 en `aad0aec`. |
| 18/11/2026 · diario | Dejar espacio para las cartas y dar a cada jugador su propia perspectiva. La arena debe cambiar por partida, la muralla debe cruzar la pantalla y la puerta debe poder caer. Añadir una prueba con bot para usar una sola cuenta. | Puertas separadas de la muralla, arena de prueba local y primeras variaciones del mapa. |
| 18/11/2026 · diario | Muralla continua, castillos más grandes y huecos junto al camino. Distribución irregular con giro de 180° para que ambos jugadores tengan las mismas oportunidades. | Primera versión con cuatro huecos por jugador, simetría y validación de 50 semillas. |
| 18–19/11/2026 · diario | Reservar zonas sin huecos en el centro y cerca de murallas y castillos. Cada plataforma debe tocar un corredor invisible ligeramente más ancho que el camino. Revisar el fondo gris del sprite de piedra. | Validación de distancia y zonas excluidas. Se preparó una pieza de muralla sin la sombra gris exterior. |
| 19/11/2026 · diario | Al abrir la partida con bot en Android Studio, la app se cerraba. Investigar desde el proyecto que se ejecuta en el emulador. | Logcat señaló un fallo al no reunir cuatro candidatos. Se añadió una disposición de respaldo válida en esa versión. |
| 19–20/11/2026 · Git | Primero leer el generador y explicar sus datos. Después crear `generateMap(seed, config)` con PRNG sembrado, arquetipos, spline, validación geométrica, huecos con cobertura y simetría. Añadir decoración por semilla, geometría completa desde el servidor, visor de 12 semillas y pruebas de 1.000 semillas. Trabajar por pasos y preservar la simulación. | Camino y visor (`8905133`), huecos y cobertura (`8616479`), selección equilibrada (`554e614`), decoración (`9975275`) e integración (`eace59f`). |
| 20/11/2026 · captura de Cloudflare | Comprobar si el Worker recibe los cambios de GitHub. Revisar qué poner en la configuración de conexión y qué probar desde el bot o con otra persona. | La usuaria vinculó `TheIza/FortRush` con `main` y después confirmó que Cloudflare generaba el despliegue. |

## 20–26 de noviembre · Cartas, combate y primera beta

| Fecha de referencia | Prompt o decisión de la usuaria | Trabajo y evidencia |
| --- | --- | --- |
| 20/11/2026 · Git | Eliminar los huecos premium. Los huecos rivales deben seguir visibles sin reaccionar al toque. Mantener el número de huecos y verificar que el mapa es aleatorio. Exigir al menos 99 % de caminos distintos, cuatro formas por encima de 5 % y menos de 2 % de respaldo. | Eliminación de premium (`0329987`), estadísticas (`ae170d6`) y selección propia (`e252a42`). El generador v2 usa siete huecos por jugador. |
| 20–22/11/2026 · Git | Conectar las cartas de torre con arrastre, vista previa, alcance real y alternativa de tocar carta y hueco. Validar propiedad, ocupación, saldo, fase, espera y acciones duplicadas en el servidor. Reservar 32 dp laterales y ajustar curvas para conservar variedad. | Margen y distribución (`3c7c83d`), construcción Android (`9d0127d`) y validación del Worker (`53956f7`). |
| 22–24/11/2026 · implementación | Confirmación de balance: 150 monedas iniciales, 5 por segundo, flechas 100, cañón 130 y espera de construcción 0 segundos. | Balance versionado compartido en `901d2b0`. La especificación consolidada incluye el aumento a 10 por segundo en el último minuto. |
| 22/11/2026 · captura y Git | Hacer las torres más pequeñas y permitir comprobarlas en el modo bot. Conservar su proporción para evitar que parezcan aplastadas. | Tamaño reducido (`8d051cb`) y construcción en modo local (`d612c9a`). La consulta posterior sobre medidas y previsualización no tiene fecha de envío confirmada. |
| 23/11/2026 · adjuntos | Actualizar el documento de planificación con el estado del juego. Guardar la nueva especificación en Markdown y continuar según sus pasos. | [Especificación consolidada](docs/especificacion.md), con 22 decisiones de producto y plan de tareas. El documento de planificación inicial llevaba fecha de 12/11. |
| 24/11/2026 · capturas | Trabajar en la copia del proyecto de Android Studio. Los cambios que debían desplegarse en Cloudflare tenían que llegar a `main`, la rama conectada al Worker. Terminar las pruebas y dejar una partida jugable para beta. | Prueba con dos identidades (`4aadec7`), cola y preparación (`b0da81d`) y combate inicial (`63ebc9c`). La usuaria confirmó el despliegue del balance desde el panel de Cloudflare. |
| 24–25/11/2026 · capturas | Dos cuentas se quedaban en cola, incluso mostrando posición 2. Revisar conexión, formación de parejas y transición a partida. | Arreglo de emparejamiento en `1cf8f02` y registro de despliegue en `d8e0241`. |
| 25/11/2026 · diario | Mostrar el apodo rival, ampliar su avatar y las barras de vida, dar margen inferior y revisar por qué la victoria por rendición no sumaba monedas. Investigar la fluidez y apuntar avatares seleccionables como mejora futura. | Cambios de nombre, recompensas persistentes y suavizado en el modo online de esa etapa. El encargo de avatares personalizables quedó anotado para más adelante. |
| 25–26/11/2026 · capturas | Las tropas causaban daño pero sus imágenes no aparecían. Revisar qué había cambiado desde la primera versión, y corregir el reintento que mostraba `ALREADY_CONNECTED`. | Dibujo basado en posiciones autoritativas, tratamiento de la conexión anterior y regresión de presencia/movimiento de tropas. |
| 26/11/2026 · capturas | Frenar a las tropas ante un muro vivo, corregir la franja gris de la piedra y suavizar los movimientos sin cargar más al servidor. Quitar el texto sobre las cartas y revisar errores `IOException`, `closed` y `EOFException`. | Ajustes del bloqueo y la interpolación (`435f22d`). Limpieza del panel y diagnóstico WebSocket (`2a7ed06`). |

## 27–30 de noviembre · Multijugador LAN y pruebas

| Fecha de referencia | Prompt o decisión de la usuaria | Trabajo y evidencia |
| --- | --- | --- |
| 27/11/2026 · adjuntos | Diagnosticar y planificar el traslado a LAN sin editar código. Limitar lecturas repetidas, dejar registro y comparar arquitecturas. Tras el diagnóstico, profundizar en QuickJS frente a Kotlin, equivalencia, escenarios, consumo y las 30 decisiones acordadas. | Plan con fases y puntos de validación. Se separó el motor reutilizable de su integración con el Worker. |
| 27/11/2026 · Git | Autorizar solo los prototipos de riesgo. Probar NSD, WebSockets, Android, APK release y funcionamiento sin Internet. Ejecutar el JavaScript original y compararlo con Node. Preservar cambios locales y preparar respaldo. Si muere el proceso del host, cancelar sin premio. Después de 30 s, conservar los resultados definitivos que no pudieron entregarse. | Prototipos en `1aa4c64`. Se preparó el registro de pruebas físicas y se mantuvo el punto de control previo a la integración. |
| 27/11/2026 · Git | Cambio de requisitos: conservar Cloudflare para el futuro online. Trabajar primero en LAN, sin fallback a Cloudflare. Conservar Firebase, Firestore y la API de apodos. Diseñar la sincronización de recompensas offline de forma idempotente y aplazar su implementación. | Plan y criterios actualizados en `3712011`. |
| 27/11/2026 · registro físico | Reporte con hotspot: móvil como host y emulador como cliente funciona. En sentido contrario se obtiene `EHOSTUNREACH`. QuickJS y Node coinciden en los casos probados en ambos equipos. Avanzar con NSD, WebSockets y QuickJS sin adaptar producción a la red virtual del emulador. | Registro y análisis en [pruebas físicas](DOCUMENTACION/MIGRACION_LAN/REGISTRO_PRUEBAS_FISICAS.md). Protocolo y pruebas de paridad ampliadas en `8e3356f`. |
| 27–29/11/2026 · fase documentada | Autorizar matchmaking LAN real desde **Jugar**. Elegir host automáticamente por ID menor, reservar y confirmar en ambos lados, impedir misma cuenta y parejas dobles, permitir salas independientes, buscar indefinidamente y avisar a los 30 s. Detenerse antes del combate. | Integración de NSD, Ktor CIO/WebSocket, reglas de reserva y confirmación de preparación. |
| 29/11/2026 · diagnóstico | Dos cuentas ven «posición 1/2» y nunca se preparan. Rastrear qué repositorio usa el botón, Cloudflare, NSD, puertos, WebSocket, reservas, estados, excepciones y versión de la APK. Añadir Logcat. | En el [diagnóstico de cola](DOCUMENTACION/MIGRACION_LAN/DIAGNOSTICO_COLA_2026-11-29.md) se documentó que la APK abierta incluía solo matchmaking online. La compilación LAN corrigió también la resolución NSD. |
| 29/11/2026 · registro físico | La usuaria confirmó que la APK diagnóstica encontró rival, mostró su apodo e inició la cuenta atrás entre móvil y emulador por router. Autorizó integrar el combate LAN completo con QuickJS, mapa y estado del anfitrión, snapshots y cambios incrementales. | [Integración de combate LAN](DOCUMENTACION/MIGRACION_LAN/COMBATE_LAN.md). Se verificó una partida completa con un cliente de pruebas y la recuperación del resultado desde el host. |
| 29–30/11/2026 · fase documentada | La usuaria informó **27 pruebas manuales: 18 superadas y 9 fallidas**. Investigar tropas que cruzan muros, diferencia de relojes, retraso de toques y rendimiento con carga. Analizar la defensa con muchas torres y reservar cambios de jugabilidad para una autorización posterior. | Se ajustó la parada a la posición real de la puerta, se separó la simulación del envío y se midió el rendimiento con 40 tropas y 14 torres. [Informe de estabilidad](DOCUMENTACION/MIGRACION_LAN/ESTABILIDAD_LAN.md). |
| 29–30/11/2026 · fase documentada | Confirmar desconexiones: el anfitrión sigue jugando si se va el cliente. El cliente intenta volver hasta 30 s y recibe el estado actual o el resultado persistido, sin reenviar acciones antiguas. Si el host pierde el estado, cancelar sin recompensas, salvo resultado definitivo. | Reconexión con snapshot completo, bloqueo de acciones del invitado durante el corte y recuperación del resultado. Sin migración de host. |
| 30/11/2026 · diario | Como no podía instalar la APK en móviles, renombrar el modo bot a **Campo de entrenamiento** y usar el mismo combate que el 1v1. Registrar qué pruebas seguían haciendo falta en red. | Entrenamiento conectado al motor QuickJS compartido. Se probaron acciones de ambos lados, venta y rendición. [Campo de entrenamiento](DOCUMENTACION/MIGRACION_LAN/CAMPO_ENTRENAMIENTO.md). |

## 30 de noviembre–1 de diciembre · Ajustes visuales y balance

| Fecha de referencia | Prompt o decisión de la usuaria | Trabajo y evidencia |
| --- | --- | --- |
| 30/11/2026 · capturas | Investigar tirones en bot y comprobar si afectan al 1v1. Demostrar aleatoriedad de mapas. Hacer continuas las murallas y dejar libre el paso detrás de las puertas. Mostrar **Destruir** junto a una torre propia con una sola pulsación. Corregir precios y recortar el rey detrás del marco. | El tiempo mediano por fotograma bajó de 300 a 32 ms en la muestra del emulador. 1.000 caminos distintos de 1.000, cinco formas y cero respaldos. Precios del catálogo: Espadachín 45, Escudero 55, Flechas 100, Cañón 130. [Pruebas y mediciones](DOCUMENTACION/MIGRACION_LAN/AJUSTES_ARENA.md). |
| 30/11/2026 · captura y diario | Bajar el panel rival para separarlo de la barra de Android. «Hay que bajar la vida del castillo y el muro a la mitad». | Se verificó el margen en el emulador y la vida completa de ambos bandos: muro 250 y castillo 200. El daño de tropas se conservó. |
| 30/11/2026 · capturas | Corregir los marcos con escudo en todas las pantallas donde aparecen: menos alargados, sin brillo encima y con textos centrados. El castillo propio debe verse por delante de la puerta en su misma posición. | Marco común para emparejamiento, entrenamiento y apodos. Se verificaron visualmente la cuenta atrás y el orden de dibujo del castillo propio. |
| 30/11/2026 · captura | Rediseñar **Jugar** en amarillo con inspiración en Clash Royale. | Botón dorado propio, más compacto y con relieve. En el emulador se comprobó que seguía abriendo la búsqueda LAN. |
| 30/11/2026 · captura. Verificación el 01/12/2026 | «Esa franja roja del camino continúala por todo el camino enemigo». | Al seleccionar una carta de tropa, el rojo cubre el tramo central y todo el recorrido rival, con verde en el tramo propio. Verificado en entrenamiento en el emulador. Compilación debug y 28 pruebas unitarias superadas. |
| 01/12/2026 · solicitud | Crear `bitacora.md` para el repositorio de GitHub con los prompts, las fechas y el trabajo realizado. | Se creó esta bitácora en la raíz y se referenciaron Git, adjuntos y documentos de validación. |
| 01/12/2026 · solicitud | Mantener la bitácora al día a medida que se mejora el juego. | Se añadió al flujo del proyecto el registro de los encargos, fechas, cambios y pruebas relevantes. |

| 01/12/2026 · solicitud | Crear tipos de mapa con caminos visiblemente diferentes, pasar a 4 o 5 huecos por jugador y conservar una copia de la versión anterior. | Cinco trazados nuevos y simetría de 180°. Las 1.000 semillas dieron caminos distintos, cero respaldos y más de 100 distribuciones de huecos por familia. Se guardó la APK previa y una copia verificada de los archivos afectados. |

| 01/12/2026 · solicitud | Ocultar Destruir al tocar otra parte del mapa y evaluar qué falta en la jugabilidad. | El cierre al tocar el camino o el terreno pasó la prueba en emulador. La simulación en cinco familias mostró que una defensa ya montada mantiene el muro casi intacto. Se propuso reforzar el papel del escudero en ataques coordinados. |

| 01/12/2026 · solicitud | Dar al escudero un papel más claro y mostrar en el menú una ficha al tocar cada carta. | Reducción constante del 30 % contra flechas y fichas con los datos del balance real. Las cuatro fichas pasaron la prueba del emulador. En el ensayo de defensa montada, el ataque coordinado derribó 2 de 5 muros, frente a 0 antes. |

| 01/12/2026 · captura y solicitud | Usar el escudo aportado como logo, cambiar el fondo y mejorar la barra inferior. | Escudo en el icono Android, la bienvenida y la cabecera. Fondo azul noche y tres pestañas etiquetadas con selección dorada. Se revisó Inicio, Cartas y Perfil en el emulador. |

| 01/12/2026 · solicitudes y captura | Volver al fondo verde original y retirar el logo de la cabecera de Inicio. | Se reutilizaron los PNG originales de los menús y se retiró el escudo señalado. La barra nueva y el icono Android se conservan. Se comprobó Inicio en el emulador. |

| 01/12/2026 · solicitud | Añadir dos tropas, dos torres y un selector de cuatro cartas siguiendo la estética del juego. | Se añadieron Ariete, Exploradores, Escarcha y Balista. El mazo guardado se aplica al entrenamiento y al 1v1 LAN. Pasaron las pruebas del editor, la mano en arena, el bot y una partida LAN con invitado de pruebas. |

| 01/12/2026 · reporte | El mazo editado desaparecía al volver a Inicio y no se usaba contra el bot. | El editor guarda automáticamente los mazos válidos. Se comprobó el mazo al entrar y volver al editor, y un despliegue de Exploradores contra el bot. |

| 01/12/2026 · solicitud | Ejecutar al menos 100 casos, comprobar cierres y salidas de partidas y evaluar un modo online independiente en Cloudflare. | 112 casos ejecutados. 112 superados, 0 fallidos y 0 omitidos. Se midió QuickJS y se verificó la variedad de mapas. El Worker público responde con un balance anterior y el prototipo admite una única partida activa. [Informe y matriz](DOCUMENTACION/QA_2026-12-01.md). |

| 01/12/2026 · solicitud | Igualar online y LAN, conservar un solo duelo simultáneo y añadir en Inicio un interruptor Online para decidir qué abre «Jugar». Dejar la comprobación de reconexión y recompensas para después. | Inicio, búsqueda y arena muestran el modo. Cloudflare se actualizó al mismo balance y generador, valida el mazo guardado y usa las mismas puertas de los muros. Pasaron 62 pruebas del Worker, 5 del motor LAN, 28 unitarias de Android y 14 en el emulador. La APK entró en la cola real, abrió el bot con Online activado y buscó en LAN al apagarlo. |

| 11/12/2026 · solicitud | Implementar la reconexión online y ejecutar las comprobaciones necesarias. | Android vuelve automáticamente a la misma partida. El Worker conserva plazos individuales de 30 segundos, mantiene el combate y permite recuperar el resultado. Se probaron un corte real con dos WebSocket locales, el regreso a la arena y la recuperación del resultado. |

| 11/12/2026 · solicitud | Añadir regalos diarios de siete días, cofres de 150 monedas con cinco copias y mejoras que se apliquen en entrenamiento, LAN y online. | Inicio ofrece el regalo diario, el cofre tiene su propia pestaña y cada ficha muestra copias, nivel y bonificaciones. El saldo y la colección se guardan en Firestore. Se verificaron el cargo único y los niveles por jugador. |

| 11/12/2026 · solicitud y capturas | Mejorar la ficha y el cofre animado, mover Cofre al primer lugar de la barra y retirar el texto sobre la acumulación de copias. | La ficha reúne la ilustración, las estadísticas con bonificación y el progreso. El cofre tiene herrajes, madera y cerradura nuevos, con los premios junto al dibujo. |

| 11/12/2026 · solicitudes | Escalonar las copias necesarias para mejorar hasta nivel 5 y revisar el despliegue de Exploradores o la carta de la derecha. | La mejora cuesta 5, 10, 15 o 20 copias según el nivel. Al seleccionar una tropa, un toque válido en el camino tiene prioridad sobre los huecos de torre cercanos. |

## Estado al cierre de esta bitácora

- **Campo de entrenamiento.** Disponible en la compilación local para probar con una sola cuenta. Comparte las reglas y la arena con LAN.
- **LAN.** Se comprobó el emparejamiento por router entre móvil y emulador. En pruebas con el emulador y un cliente WebSocket se comprobó una partida completa, la resincronización y la recuperación del resultado. Quedan por validar dos móviles físicos, hotspot sin Internet y el rendimiento visual del invitado bajo carga.
- **Online.** Se activa desde Inicio. Mantiene una sola partida activa, valida el mazo y recupera la sesión y el resultado al volver a conectar. Queda comprobar un duelo entre dos cuentas de Firebase desde redes distintas, con corte de red y abono real de la recompensa.
- **Cuentas.** Se mantienen Firebase, Firestore y la API de apodos. La sincronización de recompensas LAN sigue pendiente.
- **Progresión.** Las monedas del perfil abren cofres y los niveles cuestan entre 5 y 20 copias, hasta nivel 5. Online carga los niveles de Firebase. Entrenamiento y LAN los aplican con el motor compartido.
- **Git.** El historial contiene los commits iniciales y los prototipos LAN. Las últimas fases LAN y los ajustes de interfaz también tienen cambios en la copia local de Android Studio. Una prueba local o una APK debug no equivale a una publicación en GitHub.

[Diario técnico](docs/diario-ia.md) · [Registro de progreso](docs/progreso.md) · [Protocolo de partidas](docs/protocolo.md) · [Criterios LAN](DOCUMENTACION/MIGRACION_LAN/CRITERIOS_ACEPTACION_MODO_LAN.md)


## 11 de diciembre · Campo de entrenamiento y Amigos

| Fecha de referencia | Prompt o decisión de la usuaria | Trabajo y evidencia |
| --- | --- | --- |
| 11/12/2026 | Revisar el modo bot, investigar las tropas que parecen inmóviles y esperar autorización antes de corregir. | Partida completa hasta derrota natural en el emulador. Se observó avance y parada para atacar el muro. Se comprobó el recorte fijo de las animaciones y que el bot puede esperar por una torre aunque pueda pagar una tropa. Queda pendiente reproducir el caso concreto y acordar los arreglos. |
| 11/12/2026 | Añadir amigos por código y jugar con ellos en Online o Local. Sustituir el engranaje de Inicio por el icono de una persona y poner «Añadir amigo» como botón. | Pantalla de Amigos, alta recíproca y duelos con selección mutua. APK debug instalada en el emulador y Worker publicado. Se verificaron el acceso, la obtención del código y el rechazo del código propio. Queda la prueba de los dos modos con dos cuentas. |


## 11 de diciembre · Corrección del Campo de entrenamiento

| Fecha de referencia | Prompt o decisión de la usuaria | Trabajo y evidencia |
| --- | --- | --- |
| 11/12/2026 | Hacer visible el ataque de las tropas, permitir que el bot despliegue una tropa si aún no puede pagar la torre y probarlo en entrenamiento. | La arena muestra una embestida breve con destello en los golpes del motor. El bot envió Exploradores con 50 monedas y siguió construyendo cuando pudo. Pasaron 18 pruebas del motor, 28 de Android JVM y una instrumentada. La APK mostró golpes contra el muro en el emulador. La partida pasiva terminó en derrota tras 110,1 s de observación y volvió a Inicio en el mismo proceso, con el saldo del perfil igual y sin nuevos cierres fatales registrados. |


## 11 de diciembre · Pruebas de Amigos

Se pidió añadir un amigo por código con dos cuentas y comprobar un duelo Local y otro Online.

- Alta por código: dos perfiles de prueba en Firestore simulado aparecen en ambas listas tras una sola alta. Se verificaron repetición idempotente, rechazo de código propio y separación de la búsqueda general.
- Local: dos Android emulados con identidades de prueba se descubrieron por NSD, confirmaron la reserva y recibieron el mismo identificador de partida, la cuenta atrás completa, tropas de ambos lados y la victoria/derrota correspondientes al rendirse uno. 2/2 ejecuciones instrumentadas en la prueba final. Con un invitado por WebSocket de diagnóstico se confirmó además el rechazo de una pareja incorrecta.
- Online: dos perfiles de prueba completaron el flujo del código del Worker en Node con Firestore simulado. Vieron el mismo mapa, desplegaron por ambos lados y recibieron el resultado tras rendición. Pasaron 18 pruebas de regresión de perfiles y partidas. El endpoint público de salud confirmó `online-friends-2026-12-11.1`.
- Incidencia de pruebas: dos instancias del mismo AVD tenían la misma dirección Wi-Fi (`10.0.2.16`). En un intento inicial entre dos AVD con IP diferentes se detectó por NSD al anfitrión, pero su WebSocket devolvía `Connection refused` mientras el tercer emulador duplicado seguía activo. Con la Wi-Fi del duplicado aislada temporalmente se completó el duelo. Restauré esa Wi-Fi al terminar.
- Pendiente: alta y partidas a través de la pantalla Amigos con dos sesiones de Google reales. La segunda sesión requiere inicio de sesión y Firebase rechazó la creación de una cuenta temporal (`ADMIN_ONLY_OPERATION`). Queda también la prueba Local entre dispositivos físicos.


## 11 de diciembre · Cofre de madera

| Fecha de referencia | Prompt o decisión de la usuaria | Trabajo y evidencia |
| --- | --- | --- |
| 11/12/2026 | Rediseñar la vista del cofre siguiendo la captura con marco dorado, cinta, luz y pedestal. | Se redibujaron el panel y el cofre en Compose sobre el fondo verde existente. La cinta muestra «Cofre de madera · Nivel 1» y el mostrador indica cinco cartas. Se compiló la APK, se revisó el cofre en la app del emulador y pasaron cuatro pruebas instrumentadas, incluida la apertura con cinco copias simuladas. |


## 11/12/2026 — Cofre sin cinta

Se retiró la cinta «Cofre de madera · Nivel 1» de ProgressionScreen.kt por indicación de la usuaria. La APK debug compiló y se instaló en el emulador.


## 11 de diciembre · Animación del cofre y contador

La usuaria pidió suavizar la apertura y mover el indicador de cinco cartas. La tapa se abre con aceleración y frenado progresivos y las cartas aparecen escalonadas. «×5 cartas» se muestra debajo del botón Abrir. Se instaló la APK en el emulador y pasaron las cuatro pruebas de progresión, incluida la posición del contador y la apertura con cinco copias simuladas.


## 11 de diciembre · Modo 1 jugador, resultado y torres

Se pidió renombrar el entrenamiento y su rival, separar la vida de los castillos en el resultado, y centrar y ordenar las torres solapadas. El acceso y el HUD muestran «Modo 1 jugador» y «Enemigo bot». El resultado muestra dos líneas, «Tu castillo» y «Castillo enemigo». Las torres usan sus imágenes a resolución de pantalla, con altura normalizada y la torre más cercana dibujada delante. Pasaron 9 pruebas instrumentadas y se verificó una rendición desde la APK en el emulador.


## 11/12/2026 — Modo solitario

La usuaria pidió renombrar «Modo 1 jugador» a «Modo solitario». Se actualizaron el botón de Inicio, la preparación de partida, la etiqueta del HUD y las referencias de las pruebas de interfaz.


## 11/12/2026 — Bases de torres, cartas y cofres sin conexión

La usuaria precisó que la base de cada torre debía quedar centrada en el hueco y que las ilustraciones de las cartas podían sobresalir por arriba. Después pidió retirar el error técnico de red y abrir cofres sin Wi-Fi.

Las torres se anclan por el centro de su huella al 90 % de la altura de la imagen, con ajuste horizontal para Flechas y Balista. Las ilustraciones de las torres en la mano se suben 8 dp. Se revisaron las capturas de las cuatro torres en ambos lados del mapa.

Los cofres guardan el saldo, las aperturas preparadas por el servidor y las compras pendientes por cuenta. Las aperturas se sincronizan con el mismo identificador y las mismas cartas. Las comprobaciones del servidor evitan cobros duplicados y saldo insuficiente. Ante un cambio de saldo desde otro dispositivo se revierte la compra que el servidor rechaza. Los errores de conexión se traducen a mensajes del juego.

Pasaron 6 pruebas del servidor, 9 pruebas instrumentadas de regresión, una comprobación visual de torres en dos orientaciones y una prueba de interfaz con Wi-Fi y datos apagados. La prueba sin red usó saldo y aperturas previamente preparados como datos de prueba. La API se publicó en Cloudflare y la APK debug se instaló en el emulador habitual.

La prueba con la cuenta real no pudo descargar las aperturas porque el emulador no resolvía nombres de Internet. Sigue pendiente completar esa comprobación contra el servicio publicado. Se requiere una primera conexión para guardar el perfil y las aperturas disponibles.


## 11/12/2026 — DNS y sincronización real de cofres

La usuaria pidió corregir el DNS del emulador, verificar la apertura offline con su cuenta y reiniciar la animación cada vez que se pulsa Abrir.

Windows resolvía y alcanzaba el Worker, mientras la Wi-Fi virtual fallaba al resolver los nombres. Se reiniciaron los emuladores y el servicio de red compartido, y se arrancó el emulador habitual con el DNS comprobado del router. Después resolvió y alcanzó Google y Cloudflare por Wi-Fi.

Se abrieron dos cofres reales de 150 monedas con la cuenta activa del emulador, con Wi-Fi y datos desactivados. En la primera prueba se cerró y abrió la app antes de recuperar Internet. En la segunda se dejó la pantalla del cofre abierta. Ambas conservaron exactamente las cartas y el coste al sincronizarse. El saldo pasó de 2.150 a 2.000 y después a 1.850. Se confirmaron diez copias y cero compras pendientes.

Cada apertura tiene ahora un contador visual independiente de las cartas recibidas. La animación se reinicia incluso si dos cofres entregan las mismas cartas. Pasaron siete pruebas de Android, incluida esa regresión. Se añadió también la escucha de recuperación de Internet para iniciar la sincronización con la app abierta. La APK debug quedó instalada.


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
