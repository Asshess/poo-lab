# PROMPT-F3 — Reglas completas (F3) · feature freeze del obligatorio

Prompt de ejecución para **Claude (asistente, rol permanente de Senior Desarrollador de Videojuegos: profesional, crítico y realista)**, que hace de equipo completo: arquitectura, código, tests, UML y QA. El cliente final es la profesora de POO (UCAB) y el equipo de tres integrantes (el usuario es revisor, tester GUI y decisor). El estándar de calidad es el de `AGENTS.md`. Ejecutar fase por fase, con checkpoint y **parada obligatoria** al final de cada fase hasta recibir el OK del usuario. Este documento es la fuente de verdad del encargo.

## 1. Contexto

| | |
|---|---|
| Repositorio | `poo-lab` (raíz), proyecto en `proyecto-final/`; remote `git@github.com:Asshess/poo-lab` |
| Rama de trabajo | **`feat/F3-reglas-completas`** (se crea desde `feat/F2-red-cliente-servidor`, HEAD `df47031`) |
| Stack | Java 21 (temurin, `JAVA_HOME=/home/ashes/tools/temurin-21`), Maven 3.9.16 (`/home/ashes/tools/apache-maven-3.9.16/bin/mvn`), libGDX 1.14.2 (solo `client`) |
| Módulos | `core` (dominio puro + `net`) ← `server` (salas, game loop, snapshots); `core` ← `client` |
| Idiomas | Código y nombres en inglés; Javadoc, commits, docs y mensajes en español |
| Plan | `docs/plan/03` (tabla F3, tareas 3.1–3.15, líneas 98–120), `01` (RF + balance), `02` (paquetes/eventos), `04` (protocolo), `05` (guardias), `14` (mapas), `15` (salas), `16` (extras: qué NO hacer) |
| Decide | `docs/decisiones.md` (manda sobre el plan si hay discrepancia) |

### Diagnóstico verificado (estado real, contrastado con el código el 25/12)

- **F2 COMPLETA:** `mvn verify` verde con **312 tests** (core 157 / server 35 / client 120); `scripts/auditar.sh` exit 0 (SpotBugs 0, gitleaks 0 fugas, osv-scanner 0, zizmor 0 tras el fix del 25/12); cobertura core 91,8 % / server 82,9 % / client 39,4 %. DoD verificado en localhost (daño medido por píxeles) y VPS en fase 5. Informe: `docs/runbooks/cierre-F2.md`.
- **`core` tiene** paquetes `ability`, `event`, `hero`, `map`, `model`, `net`, `rules`, `util`. **NO tiene (los crea F3):** paquetes `guard`, `item`, `combat` (previstos en `02`); clases `Crystal`, `Inventory`, `EnergyCore`, `Guard`, `PathFinder`, `VisionSensor`, `GuardState`, `Bonus`, `BonusFactory`, `ExtractionVictory`; **la trampa con daño tampoco existe** (solo `ArtificialWallAbility`/`ArtificialWall`: el muro del Saboteador sí; la «trampa» de RF-06c con explosión de `01` §3 ambigüedad 4 es F3).
- **`GameConfig` YA tiene** los parámetros de balance de `01` §4: `MATCH_SECONDS=480`, `CRYSTALS_TO_WIN=10`, `WEIGHT_COEFFICIENT=0.15`, `GLOW_BASE=1.5`, `GLOW_PER_CRYSTAL=0.35`, `DETECT_BASE=4.0`, `DETECT_PER_CRYSTAL=0.5`, `CRYSTAL_SPAWN_SECONDS=6`, `MAX_LOOSE_CRYSTALS=8`, `RESPAWN_SECONDS=5`, `SPAWN_INVULNERABLE_SECONDS=2`, `BONUS_DROP_CHANCE=0.25`, `MAP_GUARD_MIN_SPAWN_DISTANCE=9`, `MAP_GUARD_MIN_CORE_DISTANCE=6` y las fórmulas `speedWithCrystals`/`glowRadius`/`detectRadius`. F3 los usa y les añade los que faltan (guardias, robo, súbita), **sin cambiar los existentes**.
- **Eventos:** solo `AbilityUsed`, `BlockDestroyed`, `GameEvent`, `HeroDamaged`, `WallRejected`. Los de `02` §6 (`CrystalSpawned/Picked/Dropped/Deposited`, `HeroDied/Respawned`, `BonusSpawned/Picked`, `GuardAlerted/LostTarget`, `TrapPlaced/Exploded`, `CountdownStarted/Cancelled`, `MatchEnded`) los agrega F3.
- **Protocolo:** `Protocol.VERSION = 3`; 18 `MessageType`; **`MATCH_END` está definido y con test de ida y vuelta pero NUNCA se envía** (F3 lo envía). `Snapshot(tick, heroes[], projectiles[])` con posiciones en décimas de casilla; `MatchStart` ya manda `core` y `zonas` (en F2 son decoración).
- **`server`:** `Room`/`RoomManager` (`maxRooms=1`, sala única pre-creada)/`MatchSession`/`GameLoop` (30 Hz)/`ClientSession`; `ConfigureMatch(mapStyle, mode)`; sin mutador. **`client`:** `OnlineView` (lobby + partida), interpolación + predicción, `EmbeddedServer`, menú Solo/Online/Alojar.
- **`HeroState` (net):** `ACTIVE`, `DORMANT`, `DEAD`. `DEAD` existe pero **el respawn no está implementado** (HP 0 → congelado, decisión F2).
- **3.9 parcial:** F1 ya verifica BFS `spawn→core` y `core→zona` al colocar muros artificiales (`decisiones.md` 10/12); F3 lo amplía con A\* y rutas de patrulla.
- **Hallazgos de F2** (`cierre-F2.md`): asientos fantasma en Tailscale tras `kill -9` (reiniciar el servicio del VPS antes de re-ejecutar `run-vpscheck`); cobertura client 39,4 % (UI libGDX, cubierta por recorrido vivo); LAN real entre dos laptops SIN VERIFICAR (la prueba el usuario).
- **Entrega movida a enero** (fecha exacta la da el usuario); las fechas de diciembre del plan `03` están desfasadas. **El DoD de F3 es el más importante: «Si esto está, el proyecto ya aprueba»** (`03` línea 120).

