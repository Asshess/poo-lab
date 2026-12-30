# PROMPT-F2 — Red cliente-servidor (F2)

Prompt de ejecución para **Claude (asistente, rol permanente de Senior Desarrollador de Videojuegos: profesional, crítico y realista)**, que hace de equipo completo: arquitectura, código, tests, UML y QA. El cliente final es la profesora de POO (UCAB) y el equipo de tres integrantes (el usuario es revisor, tester GUI y decisor). El estándar de calidad es el de `AGENTS.md`: POO bien aplicada (pilares y patrones solo donde resuelven un problema real), UML coherente con el código y producto funcionando. Ejecutar fase por fase, con checkpoint y **parada obligatoria** al final de cada fase hasta recibir el OK del usuario. Este documento es la fuente de verdad del encargo.

## 1. Contexto

| | |
|---|---|
| Repositorio | `poo-lab` (raíz), proyecto en `proyecto-final/`; remote `git@github.com:Asshess/poo-lab` |
| Rama de trabajo | **`feat/F2-red-cliente-servidor`** (se crea desde `feat/F1-nucleo-offline`, HEAD `d44757c`) |
| Stack | Java 21 (temurin, `JAVA_HOME=/home/ashes/tools/temurin-21`), Maven 3.9.16 (`/home/ashes/tools/apache-maven-3.9.16/bin/mvn`), libGDX 1.14.2 (solo `client`) |
| Módulos | `core` (dominio puro + paquete `net`) ← `server` (ahora sí se trabaja: servidor, sala, game loop, red); `core` ← `client` |
| Idiomas | Código y nombres en inglés; Javadoc, commits, docs y mensajes en español |
| Plan | `docs/plan/03` (tabla F2, líneas 71–100), `04` (red/hilos/snapshots), `15` (salas), `13` (LAN/Online), `14` (mapas), `10` (VPS), `01` (RF) |
| Decidido | `docs/decisiones.md` (manda sobre el plan si hay discrepancia) |

### Diagnóstico verificado (estado real, contrastado con el código el 22/12)

- **F1 COMPLETA (22/12):** `mvn verify` verde, **111 tests** (75 core + 6 server + 30 client). Build con **jacoco 0.8.16** (cobertura medida: core 90.9 %, server 59.2 %, client 32.3 % de instrucciones) y **SpotBugs 4.10.5.0** (effort Max, threshold Medium, filtros en `spotbugs-exclude.xml` con justificación por exclusión). `mvn verify` ya corre cobertura y SAST: **todo test y commit nuevo debe pasarlos**.
- **`core` listo para red:** `World` (constructor `World(WorldMap, Random)`; `tick(dt)`, `addHero`, `setMoveIntent`, `shoot`, `activateAbility`, `drainEvents`, `tileAt`/`placeTile`, `tryPlaceArtificialWall`, `tickCount`), paquetes `map` (`MapLoader`, `WorldMap` inmutable, `Tile` + 4 subtipos, `vault01` 31×19), `hero` (`Hero`, `HeroClass`, `HeroFactory`, `Shooter`/`Tank`/`Saboteur`), `ability` (`SpecialAbility` + 3 estrategias + `Cooldown`), `model` (`Vec2`, `Rect`, `Direction`, `Character` con `takeDamage`/`isAlive`/`hp`, `Projectile`), `rules.GameConfig` (balance), `event` (`HeroDamaged`, `AbilityUsed`, `BlockDestroyed`, `WallRejected`), `net.ProtocolException`. **`core` no importa `java.net` salvo en `net`** (regla del doc 04 §9).
- **`server` es solo el spike F0:** `ServerMain`, `spike.SpikeRelay`/`SpikeProtocol` (framing 4 bytes + UTF-8, tope 64 KB) y `SpikeClient`. El framing del spike confirma el esquema del protocolo final; en F2 el framing tipado se mueve a `core.net` y el spike se elimina (su test pasa al protocolo real).
- **`client`:** `LocalSession` (modo solo: 30 Hz con acumulador, `advance(dt, InputState)`, `drainEvents`), `GameView`, `CameraController`, `InputState`, `SfxSynth`/`WavWriter` (SFX sintetizados), `DesktopLauncher` + `LauncherConfig` (ya parsea `--host`/`--port`/`--name`), `dev.SfxGenerator`. El modo solo de F1 se **conserva** (pantalla Solo) y la red se añade como pantallas nuevas (Online / Alojar partida).
- **Verificación headless (probada en F0/F1):** Xvfb `:95` + `import -window root` (ImageMagick) + scan de píxeles en Python puro. Ventana del cliente: 768×448, título "Crystal Heist". UML: mmdc con config flat (`/tmp/opencode/mmdc-config.json`, `args:["--no-sandbox"]`, chromium de `~/.cache/puppeteer`).
- **VPS (`ashesvps`, tailscale `10.9.0.1`):** alcanzable desde esta máquina (verificado 22/12: puerto 22 OK). Regla de `decisiones.md`: conexión por IPv4 pública (no VPN); **no sudo dentro sin monitorear** (el usuario supervisa cada comando sudo); puerto `5555` provisional hasta la prueba de puertos del salón.
- **Prototipo de mapas:** `docs/plan/mapgen_prototype.py` es la especificación ejecutable del generador (31×19, Núcleo en (9,15), spawns/zonas fijos por posición de jugador, 3 estilos LABERINTO/ABIERTO/CRUCES con parámetros, tolerancias de justicia T_SPAWN_CORE=2 y T_CORE_ZONE=3, piso 55–85 %). El port a Java no debe producir los mismos mapas, sí pasar las mismas reglas (plan 14 §9: 300 semillas por estilo en CI).

