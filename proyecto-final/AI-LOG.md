# AI-LOG — registro de uso de IA en Crystal Heist 2D

Registro transparente de todos los usos significativos de IA (código, documentación, arte y audio) durante el desarrollo de **Crystal Heist 2D**, de acuerdo con la regla de **`docs/plan/06-assets-y-audio.md` §8** y **`AGENTS.md`**: cada uso tiene su fecha, herramienta, para qué, qué se usó o modificó y quién lo revisó. El arte final y las decisiones de dominio son del equipo humano; este archivo dice exactamente qué hizo la IA y qué quedó pendiente de verificar.

## Cómo leer este archivo

- **Índice-resumen.** Una fila por uso con las cinco columnas pedidas —fecha, herramienta, para qué, qué se usó o modificó y quién revisó— y un número `#` que enlaza a su ficha detallada.
- **Fichas.** Debajo del índice está el detalle de cada uso: fecha, herramienta y revisión; **para qué** (objetivo); **prompt resumido** (el encargo); **qué se usó o modificó** (código, documentos, decisiones, bugs y verificación); y **archivos y entregables**.
- **`claude-code (OpenCode)`** es la etiqueta con la que quedó registrada la herramienta en todas las sesiones (agente `claude-code` ejecutado desde OpenCode). Los prompts completos de cada fase están en `docs/PROMPT-F1.md`, `docs/PROMPT-F2.md`, `docs/PROMPT-F3.md` y `docs/PROMPT-F4.md`; los de F0 están en `docs/plan/12-arranque-f0.md`.
- **Verificación.** Las cifras (tests, cobertura, SpotBugs, corridas vivas) son las del momento en que se hizo cada fase y no se reescriben hacia atrás: la evolución se lee fila por fila. Un **`SIN VERIFICAR`** indica algo que la IA no pudo comprobar en esa fase y que sigue requiriendo ojo humano.
- **Revisó** nombra al responsable humano de aceptar el trabajo. `(pendiente de revisión humana de la fase)` marca explícitamente lo que todavía no tenía OK humano al registrarse.

**Resumen:** 35 usos entre el 04/12/2026 y el 30/12/2026 (F0–F5, documentación exhaustiva, entregable HTML y esta reorganización del registro).

## Índice-resumen

