# Decisiones — Crystal Heist 2D

Documento vivo: toda decisión de equipo o del asistente se anota aquí con fecha y estado.
Si `docs/plan/` y este archivo discrepan, **manda este** y se actualiza el plan.

Estados: ✅ confirmada por el usuario · 🟡 propuesta (pendiente confirmación) · ⚖️ decisión de dominio (del equipo/profesora)

## Toolchain

| Fecha | Decisión | Estado |
|---|---|---|
| 04/12 | Java 21 LTS (temurin) en local y CI; no Java 27 | ✅ |
| 04/12 | Maven 3.9.16 en `~/tools/apache-maven-3.9.16` (PATH en `~/.zshrc`) | ✅ (instalado) |
| 04/12 | libGDX 1.14.2 (verificado en Maven Central); empaquetado con `maven-shade` según poms del doc 12 (no assembly) | ✅ |
| 04/12 | CI: job `proyecto-final` en `.github/workflows/ci.yml` de la raíz `poo-lab` (temurin 21, `mvn -B -f proyecto-final/pom.xml verify`) | ✅ |
| 25/12 | CI: `persist-credentials: false` en los 6 `actions/checkout` del `ci.yml` compartido (zizmor `artipacked`, medium ×6 → 0 hallazgos; ningún job hace push). Aprobado por el usuario; **avisar al equipo que comparte el workflow** (labs 01-03, teatro) | ✅ |
| 04/12 | `gh` CLI en `~/tools/gh` (sin sudo) para PRs | ✅ |

## Red y protocolo