## 2. Decisiones cerradas (no re-litigar)

1. **Alcance F2 (✅ 10/12):** la tabla F2 completa del plan 03 (2.1–2.13, 2.16–2.20) + tareas 2.14/2.15 del doc 13 (menú Online/LAN y roles de lobby). **Sin** el protocolo de salas de F3 (3.12–3.15): no hay `QuickPlay`/`CreateRoom`/`JoinRoom`/`ListRooms` ni lista de salas. En F2 existe **una sola sala pre-creada** al arrancar el servidor (esquema del modo LAN del doc 15 §5: `maxRooms = 1`, sin menú de salas, se entra al conectarse).
2. **Protocolo canónico (✅ 04/12):** los nombres y campos de mensajes canónicos viven en los docs 15 y 13; en la fase 1 se **reescribe `docs/plan/04` §4** para eliminar la duplicación (deja el framing, las reglas de snapshot y el enlace al canónico). `protocolVersion = 1` en `core.net.Protocol`; todo cambio de mensaje en F2 sube la versión y actualiza los docs.
3. **Jugabilidad en F2:** lo mismo que el modo solo de F1 pero a 3 jugadores en red: movimiento, disparo, habilidad, bloques destructibles y **daño entre jugadores** (`Character.takeDamage` único). **No** entran: cristales, Núcleo que genera, zonas con puntuación, muerte/respawn, guardias, bonus, victoria (todo F3). El Núcleo, las zonas y los marcadores de spawn se pintan como decoración (como en F1). Un héroe con HP 0 queda congelado (igual que en F1); el respawn es F3. `MatchEnd` **se define en el protocolo** (test de ida y vuelta) pero **no se envía** hasta F3.
4. **Mapa (✅ plan 14 §7):** el servidor genera el mapa y envía la cuadrícula completa en `MatchStart` (byte por casilla, 589 bytes) + semilla + estilo. Las fases 1–3 usan `vault01` (vía `MapLoader`); la fase 4 sustituye la fuente por el generador procedural (estilo elegible en el lobby por el anfitrión) con `FixedMapGenerator` como respaldo. El cliente nunca genera mapas.
5. **Suavizado del cliente (plan 04 §5):** interpolación de entidades remotas con buffer de **100 ms** (configurable hasta 200 ms) + **predicción del jugador local con reconciliación** (número de secuencia del `MoveIntent`). La predicción está recomendada por el plan; si al final resulta arriesgada se deja solo interpolación con buffer 150 ms y se anota en el informe (no es decisión del usuario).
6. **VPS (✅ 04/12 + 10/12):** primer despliegue en la fase 5 (tarea 2.10). JRE 21 headless, usuario `crystal` sin shell, servicio systemd `crystalheist`, `ufw` solo el puerto del juego, `deploy.sh` con la IP en variable de entorno `VPS_HOST` (**nunca la IP en el repo**). Puerto 5555 provisional. Todo sudo se ejecuta **monitoreado por el usuario**.
7. **Descubrimiento UDP (doc 13 §4.4):** **NO** entra en F2. La ruta manual (escribir IP y puerto) es obligatoria y suficiente; el descubrimiento es comodidad y se decide en F4 (o se recorta).
8. **Desconexiones (doc 04 §7):** en el lobby, el puesto se libera al instante; en partida, el héroe queda "dormido" (congelado, translúcido) **30 s** y luego se elimina; si todos se van, la partida termina y la sala vuelve a lobby. Un mensaje con tipo desconocido o longitud absurda → `ProtocolException` → se cierra **esa** conexión, el servidor sigue.
9. **Sala y anfitrión (doc 15 §3):** sala única pre-creada, **pública**, código de 4 letras (alfabeto sin I ni O) generado al arrancar el servidor; anfitrión = el primero que entra; si se va, el rol pasa al siguiente por orden de llegada; la sala se cierra a los 10 s de estar vacía (reloj inyectado, sin `sleep`); solo el anfitrión envía `ConfigureMatch` (estilo de mapa y modo); si no lo es → `ErrorMsg(NO_ERES_ANFITRION)`. Inicio: los 3 listos → cuenta 3-2-1 → `MatchStart` (sin botón de inicio).
10. **Límites de red (docs 04/10/15):** `TCP_NODELAY` y keep-alive en ambos lados; `Hello` obligatorio en 5 s; `Ping` cada 2 s y cierre si 10 s sin nada; máximo 16 conexiones totales (`SERVIDOR_LLENO`) y 6 por IP; máximo 64 KB por mensaje; límite de **60 mensajes/s** por conexión (el exceso se ignora, no se castiga).
11. **Modo por defecto (✅ 04/12):** FUN es el producto; la capa LEGACY (PDF exacto) se activa con interruptores apagados. En F2 el campo `mode` de `ConfigureMatch` existe y el anfitrión elige **Extracción** (el modo Supervivencia se elige pero no se implementa hasta F3/F4: si se elige, la partida corre igual y el informe lo anota).
12. **Branch y git:** rama `feat/F2-red-cliente-servidor` creada desde `feat/F1-nucleo-offline`; `main` intacta; push solo de la rama; commits `tipo(área): qué` en español; PR solo con aprobación del usuario.