## 2. Decisiones cerradas (no re-litigar)

1. **Alcance F3 = tareas 3.1–3.15 del plan `03`.** La 3.12 (`Hello` + códigos de error) **ya está hecha en F2**: solo se verifica. **Compuerta:** 3.13–3.15 (salas múltiples) empiezan **solo después** de que una partida completa en una sola sala funcione de punta a punta (DoD de F3, fase 5) — regla de oro de `15` §10.
2. **Modo jugable: solo Extracción** (RF-22). Supervivencia (RF-23) = stretch de F4 (`03` F4 punto 7); si se elige en el lobby, la partida corre como Extracción y el informe lo anota (decisión 11 de F2).
3. **Mecánicas extra del doc `16` (M1–M9: mutadores, ruido, sobrecarga, líder marcado, cristal mayor, barriles, esquiva, variedad de guardias, premios) = F4.** En F3 **NO se crean** `Features`/`Mutator`/`MatchRules` (abstracción especulativa; `AGENTS.md`: «no agregues capas por si acaso»). La regla 8 de `AGENTS.md` (`Features.NONE` ≡ PDF) se cumple en F3 de forma natural: F3 implementa las mecánicas **obligatorias** tal cual el PDF, sin extras. El `World` sigue leyendo `GameConfig`; `MatchRules` llega con F4 (M3).
4. **Protocolo:** ampliar `Snapshot`/`GameEventMsg` y **enviar `MatchEnd`** (fases 1–5) y añadir los mensajes de salas (fase 7) **sube `Protocol.VERSION`** + actualiza docs `04`/`15`/`13` + test de ida y vuelta por mensaje modificado o nuevo.
5. **Los mensajes de lobby conservan los nombres de F2** (`ConfigureMatch`, `Leave`); `SetRoomOptions`/`LeaveRoom`/`mutator` del `15` §6 llegan con F4 (M3). Renombrar ahora toca codec + servidor + cliente + docs + tests sin ganancia funcional. La desviación del `15` §6 queda anotada en `decisiones.md`.
6. **Ambigüedades de `01` §3 se implementan como está propuesto** (decisiones del equipo): cuenta regresiva final de 10 s + robo en la bóveda de 1 cristal/2 s + se cancela si el total baja de 10; límite global 8 min → gana el de más depositados → empate = muerte súbita de 30 s; la trampa se activa al entrar un rival o guardia en su casilla (radio 1,5 casillas, 35 de daño, no daña a su dueño, **sí daña guardias**); muro artificial verificado con A\* (rechaza cerrar la ruta); desconexión en partida = dormido 30 s; daño entre jugadores: **sí** (Extracción es competitivo). La ambigüedad 1 (robo en la bóveda) queda pendiente de confirmación de la profesora: se implementa como propuesto, con los números en `GameConfig` (ajustables sin tocar código).
7. **Balance:** los valores de `01` §4 ya viven en `GameConfig`. **En F3 no se cambian números** (el playtest de balance es F4; `AGENTS.md`: cambiar balance fuera de una sesión de playtest es «preguntar primero»).
8. **Git:** rama `feat/F3-reglas-completas` desde `feat/F2-red-cliente-servidor` (`df47031`); `main` intacta; push solo de la rama; commits `tipo(área): qué` en español; PR solo con aprobación del usuario.
9. **LAN/embebido sigue con `maxRooms = 1`** (`15` §5: «el servidor LAN es lo mismo, con un tope distinto»); el online sube a `maxRooms = 4` en la fase 7.
10. **Niebla de guerra (3.8): oscurecimiento simple** (recortable según `03` §8 punto 5), no la versión «bonita».
11. **VPS:** F3 no exige redeploy. Si el usuario lo quiere: `deploy.sh` + **reiniciar el servicio primero** (fantasmas de Tailscale, `cierre-F2.md` §4.3); todo sudo lo ejecuta y monitorea el usuario.
12. **CI:** `persist-credentials: false` ya aplicado a los 6 `checkout` del `ci.yml` compartido (commit `14a5141`, zizmor 0 hallazgos); avisar al equipo que comparte el workflow.