| # | Fecha | Herramienta | Para qué | Qué se usó o modificó | Revisó |
|---|---|---|---|---|---|
| [1](#e1) | 04/12/2026 | claude-code (OpenCode) | F0 — Base Maven, núcleo mínimo, spikes y CI | Todo el código de la rama `feat/F0-fundaciones` (F0) | Asshess |
| [2](#e2) | 04/12/2026 | claude-code (OpenCode) | Moodboard visual y prompt de arte | Solo documentación visual, el arte final lo produce el chat de Claude Web del usuario | Asshess |
| [3](#e3) | 10/12/2026 | claude-code (OpenCode) | F1 fase 1 — Movimiento y colisión | Todo el código de `core` de la rama `feat/F1-nucleo-offline` (fase 1), `docs/uml/02-*` y `docs/decisiones.md` | Asshess |
| [4](#e4) | 10/12/2026 | claude-code (OpenCode) | F1 fase 2 — Combate y habilidades | `core/src/main/.../ability/`, `.../model/{Projectile,Shield}`, `.../event/{HeroDamaged,BlockDestroyed,AbilityUsed,WallRejected}` … | Asshess |
| [5](#e5) | 21/12/2026 | claude-code (OpenCode) | F1 fase 3 — Cliente libGDX y modo solo | `client/src/main/.../{GameView,LocalSession,InputState,CameraController,SfxSynth,WavWriter,DesktopLauncher}.java` … | Asshess |
| [6](#e6) | 22/12/2026 | claude-code (OpenCode) | F2 fase 1 — Protocolo binario | `core/src/main/.../net/` (25 archivos nuevos) … | Asshess |
| [7](#e7) | 22/12/2026 | claude-code (OpenCode) | F2 fase 2 — Servidor headless y sala | `core/src/main/.../util/{Clock,SystemClock}.java`, `core/src/main/.../World.java` (+`removeHero`) … | Asshess |
| [8](#e8) | 24/12/2026 | claude-code (OpenCode) | F2 fase 3 — Cliente de red | `client/src/main/.../{ClientSocket,NetConnection,NetSession,SnapshotBuffer,HeroPrediction,CollisionGrid,MainView,OnlineView,LauncherConfig,DesktopLauncher}.java` … | Asshess |
| [9](#e9) | 24/12/2026 | claude-code (OpenCode) | F2 fase 4 — Mapas procedurales | `core/src/main/.../map/*` (nuevos), `core/src/main/.../rules/GameConfig.java` … | Asshess |
| [10](#e10) | 24/12/2026 | claude-code (OpenCode) | F2 fase 5 — Endurecimiento, LAN embebida y VPS | `core/src/main/.../net/{ConnectionTarget,ErrorCode,Protocol}.java` … | Asshess |
| [11](#e11) | 25/12/2026 | claude-code (OpenCode) | F2 fase 6 — UML final, auditoría y DoD | `docs/uml/{05-despliegue,06-secuencia-lobby-partida,07-secuencia-desconeccion,08-secuencia-latencia}` (.mmd/.svg/.png) + `docs/uml/README.md` … | Asshess |
| [12](#e12) | 26/12/2026 | claude-code (OpenCode) | F3 fase 1 — Cristales y Núcleo de Energía | `core/src/main/.../item/{Crystal,Inventory}.java`, `core/src/main/.../map/EnergyCore.java` … | Asshess |
| [13](#e13) | 26/12/2026 | claude-code (OpenCode) | F3 fase 2 — Zonas, depósito, muerte y respawn | `core/src/main/.../event/{HeroDied,HeroRespawned,CrystalDropped,CrystalDeposited}.java` (nuevos), ediciones en `World` … | Asshess |
| [14](#e14) | 26/12/2026 | claude-code (OpenCode) | F3 fase 3 — Guardias, visión y sabotaje | `core/src/main/.../guard/*` (10 clases nuevas), `core/src/main/.../combat/Trap.java` … | Asshess |
| [15](#e15) | 27/12/2026 | claude-code (OpenCode) | F3 fase 4 — Bonus (RF-18..20) | `core/src/main/.../item/{Bonus,BonusFactory,Camouflage,HealthPotion,SpeedBooster,Supercharger}.java` (nuevos) … | Asshess |
| [16](#e16) | 27/12/2026 | claude-code (OpenCode) | F3 fase 5 — Victoria de Extracción (RF-21/22) | `core/src/main/.../rules/ExtractionVictory.java` (nuevo) … | Asshess |
| [17](#e17) | 27/12/2026 | claude-code (OpenCode) | F3 fase 6 — HUD del cliente | `core/src/main/.../event/SuddenDeathStarted.java` (nuevo) … | Asshess |
| [18](#e18) | 27/12/2026 | claude-code (OpenCode) | F3 fase 7 — Salas múltiples, partida rápida y revancha | `core/src/main/.../net/{MessageType,Protocol,MessageCodec,QuickPlay,CreateRoom,JoinRoom,ListRooms,RoomList,RoomInfo,Rematch,RoomUpdate,ErrorCode}.java` … | Asshess |
| [19](#e19) | 27/12/2026 | claude-code (OpenCode) | F3 fase 8 — UML v9, auditoría y DoD de F3 | `docs/uml/*` (14 diagramas + README), `docs/runbooks/demo-f3-dod/{run-dod.sh,BotDod.java,capturas/}` … | Asshess |
| [20](#e20) | 27/12/2026 | claude-code (OpenCode) | F4 fase 0 — Preflight y línea base | `docs/runbooks/demo-f3-dod/run-dod.sh` (check 4 recalibrado), `docs/runbooks/checkpoint-F4-fase-0.md` (nuevo), `AI-LOG.md` … | Asshess |
| [21](#e21) | 28/12/2026 | claude-code (OpenCode) | F4 fase 1 — Audio completo | `client/src/main/.../{SfxSynth,MusicSynth,AudioMixer,SfxMap,GameAudio,MainView,GameView,OnlineView}.java` … | Asshess |
| [22](#e22) | 28/12/2026 | claude-code (OpenCode) | F4 fase 2 — Efectos visuales (caja de jugos) | `client/src/main/.../{MatchEffects,ScreenShake,Particles,FloatingTexts,DamageFlash,HpBarTrail,Vignette,AlertBounce}.java` (nuevas) … | Asshess |
| [23](#e23) | 28/12/2026 | claude-code (OpenCode) | F4 fase 3 — Niebla con luces, minimapa y flecha de zona | `client/src/main/.../{EdgeArrow,FogOfWar,GameView,Minimap,OnlineView}.java` … | Asshess (pendiente de revisión humana de la fase) |
| [24](#e24) | 28/12/2026 | claude-code (OpenCode) | F4 fase 4 — Ajustes, LAN UDP y cierre de sala inactiva | `server/src/main/.../{ServerConfig,Room}.java` … | Asshess |
| [25](#e25) | 28/12/2026 | claude-code (OpenCode) | F4 fase 5a — Strategy de balance e inyección en `World` | `core/src/main/.../rules/{Features,Mutator,MatchRules,MatchOptions}.java` (nuevos), ediciones en `World.java` … | Asshess |
| [26](#e26) | 28/12/2026 | claude-code (OpenCode) | F4 fase 5b — Contrato V6 del protocolo | `core/src/main/.../net/{Protocol,MessageType,EventKind,GameEventMsg,HelloAccepted,RoomUpdate,MatchStart,MatchEnd,MessageCodec,SetMatchOptions}.java` … | Asshess |
| [27](#e27) | 28/12/2026 | claude-code (OpenCode) | F4 fase 6 — M1 ruido y M2 sobrecarga del Núcleo | `core/src/main/.../rules/GameConfig.java` (constantes M1/M2) … | Asshess |
| [28](#e28) | 29/12/2026 | claude-code (OpenCode) | F4 fase 7 — M4 líder marcado y M5 cristal mayor | `core/src/main/.../rules/GameConfig.java` (constante M4), `core/src/main/.../event/{LeaderMarked,LeaderCleared}.java` (nuevos) … | Asshess |
| [29](#e29) | 29/12/2026 | claude-code (OpenCode) | F4 fase 8 — M8 premios y rango + M9 esquiva | `core/src/main/.../rules/{GameConfig,AwardTitle,AwardsComputer}.java` (2 nuevas), `core/src/main/.../event/DashUsed.java` (nueva) … | Asshess |
| [30](#e30) | 29/12/2026 | claude-code (OpenCode) | F4 fase 9 — M6 barriles explosivos y M7 variedad de guardias | `core/src/main/.../map/{ExplosiveBarrel,Tile,WorldMap,MapLoader,RuleBasedMapGenerator}.java` … | Asshess |
| [31](#e31) | 29/12/2026 | claude-code (OpenCode) | F4 fase 10 — UML v17, auditoría, video del DoD y cierre | `docs/uml/{02-clases-dominio-f0,README}`, `docs/runbooks/demo-f3-dod/BotDod.java` (flags F10) … | Asshess |
| [32](#e32) | 30/12/2026 | claude-code (OpenCode) | F5 — Endurecer y entregar | `server/src/main/java/ve/ucab/crystalheist/server/{GameServer,ServerMain,RoomManager}.java` … | Asshess |
| [33](#e33) | 30/12/2026 | claude-code (OpenCode) | Documentación exhaustiva — Javadoc, decisiones legibles e informe | 84 archivos Java (Javadoc de 183 métodos en 81 + correcciones de sintaxis en 7), `docs/decisiones.md`, `docs/informe.md` … | Asshess |
| [34](#e34) | 30/12/2026 | claude-code (OpenCode) | Entregable HTML autocontenido | `docs/entregable.html` | Asshess |
| [35](#e35) | 30/12/2026 | claude-code (OpenCode) | Reparación y reorganización de `AI-LOG.md` | `AI-LOG.md` | Asshess |

## Fichas detalladas

<a id="e1"></a>

### 1 · F0 — Base Maven, núcleo mínimo, spikes y CI

**Fecha:** 04/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** Estructura Maven multimódulo, utilidades de `core`, `MapLoader` + `vault01`, spikes de red y libGDX, UML v1 y CI

**Prompt resumido.** Crear la base del proyecto según `docs/plan/12-arranque-f0.md`: Maven multimódulo, `core` mínimo, `vault01`, spikes de red y libGDX, UML v1 y CI.

**Qué se usó o modificó.**

- Estructura Maven multimódulo, utilidades `core` (`GameConfig`, `Vec2`, `Rect`, `Direction`), `MapLoader` + `vault01.txt` + tests, spikes de red y libGDX, UML v1, CI

**Archivos y entregables.**

- Todo el código de la rama `feat/F0-fundaciones` (F0)

<a id="e2"></a>

### 2 · Moodboard visual y prompt de arte

**Fecha:** 04/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** Moodboard visual D1–D6 y prompt de arte para el chat de Claude Web

**Prompt resumido.** Diseñar el moodboard visual del proyecto (D1–D6) y redactar el prompt de arte que usaría el chat de Claude Web.

**Qué se usó o modificó.**

- Moodboard visual `docs/visual/17-moodboard-visual.html` (D1–D6) y prompt de arte `docs/visual/18-prompt-claude-web-arte.md`

**Archivos y entregables.**

- Solo documentación visual
- el arte final lo produce el chat de Claude Web del usuario

<a id="e3"></a>

### 3 · F1 fase 1 — Movimiento y colisión

**Fecha:** 10/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F1 fase 1 — `Tile` con subtipos, `World`, jerarquía de entidades, colisión AABB, `HeroFactory`, UML v2 y tests

**Prompt resumido.** Ejecutar F1 fase 1 (`docs/PROMPT-F1.md`): movimiento, colisión y jerarquía de entidades.

**Qué se usó o modificó.**

- F1 fase 1 (movimiento y colisión): `Tile`→interfaz con subtipos, `World` (tick, retícula mutable, eventos), jerarquía `GameObject→Entity→Character→Hero` + 3 clases + `HeroFactory`, colisión AABB por eje, `spawnCenter`, UML v2, tests y recorrido vivo sobre `vault01`

**Archivos y entregables.**

- Todo el código de `core` de la rama `feat/F1-nucleo-offline` (fase 1)
- `docs/uml/02-*` y `docs/decisiones.md`

<a id="e4"></a>

### 4 · F1 fase 2 — Combate y habilidades

**Fecha:** 10/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F1 fase 2 — `Projectile` con DDA y perforación, `Shield`, `SpecialAbility` (Strategy), `Cooldown` y eventos

**Prompt resumido.** Ejecutar F1 fase 2 (`docs/PROMPT-F1.md`): combate, habilidades de clase y eventos.

**Qué se usó o modificó.**

- F1 fase 2 (combate y habilidades): `Projectile` con colisión DDA y perforación, `Shield` (escudo del Tanque), `SpecialAbility` (Strategy) + `PiercingShot`/`TankShield`/`ArtificialWallAbility`, `Cooldown` con reloj del mundo, eventos `HeroDamaged`/`BlockDestroyed`/`AbilityUsed`/`WallRejected`, `World` (reloj, `shoot`, `activateAbility`, BFS de conexión, muros artificiales), `Rect.intersectsSegment`, constantes en `GameConfig`, `AbilityTest` + `ProjectileTest` (15 tests), UML v3

**Archivos y entregables.**

- `core/src/main/.../ability/`
- `.../model/{Projectile,Shield}`
- `.../event/{HeroDamaged,BlockDestroyed,AbilityUsed,WallRejected}`
- ediciones en `World`
- `Hero`
- subclases
- `Character`
- `Rect`
- `GameConfig`
- `WorldMap`
- tests en `core/src/test/...`
- `docs/uml/02-*` (mmd+png+README)
- `AI-LOG.md` y `docs/decisiones.md`

<a id="e5"></a>

### 5 · F1 fase 3 — Cliente libGDX y modo solo

**Fecha:** 21/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F1 fase 3 — render libGDX, `LocalSession`, cámara, input, SFX sintetizados y verificación en vivo

**Prompt resumido.** Ejecutar F1 fase 3 (`docs/PROMPT-F1.md`): cliente render en modo solo, input, cámara y audio básico.

**Qué se usó o modificó.**

- F1 fase 3 (cliente render, modo solo): síntesis de SFX PCM 16-bit mono (`SfxSynth`/`WavWriter`), `LocalSession` (game loop 30 Hz con acumulador y reloj inyectable, sin libGDX → testeable), `InputState` POJO, `CameraController` (cámara instantánea), `GameView` (libGDX: render del mapa vault01, héroe por clase, proyectiles, escudo del Tanque, muro del Saboteador, HUD HP/cooldown, selección de clase, pausa) y `DesktopLauncher` apuntando a `GameView` (se elimina el spike F0 `SpikeGame`);
- verificación en vivo Xvfb + pixel scan

**Archivos y entregables.**

- `client/src/main/.../{GameView,LocalSession,InputState,CameraController,SfxSynth,WavWriter,DesktopLauncher}.java`
- borrado de `SpikeGame.java`
- `AI-LOG.md`
- tests puros en `client/src/test/...`

<a id="e6"></a>

### 6 · F2 fase 1 — Protocolo binario

**Fecha:** 22/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F2 fase 1 — protocolo binario V1 en `core.net` con prefijo de longitud, mensajes `record` y codecs

**Prompt resumido.** Ejecutar F2 fase 1 (`docs/PROMPT-F2.md`): protocolo binario con prefijo de longitud y codecs.

**Qué se usó o modificó.**

- F2 fase 1 (protocolo binario en `core.net`): `Protocol` (`VERSION=1`, 64 KB), `MessageType` (18), mensajes como `record` (`Hello`, `RoomUpdate`, `MatchStart` con cuadrícula byte a byte, `Snapshot` en décimas de casilla, ...), `MessageCodec` (framing `[int longitud][byte tipo][payload]`, `read`→`null` en EOF ordenado, `ProtocolException` en tipo/longitud/payload inválidos), `HelloValidator` (puro: versión→clave→nombre), `Tile.code()`/`fromCode`;
- tests de ida y vuelta (17), de rechazo (9) y del validador (11);
- reescritura de 04 §4, nota de alcance F2 en 15 §6, exclusión SpotBugs justificada

**Archivos y entregables.**

- `core/src/main/.../net/` (25 archivos nuevos)
- `core/src/main/.../map/{Tile,FloorTile,IndestructibleWall,DestructibleBlock,ArtificialWall}.java`
- `core/src/test/.../net/{MessageCodecRoundTripTest,MessageCodecRejectTest,HelloValidatorTest}.java`
- `core/src/test/.../map/TileTest.java`
- `spotbugs-exclude.xml`
- `docs/plan/04`
- `docs/plan/15`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e7"></a>

### 7 · F2 fase 2 — Servidor headless y sala

**Fecha:** 22/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F2 fase 2 — servidor de sala, game loop 30 Hz, snapshots 20 Hz, límites de conexión y rate limiting

**Prompt resumido.** Ejecutar F2 fase 2 (`docs/PROMPT-F2.md`): servidor headless de sala con game loop y snapshots.

**Qué se usó o modificó.**

- F2 fase 2 (servidor headless de sala): `ServerConfig` (topes 16/6 por IP, timeouts, `emptyRoomCloseMillis`, `countdownMillis`), `MessageRateLimiter` (60 msg/s), `GameLoop` (30 Hz con acumulador y reloj inyectable, snapshots 20 Hz), `MatchSession` (World + intenciones + eventos→mensajes + héroes dormidos), `Room` (hilo propio, máquina OPEN/COUNTDOWN/IN_MATCH/FINISHED/CLOSED, inbox `ConcurrentLinkedQueue`, **sin `synchronized`**: cierre con flag `volatile` + `interrupt`), `RoomManager` (sala única pre-creada, topes total/IP, re-apertura de sala vacía con el mismo código), `GameServer` (`ServerSocket` + accept, una `ClientSession` por cliente con lector/escritor, `Ping`→`Pong`), `ServerMain` (CLI `--port`/`--password`), `core.util.Clock`/`SystemClock`, `World.removeHero`;
- se elimina el spike F0 (`spike.*`, su framing vive ya en `core.net`);
- tests unitarios (`ServerConfig`, `MessageRateLimiter`, `GameLoop`, `MatchSession`) e integración de red sobre sockets reales (`FakeClient`): 3 clientes juegan de principio a fin, desconexión→héroe dormido y retiro, `Hello` inválido, topes total/IP, cierre de sala vacía a los 10 s, `NO_ERES_ANFITRION`, transferencia de anfitrión;
- exclusión SpotBugs justificada para `MatchSession`/`Room`;
- verificación en vivo headless (3 clientes, countdown con reloj real)

**Archivos y entregables.**

- `core/src/main/.../util/{Clock,SystemClock}.java`
- `core/src/main/.../World.java` (+`removeHero`)
- `core/src/test/.../WorldTest.java`
- `server/src/main/.../{ServerConfig,MessageRateLimiter,MatchSession,GameLoop,RoomCommand,ClientSession,Room,RoomManager,GameServer}.java`
- `server/src/main/.../ServerMain.java`
- borrado de `server/src/{main,test}/.../spike/*`
- `server/src/test/.../{FakeClient,FakeClock,TestMaps,ServerConfigTest,MessageRateLimiterTest,GameLoopTest,MatchSessionTest,ServerIntegrationTest}.java`
- `spotbugs-exclude.xml`
- `AI-LOG.md`

<a id="e8"></a>

### 8 · F2 fase 3 — Cliente de red

**Fecha:** 24/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F2 fase 3 — `NetSession`, `ClientSocket`, predicción, interpolación y vistas online

**Prompt resumido.** Ejecutar F2 fase 3 (`docs/PROMPT-F2.md`): cliente de red y lobby.

**Qué se usó o modificó.**

- F2 fase 3 (cliente de red): `ClientSocket` (framing con `MessageCodec`, `Ping` cada 2 s, `TCP_NODELAY`), `NetConnection`, `NetSession` (CONNECTING→LOBBY→COUNTDOWN→MATCH→DISCONNECTED, hilo de red que publica estado/eventos), `SnapshotBuffer` (interpolación lineal, buffer ~3, retardo 100 ms), `HeroPrediction` (predicción local + reconciliación por tolerancia), `CollisionGrid`, `MainView` (menú Solo/Online), `OnlineView` (conexión, lobby con 3 tarjetas, countdown, partida con HUD de vida y ping, SFX por `GameEventMsg`, dormidos/muertos translúcidos), `LauncherConfig` (`--mode`/`--key` + `client.properties`), `DesktopLauncher` → `MainView`;
- fix del bucle infinito de `Projectile.update` al cruzar fronteras enteras hacia O/N (con test de regresión);
- 60 tests nuevos en 8 archivos (`ClientSocketTest`, `CollisionGridTest`, `HeroPredictionTest`, `LauncherConfigTest`, `NetSessionTest`, `OnlineViewTest`, `SnapshotBufferTest`, `MainViewTest`) + 2 en `ProjectileTest`;
- verificación en vivo en Xvfb con pixel scan y OCR de los 7 puntos del DoD (galería y runbook);
- `docs/uml/02-*` v6 + SVG

**Archivos y entregables.**

- `client/src/main/.../{ClientSocket,NetConnection,NetSession,SnapshotBuffer,HeroPrediction,CollisionGrid,MainView,OnlineView,LauncherConfig,DesktopLauncher}.java`
- `core/src/main/.../model/Projectile.java`
- `core/src/test/.../model/ProjectileTest.java`
- `client/src/test/.../*Test.java`
- `client.properties.example`
- `.gitignore`
- `spotbugs-exclude.xml`
- `docs/uml/*`
- `docs/runbooks/checkpoint-F2-fase-3.md`
- `docs/runbooks/demo-f2-fase-3/`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e9"></a>

### 9 · F2 fase 4 — Mapas procedurales

**Fecha:** 24/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F2 fase 4 — generación por semilla, 8 reglas `MapRule` (Strategy), validación y 300 semillas por estilo

**Prompt resumido.** Ejecutar F2 fase 4 (`docs/PROMPT-F2.md`): mapas procedurales deterministas con reglas de validez.

**Qué se usó o modificó.**

- F2 fase 4 (mapas procedurales): `MapStyle` (record de parámetros), `Violation`, `MapRule`/`MapValidator` (Strategy) + 8 reglas (R1–R8, `FairnessRule` parametrizada para R3/R4), `MapGraph` (BFS con arreglos), `ProtectedCells`/`MapTemplate` (esqueleto 31×19), `GeneratedMap`, `MapGenerator`, `RuleBasedMapGenerator` (puerto fiel de `mapgen_prototype.py` + segundo `fillDeadEnds` tras bloques), `FixedMapGenerator`;
- `Room` inyecta `MapGenerator` y `Random` de semillas, `RoomUpdate` gana `seed` (`Protocol.VERSION = 2`), `RoomManager`/`GameServer` propagan la inyección, `OnlineView` muestra la semilla;
- muro `(15,5)` en `vault01.txt` (R3/R4);
- tests de reglas, generador (900 semillas, simetría, celdas protegidas, tiempo), respaldo, codec y servidor;
- UML v7;
- verificación en vivo

**Archivos y entregables.**

- `core/src/main/.../map/*` (nuevos)
- `core/src/main/.../rules/GameConfig.java`
- `core/src/main/.../net/{Protocol,MessageCodec,RoomUpdate}.java`
- `core/src/main/resources/maps/vault01.txt`
- `core/src/test/.../map/*Test.java`
- `core/src/test/.../net/MessageCodecRoundTripTest.java`
- `server/src/main/.../{Room,RoomManager,GameServer,MatchSession}.java`
- `server/src/test/.../ServerIntegrationTest.java`
- `client/src/main/.../OnlineView.java`
- `client/src/test/.../NetSessionTest.java`
- `docs/plan/{04,12,14,15}`
- `docs/uml/02-*`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e10"></a>

### 10 · F2 fase 5 — Endurecimiento, LAN embebida y VPS

**Fecha:** 24/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F2 fase 5 — `ConnectionTarget`, `EmbeddedServer` (alojar partida), LAN, scripts de VPS y protocolo V3

**Prompt resumido.** Ejecutar F2 fase 5 (`docs/PROMPT-F2.md`): endurecer la red, botón alojar partida, LAN y VPS.

**Qué se usó o modificó.**

- F2 fase 5 (endurecimiento, LAN embebida y VPS): `ConnectionTarget` (record PUBLIC/LOCAL/OTHER), `ErrorCode.SERVIDOR_CERRADO` (`Protocol.VERSION = 3`), `ClientSession` (timeouts/keep-alive/rate-limit, ya de fase 2) + `ClientSocket.setKeepAlive(true)`, `LaggySocket` (200 ms RTT y 5 % pérdida de snapshots con semilla), `EmbeddedServer` + `localIpv4()`, `ConnectForm`/`ConnectView` (menú Online/LAN: público/local/otro, puerto y clave), `MainView` con 3 opciones (Solo / Online-LAN / Alojar partida) y `--mode host`, `OnlineView` con panel de alojamiento y `LAG`, `LauncherConfig` con `--lag` y alias de `client.properties`, `RoomManager.shutdown()` con `SERVIDOR_CERRADO`, `deploy.sh` + `deploy/crystalheist.service`;
- tests de rechazo/rate-limit/keepalive, `ConnectionTargetTest`, `LaggySocketTest`, `ConnectFormTest`, `EmbeddedServerTest` (partida de 3 y variante con lag);
- UML v8 + SVG/PNG;
- verificación en vivo Xvfb;
- además, tras la prueba en vivo: tope de 60 FPS en `DesktopLauncher` (sin vsync en Xvfb los 3 clientes quemaban ~360 % de CPU y 88 °C; con tope quedan en ~23 % y ≤66 °C), `localIpv4()` filtra puentes virtuales y prioriza la interfaz física, glifos `★/—/…/flechas` reemplazados por ASCII, shutdown hook en `EmbeddedServer` y `Ping` ruteado por `LaggySocket` (ping medido 201 ms con `--lag 200`)

**Archivos y entregables.**

- `core/src/main/.../net/{ConnectionTarget,ErrorCode,Protocol}.java`
- `client/src/main/.../{ClientSocket,LaggySocket,EmbeddedServer,ConnectForm,ConnectView,MainView,OnlineView,LauncherConfig,NetSession}.java`
- `client/pom.xml`
- `server/src/main/.../{RoomManager,GameServer}.java`
- tests en `core/server/client`
- `deploy.sh`
- `deploy/crystalheist.service`
- `spotbugs-exclude.xml`
- `client.properties.example`
- `docs/plan/{02,04,15}`
- `docs/uml/*`
- `docs/runbooks/checkpoint-F2-fase-5.md`
- `docs/decisiones.md`
- `README.md`
- `AGENTS.md`
- `AI-LOG.md`

<a id="e11"></a>

### 11 · F2 fase 6 — UML final, auditoría y DoD

**Fecha:** 25/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F2 fase 6 — UML de despliegue y secuencias, auditoría repetible, runbooks y cierre de F2

**Prompt resumido.** Ejecutar F2 fase 6 (`docs/PROMPT-F2.md`): UML final, auditoría exhaustiva y DoD de F2.

**Qué se usó o modificó.**

- F2 fase 6 (UML final, auditoría exhaustiva y DoD final): diagrama de despliegue + 3 secuencias (lobby→partida, desconexión a mitad de partida, latencia/interpolación) con PNG/SVG regenerados por mmdc;
- auditoría repetible `scripts/auditar.sh` (`mvn verify` + SpotBugs + JaCoCo por módulo + gitleaks + osv-scanner + zizmor + greps de las reglas de arquitectura);
- escenario de combate del DoD en vivo (`run-dod-combate.sh`: servidor + 3 clientes localhost, disparos y daño medido por píxeles de la barra de vida con `measure_hp.py`/`white_pixels.py`);
- informe de cierre de F2.
- **Sin código de producción**: sólo docs, UML, runbooks y herramienta de auditoría

**Archivos y entregables.**

- `docs/uml/{05-despliegue,06-secuencia-lobby-partida,07-secuencia-desconeccion,08-secuencia-latencia}` (.mmd/.svg/.png) + `docs/uml/README.md`
- `scripts/auditar.sh`
- `docs/runbooks/cierre-f6/` (`run-dod-combate.sh`, `measure_hp.py`, `white_pixels.py`, `capturas/`, `galeria.html`)
- `docs/runbooks/cierre-F2.md`
- `AI-LOG.md`

<a id="e12"></a>

### 12 · F3 fase 1 — Cristales y Núcleo de Energía

**Fecha:** 26/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 1 — `Crystal`, `Inventory<T>`, `EnergyCore` determinista y eventos de aparición/recogida

**Prompt resumido.** Ejecutar F3 fase 1 (`docs/PROMPT-F3.md`): cristales, recogida y Núcleo de Energía.

**Qué se usó o modificó.**

- F3 fase 1 (cristales y Núcleo de Energía): `item/Crystal` (mutable, centinela `LOOSE=-1`), `item/Inventory<T>` genérico, `map/EnergyCore` (generador periódico con *ready latch* y dispersión determinista con el `Random` inyectado), eventos `CrystalSpawned`/`CrystalPicked`, `World` (paso 6 del orden fijo: recogida punto-vs-AABB en orden de lista, cristales llevados siguen al portador, `spawnCrystal`/`updateCrystals`), `Hero` (`pickUp`, `crystalCount`, velocidad con peso `effectiveSpeed=base/(1+0.15n)`, `glowRadius`, `detectRadius`), `GameConfig` (+`CRYSTAL_SPAWN_SCATTER`), `Protocol.VERSION=4` (`Snapshot` += `crystals[]`+`carried`, `EventKind`/`GameEventMsg`/`MessageCodec`), `MatchSession.buildSnapshot` y **fix de `toMessage`** (no mapeaba los eventos de cristal → `IllegalArgumentException` cada tick del hilo de sala), cliente (`SnapshotBuffer`/`GameView`/`OnlineView`: cristales con borde negro, halo de brillo RF-13, HUD «Cristales: N»);
- **fix de color del HUD** (`font.setColor` en vez de `batch.setColor`: `font.draw` usa el color de la fuente, el contador salía del color de la clase);
- tests nuevos (`EnergyCoreTest` 8, `WorldCrystalTest` 7, `InventoryTest` 4, codec de eventos de cristal, `MatchSessionTest`) y runbook vivo `demo-f3-fase-1` (Test A cristal en el Núcleo, recogida ≥2, glow 3803 px en otra ventana, ratio de velocidad 0.778∈[0.55,0.85]);
- logging DBG temporal usado para el diagnóstico y **revertido** antes de commitear

**Archivos y entregables.**

- `core/src/main/.../item/{Crystal,Inventory}.java`
- `core/src/main/.../map/EnergyCore.java`
- `core/src/main/.../event/{CrystalSpawned,CrystalPicked}.java`
- ediciones en `World`
- `hero/Hero`
- `rules/GameConfig`
- `net/{EventKind,GameEventMsg,MessageCodec,Protocol,Snapshot}.java`
- `server/src/main/.../MatchSession.java`
- `client/src/main/.../{SnapshotBuffer,GameView,OnlineView}.java`
- tests en `core/server/client`
- `docs/plan/04-red-y-servidor.md`
- `docs/runbooks/demo-f3-fase-1/`
- `docs/runbooks/checkpoint-F3-fase-1.md`
- `AI-LOG.md`

<a id="e13"></a>

### 13 · F3 fase 2 — Zonas, depósito, muerte y respawn

**Fecha:** 26/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 2 — zonas de escape, depósito, muerte/respawn e invulnerabilidad

**Prompt resumido.** Ejecutar F3 fase 2 (`docs/PROMPT-F3.md`): zonas de escape y depósito, muerte y respawn.

**Qué se usó o modificó.**

- F3 fase 2 (zonas, depósito, muerte/respawn): eventos `HeroDied`/`HeroRespawned`/`CrystalDropped`/`CrystalDeposited`;
- `Character` con invulnerabilidad por tick (`setInvulnerable`/`isInvulnerable`, `takeDamage` la ignora — puerta única de daño —) y `restore()`;
- `Hero` con estado muerto (`beginDeath`/`finishDeath`, `respawnSecondsLeft`), puntaje (`depositedCount`/`addDeposited`) y `drainInventory()`;
- `World.addHero(hero, playerIndex)` (índice 1..3 = spawn/respawn/zona), pasos `updateHeroesLife`/`die` (derrame **en el sitio exacto** de la muerte, sin dispersión — RF-14 literal)/`respawn` (Spawn Point + 2 s de invulnerabilidad — RF-17)/`updateDeposits`+`deposit` (lote, solo zona propia, cristal sale del mapa — RF-11);
- protocolo **V4 ampliado sin bump** (fases 1–5 comparten el bump 3→4; el siguiente es 4→5 en fase 7): `Snapshot` += `deposited`/`respawnTicks`, codec de ida y vuelta de los 4 eventos;
- server (`MatchSession.buildSnapshot`/`respawnTicks`/`toMessage`, `Room.addHero(hero, i+1)`);
- client (`SnapshotBuffer` con guarda de estado `DEAD→ACTIVE` — no interpola la posición entre muerte y spawn; `OnlineView`/`GameView`: héroe muerto translúcido, HUD «Depositados» y «Respawn en N s», **fix ZONE→WHITE** del contador — el teal `#2c4a5e` era ilegible, lo descubrió el recorrido vivo; `LocalSession` juega el puesto 1);
- tests: `WorldLifeTest` (10: derrame en el sitio, eventos, otro héroe recoge el derrame, respawn a los 5 s, el muerto no se mueve, invulnerabilidad ignora daño, depósito propio/en lote/zona ajena no deposita, `addHero` rechaza índice inválido), codec, `MatchSessionTest.respawnTicks`, `SnapshotBufferTest`;
- runbook vivo `demo-f3-fase-2` con walk **closed-loop por tramo** (centroide del color de clase en la ventana de otro cliente: modos `ana`/`sofi`/`lui`), detección de muerte por píxeles rojos GUARD (`dead_scan`, umbral >50; el OCR de la palabra era poco confiable) y **velocidad efectiva con cristales** (`base/(1+0.15n)`: el walk del depósito a velocidad base se quedaba corta — corridas 7/10/11 derivaron en el laberinto) — **FAIL=0** en la corrida 12 (semilla 2135704562874903452): recogida «Cristales: 2», muerte 194 px rojos, respawn 1285 px, muerte B 192 px, ráfaga de invulnerabilidad ignorada, derrame 367 px, Luis recoge 5, «Depositados: 5», control 272 px ≈ 30 de daño

**Archivos y entregables.**

- `core/src/main/.../event/{HeroDied,HeroRespawned,CrystalDropped,CrystalDeposited}.java` (nuevos)
- ediciones en `World`
- `hero/Hero`
- `model/Character`
- `net/{EventKind,GameEventMsg,MessageCodec,Snapshot}.java`
- `server/src/main/.../{MatchSession,Room}.java`
- `client/src/main/.../{SnapshotBuffer,OnlineView,GameView,LocalSession}.java`
- tests en `core/server/client`
- `docs/plan/04-red-y-servidor.md`
- `docs/decisiones.md`
- `docs/runbooks/demo-f3-fase-2/`
- `docs/runbooks/checkpoint-F3-fase-2.md`
- `AI-LOG.md`

<a id="e14"></a>

### 14 · F3 fase 3 — Guardias, visión y sabotaje

**Fecha:** 26/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 3 — IA de guardias con patrón State, A*, visión, trampas del Saboteador y muro artificial

**Prompt resumido.** Ejecutar F3 fase 3 (`docs/PROMPT-F3.md`): guardias con patrulla/persecución/búsqueda, visión y sabotaje.

**Qué se usó o modificó.**

- F3 fase 3 (guardias, visión y sabotaje): paquete `guard` con patrón State (`PatrolState`/`ChaseState`/`SearchState`, timers de `05` §2), `Guard` (extiende `Character`), `PathFinder` (A\* 4 vecinos, recálculo cada 0,4 s), `PatrolRoute` (waypoints del mapa, 100 semillas sin atascarse), `VisionSensor` (cono 90°/5 casillas + LOS Bresenham + brillo ≤4 con ≤2 muros; camuflaje/invulnerable/muerto no se detectan), `GuardSpawner` (inicial + escalado +1/90 s hasta 4);
- `combat/Trap` (dueño, radio 1,5, 35 daño, no daña a su dueño, sí a guardias que reaparecen a los 8 s);
- `World` (paso de guardias/trampas, contacto 20 con cooldown 1 s + 0,5 s invulnerabilidad mínima, línea de vista compartida);
- `ArtificialWallAbility` dual (muro enfrente + trampa propia; rechaza por guardia vivo o cierre de rutas A\*/BFS; `WallPlaced`/`WallRejected`);
- `Projectile` daña guardias;
- red **V4 ampliado sin bump** (`Snapshot` += `guards[]`/`traps[]`, `GameEventMsg` 7 componentes con `guardId`, 5 eventos apéndiceados con ordinales intactos);
- server (`MatchSession` snapshot/eventos, `Room.startMatch` spawna guardias — el modo solo no);
- client (`OnlineView` dibuja guardias, cono por celdas con LOS local y trampas, `WallPlaced`→`CollisionGrid` — antes el muro era invisible en online; `SnapshotBuffer` interpola guardias sin cruzar muerte/respawn, trampas no se interpolan);
- **fix** `WallPlaced` (commit aparte);
- runbook vivo `demo-f3-fase-3` (3 corridas: clamping de regiones ±100 px, cámara de Ana por la ventana fija de Sofi, 3 reintentos de Luis — corrida final FAIL=0: trampa 100→0 px, muro 700 px, cono 8485 px, barra 1285→128→muerte, patrulla evidenciada);
- `GenSpawns.java` + `plan_fase3.py` (BFS de rutas/casillas de trampa)

**Archivos y entregables.**

- `core/src/main/.../guard/*` (10 clases nuevas)
- `core/src/main/.../combat/Trap.java`
- `core/src/main/.../event/{GuardAlerted,GuardLostTarget,TrapPlaced,TrapExploded,WallPlaced}.java`
- ediciones en `World`
- `hero/Hero`
- `ability/ArtificialWallAbility`
- `combat/Projectile`
- `map/MapGraph`
- `rules/GameConfig`
- `net/{EventKind,GameEventMsg,MessageCodec,Snapshot}.java`
- `server/src/main/.../{MatchSession,Room}.java`
- `client/src/main/.../{OnlineView,SnapshotBuffer,GameView}.java`
- tests en `core/server/client`
- `docs/plan/{02,04}`
- `docs/decisiones.md`
- `docs/runbooks/demo-f3-fase-3/`
- `docs/runbooks/checkpoint-F3-fase-3.md`
- `AI-LOG.md`

<a id="e15"></a>

### 15 · F3 fase 4 — Bonus (RF-18..20)

**Fecha:** 27/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 4 — jerarquía `Bonus` con 4 subclases, aparición al romper bloques y efectos temporales

**Prompt resumido.** Ejecutar F3 fase 4 (`docs/PROMPT-F3.md`): bonus de camuflaje, vida, velocidad y sobrecarga (RF-18..20).

**Qué se usó o modificó.**

- F3 fase 4 (bonus, RF-18..20): paquete `item` con **jerarquía de clases** (no enum — el UML de `02` §3/§5 exige `Bonus <<abstract>>` con `apply`/`expire`/`getDuration`; el «enum ×4» del PROMPT queda descartado y anotado): `Bonus` (abstract, extiende `GameObject`), `HealthPotion` (+30 HP instantáneo), `SpeedBooster` (6 s: coeficiente de peso 0,075 y ×1,25 de velocidad), `Supercharger` (**ventana de 5 s**: cooldown a cero y `useAbility` no consume dentro), `Camouflage` (5 s: `glowRadius=0`/`detectRadius=0` vía `Hero`, los guardias no lo detectan — RF-20), `BonusFactory` (elección con el `Random` inyectado);
- eventos `BonusSpawned(bonusId,bonusType)`/`BonusPicked(heroId,bonusType)`;
- `World`: `destroyBlockAt` sigue siendo la única puerta de rotura (drop 25 % `BONUS_DROP_CHANCE` — RF-18), recogida AABB, **un efecto a la vez** (recoger uno de duración reemplaza al activo con su `expire()`) y el **reloj de activos en el `World`** (`LinkedHashMap<Integer,ActiveBonus>`; `Hero` solo primitivos — corrige SpotBugs EI_EXPOSE_REP por rediseño);
- red **V4 ampliada sin bump**: `Snapshot` += séptimo componente `bonuses[]` (`SnapshotBonus(id,xTenths,yTenths,typeCode 0..3)`, no se interpolan — `reference()` como las trampas) y `SnapshotHero` += `camouflaged`/`boosterTicks`/`superchargeTicks`, `GameEventMsg` += `BONUS_SPAWNED` (sin payload)/`BONUS_PICKED(heroId)` apéndiceados;
- server (`MatchSession`: snapshot con bonus/efectos y eventos);
- client (`GameView`/`OnlineView`: bonus con borde negro y color por tipo — `bonusColor` placeholder compartido, héroe camuflado α=0.35 **sin halo**, local y remoto; `SnapshotBuffer.InterpolatedHero.camouflaged`);
- tests `BonusTest`/`BonusFactoryTest`/`WorldBonusTest` (drop con semilla fija, un efecto a la vez, caducidad y **integración: un guardia NO detecta al camuflado con `VisionSensor`**), codec de ida y vuelta, `MatchSessionTest`, `SnapshotBufferTest`;
- **runbook vivo `demo-f3-fase-4` en modo solo** (determinista: semilla 12345, mapa `vault01`, **RNG congelado con N=8 cristales** — el `EnergyCore` llena el tope a los ~48 s y lleno el tope el consumo cesa; sonda headless `PlanFase4` compila y verifica al inicio: crate (14,3) → CAMOUFLAGE, disparo desde (14,2) mirando abajo, ruta `down:1;left:1`): corrida 1 **FAIL** — los tramos separados por `;` se perdían (`for seg in $PATH_SEGS` no parte por `;`: Ana se quedó en la columna 15 y la bala chocó el muro (15,5); diagnosticado con el bbox marrón de los crates = `camX` 112) + el nombre «Ana» antialiasado casaba con el filtro CAMO (22 px falsos);
- correcciones `tr ';' ' '` + **check 2b** (la columna se verifica con el crate #7a5c3e debajo de Ana — la cámara centra al héroe y la cuenta de cyan no distingue columnas) + región por debajo del nombre;
- corrida 2 **FAIL=0**: drop 110 px, recogida 0 px, blend 380 px, caducidad blend 0 → cyan 380 px (duración 5 s — RF-19/20);
- «el guardia lo pierde» **SIN VERIFICAR en vivo** (solo no spawna guardias, decisión de fase 3) — cubierto por `WorldBonusTest`

**Archivos y entregables.**

- `core/src/main/.../item/{Bonus,BonusFactory,Camouflage,HealthPotion,SpeedBooster,Supercharger}.java` (nuevos)
- `core/src/main/.../event/{BonusSpawned,BonusPicked}.java` (nuevos)
- ediciones en `World`
- `hero/Hero`
- `rules/GameConfig`
- `net/{EventKind,GameEventMsg,MessageCodec,Snapshot}.java`
- `server/src/main/.../MatchSession.java`
- `client/src/main/.../{GameView,OnlineView,SnapshotBuffer}.java`
- tests en `core/server/client`
- `docs/plan/{02,04}`
- `docs/decisiones.md`
- `docs/runbooks/demo-f3-fase-4/`
- `docs/runbooks/checkpoint-F3-fase-4.md`
- `AI-LOG.md`

<a id="e16"></a>

### 16 · F3 fase 5 — Victoria de Extracción (RF-21/22)

**Fecha:** 27/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 5 — `ExtractionVictory`, cuenta regresiva, muerte súbita y ganador

**Prompt resumido.** Ejecutar F3 fase 5 (`docs/PROMPT-F3.md`): regla de victoria de Extracción, cuenta regresiva y empate.

**Qué se usó o modificó.**

- F3 fase 5 (victoria de Extracción, RF-21/22 — **compuerta de la fase 7**): `rules/ExtractionVictory` como **clase con estado** (no la interfaz `VictoryCondition` del UML `02`; colaborador tick-eado por `World` tras `updateDeposits`, precedente `EnergyCore.tick`): el primero en depositar 10 cristales dispara la cuenta final de 10 s (`CountdownStarted(leaderId)`);
- un rival **vivo** en la celda del centro de la zona del líder roba 1 depositado cada 2 s (`STEAL_SECONDS`; `addDeposited(-1)`, NO se transfiere) y si el total baja de 10 la cuenta se cancela (`CountdownCancelled(stealerId)`);
- la cuenta llega a 0 → gana el líder (la cuenta activa **pausa** el límite de tiempo);
- límite global de 8 min: más depositados gana, empate → muerte súbita de 30 s (`SUDDEN_DEATH_SECONDS`; baseline de `depositedCount`, quien lo supere gana en orden de registro, timer agotado → `NO_WINNER`);
- **crédito de bajas** para las stats del `MatchEnd`: `Character.lastAttackerId` + overload `takeDamage(int, int)` (la de 1 arg delega con −1; el daño sigue teniendo una sola puerta), `Hero.killCount`, `World.die()` acredita al último atacante identificado (proyectil por `ownerId`, trampa por dueño; el contacto de guardia queda en −1 y no acredita), `restore()` limpia el rastro;
- protocolo **V4 ampliado sin bump** (`EventKind` += `COUNTDOWN_STARTED`/`COUNTDOWN_CANCELLED` apéndiceados al final, ordinales intactos, payload en `heroId`; el bump 4→5 es la fase 7);
- server `MatchSession` cierra el encuentro **una sola vez** (`matchOver` + early-return en `tick`, `finishMatch` difunde `buildMatchEnd` con ganador y stats por jugador) y los **héroes dormidos que se van archivan sus stats en `retiredStats` antes de `removeHero`** (sin eso la pantalla final daba 0/0 a quien se fue — bug cazado por test);
- client `NetSession` += estado `GAME_OVER` (pegajoso: el `RoomUpdate(OPEN)` de la sala reabierta no lo pisa; solo se alcanza desde MATCH; `dismissGameOver()` → LOBBY) y `OnlineView`: **pantalla de ganador** (nombre o «¡EMPATE!», stats de bajas + cristales y semilla; ENTER/ESC/SPACE la descarta) + **banner de cuenta final** desde eventos con reloj local (solo display; la cuenta la lleva el servidor) + reset de retícula/predicción ante un `MatchStart` nuevo (la revancha dibujaba el mapa viejo);
- **runbook vivo `demo-f3-fase-5` cazó un bug de producción** (corrida 1): un disparo hacia el oeste desde la columna del borde salía de la retícula (col=−1) — los mapas generados no tienen borde completo de muro — y `hitTile` llamaba a `tileAt` fuera de rango → `ArrayIndexOutOfBoundsException` **en cada tick que congelaba el hilo de la sala** (33k SEVERE, snapshots obsoletos, nunca llegaba el `MatchEnd`);
- corrección con comprobación de límites en `Projectile.update` (fuera de la retícula el proyectil se pierde) y test de regresión rojo→verde;
- runbook con 2 bots headless `BotFase5` por sockets reales (BFS sobre la cuadrícula del `MatchStart`, recoge del Núcleo, deposita hasta 10, dispara a guardias cercanos) + Ana gráfica en Xvfb como espectadora y 10 checks de píxel;
- `wait_grep` falla temprano si un bot sale antes o el servidor reporta SEVERE;
- 3 corridas (1 FAIL: AIOOBE; 2: 10/11 — check 4 mal calibrado, la captura del lobby resultó píxel a píxel idéntica a la referencia de fase 2, el app estaba bien; 3 **FAIL=0**: cuenta `leader=3`, banner GLOW=262 px, `MATCHEND winner=3 1:0:0 3:1:10 2:1:10` con **crédito de bajas en vivo** (1 kill por bot), overlay 58.1→4.4, stats WHITE=486 px, dismiss→lobby WHITE=112 px, servidor cierra y reabre la sala);
- `mvn -q verify` verde: **439 tests** (core 270 / server 41 / client 128)

**Archivos y entregables.**

- `core/src/main/.../rules/ExtractionVictory.java` (nuevo)
- `core/src/main/.../event/{CountdownStarted,CountdownCancelled}.java` (nuevos)
- ediciones en `World`
- `hero/Hero`
- `model/{Character,Projectile}`
- `rules/GameConfig`
- `net/{EventKind,GameEventMsg,MessageCodec}.java`
- `server/src/main/.../MatchSession.java`
- `client/src/main/.../{NetSession,OnlineView}.java`
- tests en `core/server/client`
- `docs/plan/{02,04}`
- `docs/decisiones.md`
- `docs/runbooks/demo-f3-fase-5/`
- `docs/runbooks/checkpoint-F3-fase-5.md`
- `AI-LOG.md`

<a id="e17"></a>

### 17 · F3 fase 6 — HUD del cliente

**Fecha:** 27/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 6 — HUD, niebla de guerra, avisos, muerte súbita y pantallas de fin en el cliente

**Prompt resumido.** Ejecutar F3 fase 6 (`docs/PROMPT-F3.md`): HUD del cliente, niebla de guerra y pantallas de fin.

**Qué se usó o modificó.**

- F3 fase 6 (HUD del cliente, 3.8): **niebla de guerra = oscurecimiento simple** (decisión 10 del PROMPT): clase `client/FogOfWar` **pura** (sin libGDX) con `RADIUS_FULL=6`/`RADIUS_MAX=10`/`MAX_ALPHA=0.8` — las constantes viven en el cliente (la niebla es solo display; el servidor no la conoce);
- oscurecimiento por casilla según distancia euclídea al héroe local, dibujado tras las entidades del mundo y **antes del HUD** (HUD y banners son espacio de pantalla y no se oscurecen), en ambas vistas (`OnlineView`+`GameView`).
- **Signos de alerta de guardia** (S9 de `07`, versión simple; la animada con rebote = F4): `OnlineView.symbolFor` CHASE→«!»/SEARCH→«?»/PATROL→nada sobre el guardia (el estado ya viaja en el snapshot desde fase 3; solo `OnlineView`, el modo solo no dibuja guardias).
- **Indicadores de efectos** (diferidos de la fase 4): clase `client/HeroEffects` pura (orden fijo BOOSTER/SUPERCHARGER/CAMOUFLAGE, puntos 6×6 px sobre la cabeza en colores `Palette.BONUS_*`);
- `SnapshotBuffer.InterpolatedHero` += `boosterTicks`/`superchargeTicks` (estado discreto del snapshot base, no se interpola — **sin cambio de protocolo**).
- **Banner de muerte súbita** (diferido de la fase 5, decisión (e)): record `SuddenDeathStarted` **sin payload** (la duración la conoce `GameConfig.SUDDEN_DEATH_SECONDS` en los dos extremos), emitido por la rama de empate de `ExtractionVictory.checkTimeLimit`;
- `EventKind.SUDDEN_DEATH` apéndiceado tras `COUNTDOWN_CANCELLED` (ordinales intactos; V4 ampliada sin bump — el bump 4→5 es la fase 7);
- banner «¡MUERTE SÚBITA! N…» con reloj local (solo display) mutuamente excluyente con el banner de la cuenta final.
- **Barra de cooldown en `OnlineView`**: el PROMPT la daba por existente pero solo estaba en `GameView`;
- el snapshot no lleva el cooldown (cambiarlo sería cambio de protocolo y la VERSION 4 se queda) → **estimación display-only** desde el último `AbilityIntent` enviado (función pura `cooldownRemaining`; mismo patrón que el reloj local del banner de cuenta);
- el layout del HUD espeja a `GameView`.
- **Fix** (`a80387d`): `iniciarPartida` reinicia también banners y cooldown en cada `MatchStart` nuevo (el banner de súbita sobrevivía una revancha rápida — el de la cuenta final estaba protegido por su guarda «restante ≤ 0» y el de súbita no).
- Tests: `FogOfWarTest` (3: fronteras y rampa monótona), `HeroEffectsTest` (2), `OnlineViewTest` +2 (signo por estado, cooldown aplastado a [0, duración]), `SnapshotBufferTest` +1 (los ticks viajan), core +2 (súbita se emite/no se emite, round-trip) y `MatchSessionTest` +1 — `mvn -q verify` verde con **449 tests** (core 272 / server 41 / client 136).
- Runbook vivo `demo-f3-fase-6` reutilizando `BotFase5` (tolera eventos desconocidos) y las regiones de fase 5: **corrida 1 FAIL=0 (10/10)** — niebla en rejilla 8×5 max=69.9/min=16.8/**ratio=4.15** (calibrada en las dos direcciones: sin niebla la captura de fase 5 da 1.63 → falla; con niebla el smoke de solo da 3.99 → pasa), nombre 38 px CRYSTAL, **barra de cooldown 1264 px** (en fase 5 la franja daba 0), «K listo» 57 px + OCR exacto, sin banner antes de la cuenta (GLOW=0), `COUNTDOWN leader=2` + banner GLOW=333 px;
- el OCR del nombre quedó como aviso (fuente fina: lee «Pam…» por «Ana») y la región de «K listo» se recalibró contra el smoke de solo (filas 40..54, la fuente pinta con el borde superior en `hudY-26`).
- SIN VERIFICAR en vivo (documentado en el checkpoint): banner de súbita (exige empate en el límite de 8 min — cambiar `MATCH_SECONDS` es balance), signos de guardia e indicadores de efectos en vivo, y el reinicio en revancha

**Archivos y entregables.**

- `core/src/main/.../event/SuddenDeathStarted.java` (nuevo)
- ediciones en `net/{EventKind,GameEventMsg,MessageCodec}.java` y `rules/ExtractionVictory.java`
- `server/src/main/.../MatchSession.java`
- `client/src/main/.../{FogOfWar,HeroEffects}.java` (nuevas)
- `{OnlineView,GameView,SnapshotBuffer}.java`
- tests en `core/server/client`
- `docs/plan/{02,04}`
- `docs/decisiones.md`
- `docs/runbooks/demo-f3-fase-6/`
- `docs/runbooks/checkpoint-F3-fase-6.md`
- `AI-LOG.md`

<a id="e18"></a>

### 18 · F3 fase 7 — Salas múltiples, partida rápida y revancha

**Fecha:** 27/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 7 — protocolo V5, `RoomManager`, partida rápida, revancha y lista de salas

**Prompt resumido.** Ejecutar F3 fase 7 (`docs/PROMPT-F3.md`): salas múltiples, quick play, rematch y lista de salas.

**Qué se usó o modificó.**

- F3 fase 7 (salas múltiples, partida rápida y revancha, 3.12–3.15): protocolo **VERSION 4→5** con `QuickPlay`/`CreateRoom(visibility)`/`JoinRoom(code)`/`ListRooms`/`Rematch` (C→S) y `RoomList` (S→C) apéndiceados al final de `MessageType` (ordinales de F2 intactos; round-trip de codec);
- `RoomInfo(code, players, maxPlayers, mapStyle, state)` — `maxPlayers` viaja para que el cliente no asuma el tope y `joinable()` es deducida;
- `RoomUpdate` += `visibility`;
- `SALA_NO_EXISTE` en uso.
- Servidor: `RoomManager` multi-sala (`ServerConfig.maxRooms`: LAN/embebido 1, online 4) con `createRoom`/`joinByCode`/`quickPlay`/`listPublic`;
- `quickPlay` = la pública `OPEN` más antigua con puesto libre (`createdAt`+código) o crea una;
- códigos 4 letras `ABCDEFGHJKLMNPQRSTUVWXYZ` (sin I ni O) normalizados y sin colisión en 1000 generaciones;
- límites de 15 §7 (2 salas seguidas → `DEMASIADAS_SOLICITUDES`);
- revancha = `ready=true` del remitente (`Room.handleRematch`), `afterMatch` reabre con semilla nueva, todos listos → cuenta por la ruta de `ReadyToggle`, en `IN_MATCH` → `SALA_EN_PARTIDA`;
- **diferido** el cierre de sala inactiva 10 min (15 §3, anotado en `decisiones.md`).
- Cliente: estado `ROOM_MENU` con `RoomMenuForm` **pura** (testeable sin libGDX) + `RoomMenuView` (rápida, crear con P, unirse con código, lista de públicas que se refresca ~3 s);
- lobby con código enorme (fuente 2.3×) + chip de visibilidad;
- `GAME_OVER` con revancha (R/ENTER/SPACE) y salir (ESC);
- guarda del `RoomUpdate` rancio.
- Tests de 15 §9: `MultiRoomTest` + `MultiRoomIntegrationTest` (6 clientes falsos en 2 salas sin mezclarse, caída de un cliente no afecta a la otra, errores, privadas, tope, rate-limit, sala vacía, `hostId`) + `RoomMenuFormTest` + `NetSessionTest` +19 — `mvn -q verify` verde con **494 tests** (core 279 / server 60 / client 155).
- Runbook vivo `demo-f3-fase-7` (servidor + 5 bots headless `BotFase7` + Ana gráfica en Xvfb; 24 checks 0→12b): corrida 6 **FAIL=0** — QuickPlay agrupa y crea salas con anfitriones distintos, menú/lista/lobby por OCR+píxeles (código ZWAC 4/4, chip, lista crece), **MatchEnd disjuntos por sala** (ZWAC=[1 2 3] vs JVEP=[4 5 6], sin mezcla en vivo con 6 clientes), «revancha» OCR en la pantalla de fin y revancha en vivo con semilla nueva + 2.º «partida empezó». 6 corridas;
- bugs cazados y corregidos: (1) **`GuardSpawner` del escalado ofrecía casillas cuyo bloque había roto un proyectil** —pisible en la retícula viva del `World` pero bloque en la generada— y `PatrolRoute.compute` valida el origen sobre la generada → `IllegalArgumentException` SEVERE en el hilo de la sala (bug latente desde fase 3, destapado por las semillas del runbook);
- fix: candidatas pisables en **ambas** retículas, test de regresión rojo→verde sobre la semilla 24026702172814420;
- (2) bots sin keep-alive recibían EOF a los 10 s (`SO_TIMEOUT`) → ping 2 s en `BotFase7`;
- (3) el runbook lanzaba a D/E/F sin el argumento `rematch` (bug del script: salían tras el `MatchEnd` sin pedir revancha);
- (4) OCR del código enorme: psm 6 no lo lee, psm 8+4×+eng sí (Q↔O tratado con ≥3/4 letras);
- `ocr_region.py` += `OCR_SCALE`/`OCR_LANG`/`OCR_PSM` backward-compatible;
- (5) umbral 5a recalibrado (>100: los glifos finos U/Y dan ~192 px frente a ~397 de Q/O);
- (6) layout `RoomMenuView` (cajas 44 px, `>` en vez de `▶` — la fuente default no trae glifos de flecha) y `OnlineView` (GLOW del código en `codeFont`: `font.setColor` no afecta a otra instancia — salía en blanco)

**Archivos y entregables.**

- `core/src/main/.../net/{MessageType,Protocol,MessageCodec,QuickPlay,CreateRoom,JoinRoom,ListRooms,RoomList,RoomInfo,Rematch,RoomUpdate,ErrorCode}.java`
- `core/src/main/.../guard/GuardSpawner.java` (+`GuardSpawnerTest.java`)
- `server/src/main/.../{RoomManager,Room,ServerConfig,RoomCommand}.java`
- `client/src/main/.../{RoomMenuForm,RoomMenuView,OnlineView,NetSession,MainView}.java`
- tests en `core/server/client`
- `docs/runbooks/demo-f3-fase-7/{run-fase7.sh,BotFase7.java,capturas/}`
- `docs/runbooks/demo-f2-fase-5/ocr_region.py`
- `docs/runbooks/checkpoint-F3-fase-7.md`
- `docs/plan/{04,13,15}`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e19"></a>

### 19 · F3 fase 8 — UML v9, auditoría y DoD de F3

**Fecha:** 27/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F3 fase 8 — UML v9 (14 diagramas), runbook `demo-f3-dod`, auditoría y cierre de F3

**Prompt resumido.** Ejecutar F3 fase 8 (`docs/PROMPT-F3.md`): UML, auditoría y DoD de F3.

**Qué se usó o modificó.**

- F3 fase 8 (UML, auditoría y DoD de F3): **UML v9** — 14 diagramas en `docs/uml/` (6 nuevos: `09-estados-guardia`, `12-estados-heroe`, `10-secuencia-partida`, `11-secuencia-salas`, `14-secuencia-disparar`, `13-clases-red-protocolo`; `02-clases-dominio-f0` → v9 con la API real de F3: `Bonus`+`BonusFactory`, `Guard` State, `PathFinder`, `VisionSensor`, `GuardSpawner`, `EnergyCore`, `ExtractionVictory`, `RoomManager` multi-sala, `NetSession` 7 estados; `03-estados-partida` → v2 con muerte súbita y revancha), exportados a SVG+PNG con mmdc 12.2.0 — documentado el límite `maxTextSize` de Mermaid v12 (50 000 chars; `02` necesita config con 1 000 000 y `--size 2800`).
- **Auditoría** `scripts/auditar.sh` EXIT=0: 494 tests (core 279/server 60/client 155), SpotBugs 4.10.5 0 bugs, gitleaks 8.30.1 0 fugas (158 commits), osv-scanner 2.8.1 0, zizmor v1.33.1 0, JaCoCo core 93,6 %/server 87,0 %/client 33,1 %.
- **DoD de F3 en vivo** (runbook `demo-f3-dod`, corrida 3 FAIL=0): partida de Extracción con 3 jugadores (2 bots por socket real + cliente gráfico en Xvfb), guardias=2, 46 cristales recogidos, 34 depósitos, 4 bonus, IA de guardias viva (56 `GUARD_ALERTED`, 38 `GUARD_LOST_TARGET`, 112 `HERO_DAMAGED`), ganador con `MatchEnd` y pantalla verificada por píxeles (título GLOW + OCR «iGANO B!», stats WHITE, OCR «revancha»);
- 3 corridas con semillas y ganadores distintos

**Archivos y entregables.**

- `docs/uml/*` (14 diagramas + README)
- `docs/runbooks/demo-f3-dod/{run-dod.sh,BotDod.java,capturas/}`
- `docs/runbooks/checkpoint-F3-fase-8.md`
- `docs/runbooks/cierre-F3.md`
- `AI-LOG.md`
- **sin cambios en core/server/client**

<a id="e20"></a>

### 20 · F4 fase 0 — Preflight y línea base

**Fecha:** 27/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 0 — verificar línea base de tests y recalibrar probabilísticamente el check 4 del DoD de F3

**Prompt resumido.** Ejecutar F4 fase 0 (`docs/PROMPT-F4.md`): preflight, línea base de tests y DoD de F3.

**Qué se usó o modificó.**

- F4 fase 0 (preflight y línea base): `mvn -q verify` EXIT=0 con **494 tests** (core 279/server 60/client 155, recount de surefire);
- runbook `demo-f3-dod` sobre los jars frescos: corrida 1 **FALLA check 4** (`BONUS_SPAWNED=0`) — **no es regresión**: esa partida tuvo 2 bloques rotos y el drop es 25 % por bloque, P(0)=0.75²=56 % (comportamiento esperado);
- el check estaba mal calibrado.
- **Corrección del runbook** (probabilísticamente honesto): OK con ≥1 bonus (con nº de bloques en el mensaje);
- FALLA solo con ≥20 bloques y 0 bonus (P≈0.3 %: señal real de regresión del drop, RF-18);
- AVISO con P(0|k)=0.75^k calculada en bash cuando hay pocos bloques.
- Corrida 2 post-corrección **FAIL=0**: sala WQYF, 3 jugadores, guards=2, 42 recogidas/21 depósitos/38 `CRYSTAL_DEPOSITED`, **12 bonus de 30 bloques**, 18 `GUARD_ALERTED`/10 `GUARD_LOST_TARGET`/72 `HERO_DAMAGED`, ganador con título GLOW 91 px (OCR «iGANO A!»), stats WHITE 392 px, OCR «revancha»;
- 7a/7b AVISO por diseño (niebla; evidencia = eventos servidor + tests). ffmpeg 8.0.1 con x11grab verificado para el DoD de video de F4.
- Decisión de fase: **seguir en `feat/F3-reglas-completas`** (F4 appenda encima, un solo push por fase)

**Archivos y entregables.**

- `docs/runbooks/demo-f3-dod/run-dod.sh` (check 4 recalibrado)
- `docs/runbooks/checkpoint-F4-fase-0.md` (nuevo)
- `AI-LOG.md`
- **sin cambios en core/server/client**

<a id="e21"></a>

### 21 · F4 fase 1 — Audio completo

**Fecha:** 28/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 1 — 27 SFX y 3 pistas sintetizados, `AudioMixer`, `SfxMap` y determinismo de audio

**Prompt resumido.** Ejecutar F4 fase 1 (`docs/PROMPT-F4.md` §6): audio completo sintetizado.

**Qué se usó o modificó.**

- F4 fase 1 (audio completo, doc `06` + `PROMPT-F4` §6): catálogo de **27 SFX** sintetizados (`SfxSynth` +23: interfaz ui_hover/ui_click/ready/count_tick/match_start/victory/defeat, héroes death/respawn/shield_on/pierce_shot, sabotaje trap_place/trap_explode, cristales crystal_spawn/crystal_pickup/crystal_drop/deposit, bonus, guardias guard_alert/guard_lost, mapa core_hum/final_alarm) + **3 pistas** (`MusicSynth`: menu_loop 12 s, match_loop 8 s, final_loop 2 s; loops **sin costura**: señal 0 en las fronteras o ciclos enteros).
- Nuevas clases puras testeables: `SfxMap` (evento→cue con pitch/volumen; `eventCue` de red y `domainCue` de dominio son espejo; pitch de recogida S8 +6 %/cristal con tope 12; `BONUS_SPAWNED` silencioso por diseño; bonus **genéricos** hasta el bump V6 de la fase 5 — el evento de red no viaja con el tipo), `AudioMixer` (master 0.8/música 0.55/SFX 0.9 + mute; persistencia en `audio.properties` del directorio de trabajo, convención `client.properties`; archivo ausente/corrupto/NaN → defaults, el audio nunca rompe el arranque), `GameAudio` (pegamento libGDX: carga los 30 WAV, música excluyente NONE/MENU/MATCH, ducking de la cuenta final al 40 % + `final_loop` encima — doc 06 §6.3 —, ambientes por proximidad `core_hum` <6 casillas / `guard_chase` CHASE <10 casillas; la posee `MainView`, se pasa a las vistas por `setAudio`, sin dispositivo de audio el juego sigue en silencio).
- Cableado: `MainView` (carga la mezcla, música de menú, hover/click del menú, dispose al final), `GameView` (eventos del mundo vía `playDomain`, disparo por diferencia de proyectiles, música MATCH + fanfarria en `startMatch`, ambiente por distancia al Núcleo y guardias en CHASE), `OnlineView` (eventos de red vía `playEvent` con el carried del snapshot local, música/sting por transición de estado con guarda `lastAudioState`, tic-tac por segundo del banner de cuenta final, ducking en COUNTDOWN_STARTED/SUDDEN_DEATH y unduck en CANCELLED, lobby con CLICK/READY, ambiente sobre el último snapshot).
- **API de libGDX 1.14.2**: `Sound.play/loop` devuelven `long` (no existe `SoundId`);
- los loops ambiente gestionan manjador con `stop(long)`.
- **Bugs cazados**: `AudioMixer` aceptaba `NaN` en los volúmenes (`Float.parseFloat("NaN")` no lanza; test rojo → fix con `Float.isNaN`→default) y `save` duplicaba `file.getParent()` (SpotBugs NP_NULL → variable local);
- `GameAudio.mixer()` fuera (getter muerto);
- `beep.wav` del spike F0 **borrado** (recurso muerto, nada lo cargaba) con su fila de `CREDITS.md` fuera.
- `SfxGenerator` ampliado: genera los 27 SFX + 3 pistas (WAV 16-bit mono 44100) en `sfx/` y `music/`;
- **26 filas nuevas en `CREDITS.md`** (formato propio/sintetizado).
- SpotBugs: las 3 inyecciones del motor vivo (`GameAudio` ctor, `GameView/OnlineView.setAudio`) excluidas con porqué en `spotbugs-exclude.xml` (mismo patrón que `ClientSocket`/`RoomMenuView`/`LaggySocket`).
- Tests: `SfxSynthTest` +3 (duraciones/fundido del catálogo F4 espejando las fórmulas, loops casando en fronteras, determinismo y rango 16-bit), `MusicSynthTest` 6 (duraciones 12/8/2 s, no silencioso, sin recortar más que ±0.95, determinismo, fronteras ≈0), `AudioMixerTest` 10 (defaults, clamp, efectivos, mute, round-trip de propiedades, ausente/corrupto/NaN → defaults, save/load con `@TempDir`), `SfxMapTest` 8 (todos los `EventKind` con cue salvo BONUS_SPAWNED, habilidad por tipo, espejo dominio↔red con nombre/pitch/volumen, pitch S8 con tope y negativos, rangos de la cue e IAE de nombre vacío, UiCue en catálogo, **integridad**: los 27+3 recursos existen en el classpath).
- `mvn -q verify` verde con **521 tests** (core 279/server 60/client 182) y SpotBugs 0 bugs.
- Runbook de regresión `demo-f3-dod` sobre los jars frescos: ver `docs/runbooks/checkpoint-F4-fase-1.md`

**Archivos y entregables.**

- `client/src/main/.../{SfxSynth,MusicSynth,AudioMixer,SfxMap,GameAudio,MainView,GameView,OnlineView}.java`
- `client/src/main/.../dev/SfxGenerator.java`
- `client/src/main/resources/sfx/*.wav` (23 nuevos + `beep.wav` borrado)
- `client/src/main/resources/music/*.wav` (3 nuevos)
- `client/src/test/.../{SfxSynthTest,MusicSynthTest,AudioMixerTest,SfxMapTest}.java`
- `CREDITS.md`
- `spotbugs-exclude.xml`
- `docs/decisiones.md`
- `docs/runbooks/checkpoint-F4-fase-1.md`
- `AI-LOG.md`

<a id="e22"></a>

### 22 · F4 fase 2 — Efectos visuales (caja de jugos)

**Fecha:** 28/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 2 — 7 clases puras display + `MatchEffects`: screen shake, partículas, textos flotantes, viñeta…

**Prompt resumido.** Ejecutar F4 fase 2 (`docs/PROMPT-F4.md` §7): efectos visuales/juice.

**Qué se usó o modificó.**

- F4 fase 2 (efectos visuales, doc `07` + `PROMPT-F4` §7 — la caja de jugos): **7 clases puras display (sin libGDX, testeables) + fachada `MatchEffects`** (mismo patrón que `FogOfWar`: la simulación no los conoce, el servidor manda): `ScreenShake` (S2: trauma² con `MAX_OFFSET_PX=9`, `Random` inyectado, decae con dt; las vistas suman el offset a la cámara), `Particles` (S3: capacidad fija, gravedad por tipo `KIND_SHOT`/`KIND_IMPACT`/`KIND_BLOCK`/`KIND_EXPLOSION`, `burstShot/burstImpact/burstBlock/burstExplosion`), `FloatingTexts` (A8: «-N» de daño y «cristal +1» que suben `RISE_TILES_PER_SEC=0.9` y viven `LIFETIME_SECONDS=0.9`), `DamageFlash` (S1: sprite en blanco `FLASH_SECONDS=0.08` pico `PEAK_ALPHA=0.9`; re-disparar reinicia), `HpBarTrail` (S6: copia roja retrasada — espera y luego desciende hasta el HP real), `Vignette` (A11: `HP_THRESHOLD=0.25`, `alphaAt` 0 sobre el umbral y rampa a `MAX_ALPHA=0.42` con HP a 0; `pulseAlpha` seno [0,1], período 0.85 s la viñeta y 0.55 s el borde S7; constantes de presentación del cliente), `AlertBounce` (S9: rebote vertical del signo «!»/«?» al pasar a Chase/Search).
- **Semillas inyectadas como `long`** y derivadas con splitmix64 (`mix64`): determinismo sin `Math.random()` ni `Random` expuesto (SpotBugs).
- **`MatchEffects`** = único pegamento: ganchos semánticos (`onHeroDamaged(x,y,damage,local)`, `onHeroDied`, `onShot`, `onTrapExploded`, `onBlockDestroyed`, `onCrystalPicked`, `setHpTarget`) + dibujo (`drawWorld` tras la niebla, `drawFlash`, `drawVignette`, `drawCountdownBorder`);
- compone `ScreenShake`/`Particles`/`FloatingTexts`/`DamageFlash`/`HpBarTrail` + `Map<Integer,AlertBounce>` por guardia;
- `Vignette` estático.
- **Cableado**: `GameView` (solo) y `OnlineView` (online) poseen `new MatchEffects(System.nanoTime())`;
- ganchos por eventos de dominio (`HeroDamaged`, `HeroDied`, `BlockDestroyed`, `TrapExploded`, `CrystalPicked`) / `GameEventMsg` (`efectoDeEvento`);
- el número sale sobre la víctima (local o rival), destello y sacudida solo si la víctima es local;
- disparo por nacimiento de proyectil (`seenProjectiles` / diferencia de ids porque `World` compacta con `removeIf`).
- **Fix del signo de alerta** (`OnlineView`): dibujado **encima** del guardia (`gy + guardSize/2 + 10f − hop`) con rebote `AlertBounce` (antes lo tapaba).
- **Latido A11**: SFX `heartbeat` (28.º, 27→28) sintetizado en `SfxSynth`/`SfxGenerator` (doble pulso grave 65 Hz «lub-dub», ciclo 0.8 s sin costura) + fila en `CREDITS.md`;
- `GameAudio.updateHeartbeat` (vida < 25 % y vivo).
- **Correcciones de la fase**: (1) el modo solo **no tiene guardias** (`spawnInitialGuards` solo lo llama `Room.startMatch`) → el código de dibujo de guardias de `GameView` (premisa falsa de sesiones previas) se **eliminó como código muerto**;
- el bucle de guardias del ambiente (fase 1) queda dormente.
- (2) En solo el héroe **nunca recibe daño** (trampas excluyen al dueño; sin guardias ni rivales) → los efectos de daño se verifican en **online**.
- (3) Bugs cazados por tests (rojo→fix): `HpBarTrail.update` perdía el tiempo sobrante de la espera;
- `Vignette.alphaAt` no aplastaba HP negativo.
- (4) Gap anotado para F5: `GameView` no dibuja trampas (`OnlineView` sí).
- **Runbook vivo `demo-f4-fase-2`** (online Xvfb :95, puerto 5559): `BotAggro` (persigue a Ana por BFS, dispara hasta ~15 % de vida y se detiene para sostener la viñeta; marcas `AGRO shot anaHp=N/90` y `STATE hp=…`), `BotDod`, Ana gráfica (Tirador id 3, spawn 28.5/9.5 → pantalla 688/224);
- `scan_fase2.py` (pos/vignette/effects/trail sobre capturas root 1024×520 con ventana en (0,36));
- corrida 1 **FALLÓ** (bugs del runbook: Check 2 contaba `HERO_DAMAGED` antes del primer impacto; banda de números demasiado arriba donde los «-N» ya decaían) → corregidos (Check 2 al final con marcas acumuladas; banda y∈[sy−56, sy−12] con exclusión neutral spread<48 de la etiqueta «Ana» WHITE y del nombre cian del HUD) y **corrida 2 FAIL=0**: sala SSFX, 3 jugadores;
- Check 2: 10 disparos + 16 `HERO_DAMAGED hero=3`;
- **Check 3 duro: viñeta 32016 px GUARD ≥ 500, verificada visualmente** (marco rojizo en los 4 bordes);
- números 94→145 (+51, glifos verificados);
- destello +374;
- trail 1112 px (barra roja ~0.87 sobre HP ~0.11, verificado);
- Ana sobrevive.
- Regresión `demo-f3-dod` sobre los jars de la fase: **FAIL=0** (sala DLAX, 40/20 recogidas/depósitos, 94 daños, ganador verificado).
- **UML** `02-clases-dominio-f0` += las 8 clases (`<<PURA>>` ×7 + fachada con composición, relaciones `GameView/OnlineView --> MatchEffects`, `..> Vignette`), re-exportado SVG+PNG con mmdc 12.2.0 (`maxTextSize=1000000`, `--size 2800`);
- las 8 clases renderizan en el SVG.
- `mvn -q verify` verde: **586 tests** (core 279 / server 60 / client 247, +65 en 8 archivos de test), SpotBugs 0.
- **Protocolo sin cambios** (VERSION=5; el bump V6 es la fase 5)

**Archivos y entregables.**

- `client/src/main/.../{MatchEffects,ScreenShake,Particles,FloatingTexts,DamageFlash,HpBarTrail,Vignette,AlertBounce}.java` (nuevas)
- `{GameView,OnlineView,GameAudio,SfxSynth,SfxMap}.java`
- `client/src/main/.../dev/SfxGenerator.java`
- `client/src/main/resources/sfx/heartbeat.wav` (nuevo)
- `client/src/test/.../{MatchEffectsTest,ScreenShakeTest,ParticlesTest,FloatingTextsTest,DamageFlashTest,HpBarTrailTest,VignetteTest,AlertBounceTest}.java` (nuevas)
- `{SfxSynthTest,SfxMapTest}.java`
- `CREDITS.md`
- `docs/uml/02-clases-dominio-f0.{mmd,svg,png}`
- `docs/runbooks/demo-f4-fase-2/{run-fase2.sh,BotAggro.java,scan_fase2.py,capturas/}`
- `docs/runbooks/checkpoint-F4-fase-2.md`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e23"></a>

### 23 · F4 fase 3 — Niebla con luces, minimapa y flecha de zona

**Fecha:** 28/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess (pendiente de revisión humana de la fase)

**Para qué.** F4 fase 3 — niebla con luces (A1), minimapa (A2) y flecha de zona (A3), todo display puro

**Prompt resumido.** Ejecutar F4 fase 3 (`docs/PROMPT-F4.md` §8): luces en la niebla, minimapa y flecha de zona.

**Qué se usó o modificó.**

- F4 fase 3 (niebla con luces A1, minimapa A2, flecha de zona A3 — `PROMPT-F4` §8): **código y tests del cliente** — `FogOfWar` reescrita (rampa base intacta + `alphaAt(dist,x,y,lights)` con punch de la luz más cercana, record `Light`, `coreLightRadius` 3±0.75 período 2 s, `CRYSTAL_LIGHT_RADIUS=2.5`);
- `Minimap` nueva (geometría pura Y-up: cuadro 150 px esquina inferior derecha, `showsRival` = brillo y no camuflaje);
- `EdgeArrow` nueva (pura y genérica, la comparte M4 fase 7: rayo→clamp al rectángulo insetado, `Placement(visible,x,y,angleDeg)`);
- cableado en `GameView` y `OnlineView` (luces por fotograma con guard de null, `dibujarMinimap` tras el HUD, `dibujarFlechaZona` con `ShapeRenderer.triangle` tras `batch.end()`, pulso del Núcleo con `renderEpochNano`+`System.nanoTime()` solo display).
- **21 tests puros nuevos** (FogOfWar 9, Minimap 5, EdgeArrow 7);
- `mvn -q verify` verde con 604 tests (core 279/server 60/client 265), SpotBugs 0.
- **Runbook vivo `demo-f4-fase-3`** (modo SOLO, Xvfb :95, `scan_fase3.py` + `run-fase3.sh`): gradiente A1 ratio 3.82 ≥ 2.2 (el pixel scan que exige la spec), luz del Núcleo 1024 px cian puro (discriminante: sin luz sería (42,134,153)), minimapa borde 912/punto propio 30/GLOW 36, precondición A3 zona visible en spawn 3003 px, flecha tras maniobra anclada a muros 161 px en el borde superior;
- regresión DoD `demo-f3-dod` FAIL=0.
- Bugs del runbook cazados y corregidos en la fase (tolerancia ±18 del escáner zone casaba con muros atenuados → ±3; banda de la flecha ensanchada por el tramo D variable).
- **UML v10** `02-clases-dominio-f0` += API de luces, `Minimap`, `EdgeArrow` y relaciones;
- re-exportado SVG+PNG con mmdc 12.2.0.
- Checkpoint `docs/runbooks/checkpoint-F4-fase-3.md`;
- fila en `docs/decisiones.md`.
- Sin cambio de protocolo (VERSION 5; bump V6 en fase 5).

**Archivos y entregables.**

- `client/src/main/.../{EdgeArrow,FogOfWar,GameView,Minimap,OnlineView}.java`
- `client/src/test/.../{EdgeArrowTest,FogOfWarTest,MinimapTest}.java`
- `docs/uml/02-clases-dominio-f0.{mmd,svg,png}`
- `docs/runbooks/demo-f4-fase-3/{run-fase3.sh,scan_fase3.py}`
- `docs/runbooks/demo-f3-dod/capturas/`
- `docs/runbooks/checkpoint-F4-fase-3.md`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e24"></a>

### 24 · F4 fase 4 — Ajustes, LAN UDP y cierre de sala inactiva

**Fecha:** 28/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 4 — menú de ajustes/ayuda (A4), descubrimiento UDP LAN y cierre de sala inactiva

**Prompt resumido.** Ejecutar F4 fase 4 (`docs/PROMPT-F4.md` §8): ajustes, descubrimiento UDP LAN y cierre de sala inactiva.

**Qué se usó o modificó.**

- F4 fase 4 (ajustes A4, descubrimiento UDP LAN y cierre de sala inactiva — `PROMPT-F4` §8, docs `13` §4.4 y `15` §3): **A4 menú de ajustes/pausa local** — `SettingsForm` **pura** (patrón `RoomMenuForm`: campos `VOLUME_MASTER/MUSIC/SFX/MUTE/FULLSCREEN/CONTROLS/DONE`, pasos `VOLUME_STEP=0.1`, fuente de verdad = `AudioMixer` inyectado) + `ControlsHelp` **pura** (teclas `07` §6 + `oneLiner()`) + `SettingsView` (modal `InputProcessor`; al cerrar guarda `AudioMixer.save`→`audio.properties` y aplica pantalla completa **best effort**).
- Accesible con **tecla S** desde el menú principal (`MainView.openSettings`, `menuInputLock`=2 fotogramas) y desde la **partida online** (ESC→pausa→**ENTER**: `OnlineView.openMatchSettings`; `renderMatch` early-return mientras el menú está abierto, `updateMatch` deja de leer entrada; **no pausa el servidor** — `NetSession` sigue recibiendo en su hilo daemon).
- La mezcla se inyecta en `OnlineView` (`setAudioMixer`) y se conserva aunque `audio` sea null.
- Lobby con `ControlsHelp.oneLiner()`;
- overlay de pausa «Enter: ajustes».
- **Descubrimiento UDP LAN** — protocolo `CRYSTALHEIST|DISCOVER|1` / `…|OFFER|1|host|puertoTCP|players|max` al UDP **5556** (juego TCP 5555): `ServerOffer` (record + `parse` defensivo + `buildOffer`), `LanDiscovery` (`scan` broadcast+interfaces con dedupe, `scanOn` loopback), `LanResponder` (Runnable/AutoCloseable, puerto inyectable) — **en el anfitrión** (`MainView.startHosting`→`startLanResponder`), no en `ServerMain` (el standalone online/VPS no descubre).
- `ConnectForm` += `LAN_SCAN`/`applyOffer`/`offerLabel`;
- `ConnectView` += BUSCAR LAN + overlay `SCANNING/RESULTS/EMPTY` (scan en hilo daemon, `lanScanGeneration`).
- **Cierre de sala inactiva 10 min** — `ServerConfig` += `inactiveRoomCloseMillis` (defecto 10 min, validación `>0`);
- mecanismo en **`Room.runOnce()`** (no un sweep del `RoomManager`): `lastActivityMillis`+`touchActivity()` (lo llaman `handle()` y `afterMatch()`), check solo `OPEN` y sala no vacía (**no pisa** el cierre de vacía 10 s; `IN_MATCH` no se cierra), `closeRoom(String motivo)`.
- **SpotBugs**: 9 hallazgos → NPE real de `ServerOffer.parseIntOrEmpty` arreglado (`split(...,-1)` nunca da null), código muerto `SettingsForm.audio()` fuera, exclusiones de diseño documentadas con porqué.
- **Runbook `demo-f4-fase-4`** (Xvfb :95): ajustes desde el menú principal (S→OCR «Volumen»/«Ajustes», 5×↓+ENTER→OCR «Controles»/«Disparar», ESC+ESC→vuelta) + barras de volumen 6930 px (=defaults 0.8/0.55/0.9×14) + **LAN loopback con las clases reales** (`LanLoopback.java` compilado contra `client.jar`).
- Regresión DoD `demo-f3-dod` FAIL=0 (46/21/38, guards=2, ganador=1).
- **UML v11** += `AudioMixer`/`SettingsForm`/`SettingsView`/`ControlsHelp`/`ServerOffer`/`LanDiscovery`/`LanResponder`/`ConnectView_LanState` + API de fase 4 en `ServerConfig`/`Room`/`MainView`/`OnlineView`/`ConnectForm`/`ConnectView`;
- re-exportado SVG+PNG (corregido: el `;` en etiqueta de relación es separador de sentencias en mermaid).
- `mvn -q verify` verde con **639 tests** (core 279/server 65/client 295), SpotBugs 0.
- Sin cambio de protocolo (VERSION 5; bump V6 en fase 5)

**Archivos y entregables.**

- `server/src/main/.../{ServerConfig,Room}.java`
- `client/src/main/.../{ServerOffer,LanDiscovery,LanResponder,SettingsForm,ControlsHelp,SettingsView,ConnectForm,ConnectView,MainView,OnlineView}.java` (6 nuevas)
- tests en `server/client` (`ServerOfferTest`, `LanDiscoveryTest`, `SettingsFormTest`, `ControlsHelpTest`, `ConnectFormTest`+4, `ServerIntegrationTest`+3, `ServerConfigTest`+2, `EmbeddedServerTest`)
- `spotbugs-exclude.xml`
- `docs/uml/02-clases-dominio-f0.{mmd,svg,png}`
- `docs/runbooks/demo-f4-fase-4/{run-fase4.sh,scan_fase4.py,lanhelper/…/LanLoopback.java,capturas/}`
- `docs/runbooks/checkpoint-F4-fase-4.md`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e25"></a>

### 25 · F4 fase 5a — Strategy de balance e inyección en `World`

**Fecha:** 28/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 5a — `Features`, `Mutator`, `MatchRules`, `MatchOptions` e inyección sin romper el PDF exacto

**Prompt resumido.** Ejecutar F4 fase 5a (`docs/PROMPT-F4.md` §8): Strategy de balance detrás de Features/Mutator.

**Qué se usó o modificó.**

- F4 fase 5a (Strategy de balance — doc 16 §M3, `PROMPT-F4` §8 fase 5 dividida en 5a/5b): **core + refactor de inyección** — clases nuevas en `core/rules`: `Features` (9 interruptores M1-M9; `NONE`=PDF exacto, `DEFAULT`=prioridades 1-5 encendidas; el boceto del doc 16 §2 tiene 6 flags y mete `seed` en `MatchOptions` — la semilla ya la transporta `MatchStart`), `Mutator` (enum NONE/APAGON/FRENESI/PLOMO/OIDO_FINE/TURBO con 9 multiplicadores sobre `GameConfig`; `randomPick` con `Random` inyectado da NONE el 40 % y el pool es `values()[1..]` sin campo estático — immune al orden de inicialización de enums), `MatchRules` (valores finales ya multiplicados; `of(Mutator)` = `GameConfig` × mutador; cubre **solo** los valores que cambia un mutador — el resto del balance se queda en `GameConfig` para no crear una abstracción especulativa) y `MatchOptions` (features+mutator+style, rechaza nulos; sin semilla).
- Refactor retrocompatible: `World` += ctor de 3 args y `rules()` (el de 2 delega en `MatchRules.of(NONE)`);
- `Hero` += campo `rules` — cooldowns multiplicados en el ctor (nacen ahí), `glowRadius()`×`glowMul`, `weightCoefficient()`×`weightMul`, velocidad×`speedMul`;
- `HeroFactory.create` overload con reglas (el de 4 args delega en NONE — ~50 sitios de llamada intactos);
- `Shooter`/`Tank`/`Saboteur` += ctor con reglas (la sonda de embestida del Tanque usa `world.rules().speedMul()`);
- `EnergyCore` (periodo/tope), `ExtractionVictory` (límite global) y `VisionSensor` (cono) leen `world.rules()`.
- APAGON baja **solo** `glowRadius`: el doc 16 §M3 lo acota a «glowRadius y la capa de oscuridad del cliente» y `detectRadius` (4.0+0.5·n) es fórmula aparte — tocar la detección sería balance del equipo humano. 23 tests nuevos: `MatchRulesTest` 7 (equivalencia NONE≡GameConfig + valor final de cada mutador), `MutatorTest` 5 (modificadores + distribución 40 % con semilla fija, 20000 muestras en ventana 37-43 % + cobertura del enum), `FeaturesTest` 2, `MatchOptionsTest` 4 y `MatchRulesWiringTest` 5 de **cableado real** (el Núcleo de FRENESI spawna a los 3 s, el héroe de TURBO tiene cooldowns ×0.8, el de APAGON brilla ×0.6, el de PLOMO pesa ×1.5).
- **UML v12** `02-clases-dominio-f0` += las 4 clases + API de `World`/`Hero`/`HeroFactory`/subclases + sección de relaciones F4 5a;
- re-exportado SVG+PNG con mmdc (**trampa de mermaid**: un `:` dentro de la etiqueta de una relación parte la sentencia y rompe el parseo — va con `—`, igual que el `;` de la fase 4).
- Regresión DoD `demo-f3-dod` FAIL=0 (sala ANPH: 44 recogidas/21 depósitos/38 eventos, guards=2, 8 bonus de 26 bloques, 32 alertas de guardia, ganador=2, OCR «iGANO B!») — confirma que el refactor no cambió ningún comportamiento visible.
- `mvn -q verify` verde con **662 tests** (core 302 / server 65 / client 295), SpotBugs 0.
- **Sin cambio de protocolo** (VERSION 5; el bump V6 único, `SET_MATCH_OPTIONS`, el lobby y el panel `--dev` son la fase 5b)

**Archivos y entregables.**

- `core/src/main/.../rules/{Features,Mutator,MatchRules,MatchOptions}.java` (nuevos)
- ediciones en `World.java`
- `hero/{Hero,HeroFactory,Shooter,Tank,Saboteur}.java`
- `map/EnergyCore.java`
- `rules/ExtractionVictory.java`
- `guard/VisionSensor.java`
- tests en `core/src/test/.../rules/{MatchRulesTest,MutatorTest,FeaturesTest,MatchOptionsTest,MatchRulesWiringTest}.java`
- `docs/uml/02-*` (mmd+svg+png)
- `docs/decisiones.md`
- `docs/runbooks/checkpoint-F4-fase-5a.md`
- `AI-LOG.md`

<a id="e26"></a>

### 26 · F4 fase 5b — Contrato V6 del protocolo

**Fecha:** 28/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 5b — protocolo V6: `SET_MATCH_OPTIONS`, 25 tipos de mensaje, 28 eventos y stats S10

**Prompt resumido.** Ejecutar F4 fase 5b (`docs/PROMPT-F4.md` §5/§8): contrato de red V6 para las mecánicas extra.

**Qué se usó o modificó.**

- F4 fase 5b (contrato V6 — el bump único de protocolo de F4, `PROMPT-F4` §5/§8): **protocolo** — `Protocol.VERSION` 5→**6**;
- `MessageType.SET_MATCH_OPTIONS` nuevo (apéndice ordinal 24; 25 tipos);
- `EventKind` 20→**28** (+NOISE_EMITTED, SURGE_WARNING, SURGE_FIRED, LEADER_MARKED, LEADER_CLEARED, BARREL_EXPLODED, DASH_USED, AWARDS_COMPUTED — los emite el servidor en F6-F9, ya viajan definidos para un solo bump);
- `GameEventMsg` 7→**12** componentes (+`bonusType` −1=N/A, +`radius`, +`seconds`, +`source` 1-5, +`awards` con record anidado `Award(heroId, titleCode 0-5)`);
- `MatchEnd.PlayerResult` 3→**6** (+`deaths`, +`blocksBroken`, +`damageDealt` — daño solo a rivales, los guardias no cuentan);
- `HelloAccepted` += `devMode`;
- `RoomUpdate` y `MatchStart` += `mutator`+`features` (máscara 9 bits con `Features.mask()`/`fromMask()`, bits altos ignorados al leer);
- `bonusType` validado `0..CODE_CAMOUFLAGE` al decodificar (helper `readBonusType`, mismo criterio que el snapshot).
- **Servidor** — `ServerConfig` += `devMode` (15.º componente, `lanConfig` hereda, helper `withDevMode`);
- `ServerMain` parsea `--dev` como bandera suelta;
- `Room` inicia `Features.DEFAULT`+`Mutator.NONE`, `handleSetMatchOptions` (solo anfitrión, no en partida, normaliza mutador→NONE con M3 apagado) difunde por `RoomUpdate`;
- `startMatch` inyecta `MatchRules.of(mutator)` en `World` 3-arg y `HeroFactory.create` 5-arg (cierre del cableado 5a);
- `MatchSession` 8-arg viaja features/mutator en `MatchStart` y las 3 stats nuevas en `MatchEnd` (incluidas las de héroes retirados por dormidos).
- **Stats S10 en core** — `Hero` += contadores `deaths/blocksBroken/damageDealt` + accessors;
- `World.die` cuenta muertes;
- `destroyBlockAt(col,row,breakerId)`/`breakDestructibleBlocksIn(Rect,breakerId)` acreditan bloques (proyectil=ownerId, Tanque=embestida);
- `World.creditDamage(attackerId, amount)` desde Projectile y trampa (acredita al dueño la trampa; se conta el golpe que alcanza, no la mitigación).
- **Cliente** — `NetSession.devMode()`;
- lobby: línea de mutador (**V**, anfitrión, solo con M3 encendido) + **panel de interruptores `--dev`** (**P**; anfitrión+servidor `--dev`; A/D recorre, W/S/J/ENTER alterna bit, ESC sigue saliendo) con hints dinámicos;
- pantalla final += columnas Muertes/Bloques/Daño;
- niebla ×`glowMul` en 3 sitios y cono de guardia ×`guardVisionRange` vía `MatchRules.of(matchStart.mutator())` (display: el servidor manda);
- `GameView` dibuja trampas (gap de fase 2 cerrado).
- **Audio** — 4 variantes de bonus (`bonus_health/booster/supercharger/camouflage`; código desconocido→genérico) + 6 cues de eventos M1-M9 (`noise_ping`, `surge_alarm`, `surge_burst`, `leader_ping`, `dash_whoosh`, `awards`);
- catálogo 28→**38** (10 recetas `SfxSynth` + `bonusCue(int)` + `SfxGenerator` + 10 WAV + 10 filas `CREDITS.md`);
- `BONUS_SPAWNED` sigue silencioso por diseño.
- **Tests** — nuevo `WorldStatsTest` (7: muertes, bloques con/sin autor, embestida Tanque, creditDamage, proyectil `SHOOTER_PRIMARY_DAMAGE`, trampa `TRAP_DAMAGE`), nuevo test de integración `setMatchOptionsSoloAnfitrionYPropagaPorRoomUpdate` (sockets reales: no anfitrión→NO_ERES_ANFITRION, propagación por RoomUpdate, normalización M3);
- round-trip V6 completo (`MessageCodecRoundTripTest`: helloAccepted ×2, roomUpdate ×3, matchStart ×2, setMatchOptions ×3, 8 eventos nuevos, bonus con tipo, matchEnd 6 ints), `MessageCodecRejectTest` += bonusTypeFueraDeRango, `FeaturesTest` += máscara ida-y-vuelta y bits altos, `ServerConfigTest` += devMode, `MatchSessionTest` ctor 8-arg ×3 + aserciones S10, `SfxMapTest` += variantes de bonus y fallback (payload 12 args);
- actualizados todos los call-sites de los records (HelloAccepted ×2 args, RoomUpdate/MatchStart/ServerConfig/GameEventMsg/PlayerResult) en server y client.
- `mvn verify` verde con **676 tests** (core 313 / server 67 / client 296), SpotBugs 0.
- Regresión DoD `demo-f3-dod` sobre los jars V6: **FAIL=0** (sala GPHK, 3 jugadores, 32 recogidas/14 depósitos, guards=2, 4 bonus de 16 bloques, ganador=1, OCR «iGANO A!»).
- **UML v13** `13-clases-red-protocolo` reescrito al contrato V6 + re-exportado SVG/PNG.
- **SIN VERIFICAR**: panel `--dev` en vivo (cubierto por tests de codec y sala; el recorrido visual queda para el playtest humano), mutador jugado de verdad en partida completa (propagación testeada), audibilidad de los 10 SFX nuevos

**Archivos y entregables.**

- `core/src/main/.../net/{Protocol,MessageType,EventKind,GameEventMsg,HelloAccepted,RoomUpdate,MatchStart,MatchEnd,MessageCodec,SetMatchOptions}.java`
- `core/src/main/.../{World.java,hero/Hero.java,hero/Tank.java,model/Projectile.java}`
- tests `core/.../WorldStatsTest.java` (nuevo) + round-trip/reject/features/config
- `server/src/main/.../{ServerConfig,ServerMain,ClientSession,Room,RoomCommand,RoomManager,MatchSession}.java` + tests de integración
- `client/src/main/.../{NetSession,OnlineView,GameView,SfxMap,SfxSynth,dev/SfxGenerator}.java` + tests de cliente
- `client/src/main/resources/sfx/*.wav` (10 nuevos)
- `CREDITS.md`
- `docs/uml/13-clases-red-protocolo.{mmd,svg,png}`
- `docs/plan/04-red-y-servidor.md` §4
- `docs/plan/15-salas-y-matchmaking.md` §6
- `docs/decisiones.md`
- `docs/runbooks/checkpoint-F4-fase-5b.md`
- `AI-LOG.md`

<a id="e27"></a>

### 27 · F4 fase 6 — M1 ruido y M2 sobrecarga del Núcleo

**Fecha:** 28/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 6 — M1 ruido (los guardias lo oyen) y M2 sobrecarga del Núcleo

**Prompt resumido.** Ejecutar F4 fase 6 (`docs/PROMPT-F4.md` §Fase 6): mecánicas M1 (ruido) y M2 (sobrecarga).

**Qué se usó o modificó.**

- F4 fase 6 (M1 ruido + M2 sobrecarga — `PROMPT-F4` §Fase 6, doc 16 §M1/§M2): **M1 ruido** — `World.emitNoise(heroId, point, baseRadius, source)` gateado por `features.noise()`;
- radio efectivo = base × `rules.noiseMul()` (OIDO_FINE ×2);
- **BFS flood-fill por celdas transitables** desde la casilla del ruido (muros bloquean el sonido, doc 16 §M1; vecinos N→E→S→O en orden fijo — determinismo);
- los guardias alcanzados reaccionan vía `Guard.hearNoise(point)` → **Búsqueda** hacia el punto (`alertTo`, signo «?» del cliente por convención S9 previa; un guardia en CHASE también reacciona — SearchState re-adquiere al ver);
- cooldown `GUARD_NOISE_REACTION_COOLDOWN_SECONDS = 3` por guardia (`noiseCooldown` en `tickTimers`/`respawn`).
- Fuentes: disparo 6/source 1 (`World.shoot`), perforante 9/source 2 (`PiercingShot.activate`), embestida 7/source 3 (`TankShield.activate`), trampa 10/source 4 (`explodeTrap`, autor = dueño), bloque 5/source 5 (`destroyBlockAt`, autor = breakerId).
- `NoiseEmitted` se emite **siempre** con el flag ON (aunque nadie oiga): las ondas del cliente.
- **M2 sobrecarga** — programación en `EnergyCore.tickSurge` (gateada por `features.surge()`): primera a `SURGE_FIRST_SECONDS = 60`, intervalo 75, tope `SURGE_MAX_PER_MATCH = 4`;
- aviso a 55 s (`SurgeWarning`, una vez por sobrecarga), fuego a 60 (`SurgeFired` + ráfaga de `SURGE_BURST_CRYSTALS = 4` en celdas ortogonales transitables —si faltan, scatter en el centro— + `World.alertGuardsToPoint(centro)`, alarma global que ignora la espera de ruidos).
- **Los cristales de ráfaga no cuentan para el tope de sueltos** (lectura literal de doc 16 §M2): `Crystal` += flag `surge` (`markSurge`/`isSurge`), `World.spawnSurgeCrystal`, el check de tope del spawner normal pasa a `looseCrystalCountExcludingSurge()` (`looseCrystalCount()` sigue viendo la realidad).
- **Compatibilidad**: el ctor de 3 args de `World` delega en `Features.NONE` (modo solo y tests PDF-exactos);
- el de 4 inyecta los interruptores que conserva `Room` entre revanchas (`Room.startMatch` → `new World(map, random, rules, features)`).
- **Cliente** — clase pura `NoiseWaves` (spawn/update/active/clear, reloj monotono por parámetro, `WAVE_LIFETIME_SECONDS = 1.1`, `RINGS = 3`) poseída por `OnlineView`: `NOISE_EMITTED` → olas GLOW concéntricas (`dibujarOlasRuido`, pase `ShapeRenderer` tras `batch.end()`, 3 anillos que se expanden y apagan);
- `SURGE_WARNING` → banner «¡SOBRECARGA DEL NÚCLEO! N…» (reloj local, un peldaño bajo el de súbita) + luz roja pulsante sobre el Núcleo (`dibujarLuzSobrecarga`, latido ~1,5 Hz);
- `SURGE_FIRED` limpia el aviso;
- reset en `iniciarPartida`/`resetMatch` (revancha).
- SFX ya cableados por `SfxMap` (5b).
- **Tests** — `WorldNoiseTest` 10 (disparo→SEARCH, muro bloquea, radio por camino ≠ recta, OIDO_FINE ×2, flag apagado, evento sin guardias, trampa, bloque lejos/cerca, perforante+embestida, cooldown 3 s), `WorldSurgeTest` 5 (aviso 55 s, fuego 60 s, tope 4 por partida, ráfaga ignora el tope pero no lo ocupa, flag apagado) y `NoiseWavesTest` 5 (nacimiento, expiración, progreso topeado, orden, clear).
- **Bugs cazados por los tests** (rojo→fix): mapas de test no rectangulares (fila de 12), falta de spawns `a/b/c` (el héroe moría y `respawn` petaba con NPE), off-by-one por acumulación binaria de `1/30` en los umbrales de tiempo (margen de un peldaño).
- **Runbook vivo `demo-f4-fase-6`** (solo bots, sin Xvfb, puerto 5561): sala GNRQ con 3 bots → **437 NOISE_EMITTED** y **1 aviso + 1 sobrecarga en vivo** (partida ~115 s de reloj), MATCHEND con ganador;
- corrección del diagnóstico de duración (el grep original cazaba `t=` de otros patrones y daba 3209 s).
- Regresión DoD `demo-f3-dod`: corrida 1 **FALLA solo check 4** (22 bloques rotos, 0 bonus; P(0)≈0.2 % — el drop no se tocó: `random.nextFloat() < BONUS_DROP_CHANCE` intacto y testeado en `WorldBonusTest`), re-corrida **FAIL=0** (sala RCQH: 64 recogidas/13 depósitos/22 `CRYSTAL_DEPOSITED`, 6 bonus de 26 bloques, guards=2, 100 alertas de guardia, ganador=1, OCR «iGANO A!») — la corrida 1 fue aleatoriedad, no regresión.
- **UML v13** `02-clases-dominio-f0` += `World` 4-arg/`features()`/`emitNoise`/`alertGuardsToPoint`/`spawnSurgeCrystal`/`looseCrystalCountExcludingSurge`, `Guard.hearNoise`/`alertTo`, `Crystal.isSurge`/`markSurge`, `EnergyCore` (programación de surge) y los 3 eventos nuevos;
- **UML v2** `09-estados-guardia` += transiciones ruido/sobrecarga → Búsqueda;
- re-exportados SVG+PNG con mmdc (configs de /tmp recreados).
- `mvn -q verify` verde con **696 tests** (core 328 / server 67 / client 301), SpotBugs 0.
- **SIN VERIFICAR** en vivo: las olas y el banner en pantalla (display puro; ciclo de vida cubierto por `NoiseWavesTest`), que un guardia concreto PASÓ a Búsqueda por ruido (el estado viaja en el snapshot; geometría exacta en `WorldNoiseTest`)

**Archivos y entregables.**

- `core/src/main/.../rules/GameConfig.java` (constantes M1/M2)
- `core/src/main/.../event/{NoiseEmitted,SurgeWarning,SurgeFired}.java` (nuevos)
- `core/src/main/.../guard/Guard.java`
- `core/src/main/.../item/Crystal.java`
- `core/src/main/.../map/EnergyCore.java`
- `core/src/main/.../ability/{PiercingShot,TankShield}.java`
- `core/src/main/.../World.java`
- `server/src/main/.../server/{Room,MatchSession}.java`
- `client/src/main/.../client/{NoiseWaves,OnlineView}.java` (primera nueva)
- tests `core/src/test/.../WorldNoiseTest.java`
- `core/src/test/.../WorldSurgeTest.java`
- `client/src/test/.../NoiseWavesTest.java` (nuevos)
- `docs/uml/{02-clases-dominio-f0,09-estados-guardia}.{mmd,svg,png}`
- `docs/runbooks/demo-f4-fase-6/run-fase6.sh`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e28"></a>

### 28 · F4 fase 7 — M4 líder marcado y M5 cristal mayor

**Fecha:** 29/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 7 — M4 líder marcado y M5 cristal mayor

**Prompt resumido.** Ejecutar F4 fase 7 (`docs/PROMPT-F4.md` §Fase 7): mecánicas M4 (líder marcado) y M5 (cristal mayor).

**Qué se usó o modificó.**

- F4 fase 7 (M4 líder marcado + M5 cristal mayor — `PROMPT-F4` §Fase 7, doc 16 §M4/§M5): **M4** — `World.updateLeaderMark()` (gateado por `features.leaderMark()`) recalcula cada tick tras `updateDeposits` el héroe con mayor **total** (`depositedCount + weightUnits`) si ≥ `LEADER_MARK_TOTAL = 6` (constante nueva `GameConfig` documentada; el playtest puede subirla a 8);
- nuevos eventos de dominio `LeaderMarked(heroId)`/`LeaderCleared()` + mapeos en `MatchSession.toMessage` (`GameEventMsg.leaderMarked/leaderCleared` ya existían desde 5b).
- Empates dejan firme al vigente (comparación estricta, determinismo regla de oro 4);
- traspaso de manos emite `LeaderCleared` + `LeaderMarked`;
- cancela al bajar del umbral o irse el líder (dormido retirado → recalcula con los que quedan).
- Accessor `markedLeaderId()`.
- Cliente: `leaderId` anclado por `LEADER_MARKED`/`LEADER_CLEARED`;
- `dibujarMarcaLider` = objetivo «Marcado» pulsante GUARD sobre la cabeza (anillo rojo + centro blanco) y, fuera de pantalla, flecha roja pulsante de borde reutilizando `EdgeArrow` (compartida desde F3 fase 3);
- SFX `leader_ping` ya cableado (5b).
- **M5** — `Crystal` += `kind` (`KIND_NORMAL = 1`, `KIND_MAYOR = 3`; `markMayor()`/`isMayor()`/`kind()`);
- `Hero.weightUnits()` = suma de kinds (el doc pedía `Inventory.weightUnits()` pero `Inventory<T>` es genérico y solo cristales tienen valor — vive en `Hero`, anotado en decisiones.md);
- las fórmulas de `01` §4.3 (`effectiveSpeed`, `glowRadius`, `detectRadius`) consumen `weightUnits` — **con flag apagado todos son normales y coinciden con `crystalCount()` (PDF exacto)**.
- El depósito suma **unidades** (`deposit` → `CrystalDeposited.count` en unidades; el mayor deposita 3; `CRYSTALS_TO_WIN = 10` sigue contando cristales normales) y el derrame conserva el valor.
- `EnergyCore.burstCrystals`: con `bigCrystal` prendido el **primer** cristal de la ráfaga es MAYOR (orden fijo N→E→S→O determinista);
- flag apagado en `Features.DEFAULT` (prioridad 6, hasta playtest).
- **Protocolo — bump V7** (`Protocol.VERSION` 6→7, único de la fase; el doc 16 §M5 exige «Snapshot: cristal lleva kind»): `SnapshotCrystal` += `kind` al final (el codec lo valida al decodificar: solo 1 y 3, `ProtocolException` si no) y `SnapshotHero.carried` pasa a **unidades de peso** (suma de kinds — así el halo del cliente «brilla como tres» sin lógica extra y `deposited` es coherente);
- con `bigCrystal` apagado ambos campos quedan idénticos al V6.
- `MatchSession.buildSnapshot` manda `weightUnits` y el kind de cada cristal.
- Cliente: cristal mayor suelto pintado ×1.6, luz de niebla ×1.4, punto de minimapa ×1.5;
- el llevado conserva tamaño (su «brillo como tres» lo aporta el halo vía `carried` en unidades);
- reset de `leaderId` en `iniciarPartida`/`resetMatch`.
- **Tests** — `WorldLeaderTest` 8 (umbral 6 exacto y 5 corto, botín cargado cuenta, retador estricto toma la marca, empate deja firme, muerte cancela con `LeaderCleared`, líder que se va recalcula, flag apagado = PDF), `WorldBigCrystalTest` 8 (kind 1/3, brillo y detección como 3, mismo peso = misma velocidad, flag apagado = conteo, depósito +3 con `CrystalDeposited` en unidades, derrame conserva el valor, la ráfaga suelta exactamente 1 mayor con flag prendido y 0 con apagado) y rechazo de kind inválido en `MessageCodecRejectTest` + cristal mayor en el round-trip de `MessageCodecRoundTripTest`.
- **Bugs cazados en la fase** (runbook): `-Dbot.big` a secas deja la propiedad del JVM como cadena vacía y `Boolean.getBoolean` la parsea como `false` — el runbook falló el check 0b hasta corregirlo a `-Dbot.big=true`.
- **Runbook vivo `demo-f4-fase-7`** (solo bots, sin Xvfb, puerto 5562): bot A (anfitrión) con `-Dbot.big=true` manda `SetMatchOptions` con bigCrystal prendido antes de listarse (el servidor procesa la cola en orden; sin gate de devMode en `handleSetMatchOptions`);
- sala CZCU con 3 bots → **1 LEADER_MARKED en vivo** (M4) y **1 cristal mayor kind=3 visto en el snapshot + 1 sobrecarga** (partida 91 s, M5), MATCHEND ganador=1.
- Regresión DoD `demo-f3-dod` **FAIL=0** (sala ZZPJ: 42 recogidas/15 depósitos/26 `CRYSTAL_DEPOSITED`, 6 bonus de 22 bloques, guards=2, 80 alertas de guardia, ganador=1, OCR «iGANO A!», stats y revancha leídas).
- **UML v14**: `02-clases-dominio-f0` += `LeaderMarked`/`LeaderCleared`, `Crystal.kind`/`markMayor`/`isMayor`, `Hero.weightUnits`, `World.markedLeaderId` y notas M4/M5 en `EnergyCore`/`CrystalDeposited`/`Hero`;
- `13-clases-red-protocolo` += clase `SnapshotCrystal` (kind) y `VERSION = 7`;
- re-exportados SVG+PNG con mmdc (configs de /tmp recreados: `pptr-config.json` con `args:[--no-sandbox]` vía `-p`, `mmdc-big-config.json` con `maxTextSize:1000000` vía `-c` — el 02 necesita el grande o sale roto).
- **SIN VERIFICAR** en vivo: la flecha pulsante y el ícono «Marcado» en pantalla (display puro; los datos viajan en eventos y snapshot), el cristal grande pintado (el kind viaja validado por el round-trip), el mayor **recogido y depositado** en vivo (el bot lo ve en el snapshot pero no lo persigue; el depósito +3 lo cubre `WorldBigCrystalTest`), `leaderId` del cliente en vivo

**Archivos y entregables.**

- `core/src/main/.../rules/GameConfig.java` (constante M4)
- `core/src/main/.../event/{LeaderMarked,LeaderCleared}.java` (nuevos)
- `core/src/main/.../item/Crystal.java`
- `core/src/main/.../hero/Hero.java`
- `core/src/main/.../map/EnergyCore.java`
- `core/src/main/.../World.java`
- `core/src/main/.../net/{Protocol,Snapshot,MessageCodec}.java`
- `server/src/main/.../server/MatchSession.java`
- `client/src/main/.../client/OnlineView.java`
- tests `core/src/test/.../WorldLeaderTest.java`
- `core/src/test/.../WorldBigCrystalTest.java` (nuevos)
- `MessageCodecRoundTripTest.java`
- `MessageCodecRejectTest.java`
- `docs/runbooks/demo-f4-fase-7/run-fase7.sh`
- `docs/runbooks/demo-f3-dod/BotDod.java` (flag `-Dbot.big` + marca MAYOR)
- `docs/plan/{04,15,16}`
- `docs/uml/{02-clases-dominio-f0,13-clases-red-protocolo}.{mmd,svg,png}`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e29"></a>

### 29 · F4 fase 8 — M8 premios y rango + M9 esquiva

**Fecha:** 29/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 8 — M8 premios y rango (`AwardsComputer`, `AwardTitle`) y M9 esquiva (dash)

**Prompt resumido.** Ejecutar F4 fase 8 (`docs/PROMPT-F4.md` §Fase 8): mecánicas M8 (premios) y M9 (esquiva).

**Qué se usó o modificó.**

- F4 fase 8 (M8 premios y rango + M9 esquiva — `PROMPT-F4` §Fase 8, doc 16 §M8/§M9): **M8 contadores en `Hero`** — `maxWeightUnits` (solo sube al recoger; `pickUp` hace `max(actual, weightUnits)`), `camouflageSeconds` (el `World` los acumula en `updateActiveBonuses` mientras el bonus está activo), `guardsAttracted` (`Guard.startChase` acredita antes de emitir `GuardAlerted` — una fuente, dos lecturas; perseguir no vuelve a contar) y `trapDamage` (`explodeTrap` acredita al dueño, **distinto** del `damageDealt` general: el golpe de la trampa cuenta en los dos, el daño normal solo en el general).
- **`AwardsComputer` puro** (`core/rules`): `Stats(heroId, maxWeightUnits, camouflageSeconds, guardsAttracted, blocksBroken, trapDamage, deaths)` → `List<Award(heroId, title)>`;
- desempates deterministas por categoría (Codicioso→más peso; Fantasma→más camuflaje y a igual **menos** guardias; Demoledor→más bloques; Artificiero→más daño de trampas; Cebo→más guardias; Superviviente→**menos** muertes; a igual estadística gana el id más bajo);
- título solo con margen **estrictamente positivo** (Fantasma y Cebo pueden salir en la misma partida: categorías distintas);
- **un título por jugador** (mayor margen; empate → ordinal menor) **sin promover al segundo puesto** (anotado en decisiones.md);
- <2 jugadores → vacía.
- `AwardTitle` enum códigos 0-5 en el orden de la tabla del doc 16 (moverlos sería cambio de protocolo);
- `fromCode` null para código desconocido.
- **Difusión**: `finishMatch` difunde `awardsComputed` **antes** del `MatchEnd` (mismo broadcaster, orden TCP) gateado por `features.awards()`;
- `NetSession` lo captura en campo `awards` aparte (la cola se drena en MATCH y el evento llega justo antes del GAME_OVER) y lo descarta en cada `MatchStart` (sin títulos rancios);
- pantalla de fin += columna «Título» y línea «Rango».
- **M9 esquiva en `Hero`** — `tryDash(world)`: valida vida+cooldown, consume el cooldown al arrancar (patrón `Cooldown`, escalado por `rules.cooldownMul()` — TURBO acorta);
- distancia = `DASH_DISTANCE_TILES (2.5)` × factor de peso (`effectiveSpeed(1, weightUnits, weightCoefficient)` — Propulsor/PLOMO entran solos);
- dirección = intención o mirada;
- `update()` desliza a velocidad fija con colisión por eje **sin girar a mitad** y el último tick recorre solo la fracción (`min(dt, restante)`) — distancia total exacta;
- **sin invulnerabilidad** (doc 16 §M9);
- `beginDeath` cancela el dash.
- Flag y clase (Tanque excluido) en `World.dash` — la sesión solo reenvía (regla 1);
- `playerId` inválido lanza en el hilo de la sala, capturado por comando.
- Tecla **Shift fija** (documentada en decisiones.md).
- Predicción display-only: SFX y polvo salen del evento `DASH_USED`, no del pulsar.
- **Protocolo — bump V8** (`Protocol.VERSION` 7→8): `DashIntent` (apéndice ordinal 25, **sin payload** — el wire mide prefijo+tipo, lo fija el round-trip).
- Los premios M8 no cambiaron el protocolo (`AWARDS_COMPUTED` ya viajaba desde V6);
- la fase 8 los **emite**.
- **Perfil local `ProfileStore`** (cliente, `profile.json` del directorio de trabajo, patrón `AudioMixer`): JSON plano local y editable a mano, parser tolerante a mano (negativo→0, roto/ausente→ceros);
- niveles Ratero→Carterista (**5**)→Atracador (**15**)→Cerebro (**30**) — umbrales elegidos en decisiones.md;
- `recordMatch(won, crystals)` + guarda de identidad `profiledEnd` (un registro por pantalla de fin).
- **Tests +55**: `AwardsComputerTest` 11, `WorldDashTest` 11, `WorldAwardCountersTest` 10, codec round-trip DashIntent 1, `MatchSessionTest` +7 (applyDash reenvía/Tanque no/flag apagado/jugador fuera lanza, DashUsed→mensaje, premios antes del MatchEnd con título correcto, sin flag no hay premios, stats del retirado alimentan), `ProfileStoreTest` 11, `NetSessionTest` +2 (captura antes del MatchEnd, descarte en MatchStart nuevo), `ParticlesTest` +1 (`burstDash` 8 KIND_DASH), `MatchEffectsTest` +1 (`onDash` siembra polvo).
- `mvn -q verify` verde con **768 tests** (core 378/server 74/client 316), SpotBugs 0 (`NetSession.awards()` pasó a copia defensiva — EI_EXPOSE_REP).
- **Runbook vivo `demo-f4-fase-8`** (solo bots, sin Xvfb, puerto 5563): bot A (anfitrión) con `-Dbot.dash=true` manda `SetMatchOptions` con dash prendido antes de listarse;
- los 3 con `-Dbot.dashplay=true` (DashIntent cada 5 s);
- sala JXLV → **57 DASH_USED en vivo** (M9) y **premios difundidos antes del MatchEnd** (línea 670 < 671; `PREMIOS 3=2` = El Fantasma para el ganador), MATCHEND ganador=3 (~103 s).
- `BotDod` += marcas `OPCIONES big=… dash=…` y `PREMIOS hero=código …`.
- Regresión DoD `demo-f3-dod` **FAIL=0** (sala UDYP: 72 recogidas/11 depósitos/18 `CRYSTAL_DEPOSITED`, 8 bonus de 40 bloques, guards=2, 110 alertas de guardia, ganador=1, OCR «iGANO A!»).
- **SIN VERIFICAR** en vivo: polvo de partículas, SFX del dash y columna «Título»/«Rango» en pantalla de fin (display puro; datos viajan en eventos, round-trip del codec los valida), que en partida normal (dash apagado) NO haya esquiva (PDF exacto, cubierto por `WorldDashTest`)

**Archivos y entregables.**

- `core/src/main/.../rules/{GameConfig,AwardTitle,AwardsComputer}.java` (2 nuevas)
- `core/src/main/.../event/DashUsed.java` (nueva)
- `core/src/main/.../hero/Hero.java`
- `core/src/main/.../guard/Guard.java`
- `core/src/main/.../World.java`
- `core/src/main/.../net/{Protocol,MessageType,MessageCodec,DashIntent,GameEventMsg}.java`
- `server/src/main/.../server/{MatchSession,Room,RoomCommand,RoomManager}.java`
- `client/src/main/.../client/{ProfileStore,NetSession,OnlineView,MainView,ControlsHelp,Particles,MatchEffects}.java` (ProfileStore nueva)
- tests `core/src/test/.../rules/AwardsComputerTest.java`
- `core/src/test/.../WorldDashTest.java`
- `core/src/test/.../WorldAwardCountersTest.java` (nuevos)
- `{MessageCodecRoundTripTest}.java`
- `server/src/test/.../MatchSessionTest.java`
- `client/src/test/.../{ProfileStoreTest,NetSessionTest,ParticlesTest,MatchEffectsTest}.java`
- `docs/runbooks/demo-f4-fase-8/run-fase8.sh`
- `docs/runbooks/demo-f3-dod/BotDod.java` (flags dash + marcas OPCIONES/PREMIOS)
- `docs/plan/{04,15,16}`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e30"></a>

### 30 · F4 fase 9 — M6 barriles explosivos y M7 variedad de guardias

**Fecha:** 29/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 9 — M6 barriles explosivos y M7 sabueso, cámaras y variedad de guardias

**Prompt resumido.** Ejecutar F4 fase 9 (`docs/PROMPT-F4.md` §Fase 9): mecánicas M6 (barriles) y M7 (guardias).

**Qué se usó o modificó.**

- F4 fase 9 (M6 barriles explosivos + M7 variedad de guardias — `PROMPT-F4` §Fase 9, doc 16 §M6/§M7): **M6** — `ExplosiveBarrel` subclase de `Tile` (código 4, char `B`, `GameConfig.BARREL_HP`, `onHit` propio — polimorfismo para el informe);
- `BarrelExploded(col,row)`;
- `World`: `stripBarrels()` con el flag apagado convierte los barriles a bloques **antes** de anunciar el mapa (el grid de una partida PDF-exacta nunca muestra un 4), `scheduleBarrelExplosion` (cola `PendingBarrel` con retardo 0.2 s visible y dedup por celda — la cadena se ve), `updateBarrels` tras proyectiles en el tick, `explodeBarrel`: 30 de daño en radio 1.5 que **incluye al que rompió** (`takeDamage(30,-1)` — sin crédito, suicidio no atribuido), rompe bloques vecinos encadenando detonaciones, ruido radio 10 (`NOISE_SOURCE_TRAP`) y daño a rival atribuido al rompedor (`creditDamage` + `addTrapDamage`, mismo contador que trampas — M8 «El Artificiero»; guardias sin evento de crédito);
- generador `convertBlocksToBarrels` (2-4 bloques, **regla par-o-nada** con su espejo: la simetría es invariante de test) y `MapLoader` cuenta barriles en `crateCount` vía `isDestructible()`;
- cliente: barril pintado (`Palette.BARREL`) y celda calcinada tras detonar (`BARREL_EXPLODED`).
- **M7** — **Sabueso** subclase de `Guard` con hooks (`detectTarget`, `chaseSpeed()`, `contactDamage()`, `noiseSensitivity()`, `kindCode()` — herencia + polimorfismo, los estados preguntan al hook en vez de usar `VisionSensor` fijo): no ve — detecta por brillo ×1.5 (`SABUESO_SENSE_RADIUS_MUL`, límite de muros `GUARD_GLOW_WALL_LIMIT`=2) y ruido ×1.5 (el `emitNoise` del `World` escala por guardia con BFS por celdas transitables, sin corte por radio);
- 40 HP, daño 15, persecución 5.0;
- entra por `scaleGuards` pasados `SABUESO_AFTER_SECONDS` (180 s) con el mismo intervalo y tope que los comunes.
- **Cámara** (NO es un `Guard`): fija en su casilla de muro (`WorldMap.cameraSpawns()`; char `K` — la casilla queda `IndestructibleWall` en el grid y `Tile.fromChar('K')` es null), cono de 120° × 7 casillas que gira a 60°/s, detecta con LOS y alerta a los **2 guardias más cercanos** (`alertTo` + `GuardAlerted` + `addGuardAttracted`) con cooldown 5 s;
- nace con la partida (`Room.spawnCameras` cuando `guardVariety` prendido);
- el generador `placeCameras` las coloca al final de la lista (su casilla ya era muro: la transitabilidad no cambia), en par espejo o casilla sola de la columna central (simetría) mirando al menos un piso ortogonal (`looksAtFloor`).
- **Protocolo — bump V9** (sin tipos nuevos, ordinales V8 intactos): el grid de `MatchStart` admite el código 4;
- `SnapshotGuard` += `kind` al final (0 común / 1 sabueso; el codec rechaza >1 con `ProtocolException`, mismo criterio que cristal y bonus);
- `Snapshot` += `cameras[]` como noveno componente (`SnapshotCamera(id, xTenths, yTenths, angleTenths)`, no se interpola);
- constructores de conveniencia intactos.
- Cliente: `Palette.SABUESO` violeta y **sin cono** para el sabueso, `drawCameras` (cono blanco translúcido + cuerpo), `SnapshotBuffer.InterpolatedGuard.kind`.
- **Tests +26** (core 404): `WorldBarrelTest` 9 (detonación con daño y cadena, daña al rompedor sin crédito, atribución al que rompió, ruido radio 10 alerta guardias, guardias también reciben daño, dedup por celda, flag apagado = sin barriles en el grid, `stripBarrels`), `SabuesoTest` 6 (no ve — solo brillo ×1.5 y ruido ×1.5, hp 40, daño 15, persecución 5.0, kind 1), `WorldGuardVarietyTest` 8 (cámaras una por casilla K y solo una vez, cono gira y alerta a los 2 más cercanos con cooldown, sin guardias no alerta a nadie, sabueso entra a los 180 s con el mismo tope, flag apagado = sin cámaras ni sabuesos), generador +2 a **300 semillas por estilo** (2-4 barriles con ≥2 si hay ≥2 bloques; cámaras en muro, simétricas y mirando algo), codec round-trip con kind=1 y cámaras + rechazo de kind=2, `TileTest` código 4/char `B`/`K` en marcadores;
- `ServerIntegrationTest` convierte el código 4 esperado del generador a bloque 2 (el servidor juega con `Features.DEFAULT`, barriles apagados).
- **Bugs cazados en la fase**: (1) `fillDeadEnds` **muraba barriles** — los contaba «piso» y un barril en callejón sin salida se convertía en muro en silencio, perdiendo conversión (el test de 2-4 barriles lo cazó en ABIERTO semilla 14: 1 barril de 4; fix: saltar celdas `B` en el relleno + comentario);
- (2) runbook: el check de rotación medía con `sleep 12` fijo y perdió la carrera con el primer HB (t≈0) → espera por conteo de latidos;
- (3) runbook: el awk del check imprimía `SI` y `END` sacaba también `SINDATOS` (exit dispara END) → bandera `stop`.
- **Runbook vivo `demo-f4-fase-9`** (solo bots, sin Xvfb, puerto 5564): bot A (anfitrión) con `-Dbot.barrels=true -Dbot.gvar=true` manda `SetMatchOptions` con barrels (bit 6) y guardVariety (bit 7) prendidos antes de listarse;
- los 3 con `-Dbot.barrelplay=true` **cazan barriles** (van al más cercano con vecino pisable y le disparan; tras la primera detonación confirmada esperan en el Núcleo — así nadie deposita, la partida no termina antes de los 180 s y el sabueso es siempre observable).
- Sala GSTP: **1 cámara** en el snapshot desde el inicio (M7), **cono girando en vivo** (ang0 60→3040 entre latidos, coherente con 60°/s), **2 detonaciones** `BARREL_EXPLODED` (M6), **sabueso id=4 hp=40 a t=185** (M7), servidor sin SEVERE.
- `BotDod` += flags `-Dbot.barrels`/`-Dbot.gvar`/`-Dbot.barrelplay` y marcas `CAMS n=…`, `SABUESO id=… hp=…`, `BARREL_SHOT`, `EV BARREL_EXPLODED col=… row=…`, `HB` += `cams=N ang0=A sab=K`.
- `mvn -q verify` verde con **794 tests** (core 404 / server 74 / client 316).
- **UML v16**: `02-clases-dominio-f0` += `ExplosiveBarrel`, `Sabueso`, `Camera`, `BarrelExploded`, `World.spawnCameras/cameras`, `WorldMap.cameraSpawns`, hooks de `Guard`, `Tile.code/fromCode` (estaba incompleto) y relaciones (mermaid: prohibido `:` y `;` en etiquetas de relación — el parseo se rompió y se corrigió);
- `13-clases-red-protocolo` += `SnapshotCamera`, `SnapshotGuard` (kind), `cameras[]`, grid código 4 y `VERSION = 9`;
- `09-estados-guardia` += nota sabueso/cámara;
- re-exportados SVG+PNG con mmdc (configs de /tmp).
- **SIN VERIFICAR** en vivo: el barril pintado, el cuerpo violeta del sabueso y el cono de la cámara en pantalla (display puro; los datos viajan en snapshot/eventos y el round-trip del codec los valida), la cadena entre barriles vecinos en vivo (la cubre `WorldBarrelTest`), el ruido del barril como onda visible (el evento NOISE_EMITTED se verificó en fase 6)

**Archivos y entregables.**

- `core/src/main/.../map/{ExplosiveBarrel,Tile,WorldMap,MapLoader,RuleBasedMapGenerator}.java`
- `core/src/main/.../guard/{Sabueso,Camera,Guard}.java`
- `core/src/main/.../event/BarrelExploded.java` (nuevo)
- `core/src/main/.../rules/GameConfig.java` (constantes M6/M7)
- `core/src/main/.../net/{Protocol,Snapshot,MessageCodec}.java`
- `core/src/main/.../World.java`
- `server/src/main/.../server/{Room,MatchSession}.java`
- `client/src/main/.../client/{OnlineView,SnapshotBuffer,GameView,Palette}.java`
- tests `core/src/test/.../WorldBarrelTest.java`
- `guard/SabuesoTest.java`
- `WorldGuardVarietyTest.java` (nuevos)
- `map/RuleBasedMapGeneratorTest.java`
- `net/{MessageCodecRoundTripTest,MessageCodecRejectTest}.java`
- `map/TileTest.java`
- `server/.../ServerIntegrationTest.java`
- `docs/runbooks/demo-f4-fase-9/run-fase9.sh` (nuevo)
- `docs/runbooks/demo-f3-dod/BotDod.java` (flags F9 + marcas)
- `docs/plan/{04,14,15,16}`
- `docs/uml/{02-clases-dominio-f0,09-estados-guardia,13-clases-red-protocolo}.{mmd,svg,png}`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e31"></a>

### 31 · F4 fase 10 — UML v17, auditoría, video del DoD y cierre

**Fecha:** 29/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F4 fase 10 — UML v17, auditoría, video del DoD, `cierre-F4.md` y fila de cierre

**Prompt resumido.** Ejecutar F4 fase 10 (`docs/PROMPT-F4.md` §Fase 10): UML, auditoría, video del DoD y cierre de F4.

**Qué se usó o modificó.**

- F4 fase 10 (UML, auditoría, video del DoD y cierre — `PROMPT-F4` §Fase 10): **UML v17** — checklist `16` §9 completo: `02-clases-dominio-f0` += `SfxMap` (catálogo de 38 SFX, `SfxCue`/`UiCue`/`eventCue`/`domainCue`/`bonusCue`/`pickupPitch` — pura) y `NoiseWaves` (olas M1 del cliente — puras, poseídas por `OnlineView`) + relaciones (APIs verificadas contra el código);
- `docs/uml/README.md` actualizado (filas 02/09/13 desactualizadas desde F3).
- Exportados SVG+PNG con mmdc (configs /tmp/opencode).
- **Auditoría** `scripts/auditar.sh` EXIT 0: 794 tests, SpotBugs 0, gitleaks 0 fugas (171 commits), osv-scanner 0, zizmor 0, JaCoCo core 94,2 % / server 86,1 % / client 37,2 %;
- avisos de determinismo revisados a mano (`World.activeBonuses` LinkedHashMap; `RoomManager.newCode` solo `contains`).
- **Video del DoD** (`demo-f4-video`, puerto 5565, servidor `--dev`, Xvfb :95): guion menú → ajustes → conexión LAN → lobby con mutador FRENESI → partida con 3 jugadores (bots con big/dash/barriles/gvar vía `SetMatchOptions`) → detonación de barril → fin con premios y rango, grabado con `ffmpeg -f x11grab` (1024×520@30, h264).
- `BotDod` += `-Dbot.mutator=NOMBRE` (anfitrión; desconocido → `MUTATOR_DESCONOCIDO` + NONE) y `-Dbot.barrelplay=once` (un barril y luego juego normal → la partida termina con MatchEnd y premios).
- Sala QZNS PASS: duración 130,6 s, brillo 17,8-36,3, menú WHITE 100 px, ajustes GLOW 145 px, lobby CRYSTAL 160 px, barril 928 px, fin GLOW 91 px + OCR «iGANO A!» + stats WHITE 1266 px + Rango BOOSTER 405 px, premios antes del MatchEnd, cliente sin excepciones, servidor sin SEVERE.
- Bug de calibración cazado (corrida 1): checks de píxeles sobre fotogramas h264 (la compresión degrada la fuente bitmap) → la puerta visual se mide sobre los PNG de fidelidad y el video con ffprobe + brillo;
- la pantalla de fin es oscura por diseño (fuera del check de brillo);
- guion alargado a ~2 min;
- el OCR no lee la fuente bitmap (checks duros = píxeles).
- Video 12 MB commiteado en `docs/runbooks/demo-f4-video/video-f4.mp4`.
- **cierre-F4.md** + fila de decisiones.
- SIN VERIFICAR en `cierre-F4.md` §5

**Archivos y entregables.**

- `docs/uml/{02-clases-dominio-f0,README}`
- `docs/runbooks/demo-f3-dod/BotDod.java` (flags F10)
- `docs/runbooks/demo-f4-video/{run-video.sh,capturas/,video-f4.mp4}`
- `docs/runbooks/cierre-F4.md`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e32"></a>

### 32 · F5 — Endurecer y entregar

**Fecha:** 30/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** F5 — caza de bugs (determinismo, estado), UML final, informe y README

**Prompt resumido.** Cerrar la entrega (F5): cazar bugs con barrido dirigido, actualizar UML, informe y README.

**Qué se usó o modificó.**

- F5 (endurecer y entregar — caza de bugs, UML final, informe y README): **Caza de bugs** (barrido dirigido sobre producción en 8 categorías): hallazgo real de **determinismo (regla 4)** — `GameServer` usaba `new Random()` suelto y de ahí salen el código de sala y las semillas de partida (`RoomManager`/`Room.nextMatchSeed`), no reproducibles;
- fix = el constructor de 2 args siembra con `System.nanoTime()` y `ServerMain` acepta `--seed SEMILLA` (partida reproducible), con **test de regresión** `GameServerTest` (2 casos: misma semilla → mismo código; semillas distintas → códigos distintos).
- **Regla 3**: `Camera.ALERT_LIMIT` → `GameConfig.CAMERA_ALERT_LIMIT`.
- **Código muerto**: retirado `MatchOptions` (record nunca cableado — el protocolo usa `SetMatchOptions` + campos aparte) y `RoomManager.liveConnections()` (duplicado de `playersConnected()`);
- se conservan los accessors de estado del dominio (`dashSecondsLeft`, `ownerId`, `Shield`×3, `isOpen`) como API pública documentada en el UML (justificado en decisiones.md).
- **Auditoría**: `auditar.sh` pasa a `mvn -q clean verify` (un `verify` incremental sobre bytecode rancio dio `IL_INFINITE_LOOP` falso en `GameLoop.advance`; tras `clean` desaparece).
- **UML final**: `01-casos-de-uso` v2 (final), nuevo `15-actividad-partida` (flujo completo de una partida, fiel a `Room`+`ExtractionVictory`), `02` v18 (sin MatchOptions/liveConnections + nota F5), plantillas de issue/PR en `.github/`;
- re-exportados SVG+PNG;
- `docs/uml/README.md` actualizado (lista «Faltan» cerrada).
- **Informe** `docs/informe.md` (problema, diseño, decisiones, UML, pilares de POO justificados sobre el código real, pruebas, IA, limitaciones).
- **README** ejecutable por un tercero (3 modos paso a paso + controles + flags `--dev`/`--seed`, verificado contra `LauncherConfig`/`MainView`).
- **RF-23 Supervivencia diferida** por decisión del usuario (fila en decisiones.md).
- Merge a `main` + tag `proyecto-final/v1.0` con aprobación del usuario

**Archivos y entregables.**

- `server/src/main/java/ve/ucab/crystalheist/server/{GameServer,ServerMain,RoomManager}.java`
- `server/src/test/java/ve/ucab/crystalheist/server/GameServerTest.java`
- `core/src/main/java/ve/ucab/crystalheist/rules/{GameConfig,Camera→rules}.java`
- `core/src/main/java/ve/ucab/crystalheist/guard/Camera.java`
- `core/src/main/java/ve/ucab/crystalheist/rules/MatchOptions.java` (retirado)
- `scripts/auditar.sh`
- `docs/uml/{01,02,15}*.mmd+svg+png`
- `docs/uml/README.md`
- `docs/informe.md`
- `docs/runbooks/checkpoint-F5.md`
- `README.md`
- `CREDITS.md` (sin cambios)
- `.github/{ISSUE_TEMPLATE,PULL_REQUEST_TEMPLATE.md}`
- `docs/decisiones.md`
- `AI-LOG.md`

<a id="e33"></a>

### 33 · Documentación exhaustiva — Javadoc, decisiones legibles e informe

**Fecha:** 30/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** Documentación exhaustiva — Javadoc de 183 métodos, 7 correcciones de doclint, guía de decisiones e informe

**Prompt resumido.** Objetivo del usuario: «absolutamente todo el código documentado, cada decisión con su porqué y su solución, legible».

**Qué se usó o modificó.**

- **Documentación exhaustiva** (objetivo del usuario: «absolutamente todo el código documentado, cada decisión con su porqué y su solución, legible»): (a) **Javadoc en los 183 métodos públicos/protected que no lo tenían** (core 128, client 52, server 3; 0 tipos sin documentar): overrides de interfaces (`type()`, `activate()`, `isWalkable()`, `check()`, `apply()`…), constructores, `main`, accessors y métodos de modelo (`Vec2`, `Entity`…), todos en español y con el porqué del comportamiento (códigos de protocolo, constantes de `GameConfig`, docs de referencia).
- Insertado con script de validación previa a la escritura (firma esperada por línea, inserciones de abajo arriba, aborta sin escribir si algo no coincide);
- escáner de brechas en 0.
- (b) **Correcciones de sintaxis Javadoc** (7 errores preexistentes hallados con `javadoc -Xdoclint:all,-missing`): `@param dirección`→`direction` (`ShootIntent`), `{@link DataOutputStream}`/`{@link DataInputStream}` sin importar (`Protocol`), `</p>` de cierre inesperado tras `</ul>`/`<pre>` (`MapLoader`, `SfxGenerator`), `{@link #destroyBlockAt}`→`{@link World#destroyBlockAt}` (`ExplosiveBarrel`), `EnergyCore` cualificado con `.map` (`Crystal`), `DestructibleBlock#nextState`→`#onHit` (`WorldMap`);
- doclint en 0 en los tres módulos.
- (c) **Guía legible de decisiones** (`docs/decisiones.md`, secciones nuevas «Cómo leer este documento» y «Guía de decisiones (qué, porqué y solución)»): cada decisión agrupada por tema con qué / porqué / solución en lenguaje claro;
- el registro cronológico queda como fuente de verdad.
- `docs/informe.md` actualizado (main + tag y puntero a la guía).
- `mvn -q clean verify` verde

**Archivos y entregables.**

- 84 archivos Java (Javadoc de 183 métodos en 81 + correcciones de sintaxis en 7)
- `docs/decisiones.md`
- `docs/informe.md`
- `AI-LOG.md`

<a id="e34"></a>

### 34 · Entregable HTML autocontenido

**Fecha:** 30/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** Entregable HTML — página única offline que resume el problema, la arquitectura, la POO, los patrones, las decisiones, la calidad, la ejecución y los límites

**Prompt resumido.** Crear un entregable HTML autocontenido y offline que explique el proyecto de forma visual y legible.

**Qué se usó o modificó.**

- **`docs/entregable.html`** (719 líneas): archivo único sin CDNs ni dependencias externas, pensado para verse offline y en preview; usa la paleta del juego de `Palette.java` (fondo `#0a0e14`, cristal `#46e0ff`, guardia `#ff4d5e`…).
- Secciones: hero con estadísticas (792 tests, cobertura, calidad, 16 UML, protocolo V9), problema, arquitectura (`client → core ← server` en diagrama flexible de una fila), 8 pilares de POO, tabla de patrones y pills de `Features`, **11 decisiones en `<details>`** con formato qué / por qué / solución, calidad, cómo ejecutar y límites + uso de IA.
- **Bug cazado y corregido en la fase**: el grid del diagrama de arquitectura partía `server/` a una segunda fila; se cambió a flex de una fila y las flechas rotan 90° en móvil.
- **Verificación en navegador real** (Chromium con `playwright-cli` sobre `http://127.0.0.1:8799`; `file:` bloqueado): escritorio 1280 px y móvil 390 px, 0 errores de consola salvo `favicon.ico` 404. Capturas temporales en `/tmp/opencode/entregable-*.png`.

**Archivos y entregables.**

- `docs/entregable.html`

<a id="e35"></a>

### 35 · Reparación y reorganización de `AI-LOG.md`

**Fecha:** 30/12/2026 · **Herramienta:** claude-code (OpenCode) · **Revisó:** Asshess

**Para qué.** Hacer `AI-LOG.md` legible, entendible y detallado sin perder contenido ni trazabilidad

**Prompt resumido.** Objetivo del usuario: «¿sería posible hacer que el AI-LOG.md sea más legible y entendible? Más detallado» (tras reportar que la tabla se veía rota en la vista previa de VS Code).

**Qué se usó o modificó.**

- **Reparación de la tabla** (commit `010c834`): se eliminó una línea en blanco arrastrada por F3 fase 5 (commit `20dc1067`) que en GFM cerraba la tabla y hacía que las filas siguientes se vieran como párrafos; se reconstruyó la fila de F4 fase 3 (commit `92bf7a7`), que había nacido con 3 celdas y sin la columna «Qué se usó o modificó», usando los archivos reales del commit y su checkpoint, y se movió «Revisó» a su columna.
- **Reorganización** (esta rama `docs/ai-log-legible`): el archivo pasa de una tabla única con celdas de hasta 6,5 KB a **(1) cómo leer el archivo**, **(2) índice-resumen** con una fila por uso y enlace a su ficha, y **(3) fichas detalladas** por uso con fecha, herramienta, quién revisó, para qué, prompt resumido, qué se usó o modificó en viñetas y archivos/entregables.
- Se añadieron las **dos filas que faltaban** (entregable HTML y esta reorganización) y se conservaron íntegras las cifras, decisiones, bugs y avisos `SIN VERIFICAR` de las 33 filas originales; los `|` escapados de las celdas se muestran ya como `|` normales dentro de las fichas.
- **Verificación**: script de validación sobre la tabla (35 filas de datos, todas con las 6 columnas del índice y sin líneas en blanco internas; se cuentan solo pipes no escapados) y comprobación de que todos los code spans y archivos de la versión anterior siguen presentes en las fichas.

**Archivos y entregables.**

- `AI-LOG.md`