## 3. Reglas duras (violación = bug, no preferencia)

**Arquitectura**

1. `client → core ← server`: los módulos `client` y `server` **nunca se importan entre sí**; solo hablan por el protocolo de `core.net`.
2. **El servidor manda:** el cliente envía intenciones (`MoveIntent` con bitmask y secuencia, `ShootIntent`, `AbilityIntent`); el servidor valida y simula. Daño, cooldowns, mapas y estado **nunca** se deciden en el cliente. El cliente jamás confía en coordenadas propias para el estado: el snapshot manda.
3. **Un hilo por sala:** solo el hilo de la `Room` toca su `World`. Los hilos de red solo meten comandos en la `inbox` (`ConcurrentLinkedQueue`) y leen de la `outbox`. **Nada de `synchronized` dentro de una sala** (si hace falta, el diseño está mal). `RoomManager` usa `ConcurrentHashMap` y un solo candado para operaciones atómicas (p. ej. tomar el último puesto).
4. **Reloj fijo:** game loop a 30 Hz con `dt = 1/30 s` y acumulador (esqueleto del doc 04 §3); snapshots a 20 Hz; `GameConfig` ya trae `TICK_RATE = 30` y `SNAPSHOT_RATE = 20`. En tests, reloj inyectado (nunca `Thread.sleep` en tests de dominio; en tests de integración de red sí se puede esperar con timeouts con tope).
5. **Determinismo:** `Random`/`Rng` con semilla inyectada; prohibido `Math.random()`. Ninguna decisión iterando `HashMap`/`HashSet`; `List`/`TreeMap`; `Collections.shuffle(lista, random)`.
6. **Protocolo binario con prefijo de longitud** (`DataInputStream`/`DataOutputStream`): `[int longitud][byte tipo][payload]`, tope 64 KB. **Prohibido `ObjectOutputStream`.** Mensajes = `record`. Todo mensaje lleva **test de ida y vuelta** (encode→decode→igualdad) y el codec rechaza tipo desconocido, longitud inválida y payload truncado con `ProtocolException`.
7. **Cero números mágicos de balance o de red:** valores en `GameConfig` (balance) o en `ServerConfig` (límites de red) con Javadoc y test que los use.
8. **Sin Singleton:** dependencias por constructor. `GameServer` tiene `start()`/`stop()` y un `ServerConfig` (tarea 2.12: reutilizable desde `EmbeddedServer` del cliente).
9. Todos los sockets y flujos se cierran en `finally` o `try-with-resources`. En libGDX, `dispose()` de texturas, sonidos y `SpriteBatch`.