| Fecha | Decisión | Estado |
|---|---|---|
| 04/12 | Protocolo canónico: doc 15 (salas) + doc 13 (LAN/Online). El §4 del doc 04 se **reescribe en F2** para eliminar la duplicación (nombres de mensajes) | ✅ |
| 04/12 | Puerto `5555` es **provisional** hasta la prueba de puertos del salón (tarea 0.10) | ✅ |
| 04/12 | `maxRooms`: 1 en F2 → 4 en F3 | ✅ |
| 22/12 | `protocolVersion = 1` se fija en F2 fase 1 (`Protocol.VERSION`): framing `[int longitud][byte tipo][payload]` donde la longitud cubre el byte de tipo más el payload; tope 64 KB; `ObjectOutputStream` prohibido. Todo cambio de mensaje en F2 sube la versión y actualiza 04 §4 y 15 §6 | ✅ implementado |
| 24/12 | F2 fase 3 — reconciliación de la predicción: el `Snapshot` de F2 **no** lleva la secuencia procesada, así que el cliente reconcilia **por tolerancia** (0,5 casillas: en sintonía no toca la posición —`advance()` ya avanzó lo mismo— y si diverge se pega al servidor). El `MoveIntent.sequence` se sigue enviando. Añadir el ack de secuencia a `SnapshotHero` es un cambio de protocolo: queda como pregunta al usuario (recomendación: hacerlo cuando se toque el protocolo en fase 3/5) | 🟡 a confirmar |
| 24/12 | F2 fase 3 — la opacidad de héroes la decide el **estado** (`HeroState`): DORMANT y DEAD se pintan con alpha 0,4, ACTIVE con 1 (un dormido sigue `alive=true`, por eso no sirve `alive()`) | ✅ implementado |
| 24/12 | F2 fase 4 — **semilla en el lobby**: `RoomUpdate` gana `seed` al final (`code, players, mapStyle, mode, state, seed`), `Protocol.VERSION` sube a 2, el codec escribe/lee `long`; la sala sortea la semilla con un `Random` inyectado al crear y al terminar cada partida, y `startMatch()` genera el mapa con `RuleBasedMapGenerator` y esa semilla (el lobby y el countdown muestran "Semilla: N") | ✅ implementado |
| 24/12 | F2 fase 4 — **`vault01`** necesita un muro en `(col 15, fila 5)` para cumplir R3/R4 (P1 quedaba a menos pasos del Núcleo que P2/P3); búsqueda exhaustiva simétrica: pasa las 8 reglas sin romper densidad, simetría ni los tests existentes | ✅ implementado |
| 24/12 | F2 fase 4 — **R7 y bloques**: el prototipo no rellenaba callejones tras colocar bloques y fallaba R7 en 24/25 candidatos; se añade un segundo `fillDeadEnds` tras los bloques (desviación documentada; 300/300 por estilo, 30 000 intentos sin asimetrías) | ✅ implementado |
| 24/12 | F2 fase 4 — **respaldo**: `RuleBasedMapGenerator` agota `GameConfig.MAP_GENERATION_ATTEMPTS` (200) intentos y devuelve el `GeneratedMap` de `FixedMapGenerator` (`vault01`, `fallback=true`, `attempts=maxAttempts`); la sala loguea `WARNING` si usó respaldo; `FixedMapGenerator` marca `fallback=true` y `attempts=0` | ✅ implementado |
| 24/12 | F2 fase 4 — las clases de mapas viven en `ve.ucab.crystalheist.map` (doc 02: allí van `MapGenerator`, `MapRule`, `MapStyle`), con `MapStyle` como record de parámetros y el enum `net.MapStyle` como valor de red; los auxiliares (`MapGraph`, `ProtectedCells`, `MapTemplate`) son package-private | ✅ implementado |
| 24/12 | F2 fase 5 — protocolo v3: `ErrorCode.SERVIDOR_CERRADO` (el anfitrión cerró el servidor embebido o el servidor se apaga); `RoomManager.shutdown()` ordena las sesiones (TreeMap por id) y a cada una le envía `ErrorMsg(SERVIDOR_CERRADO)` antes de cerrar; `NetSession.describeError` lo traduce a "El anfitrión cerró la partida". Se actualizan plan 04 §4 y 15 §6 | ✅ implementado |
| 24/12 | F2 fase 5 — `ConnectionTarget` (record en `core.net`): `(Mode mode, String host, int port)` con `Mode {PUBLIC, LOCAL, OTHER}` según `PROMPT-F2` §5 (discrepa de `13` §4.1, que preveía ONLINE/LAN_HOST/LAN_JOIN: manda el prompt). La clave del servidor viaja aparte en `LauncherConfig` (no es parte del destino); `NetSession.connect(target, name, password, lagMillis)` es la única puerta de conexión del cliente | ✅ implementado |
| 24/12 | F2 fase 5 — `LaggySocket` (decorador de `NetConnection` en `client`): 100 ms de ida y 100 ms de vuelta (RTT 200 ms, flag `--lag`) con una `DelayQueue` por sentido, y 5 % de pérdida de `Snapshot` con `Random` con semilla inyectada (`lagMillis * 7919 + 17`). Los mensajes de control no se pierden y un snapshot perdido no congela al héroe (posiciones absolutas) | ✅ implementado |
| 24/12 | F2 fase 5 — "Alojar partida" usa la clave de arranque (`--key`/`key`, vacía por defecto): el `EmbeddedServer` la exige y el cliente del anfitrión la envía en su `Hello`; el lobby muestra puerto, conectados y todas las IPv4 locales | ✅ implementado |
| 24/12 | F2 fase 5 — VPS: `deploy/crystalheist.service` (plantilla con `--password CAMBIAME`), `deploy.sh` lee `VPS_HOST` del entorno (sin IP ni credenciales en el repo) y hace scp del jar + `sudo install/chown/systemctl restart`; la instalación inicial (JRE 21 headless, usuario `crystal`, `ufw`) la ejecutó el usuario con sudo monitoreado. **Ejecutado y verificado (25/12):** servicio `active`, `journalctl` sin errores, `ping` 0 % pérdida (~40 ms) y partida de 3 completa contra el VPS (`run-vpscheck.sh` → TODO OK; mapa 99,46 %, HUD PING 40 ms) | ✅ ejecutado y verificado (25/12/2026) |
| 24/12 | F2 fase 5 — tope de **60 FPS** en `DesktopLauncher` (`setForegroundFPS(60)`, `setIdleFPS(15)`; test `DesktopLauncherTest`): con Xvfb/GL por software no hay vsync y el render sin tope medía **~360–480 % de CPU por cliente** y Tctl 88 °C con 3 clientes; con el tope baja a **22–26 % por cliente** y Tctl ≤ 66 °C | ✅ implementado y medido |
| 24/12 | F2 fase 5 — `Ping` ruteado por el `LaggySocket` (`ClientSocket.routePingsThrough`): sin esto el hilo de ping escribía directo al socket real y con `--lag 200` el HUD mostraba ~100 ms (solo la vuelta); ahora mide **201 ms** (ida y vuelta) y la prueba de `EmbeddedServerTest` exige 150–450 ms | ✅ implementado |
| 26/12 | F3 fase 2 — la V4 se **amplía sin subir versión** en las fases intermedias de F3: `Snapshot` gana `deposited` y `respawnTicks` por héroe y `GameEventMsg` gana `HeroDied`/`HeroRespawned`/`CrystalDropped`/`CrystalDeposited`, pero `Protocol.VERSION` sigue en 4. Motivo: `PROMPT-F3` §4 fija un único bump `3→4` para las fases 1–5 (el siguiente es `4→5` en la fase 7) y ninguna build V4 se publica fuera de la rama (servidor y cliente se construyen juntos, sin peers mezclados). Cada mensaje nuevo lleva su test de ida y vuelta y plan `04` §4 al día. La regla general («todo cambio de mensaje la sube») queda como la de F2; la excepción F3 está anotada en `04` §4 | ✅ implementado |
| 24/12 | F2 fase 5 — `EmbeddedServer` registra un shutdown hook (`Runtime.addShutdownHook`) para que el cierre brusco del anfitrión (`kill`, cerrar la ventana sin `dispose`) igual envíe `ErrorMsg(SERVIDOR_CERRADO)`; `close()` es atómica (`AtomicBoolean`) e idempotente | ✅ implementado |
| 24/12 | F2 fase 5 — `localIpv4()` omitía nada y los puentes Docker (`br-*`) llenaban el panel de "Alojar partida" tapando la IP WiFi real: ahora filtra `docker*`/`br-*`/`veth*`/`virbr*`/`vmnet*`/`vboxnet*` y ordena físicas (`en*`/`eth*`/`wl*`) primero, luego VPN | ✅ implementado |
| 24/12 | F2 fase 5 — textos de UI sin glifos fuera de Latin-1 (`★`, `—`, `…`, `↑↓←→`): la `BitmapFont` por defecto los dibujaba como cuadros; se sustituyeron por ASCII (`(anfitrión)`, `-`, `...`, texto de ayuda en palabras) | ✅ implementado |