## 3. Reglas duras (violación = bug, no preferencia)

Heredan y **no se duplican** aquí: las reglas de arquitectura, estilo, tests y docs de `AGENTS.md` y del `PROMPT-F2.md` §3 (siguen vigentes). Lo específico de F3:

1. **El servidor decide toda regla:** recolección de cristales, depósito, puntaje, victoria, daño de guardias, respawn, invulnerabilidad y efectos de bonus **nunca** se deciden en el cliente (RF-21; criterio 2 de `01` §5).
2. **Puerta única de daño:** `Hero.takeDamage(...)` es la única entrada de proyectiles, guardias, trampas y explosiones; consulta escudo, invulnerabilidad y camuflaje (`05` §6). Un guardia que «rode» el escudo del Tanque es un bug.
3. **Los guardias viven en el servidor** dentro de `World.tick`; el cliente solo los dibuja (`05` intro).
4. **Determinismo:** aparición de cristales, drops de bonus y waypoints de patrulla con `Random`/semilla inyectada; prohibido `Math.random()`; ninguna decisión iterando `HashMap`/`HashSet` (usa `List`/`TreeMap`/`LinkedHashMap`).
5. **Todo temporizador con reloj inyectado** (cristal 6 s, respawn 5 s, invulnerabilidad 2 s, cuenta final 10 s, robo 2 s, escalado 90 s, recálculo A\* 0,4 s, respawn de guardia 8 s, súbita 30 s): nada de `Thread.sleep` en tests de dominio ni `System.currentTimeMillis()` regado.
6. **Eventos nuevos de `02` §6** salen por `GameEventMsg`; el cliente los convierte en SFX y efectos (no lógica).
7. **Balance solo en `GameConfig`** (valores de `01` §4 ya viven ahí; cero números mágicos en clases).
8. **UML en la misma fase que el código:** diagrama de estados de guardias en la fase 3; UML completo en la fase 8. Un diagrama que no coincide con el código cuenta como bug.
9. **Protocolo:** test de ida y vuelta por cada mensaje nuevo o modificado; `Protocol.VERSION` sube; docs `04`/`15`/`13` actualizados; tope 64 KB; prohibido `ObjectOutputStream`.
10. **Tests:** toda lógica nueva lleva test; un test de regla = un caso que la viola y otro que la cumple; bug corregido → primero el test que lo reproduce (rojo), luego la corrección (verde); el mensaje nombra el caso concreto.
11. **Todo lo visible se verifica en vivo** (Xvfb `:95` + pixel scan/OCR, ventana 768×448); lo que no se pueda comprobar se dice **SIN VERIFICAR** con el punto exacto. Si algo es ambiguo, **pregunta en el checkpoint más cercano; nunca improvises en silencio**.