**Estilo**

- Nombres en inglés; Javadoc, comentarios, commits y mensajes en español. Javadoc en clases públicas y API pública de `core`.
- Sin `System.out.println` en producción (log con `java.util.logging`).
- Métodos < ~30 líneas; una clase, una responsabilidad. Excepciones de dominio (`ProtocolException`, `LobbyFullException`...) en lugar de `RuntimeException` genérica. No tragar excepciones en silencio (un hilo de red que muere en silencio deja al cliente colgado).
- Respetar `.editorconfig`; diffs pequeños.
- **SpotBugs y jacoco corren en `mvn verify`:** un hallazgo nuevo se arregla o se excluye con justificación en `spotbugs-exclude.xml` (nunca se baja el umbral para que pase).

**Tests**

- JUnit 5. Dominio en `core/src/test/java` (sin libGDX); servidor en `server/src/test/java` (tests de integración con **clientes falsos sin gráficos** sobre sockets reales en puerto aleatorio); cliente: lo puro (interpolación, reconciliación, estado de sesión, input) se testea sin libGDX; lo que exija GL se verifica en vivo (Xvfb + pixel scan) con los puntos del DoD listados uno por uno.
- Regla 21/12: **todo lo que se escribe lleva test.**
- Un test de regla = un caso que la viola y otro que la cumple.
- Bug corregido → primero el test que lo reproduce (rojo), luego la corrección (verde); el mensaje nombra el caso concreto.

**Docs**

- Cada mensaje nuevo o modificado: actualizar `docs/plan/04` y `15` (y `13` si aplica), el test de ida y vuelta y `protocolVersion`.
- Si se cambia una clase pública, el UML de `docs/uml/` se actualiza (fase 6). Un diagrama que no coincide con el código cuenta como bug.
- `client.properties` en `.gitignore`; `client.properties.example` documenta los campos (host, puerto, clave) — la IP real del VPS no va al repo.

## 4. Mensajes del protocolo en F2 (canónico: docs 15 §6 + 04 §4 reescrito)

El conjunto exacto (la fase 1 lo codifica y lo documenta; esta tabla es el contrato):

| Dirección | Mensaje | Campos | Uso |
|---|---|---|---|
| C→S | `Hello` | `protocolVersion`, `name` (1–16: letras, números, espacio, `_`, `-`), `serverPassword` | Primer mensaje obligatorio (5 s) |
| S→C | `HelloAccepted` | `yourId` | Conexión aceptada |
| S→C | `RoomJoined` | `code`, `hostId`, `slot` (0–2 por orden de llegada) | Al conectar se entra en la sala única |
| S→C | `RoomUpdate` | `code`, `players[]` (`id`, `name`, `slot`, `heroClass` ó nulo, `ready`, `isHost`), `mapStyle`, `mode`, `state` | Cualquier cambio del lobby |
| C→S | `ChooseClass` | `heroClass` | Elegir clase en el lobby |
| C→S | `ReadyToggle` | `ready` | Marcar listo |
| C→S | `ConfigureMatch` | `mapStyle`, `mode` | **Solo el anfitrión**; si no → `NO_ERES_ANFITRION` |
| S→C | `MatchStart` | `seed`, `mapStyle`, `grid` (byte por casilla, `cols`×`rows`), spawns, Núcleo, zonas, `hostId` | El mapa lo genera el servidor (fase 4; antes, `vault01`) |
| C→S | `MoveIntent` | `directionMask` (bitmask 4 dirs), `sequence` | Movimiento (el servidor decide velocidad/muro) |
| C→S | `ShootIntent` | `direction` | Disparo primario |
| C→S | `AbilityIntent` | `directionMask` opcional | Habilidad |
| S→C | `Snapshot` | `tick`, `heroes[]` (`id`, `x`,`y` en décimas de casilla, `hp`, `alive`, `state` (activo/dormido/muerto), `heroClass`), `projectiles[]` (`id`, `x`,`y`, `direction`) | 20 Hz, posiciones **absolutas** |
| S→C | `GameEventMsg` | `eventType` + datos (ver `02` §6: `HeroDamaged`, `AbilityUsed`, `BlockDestroyed`, `WallRejected`...) | Efectos y sonido |
| S→C | `MatchEnd` | `winnerId` ó `NONE`, `stats` | **Definido y probado en F2; se envía en F3** |
| C→S | `Ping` | `timestamp` | Cada 2 s |
| S→C | `Pong` | `timestamp` (eco) | Latencia |
| C→S | `Leave` | — | Salir (lobby o partida) |
| S→C | `ErrorMsg` | `code` | `VERSION_INCOMPATIBLE`, `CLAVE_INCORRECTA`, `NOMBRE_INVALIDO`, `SERVIDOR_LLENO`, `NO_ERES_ANFITRION`, `DEMASIADAS_SOLICITUDES`, `SALA_EN_PARTIDA`, `SALA_LLENA` |