## Arquitectura

| Fecha | Decisión | Estado |
|---|---|---|
| 04/12 | `World` vive en `core`; `GameLoop`, `Room` y red en `server`; `LocalSession` en `client` (coherente con `client → core ← server`) | 🟡 propuesta |
| 04/12 | Respawn 5 s ≠ invulnerabilidad 2 s: son dos parámetros distintos (espera para reaparecer; invulnerabilidad al reaparecer) y ambos van a `GameConfig` | ✅ aclarado |
| 10/12 | Arquitectura de la fila del 04/12 **confirmada** por el usuario: `World` en `core` (dominio puro), `GameLoop`/`Room`/red en `server` (F2), `LocalSession` en `client` (F1). El modo solo instancia `World` con el mismo código que simulará el servidor en F2 | ✅ |
| 10/12 | `Tile` deja de ser `enum`: interfaz + subtipos `FloorTile`, `IndestructibleWall`, `DestructibleBlock` (HP propio, `onHit` polimórfico) y `ArtificialWall` (muro del Saboteador). El Núcleo y las Zonas de Escape **no son tiles**: el loader los registra como posiciones en `WorldMap` y deja su casilla como piso (misma convención que los spawns). Alinea el UML del doc 02 §3 con el código y el argumento de herencia de POO | ✅ |
| 24/12 | F2 fase 5 — excepción a `client → core ← server`: `client.EmbeddedServer` (botón "Alojar partida") envuelve `server.GameServer`, así que `client/pom.xml` añade la dependencia de `server` (PROMPT-F2 §5 + doc 13 §4.2 piden el mismo servidor embebido en el cliente). Ningún otro archivo de `client` importa `server`. Actualizados AGENTS.md y plan 02. **Aprobada por el usuario el 25/12/2026 (opción A):** el enunciado pide que el cliente aloje, `server` es headless y sin libGDX (no hay contaminación gráfica), no hay ciclo de dependencias, y queda documentada como excepción consciente | ✅ confirmada por el usuario (25/12/2026) |