## 4. Protocolo en F3 (contrato)

**Fases 1–5 (sube `Protocol.VERSION` 3→4):**

- `Snapshot` += `crystals[]` (`id`, `xTenths`, `yTenths`, `carrierId` −1 si suelto), `guards[]` (`id`, `xTenths`, `yTenths`, `state`, `hp`), `bonuses[]` (`id`, `xTenths`, `yTenths`, `kind`), y por héroe: `carried` (cristales en inventario), `deposited` (llevados a su zona), `respawnTicks` (si está `DEAD`). Posiciones en décimas de casilla, como en F2.
- `MatchStart` **no cambia** (ya manda `core` y `zonas`; los waypoints los calcula el servidor y el cliente no los necesita).
- `MatchEnd`: **se envía** al terminar (ganador u `NONE` + stats por jugador: depositados, cargados, muertes). Ya tiene test de ida y vuelta (F2).
- `GameEventMsg`: nuevos `eventType` de `02` §6.
- `ErrorMsg`: `SALA_NO_EXISTE` reservado para la fase 7; `SALA_LLENA`/`SALA_EN_PARTIDA` ya existen.

**Fase 7 (sube `Protocol.VERSION` 4→5):** `QuickPlay`, `CreateRoom(visibility)`, `JoinRoom(code)`, `ListRooms`, `RoomList(rooms[])`, `Rematch`; `RoomUpdate` += `visibility`. Campos exactos definidos en la fase 7 con su test de ida y vuelta, siguiendo `15` §6 **menos** `mutator`/`SetRoomOptions`/`LeaveRoom` (decisión 5). Códigos de sala: 4 letras sin I ni O, tolerantes a minúsculas y espacios (`15` §4).

## 5. Fases, checkpoints y paradas obligatorias

Ejecutar fase por fase. Al terminar **cada** fase: checkpoint con la skill `cerrar-checkpoint` — `mvn -q verify` verde (tests + SpotBugs + jacoco), recorrido en vivo cuando haya cambio visible, informe en orden (qué quedó funcionando + cómo se verificó con cifras reales; bugs encontrados; qué debe hacer el usuario; decisiones pendientes), fila en `AI-LOG.md`, guardar estado en memoria y **PARADA OBLIGATORIA hasta el OK del usuario**. Lo que no se pudo comprobar se dice **SIN VERIFICAR**.

### Fase 0 — Preflight y línea base

- Entorno: Java 21, Maven, Xvfb `:95` (2400×520, ventanas 768×448), `gitleaks`/`osv-scanner` en `~/tools/bin`, `uvx zizmor`.
- Línea base medida: `mvn -q verify` (esperar 312 tests, 0 fallos) + `scripts/auditar.sh` (exit 0) + cobertura por módulo.
- Crear la rama `feat/F3-reglas-completas` desde `feat/F2-red-cliente-servidor` (`df47031`).
- Lectura obligatoria (§6 completa) y contrastar `GameConfig` contra `01` §4 (los parámetros del diagnóstico).
- Verificar qué hace hoy `ArtificialWallAbility`/`ArtificialWall` y qué falta para la trampa de RF-06c (explosión con daño, `01` §3 ambig. 4) → anotarlo en el checkpoint.
- **✅ Checkpoint 0:** línea base + rama + notas de lectura. No se escribe código de producción.

### Fase 1 — Cristales y Núcleo de Energía (3.1, 3.2; RF-10..13)