Notas: los códigos de error de salas múltiples (`SALA_NO_EXISTE`) se reservan para F3 pero pueden definirse ya si el enum es compartido; el `Snapshot` no lleva cristales/guardias/bonus (F3); el tile se codifica por su subtipo (4 valores) en un byte.

## 5. Fases, checkpoints y paradas obligatorias

Ejecutar fase por fase. Al terminar **cada** fase: checkpoint con la skill `cerrar-checkpoint` — `mvn -q verify` verde (tests + SpotBugs + jacoco), recorrido en vivo cuando haya cambio visible, informe en orden (qué quedó funcionando + cómo se verificó con cifras reales; bugs encontrados; qué debe hacer el usuario; decisiones pendientes), guardar estado en memoria y **PARADA OBLIGATORIA hasta el OK del usuario**. Lo que no se pudo comprobar se dice **SIN VERIFICAR**.

### Fase 1 — Protocolo binario en `core.net` (tarea 2.1 + parte de 2.11)

- `ve.ucab.crystalheist.net`: `Protocol` (`VERSION = 1`, `MAX_MESSAGE_BYTES = 64 * 1024`), `MessageType` (enum con los 18 mensajes de la sección 4), los mensajes como `record`, `MessageCodec` (estático: `write(Message, DataOutputStream)`, `read(DataInputStream)`; framing `[int longitud][byte tipo][payload]`; `read` devuelve `null` al EOF ordenado).
- Validaciones del codec: tipo desconocido, longitud negativa o > 64 KB, payload truncado → `ProtocolException` (con mensaje que indique qué falló).
- **Test de ida y vuelta de cada mensaje** (encode→decode→`equals`) en `core/src/test/java`; tests de rechazo (tipo desconocido, longitud absurda, truncado, `Hello` con nombre inválido).
- La lógica de validación de `Hello` (versión/clave/nombre) vive en una clase pura de `core.net` o `server` testable sin socket (p. ej. `HelloValidator`): version ≠ `Protocol.VERSION` → `VERSION_INCOMPATIBLE`; clave incorrecta → `CLAVE_INCORRECTA`; nombre inválido → `NOMBRE_INVALIDO`.
- **Documentación:** reescribir `docs/plan/04` §4 (framing + reglas de snapshot + tabla de mensajes de F2 + enlace a 15/13 como canónicos); actualizar `docs/plan/15` §6 si algún campo difiere; anotar en `docs/decisiones.md` que `protocolVersion = 1` se fijó en F2.
- **DoD fase 1:** todos los tests de ida y vuelta y de rechazo verdes en `core`; `mvn verify` verde; docs 04/15 actualizados y coherentes con el código (revisión línea por línea de la tabla de la sección 4 contra los `record`).

### Fase 2 — Servidor headless: sala, game loop, servidor (tareas 2.2, 2.3, 2.7, 2.20)