## Plan y fases

| Fecha | Decisión | Estado |
|---|---|---|
| 10/12 | **La entrega pasó a enero** (usuario: "change of plans, deadline is in January. DON'T bother about time"): el ritmo lo fijan los checkpoints, no las fechas; sin recortes por plazo | ✅ |
| 10/12 | Orden de ejecución **F1 → F2**: el núcleo jugable offline antes que la red (invierte el orden del checkpoint anterior, que ponía F2 antes) | ✅ |
| 10/12 | F2 conserva su alcance completo del plan 03: VPS (2.10), `EmbeddedServer`/LAN (2.12–2.14), salas con `maxRooms = 1`. El protocolo de salas completo (CreateRoom/JoinRoom/QuickPlay/ListRooms + pantallas) sigue siendo F3 (3.12–3.15) | ✅ |
| 10/12 | La fecha exacta de enero la dirá el usuario después (para agendar F4/F5) | 🟡 pendiente |
| 10/12 | El arte lo decide el usuario en su chat de Claude Web (`docs/visual/18`); **no bloquea F1/F2** (D1–D6 pendientes). La paleta de F1 es la oscura del moodboard; F4 re-pinta con el hex del chat de arte (cambio de constantes, no de arquitectura) | ✅ |

## Entorno

| Fecha | Decisión | Estado |
|---|---|---|
| 04/12 | Sudo local: contraseña `1234`; instalado Xvfb, x11vnc, poppler-utils, ffmpeg, gh | ✅ |
| 04/12 | Artifacts en red: contenedor `ch-artifacts` (python http.server, `proyecto-final` montado solo lectura) en **`http://10.9.0.3:9080/`** — alcanzable desde 10.9.0.X (verificado desde el VPS 10.9.0.1, 200). Todo lo que entre en el repo queda servido; para bajarlo: `docker stop ch-artifacts && docker rm ch-artifacts` | ✅ |
| 04/12 | GUI en headless: Xvfb + VNC (probado en F0) o el usuario prueba la GUI en su PC | ✅ |
| 04/12 | VPS (`10.9.0.1` tailscale, hostname `ashesvps`): **se configura al final**; conexión por IPv4 pública (no VPN); no sudo dentro sin monitoreo | ✅ |
| 04/12 | Git por SSH: `git@github.com:Asshess/poo-lab` | ✅ |
| 04/12 | Enunciado oficial en `docs/j_CrystlaHeist2D.pdf`; leído 04/12; el resumen RF-01..25 de `docs/plan/01` es **fiel** (contrastado frase por frase) | ✅ |

## Juego