- Paquete `item` (`Crystal`, `Inventory<Crystal>`) — confirmar contra `02` antes de crear; `EnergyCore` en `map` o `model`.
- `EnergyCore`: 1 cristal cada `CRYSTAL_SPAWN_SECONDS` (6 s, reloj inyectado), tope `MAX_LOOSE_CRYSTALS` (8) sueltos en el mapa.
- Recogida por colisión; **peso → velocidad** (`GameConfig.speedWithCrystals`, fórmula `01` §4.3) y **brillo → `glowRadius`/`detectRadius`** (visible a otros; guardias usarán `detectRadius` en la fase 3).
- `Snapshot` += `crystals[]` + `carried` por héroe; el cliente dibuja cristales y su glow (radio visual).
- **Tests:** reloj inyectado (aparece a los segundos esperados, respeta el tope), fórmulas numéricas (`01` §4.3: n=10 → velocidad al 40 %), recogida por colisión, `glowRadius`/`detectRadius` por n.
- **DoD:** tests verdes; en vivo: cristales aparecen en el Núcleo, un héroe los recoge, la velocidad baja visiblemente y el glow se ve en las otras ventanas.
- **✅ Checkpoint 1.**

### Fase 2 — Zonas, depósito, puntaje y muerte/respawn (3.3, 3.4; RF-11, 14..17)

- Zonas de Escape individuales (`MatchStart.zonas` ya se envía): depósito al entrar a **su** zona con cristales → puntaje `deposited` por jugador.
- Muerte (HP 0): el inventario **se derrama** como cristales sueltos en el sitio (`CrystalDropped`; cualquiera los recoge — RF-14); **respawn de 5 s** en su Spawn Point (`RESPAWN_SECONDS`); **invulnerabilidad de 2 s** al reaparecer (`SPAWN_INVULNERABLE_SECONDS`; `takeDamage` la ignora — RF-17).
- Eventos `HeroDied`/`HeroRespawned`/`CrystalDeposited`; el estado `DEAD` usa `respawnTicks` en el `Snapshot`.
- Cliente: visualización de muerte/respawn (cuenta o no dibujo) y contador de depositados.
- **Tests:** derrame (cristales en el sitio de muerte, recogibles por otros), reloj de respawn, invulnerabilidad bloquea daño, depósito suma al puntaje.
- **DoD:** tests verdes; en vivo: morir → derrame → otro recoge → respawn a los 5 s con 2 s de invulnerabilidad; depositar sube el contador.
- **✅ Checkpoint 2.**

### Fase 3 — Guardias (3.5, 3.9, 3.11; RF-07..09, 16; 3.10 parcial)

- Paquete `guard`: `PathFinder` (A\* 4 vecinos, heurística Manhattan, `PriorityQueue`+`HashMap` reutilizados, recálculo cada 0,4 s o al cambiar la casilla objetivo — `05` §4), `Guard` (extiende `Character`), `GuardState` (patrón **State**: `PATROL` 2,5 / `CHASE` 4,0 / `SEARCH` 3,0 casillas/s — `05` §2), `VisionSensor` (cono 90° de 5 casillas + línea de vista Bresenham; detección por brillo `detectRadius` con ≤2 muros entre medias; camuflaje/invulnerable/muerto **no** se detectan; elige el más cercano y desempata por más cristales — `05` §3).
- **Waypoints de patrulla calculados desde el mapa generado** (3.11): **100 semillas sin atascarse** (fixes de `05` §6: moverse al centro de la siguiente casilla, hitbox algo menor que la casilla).
- Daño por contacto 20 con **cooldown de golpe de 1 s** por guardia + 0,5 s de invulnerabilidad mínima del héroe tras daño de guardia (`05` §6); guardias con HP 80.
- **Escalado:** +1 guardia cada 90 s hasta 4 (`01` §4.5).
- **Saboteador — trampa con explosión** (ambig. 4 de `01` §3): se activa al entrar un rival o guardia en su casilla; radio 1,5 casillas; 35 de daño; no daña a su dueño; **sí daña guardias**, que reaparecen a los 8 s en su punto de patrulla (`05` §5). Eventos `TrapPlaced`/`TrapExploded`. El muro artificial amplía la verificación BFS de F1 con A\* incluyendo rutas de patrulla (3.9; test que rechaza cerrar la ruta).
- **Nota de contradicción resuelta:** `05` §2 (CHASE→SEARCH tras 1 s sin ver; SEARCH→PATROL tras 3 s) vs `01` §4.5 («3 s sin verlo»). Manda `05` (doc canónico de guardias); anotar en el Javadoc de `GameConfig` y en `decisiones.md`.
- Eventos `GuardAlerted`/`GuardLostTarget`; `Snapshot` += `guards[]`; cliente dibuja guardias y **cono de visión rojo translúcido** (como la imagen del PDF).
- **UML:** diagrama de estados de guardias (3.10 parcial).
- **Tests:** mínimos de `PathFinder` de `05` §4 (recto, rodea muro, sin camino → vacío, no pasa bloques, cambia de ruta con muro artificial), visión (cono, LOS, brillo, camuflaje), transiciones de estado, cooldown de daño, escalado a los 90 s, 100 semillas de waypoints, muro que cierra ruta → rechazado.
- **DoD:** tests verdes; en vivo: guardias patrullan, detectan (cono), persiguen y dañan; un muro/trampa del Saboteador altera la ruta; el cono se ve.
- **✅ Checkpoint 3.**