- `ve.ucab.crystalheist.server`: `ServerConfig` (port, password, `maxRooms = 1`, máx. conexiones 16/6 por IP, límite 60 msg/s, timeouts 5 s/10 s — valores con Javadoc), `GameServer` (`start()`/`stop()`, `ServerSocket`, hilo de accept, **un hilo lector por cliente** que mete comandos en la `inbox` de la sala, **un escritor por cliente** que drena la `outbox` (`BlockingQueue`, snapshots viejos se descartan si la cola se llena)), `RoomManager` (`ConcurrentHashMap`, candado único, sala única pre-creada con código de 4 letras, cierre a los 10 s de vacía con reloj inyectado), `Room` (hilo propio, `RoomState` OPEN/COUNTDOWN/IN_MATCH/FINISHED/CLOSED, `inbox` `ConcurrentLinkedQueue<RoomCommand>`), `MatchSession` (`World` + intenciones + `GameLoop`).
- `GameLoop`: 30 Hz, `dt = 1/30 s`, acumulador (esqueleto del doc 04 §3), reloj inyectable para tests; cada 33 ms (20 Hz) arma el `Snapshot` y lo envía a la `outbox` de cada jugador.
- Flujo lobby: `Hello` → `HelloAccepted` → auto-entrada en la sala → `RoomJoined` → `ChooseClass`/`ReadyToggle`/`ConfigureMatch` (anfitrión) → `RoomUpdate` a todos en cada cambio → **3 listos → COUNTDOWN 3-2-1 → `MatchStart`** (mapa `vault01` vía `MapLoader`; la cuadrícula se codifica en bytes).
- Desconexiones (2.7): `IOException` en el lector → se elimina al cliente; en lobby libera el puesto (y transfiere anfitrión si correspondía); en partida su héroe queda dormido 30 s (tick) y se elimina; si se van todos → FINISHED → sala vuelve a OPEN (cuenta nueva). Un cliente que envía basura → `ProtocolException` → solo se cierra esa conexión.
- **Tests:** (a) determinismo: `GameLoop` con reloj inyectado + semilla fija + misma secuencia de intenciones → dos `World` idénticos tick a tick; (b) integración con **3 clientes falsos sin gráficos** sobre sockets reales en puerto aleatorio: Hello→RoomJoined→clases→listos→MatchStart con la cuadrícula de `vault01`→`MoveIntent`→`Snapshot` con las posiciones esperadas→fin; (c) matar un cliente a mitad de partida: el servidor y los otros 2 siguen; (d) `Hello` con versión vieja / clave incorrecta / nombre inválido → `ErrorMsg` correcto y cierre; (e) 17ª conexión → `SERVIDOR_LLENO`; (f) sala vacía se cierra a los 10 s (reloj inyectado); (g) `ConfigureMatch` de no-anfitrión → `NO_ERES_ANFITRION`; (h) anfitrión que se va transfiere el rol al siguiente.
- El spike F0 (`spike.*`) se elimina al final de esta fase (su coverage de framing pasa al protocolo real).
- **DoD fase 2:** todos los tests de la lista verdes; `mvn verify` verde; **audit** de hilos: ningún `synchronized` dentro de `Room` (grep + lectura); `java -jar server/target/server.jar --port 5555` arranca headless y loguea (logging, no `println`) el código de sala y cada conexión/desconexión.

### Fase 3 — Cliente de red: lobby, interpolación, partida (tareas 2.4, 2.5, 2.6)

- `ve.ucab.crystalheist.client`: `NetSession` (máquina de estados CONNECTING → LOBBY → COUNTDOWN → MATCH → DISCONNECTED; un hilo de red lee el socket y publica estado/eventos al hilo de render, sin tocar el estado desde el render), `ClientSocket` (escritura con `MessageCodec`, `Ping` cada 2 s, `TCP_NODELAY`).
- **Menú:** la pantalla de selección de F1 se convierte en menú principal: **Solo** (modo F1, intacto) / **Online** (conectar: host, puerto, clave; valores por defecto desde `client.properties` si existe, ejemplo en `client.properties.example`). Errores claros en pantalla (conexión rechazada, versión incompatible, clave incorrecta, nombre inválido, servidor lleno).
- **Lobby (2.6):** código de sala grande, 3 tarjetas de jugador (nombre, clase, listo, estrella de anfitrión), selección de clase (teclado/ratón), botón Listo; si eres anfitrión: selector de estilo de mapa y modo. El estado llega solo por `RoomUpdate` (el cliente no asume nada).
- **Partida:** render idéntico al de F1 (tiles, héroes, proyectiles, HUD, cámara, SFX) + **entidades remotas interpoladas**: buffer de snapshots (~3), dibujo del estado de hace 100 ms (configurable hasta 200 ms) con interpolación lineal; **predicción del héroe local + reconciliación** con el número de secuencia (decisión 5); héroes dormidos/muertos se pintan translúcidos; `GameEventMsg` dispara SFX y efectos; indicador de ping en el HUD.
- **Tests (sin libGDX):** interpolación (posiciones en tiempos interpolados, buffer vacía, snapshot perdido), reconciliación (la secuencia del `MoveIntent` corrige la posición local al llegar el snapshot), `NetSession` (transiciones de estado con mensajes falsos, desconexión → DISCONNECTED con mensaje), `ClientSocket` framing (reutiliza el codec de `core`).
- **DoD fase 3 (en vivo, Xvfb, localhost):** `mvn package` y luego: 1 servidor + **3 clientes** (3 ventanas Xvfb, `--name Ana/Luis/Sofi`). Verificar con capturas + pixel scan, punto por punto: (1) las 3 ventanas muestran el lobby con 3 tarjetas y el código; (2) cada ventana elige clase distinta y marca listo → las 3 reciben el countdown → `MatchStart`; (3) las 3 ventanas dibujan el **mismo mapa**; (4) mover con WASD en la ventana 1 → el héroe 1 se mueve **en las otras 2 ventanas** (interpolado: capturas en 2 tiempos distintos muestran posiciones intermedias, no saltos); (5) `J` en una ventana → proyectil visible en las 3; (6) un disparo que daña a un rival → la barra de vida del rival baja **en la ventana del rival** (pixel scan de la barra antes/después); (7) matar un cliente (kill -9 del proceso) → las otras 2 siguen jugando y el héroe dormido se ve translúcido. Lo que no se pueda verificar se dice **SIN VERIFICAR** con el punto exacto.