| Fecha | Decisión | Estado |
|---|---|---|
| 04/12 | Dos capas: **LEGACY** (PDF exacto, obligatorio, interruptores apagados) + capa **FUN** detrás de `Features` (doc 16), cada mecánica pasa la prueba arcade | ✅ |
| 04/12 | Pixel art (decisión del usuario); identidad y paleta en F0 (doc 17) | ✅ |
| 04/12 | Informe **completo** para la defensa (no solo la demo) | ✅ |
| 04/12 | **Modo por defecto: FUN** (lo nuevo es el producto). LEGACY = showcase de contraste: "hasta dónde hubiéramos llegado solo con el PDF" vs. la versión final | ✅ |
| 04/12 | Confirmados (doc 17 §6): movimiento **8-dir** en FUN, `BotPlayer` como utilería de playtest/demo, **horda** en los 2 min finales (FUN) | ✅ |
| 04/12 | Dirección visual: **oscuro + glow de cristal** (usuario); opciones concretas en moodboard `docs/visual/17-moodboard-visual.html` — pendiente elección del usuario | 🟡 en revisión |
| 04/12 | Moodboard creado y verificado (sin errores de consola; paletas, glow, tiles, siluetas y 3 capturas a tamaño real renderizan; D1/D2 interactivos). La elección del usuario fija `docs/visual/paleta.md` (16 hex con rol de cada color) | ✅ documento listo |
| 04/12 | **D6** (pedido del usuario: pixel art estilo EtG/Soul Knight): 4 sprites 32×32 bocetados a mano (contorno + 3 tonos + detalle) añadidos al moodboard, comparados 1:1 en tamaño contra los 16×16. Verificado: sin errores de consola, acentos de clase y contorno presentes, elementos en posición. Pendiente elección: `16` / `32` angular (recomendado) / `32-SK` redondo | 🟡 en revisión |
| 10/12 | F1 fase 2 — diseño de combate/habilidades (decidido por el asistente, revisado por Asshess): (a) `SpecialAbility.activate` devuelve `boolean` (éxito) y `AbilityUsed` solo se emite en éxito; un muro rechazado emite `WallRejected`. (b) **El cooldown se consume al intentar**, aunque la habilidad se rechaje (evita spam de intenciones de muro). (c) Proyectiles con colisión **DDA por cruce de fronteras de retícula** (nunca atraviesan un muro de 1 casilla) y colisión héroe-proyectil por **segmento-rectángulo** (slabs; la sonda por puntos dejaba pasar héroes). (d) La embestida del Tanque rompe los bloques destructibles de su probe de destino; el escudo absorbe antes que el HP y expira con `tickTimers`. (e) El muro del Saboteador exige celda contigua pisable, tope `MAX_ARTIFICIAL_WALLS=3` y BFS `spawn→core` y `core→zona` para los 3 jugadores (falla → se restaura el tile previo) | ✅ implementado y probado (F1 fase 2) |
| 25/12 | **F3 — alcance y decisiones** (`docs/PROMPT-F3.md`): tareas 3.1–3.15 con compuerta (salas múltiples 3.13–3.15 solo tras partida completa en una sala); solo Extracción jugable (Supervivencia = F4); mecánicas extra del doc 16 (M1–M9) = F4, **no** crear `Features`/`Mutator`/`MatchRules` en F3; `MATCH_END` se envía en F3; los mensajes de lobby conservan nombres de F2 (`ConfigureMatch`/`Leave`; `SetRoomOptions`+mutator con F4 M3, desviación del 15 §6); ambigüedades 01 §3 implementadas como propuesto (la 1, robo en la bóveda, pendiente de la profesora); no se cambian números de balance en F3 (playtest = F4); LAN/embebido `maxRooms=1`, online `maxRooms=4`; niebla de guerra = oscurecimiento simple; rama `feat/F3-reglas-completas` desde `df47031` | 🟡 propuesta (PROMPT-F3.md; confirma el usuario al revisarlo) |
| 26/12 | F3 fase 2 — muerte/respawn/depósito (RF-11/14/17): (a) cada héroe lleva un **índice de jugador (1..3)** (`World.addHero(hero, playerIndex)`, el mismo que usa `MatchStart` para spawns/zonas) que define su Spawn Point (respawn) y su Zona de Escape (depósito). (b) El derrame por muerte va al **sitio exacto** de la muerte, **sin dispersión**: «en el sitio» literal del RF-14, y una casilla contigua puede ser muro (un cristal dispersado dentro de un muro sería irrecuperable y se perdería). (c) El depósito es **en lote**: pisar la zona propia con cristales los deposita todos de una vez; el cristal **sale del mapa** y suma al puntaje `deposited` del héroe (la «bóveda» de la fase 5 es ese contador, no cristales físicos). Solo cuenta la casilla del **centro** del héroe y solo la zona **propia**. (d) La invulnerabilidad de spawn vive en `Character.takeDamage` (puerta única de daño, regla 5) y cuenta con el tick (`tickTimers`), no con reloj de pared; el respawn restaura HP y quita escudo (`Character.restore`). (e) `respawnTicks` viaja en el snapshot en **ticks** (30 Hz), no segundos | ✅ implementado |
| 26/12 | F3 fase 3 — guardias, visión y sabotaje (RF-06c/08/09/16): (a) **Saboteador**: una sola activación (tecla K, cooldown compartido 10 s) con dos efectos independientes — muro artificial en la casilla **enfrente** (dirección a la que mira) y trampa explosiva en la **propia** casilla; «surtió efecto» (`AbilityUsed`) si **alguna** parte se colocó. (b) El muro **rechaza** la casilla si hay un guardia vivo encima o si cierra rutas de patrulla (A*) o la conectividad `spawn→núcleo`/`núcleo→zona` (BFS); en ambos casos (colocado o rechazado) se emite un evento (`WallPlaced`/`WallRejected`) y el cliente marca la casilla en su retícula local — sin `WallPlaced` el muro era invisible en modo online. (c) La trampa **no daña a su dueño** y sí a los guardias; explota con radio 1,5 y 35 de daño al entrar un rival o guardia; tope de 3 activas. (d) **Guardias muertos viajan en el snapshot con `hp=0`** hasta reaparecer (8 s); el cliente los oculta. Las **trampas no se interpolan** (van del `Snapshot.reference()`, como los cristales); los guardias **sí** se interpolan como los héroes pero sin cruzar muerte/respawn, y su facing/estado no se interpolan. (e) **Cono de visión del cliente**: por celdas, radio 5, `dot ≥ cos(45°)`, alfa 0.16, con línea de vista local (Bresenham sobre `grid.isWalkable`); es **guía visual** — la detección autoritativa la decide el servidor (`VisionSensor`: cono + brillo ≤4 casillas/≤2 muros, sin requerir cono). (f) El **modo solo NO spawna guardias**: solo `Room.startMatch()` llama a `world.spawnInitialGuards()` (idempotente). (g) **Protocolo VERSION se queda en 4** durante las fases 1–5 (siguiente bump 4→5 en fase 7); la V4 se amplía sin bump (snapshot += `guards[]`/`traps[]`, `GameEventMsg` pasa a 7 componentes con `guardId` segundo, eventos F3 apéndiceados al final del enum con ordinales intactos). (h) Contradicción 05 §2 vs 01 §4.5 (timers de Chase/Search): **manda 05** (CHASE→SEARCH 1 s, SEARCH→PATROL 3 s). (i) La línea de vista vive en `World` (no en el paquete `guard`), reutilizada por `VisionSensor` y por el cono del cliente | ✅ implementado |

## Equipo

| Fecha | Decisión | Estado |
|---|---|---|
| 04/12 | Roles: asistente = A+B+C+D (diseño, código, UML, QA); usuario = revisor + tester GUI + decisor | ✅ |
| 04/12 | Preguntas de la profesora: el asistente decide y consulta al usuario | ✅ |
| 04/12 | Atraso de calendario no importa; el ritmo lo fijan los checkpoints (CP-0..CP-5) | ✅ |

## Assets

| Fecha | Decisión | Estado |
|---|---|---|
| 04/12 | F0: decisiones (paleta, moodboard, `CREDITS.md`) · F1: placeholders · F4: producción del arte final | ✅ |
| 04/12 | Fuentes: Kenney CC0 (tiles, UI, SFX, música) + arte IA limpiado con pipeline PIL (posterizado a paleta); cada asset lleva fila en `CREDITS.md` | ✅ |