### Fase 4 — Bonus (3.6; RF-18..20)

- Paquete `item`: `Bonus` (enum ×4: `HEALTH` +30 HP, `BOOSTER` 6 s → coeficiente de peso 0,075 y +25 % de velocidad — `01` §4.3, `SUPERCHARGER` → cooldown a cero — `01` §4.4, `CAMOUFLAGE` 5 s → `glowRadius=0`, `detectRadius=0`, invisible a guardias y oculto en la niebla — RF-20), `BonusFactory`.
- **Drop:** 25 % al romper un bloque (`BONUS_DROP_CHANCE`, `Random` con semilla inyectada — determinista, RF-18); recogida por colisión.
- Eventos `BonusSpawned`/`BonusPicked`; `Snapshot` += `bonuses[]` + efectos activos por héroe.
- Cliente: sprites de bonus e indicadores (la fase 6 pule el HUD).
- **Tests:** un test por bonus (RF-19), drop con semilla fija, camuflaje → un guardia **no** lo detecta (integración con la fase 3).
- **DoD:** tests verdes; en vivo: romper bloques suelta bonus, se recoge y el efecto se ve (p. ej. camuflaje → translúcido y el guardia lo pierde).
- **✅ Checkpoint 4.**

### Fase 5 — Victoria Extracción (3.7; RF-21, 22) — **compuerta de la fase 7**

- `ExtractionVictory`: el primero en depositar `CRYSTALS_TO_WIN` (10) dispara una **cuenta regresiva final de 10 s visible para todos** (`CountdownStarted`); los depositados quedan en la «bóveda» de su zona; un rival que entre a esa zona **roba 1 cristal cada 2 s** (`CountdownCancelled` si el total baja de 10); la cuenta llega a 0 → **gana ese jugador**.
- **Límite global** `MATCH_SECONDS` (8 min): gana el de más depositados; empate → **muerte súbita de 30 s** (ambig. 3 de `01` §3).
- **Enviar `MatchEnd`** (ganador u `NONE` + stats por jugador); el servidor evalúa la victoria (RF-21).
- Cliente: **pantalla de ganador** con resultados y semilla.
- **Tests:** secuencia completa (aceptación de 3.7): 10 depositados → cuenta → robo → cancela o gana; límite de tiempo → más depositados → empate → súbita; `MatchEnd` con stats correctas.
- **DoD (compuerta): partida completa de Extracción con 3 jugadores de punta a punta en una sola sala** — en vivo: cristales → guardias → bonus → depósito → cuenta final → pantalla de ganador. Esto desbloquea la fase 7 (regla de oro de `15` §10: «primero una sala, después varias»).
- **✅ Checkpoint 5.**

### Fase 6 — HUD del cliente (3.8)