### Fase 4 — Mapas procedurales (tareas 2.16, 2.17, 2.18, 2.19)

- `ve.ucab.crystalheist.map` (o paquete `mapgen` si la lectura manda otra cosa; consultar `docs/plan/02` antes de crear paquete nuevo): `MapRule` (interface, Strategy), `MapValidator` (lista de reglas, devuelve violaciones), `MapStyle` (`record` con los parámetros del prototipo: LABERINTO/ABIERTO/CRUCES), `GeneratedMap` (`record`: mapa, seed, estilo, intentos, fallback), `MapGenerator` (interface), `RuleBasedMapGenerator` (puerto del algoritmo de `mapgen_prototype.py`: mitad izquierda + espejo, segmentos, bloques, barrera superior, validación, reintento con semilla derivada, `maxAttempts`, respaldo `FixedMapGenerator`), `FixedMapGenerator` (`vault01`).
- **Las 8 reglas R1–R8 del plan 14 §6**, cada una con **dos tests**: un mapa construido a mano que la VIOLA y otro que la CUMPLE.
- El servidor genera el mapa al terminar el countdown y lo envía en `MatchStart` (cuadrícula + semilla + estilo); la semilla se muestra en el lobby y (cuando exista) en la pantalla final.
- **Tests:** (a) 8 reglas × 2 casos; (b) misma semilla + estilo → mismo mapa (dos veces); (c) **300 semillas por estilo** (900 mapas) todos válidos o con fallback contado (correr en CI; si tarda, paralelizar o reducir solo con nota); (d) simetría izquierda/derecha ignorando marcadores de spawn y zona; (e) ningún bloque/muro en celda protegida; (f) `FixedMapGenerator` pasa todas las reglas; (g) tiempo medio de generación < 200 ms (anotar el medido en el informe); (h) `MatchStart` de ida y vuelta conserva la cuadrícula **byte a byte**.
- **DoD fase 4:** todos los tests verdes (incluida la batería de 900 semillas); en vivo: con el anfitrión eligiendo cada estilo, las 3 ventanas dibujan el **mismo mapa generado** (distinto de `vault01`; pixel scan de la cuadrícula) y la semilla aparece en el lobby.

### Fase 5 — Endurecimiento, LAN embebida y VPS (tareas 2.9, 2.11, 2.12, 2.13, 2.14, 2.15, 2.10)