- HUD: HP (ya existe), cristales cargados/depositados, cooldowns (ya existe), **cuenta regresiva final**, brillo propio/ajenos, **niebla de guerra = oscurecimiento simple** (decisión 10), indicadores de alerta de guardia.
- Verificación en vivo Xvfb (pixel scan/OCR): el HUD se ve, la cuenta se ve, la niebla oscurece.
- **✅ Checkpoint 6.**

### Fase 7 — Salas múltiples (3.13–3.15; compuerta: checkpoint 5 con OK)

- **Servidor:** `RoomManager` con `maxRooms = 4` (`ServerConfig`), `createRoom`/`joinByCode`/`quickPlay`/`listPublic` (`15` §5), códigos de 4 letras sin I ni O (`15` §4), pública/privada; `QuickPlay` = la sala pública abierta **más antigua** con puesto libre o crea una; límites de `15` §7 (crear sala 1 cada 5 s por conexión, etc.).
- **Protocolo** (sube `VERSION` 4→5): `QuickPlay`, `CreateRoom`, `JoinRoom`, `ListRooms`, `RoomList`, `Rematch`; `RoomUpdate` += `visibility`; error `SALA_NO_EXISTE`. Test de ida y vuelta + docs `15`/`04`/`13`.
- **LAN/embebido: sigue `maxRooms = 1` sin menú de salas** (`15` §5).
- **Cliente:** menú de salas (Partida rápida / Crear / Unirse con campo de 4 letras), lista de públicas (refresco ~3 s; las en partida se ven pero no se unen), lobby con **código enorme**, pantalla de fin con **Revancha** y Salir (3.15).
- **Tests de `15` §9:** unitarias (código sin I ni O; 1000 creaciones con `Random` fijo sin colisión; minúsculas/espacios; `SALA_LLENA`/`SALA_EN_PARTIDA`/`SALA_NO_EXISTE`; quickPlay elige la más antigua; privadas fuera de `listPublic`; transferencia de anfitrión; sala vacía cierra a los 10 s con reloj inyectado; **carrera al último puesto con hilos: solo uno entra**) + integración (6 clientes falsos en 2 salas terminan sin mezclarse; un cliente que se cae no afecta a la otra sala).
- **DoD:** 2 partidas simultáneas sin mezclarse (en vivo: 6 clientes en 2 salas) y Partida rápida funcionando.
- **✅ Checkpoint 7.**

### Fase 8 — UML, auditoría, DoD de F3 e informe

- **UML (3.10 + `02` §7):** estados de guardias (de la fase 3), secuencia de partida (lobby → cristales → victoria), salas múltiples; PNGs regenerados con mmdc (config `/tmp/opencode/mmdc-config.json`); `docs/uml/README.md`.
- **Auditoría exhaustiva** (skill `auditoria-exhaustiva`): `scripts/auditar.sh` exit 0 (`mvn verify`, SpotBugs, JaCoCo por módulo, gitleaks, osv-scanner, zizmor, greps de reglas).
- **DoD de F3 (`03` línea 120):** partida completa de Extracción con 3 jugadores, guardias, bonus y pantalla de ganador — recorrido en vivo localhost con capturas y pixel scans; VPS opcional (**reiniciar el servicio antes**, hallazgo de `cierre-F2.md` §4.3).
- Informe `docs/runbooks/cierre-F3.md` (§8), fila en `AI-LOG.md`, **PARADA OBLIGATORIA** hasta el OK antes de F4.
- **✅ Checkpoint 8.**

## 6. Lectura obligatoria antes de escribir código (en orden)

1. `AGENTS.md` (reglas, «nunca», comandos, estructura y dependencias).
2. `docs/decisiones.md` (manda sobre el plan; incluye la fila de CI del 25/12).
3. `docs/PROMPT-F2.md` §2–3 (decisiones y reglas duras heredadas de F2).
4. `docs/runbooks/cierre-F2.md` (hallazgos: fantasmas Tailscale, `MATCH_END`, cobertura client, LAN real pendiente).
5. `docs/plan/01` (RF-01..25, §3 ambigüedades, §4 balance, §5 criterios de aceptación).
6. `docs/plan/02` (paquetes, §6 eventos, §7 UML requeridos).
7. `docs/plan/03` (tabla F3 3.1–3.15 línea 98–120, §8 regla de recorte).
8. `docs/plan/04` (§4 protocolo, reglas de snapshot).
9. `docs/plan/05` (guardias: A\*, visión, estados, §6 fixes) — **completo**.
10. `docs/plan/14` (generador y waypoints), `15` (§3 reglas, §4 códigos, §6 canónico F3, §9 pruebas), `16` (§2: lo que NO se hace en F3).