- `TCP_NODELAY` + `setKeepAlive(true)` + `setSoTimeout` en cliente y servidor; `Ping`/`Pong` cada 2 s, cierre si 10 s sin actividad; límite de 60 msg/s (exceso ignorado y logueado); `Hello` en 5 s. Tests de rechazo: versión, clave, nombre, `SERVIDOR_LLENO` (ya en fase 2) y rate-limit.
- **Latencia simulada (2.9):** decorador `LaggySocket` (o cola con retraso en el cliente falso): 200 ms de ida/vuelta y 5 % de pérdida de snapshots; test de integración: la partida sigue (los snapshots llegan, las posiciones avanzan, el héroe dormido por pérdida no se congela para siempre); flag `--lag 200` en el cliente para probar en vivo.
- **`EmbeddedServer` (2.12):** `ConnectionTarget` (`record` en `core.net`: modo PUBLIC/LOCAL/OTHER, host, port) + `EmbeddedServer` en `client` que envuelve `GameServer.start()` en un hilo; botón **"Alojar partida"** en el menú (arranca el servidor local y muestra la IP local de la máquina para que los otros se unan).
- **Menú Online/LAN (2.13, 2.14):** opciones **Servidor público** (valores de `client.properties`), **Local**, **Otro (IP)** + campo de puerto + campo de clave; los mensajes de error se ven bien (todos los códigos de error de la sección 4); roles de lobby visibles: anfitrión (2.15) y `ConfigureMatch` restringido (test de rechazo ya en fase 2; aquí se ve en la UI).
- **VPS (2.10):** `deploy.sh` en el repo (IP en `VPS_HOST`, sin credenciales: scp del jar + `sudo` mv/chown/`systemctl restart`); en el VPS: JRE 21 headless, usuario `crystal`, servicio systemd `crystalheist` (archivo del doc 10 §4.4), `ufw allow 5555/tcp`; **todo sudo monitoreado por el usuario** (preparar los comandos, pausar y esperar). Verificación: servicio activo, `journalctl` sin errores, y **3 clientes** (desde esta máquina, por IPv4 pública o tailscale) completan lobby + partida contra el VPS; `ping` medido y anotado.
- **DoD fase 5:** tests de endurecimiento y latencia verdes; `EmbeddedServer`: un cliente aloja y otros 2 se unen a `127.0.0.1` y juegan (verificado en vivo en Xvfb); LAN real entre **dos laptops: SIN VERIFICAR** hasta que el usuario lo pruebe (quedar anotado); VPS: despliegue activo y partida de 3 completa contra él (capturas + `journalctl` + `systemctl status` en el informe).

### Fase 6 — UML, auditoría exhaustiva y DoD final (tarea 2.8)

- **UML (docs 13 §10 y 15 §12):** diagrama de clases del servidor (`GameServer`, `RoomManager`, `Room`, `MatchSession`, `ClientSession`, `GameLoop`) y de `core.net` (mensajes + codec); secuencias: lobby→match, desconexión a mitad de partida, latencia/interpolación; **diagrama de despliegue** (VPS + 3 clientes; LAN embebida; modo local). Coincide con el código; PNGs regenerados con el pipeline de mmdc (config `/tmp/opencode/mmdc-config.json`).
- **Auditoría exhaustiva** (skill `auditoria-exhaustiva`): `mvn verify` completo, SpotBugs limpio, jacoco con las clases nuevas cubiertas (anotar la cobertura medida por módulo), búsqueda de `Math.random`, iteraciones de `HashMap`/`HashSet`, `System.out`, sockets sin cerrar, `synchronized` dentro de `Room`, números mágicos, `ObjectOutputStream`, código que se lee bien y no hace nada (métodos sin llamada, mensajes definidos sin usar, campos de `ServerConfig` sin efecto), coherencia UML↔código y docs↔código (tabla de mensajes).
- **DoD final F2 (plan 03, línea 94):** "tres clientes se mueven, disparan y se hacen daño, en LAN real o con localhost" → recorrido final en vivo (servidor + 3 clientes localhost, y contra el VPS si está activo) con capturas y pixel scans, informe de cierre de F2 (sección 7) y **PARADA OBLIGATORIA** hasta el OK para pasar a F3.

## 6. Qué NO es F2 (si aparece, recortar)

Cristales, Núcleo que genera, zonas con puntuación, muerte/respawn/invulnerabilidad, guardias con IA, bonus, victoria/`MatchEnd` enviado, modo Supervivencia jugable, protocolo de salas múltiples (`QuickPlay`/`CreateRoom`/`JoinRoom`/`ListRooms`, códigos de sala por partida, lista de salas, kick, revancha), descubrimiento UDP, prueba de carga de 12 clientes (F4, tarea 4.w), arte/audio final (F4). Si una tarea empieza a tirar hacia F3/F4, parar, recortar y anotar en el informe (regla de recorte `03` §8: primero lo obligatorio, después lo bonito).

## 7. Informe final de F2

Al terminar (después del OK de la fase 6), informe único en `docs/runbooks/cierre-F2.md` con:

1. Qué quedó funcionando y **cómo se verificó** (cifras reales: nº tests por módulo, cobertura jacoco antes/después, capturas con pixel scans, latencia medida al VPS, tiempo de generación de mapas, tráfico de snapshots).
2. Bugs encontrados y corregidos (con su test de regresión).
3. Qué debe hacer el usuario (comandos exactos: jugar en local, alojar partida, desplegar al VPS, probar LAN entre dos laptops).
4. Decisiones pendientes, como preguntas concretas con recomendación (p. ej. puerto definitivo tras la prueba del salón).
5. Lo que quedó **SIN VERIFICAR**, dicho explícitamente (p. ej. LAN entre dos laptops reales).