## 7. Qué NO es F3 (si aparece, recortar y anotar en el informe)

Modo Supervivencia (RF-23 → stretch de F4); mecánicas extra del doc `16` (M1–M9 → F4; **no** crear `Features`/`Mutator`/`MatchRules`); arte/audio final (F4); prueba de carga de 12 clientes (4.w, F4); kick del anfitrión y «copiar código» (4.v, F4 — el mensaje `Rematch` y su flujo básico **sí** entran en la fase 7); descubrimiento UDP (F4); playtest de balance (F4; no cambiar números de `GameConfig`); redeploy del VPS (opcional, lo decide el usuario); niebla de guerra «bonita» (solo oscurecimiento simple); cuentas, base de datos, chat o progreso en servidor (`16` §8). Regla de recorte (`03` §8): **nunca** se recortan servidor autoritativo, Extracción, 3 clases con habilidad, guardias con A\*, cristales con peso y brillo, bonus, respawn ni UML coherente.

## 8. Informe final de F3

Al terminar (después del OK de la fase 8), informe único en `docs/runbooks/cierre-F3.md` con el mismo formato de `cierre-F2.md`:

1. Qué quedó funcionando y **cómo se verificó** (cifras reales: nº tests por módulo, cobertura antes/después, capturas con pixel scans, duración medida de una partida completa, tráfico de `Snapshot` con cristales/guardias/bonus).
2. Bugs encontrados y corregidos (con su test de regresión).
3. Qué debe hacer el usuario (comandos exactos).
4. Decisiones pendientes, como preguntas concretas con recomendación (p. ej. confirmación de la profesora sobre el robo en la bóveda, ambig. 1).
5. Lo que quedó **SIN VERIFICAR**, dicho explícitamente.

## Anexo A — Hallazgos heredados de F2

- **VPS:** asientos fantasma en Tailscale tras `kill -9` (`cierre-F2.md` §4.3): **reiniciar el servicio** (`sudo systemctl restart crystalheist`, lo ejecuta el usuario) antes de re-ejecutar `run-vpscheck.sh`. En loopback sí se limpia.
- **Cobertura client 39,4 %:** el resto es UI/render de libGDX, cubierto por recorrido vivo en Xvfb, no por JaCoCo.
- **LAN real entre dos laptops:** SIN VERIFICAR (la prueba el usuario). F3 no bloquea por ella.
- **osv-scanner transitivas:** el enriquecedor no resuelve los `SNAPSHOT` del reactor; se auditan a mano contra la API de OSV.

## Anexo B — Ambigüedades de `01` §3 (resoluciones implementadas en F3)

| # | Duda | Resolución |
|---|---|---|
| 1 | «Mantenga la posesión durante la cuenta final» | 10 depositados → cuenta de 10 s visible; bóveda de la zona; rival roba 1 cristal/2 s; si <10 cancela; si llega a 0 gana. (Pendiente confirmación de la profesora; números en `GameConfig`.) |
| 3 | ¿Quién gana si acaba el tiempo en Extracción? | Límite 8 min; gana el de más depositados; empate = muerte súbita de 30 s. |
| 4 | ¿Qué dispara la trampa? | Se activa al entrar un rival o guardia en su casilla; radio 1,5; 35 de daño; no daña al dueño; sí daña guardias. |
| 5 | Muro artificial que cierra el camino | El servidor verifica con A\* la conectividad; si no, rechaza la colocación. |
| 6 | Desconexión en partida | Héroe dormido (invulnerable e inmóvil) 30 s y luego se elimina; el servidor sigue. |
| 7 | Daño amigo | Sí hay en Extracción (es competitivo); en Supervivencia no (F4). |

*(La ambigüedad 2 —clases repetibles— ya se resolvió en F1/F2: sí se pueden repetir.)*
