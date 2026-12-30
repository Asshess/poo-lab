# Checkpoint F3 — Fase 3: Guardias, visión y sabotaje

Fecha: 26/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 2.

## Alcance (PROMPT-F3 fase 3)

Guardias con patrón **State** (PATROL 2,5 / CHASE 4,0 / SEARCH 3,0 casillas/s)
y visión (cono de 90° y 5 casillas + línea de vista Bresenham + detección por
brillo ≤4 casillas con ≤2 muros) — RF-07..09, 16; waypoints de patrulla
calculados desde el mapa generado (3.11); daño por contacto 20 con cooldown de
1 s; escalado +1 guardia cada 90 s hasta 4; **Saboteador**: trampa explosiva
(radio 1,5, 35 de daño, no daña a su dueño, sí a los guardias que reaparecen a
los 8 s) + muro artificial validado con A\*/BFS (3.9); eventos
`GuardAlerted`/`GuardLostTarget`/`TrapPlaced`/`TrapExploded`; `Snapshot` +=
`guards[]`/`traps[]`; el cliente dibuja guardias y **cono de visión rojo
translúcido**. Protocolo **V4 ampliado sin bump** (decisión de `PROMPT-F3` §4;
el siguiente bump es `4→5` en la fase 7).

## Implementado (todo con test)

**core** (commit `192003d`, 34 archivos, +3193 líneas)
- Paquete `guard` (10 clases): `GuardState`/`GuardStateType` (patrón **State**:
  `PatrolState`/`ChaseState`/`SearchState` sin switch gigante), `Guard`
  (extiende `Character`), `PathFinder` (A\* 4 vecinos, heurística Manhattan,
  `PriorityQueue`+`HashMap` reutilizados, recálculo cada 0,4 s o al cambiar la
  casilla objetivo — `05` §4), `PatrolRoute` (waypoints desde el mapa generado;
  **100 semillas sin atascarse**), `VisionSensor` (cono + LOS + brillo;
  camuflaje/invulnerable/muerto no se detectan; elige el más cercano y desempata
  por más cristales), `GuardSpawner` (spawner inicial + escalado +1/90 s hasta
  4).
- `combat/Trap`: dueño (`ownerHeroId` — **no se daña a sí misma**), radio 1,5,
  35 de daño, tope de 3 activas; activa al entrar un rival **o un guardia**.
- Eventos `GuardAlerted(guardId, heroId)`, `GuardLostTarget`, `TrapPlaced`,
  `TrapExploded` (+ `WallPlaced` en el fix `a6e7ad0`).
- `World` (+411): paso de guardias (State + PathFinder + VisionSensor), daño por
  contacto 20 con cooldown de 1 s por guardia + 0,5 s de invulnerabilidad mínima
  del héroe (`05` §6), paso de trampas, escalado, y la **línea de vista**
  (Bresenham sobre `grid.isWalkable`) reutilizada por `VisionSensor` y por el
  cono del cliente.
- `ArtificialWallAbility`: activación dual (tecla K) — muro en la casilla
  **enfrente** (dirección del facing) + trampa en la **propia**; «surtió efecto»
  (`AbilityUsed`) si alguna parte se colocó; el muro **rechaza** la casilla si
  hay un guardia vivo encima o si cierra rutas de patrulla (A\*) o la
  conectividad `spawn→núcleo`/`núcleo→zona` (BFS); emite `WallPlaced`/
  `WallRejected`.
- `Projectile` daña a guardias; `GameConfig` +90 líneas de balance (constantes
  de guardias/trampas/visión; la contradicción 05 §2 vs 01 §4.5 resuelta a favor
  de 05 y anotada en su Javadoc); `MapGraph` expone lo necesario para A\*.
- Red: `Snapshot` += `guards[]` (`id`, `xTenths`, `yTenths`, `hp`, `state`,
  `facingX`, `facingY`; los muertos viajan con `hp=0` hasta reaparecer) y
  `traps[]` (`id`, `col`, `row`); `GameEventMsg` pasa a **7 componentes** con
  `guardId` segundo; los 5 eventos F3 se apéndicean al final del enum con
  ordinales previos intactos; codec de ida y vuelta de cada uno.

**server** (commits `fb90d52` + `a6e7ad0`)
- `MatchSession.buildSnapshot`: `guards[]` y `traps[]`; `toMessage` mapea los 5
  eventos nuevos (incluido `WallPlaced`).
- `Room.startMatch` llama a `world.spawnInitialGuards()` (idempotente): el
  **modo solo NO spawna guardias** (decisión: solo `Room` lo hace).

**client** (commits `3020b46` + `a6e7ad0`)
- `OnlineView`: dibuja guardias (cuadrado rojo + borde), **cono de visión** por
  celdas (radio 5, `dot ≥ cos(45°)`, alfa 0.16) con línea de vista **local**
  (Bresenham sobre la retícula del cliente — guía visual; la detección
  autoritativa la decide el servidor), trampas (marcador ámbar) y
  `WallPlaced` → marca la casilla en `CollisionGrid` (antes el muro era
  invisible en modo online: el cliente solo conocía los muros del `MatchStart`).
- `SnapshotBuffer`: interpola guardias como héroes pero **sin cruzar
  muerte/respawn**; facing/estado no se interpolan; las trampas **no** se
  interpolan (viajan del `Snapshot.reference()`, como los cristales); guardias
  muertos (hp=0) se ocultan.

## Bugs encontrados y corregidos

1. **Muro invisible en modo online** (`a6e7ad0`): sin `WallPlaced` el cliente
   nunca sabía que el servidor había colocado un muro. Síntoma: el muro del
   Saboteador solo se veía en la ventana de quien lo colocaba (colocación
   local). Fix: evento nuevo + marca en `CollisionGrid`; test de codec y de
   `MatchSession`.
2. **Runbook — regiones de escaneo fuera de imagen** (corrida 1): los escáneres
   con región ±100 px crasheaban con `IndexError` cuando la casilla quedaba
   cerca del borde de la ventana de 768×448. Fix: clamping de la región a los
   límites de la imagen en los 4 escáneres.
3. **Runbook — cámara de observación de Ana** (corrida 2): Ana se observaba por
   la ventana de Luis; si Luis moría, su cámara quedaba en el lugar de su
   muerte y el centrado closed-loop de Ana derivaba (Δ=25,−7 px → FALLA falsa).
   Fix: observar a Ana por la **ventana de Sofi** (cámara fija en su spawn,
   cubre columnas ~7-31 y filas ~2-16 = toda la ruta de Ana), desacoplando su
   verificación del destino de Luis.
4. **Runbook — un solo reintento de Luis** (corrida 2): un guardia patrullero
   interceptó a Luis dos veces y con 1 reintento no alcanzó. Fix: bucle de 3
   intentos con 10 s entre ellos (respawn ~5 s + alejamiento del guardia); en
   la corrida final Luis colocó la trampa al 3.er intento.

Ninguno en el código de producción de los tests: los 393 pasaron desde la
primera ejecución de cada commit.

## Verificación en vivo (runbook `demo-f3-fase-3`, Xvfb :95, 3 clientes)

**Corrida final 26/12/2026: FAIL=0** (semilla `5601952497763091360`, estilo
LABERINTO; guardias en (12,17) y (18,17); plan BFS: trampa en (10,6), muro en
(11,6), Luis retrocede a (9,6); ruta de Ana spawn→Núcleo pasando por (10,6)).
Log completo: `log-run-final.txt`.

| # | Prueba del DoD | Resultado medido |
|---|---|---|
| 1 | Saboteador coloca trampa + muro (RF-16) | Marcador ámbar **100 px** y casilla violeta **700 px** en la ventana de Luis (`02-trampa.png`) |
| 2 | La trampa explota al pisarla (RF-16) | El marcador ámbar desaparece: **100 → 0 px** (`04-trampa-explotada.png`) |
| 3 | El cono se ve | **8485 px** de tinte de cono junto al guardia (`04-ana-pos.png`); el filtro `r−g∈[8,30]` con `r∈[55,95]` solo lo cumple el cono (α=0.16 sobre piso), ningún color sólido de la paleta |
| 4 | El guardia detecta, persigue y daña (RF-08) | Barra de Ana 1285 → **128 px** («¡guardia golpeando!») durante el acercamiento closed-loop |
| 5 | Cadena completa: muerte + respawn (RF-17) | «Respawn en 5 s» rojo + barra vacía (`06-muerte-guardia.png`); cristales derramados en el sitio de la muerte (RF-14) |
| 6 | Los guardias patrullan | AVISO al inicio (ver historial de corridas); a los ~90 s un guardia está en (7,13) — 9 casillas de su casilla de aparición y sin ningún héroe a ≤4 — salió solo: patrulla |
| 7 | Guardias salen de su zona (intercepción) | Luis cayó 2 veces en su ruta (detección por brillo ≤4 casillas sin requerir cono); el guardia de Ana cruzó el mapa hasta ella |

Detecciones (píxeles, no OCR donde no es confiable):

- **Muerte**: `dead_scan` cuenta rojo GUARD `#ff4d5e` (±50) en y[55,95]
  x[4,240] de la ventana del héroe muerto; vivo = 0 px, muerto = 190+.
- **Guardia**: `guard_scan` ±45; el sprite es 16×16 ≈ **256 px** (un centroide
  ajustado de 256 px confirma sprite; los centroides difusos son otros elementos
  — p. ej. la barra de vida, que también contiene rojo GUARD).
- **Trampa**: `trap_scan` ámbar `#ffc93d` ±35/±35/±45 (el TANK `#ff9a3d` queda
  fuera por su canal g, difiere 47 > 35); marcador ≈ 100-118 px.
- **Muro**: `sab_scan` violeta `#b07cff` ±40 en región ±14 de la casilla; ≈
  700 px (celda 32×32 menos la banda WALL_TOP de 5 px).
- **Cono**: `cone_scan` `r−g∈[8,30]`, `r∈[55,95]`, `g∈[35,70]`, `b∈[55,95]`.
- **Barra de vida**: `bar_scan` FLOOR_A ±14; lleno = 1285 px.
- **Walk closed-loop** por tramo con el centroide del color de clase en la
  ventana de otro cliente (cámaras fijas): modo `ana` (naranja en la ventana de
  Sofi, wx=1536) y `lui3` (violeta en la ventana de Sofi); `nudge` con DOBLES
  centroides (TANK + GUARD en la misma captura) para el acercamiento.

### Historial de corridas (mismo script, 3 corridas)

1. **Corrida 1** (`log` descartado): los escaneos ±100 px crashearon (bug 2).
   La cadena daño→muerte quedó verificada (barra 1285→70, muerte 190) y la
   trampa explotó (px 110→0), pero el cono no se capturó (Ana murió durante la
   caminata y el acercamiento se saltó).
2. **Corrida 2** (`log-run-2.txt`, semilla `5194266499280906237`, guardias en
   (9,14)/(21,14) — visibles): **checks 0 y 1 pasaron con confirmación directa
   de patrulla**: las casillas de aparición se vaciaron (n 64→0 y n 32→0) y el
   guardia siguió dibujado. Pero Luis murió 2 veces con 1 solo reintento (bug
   4) → sin trampa → checks 3/4 en cascada, y el centrado de Ana derivó (bug 3).
3. **Corrida final** (`log-run-final.txt`): con los bugs 2-4 corregidos,
   **FAIL=0**. Checks 0/1 quedaron en AVISO: los guardias de esta semilla
   aparecen en la fila 17, fuera del alcance de las tres cámaras de spawn
   (cobertura hasta fila ~14-16 según `camY`), así que la ráfaga inicial no los
   ve. La patrulla queda evidenciada por (a) el guardia en (7,13) a los ~90 s
   sin nadie a su alcance, (b) las dos intercepciones a Luis y la persecución
   de Ana, y (c) la confirmación directa de la corrida 2 con el mismo script.

## Tests y build

- `mvn -q verify` → **EXIT 0**, **393 tests** (core 232 / server 37 / client
  124), 0 fallos, 0 errores. SpotBugs limpio.
- Tests nuevos de la fase: `WorldGuardTest` (280 líneas: daño por contacto con
  cooldown, invulnerabilidad mínima, trampa no daña a su dueño y sí a guardias,
  reapareceso a los 8 s, escalado), `GuardTest`, `GuardStateMachineTest`
  (transiciones PATROL→CHASE→SEARCH→PATROL con los timers de `05` §2),
  `VisionSensorTest` (cono, LOS, brillo con muros, camuflaje no se detecta),
  `PathFinderTest` (recto, rodea muro, sin camino → vacío, no pasa bloques,
  cambia de ruta con muro artificial), `PatrolRouteTest` (**100 semillas** sin
  atascarse), `GuardSpawnerTest` (inicial + escalado +1/90 s hasta 4),
  `MatchSessionTest` (guards/traps en el snapshot, mapeo de eventos),
  `SnapshotBufferTest` (interpolación de guardias sin cruzar muerte/respawn),
  `AbilityTest` (activación dual muro+trampa, rechazo por guardia/ruta,
  `WallPlaced`/`WallRejected`), ida y vuelta del codec para los 5 eventos.

## Decisiones de diseño (documentadas en `docs/decisiones.md`, fila 26/12)

- **Saboteador en una sola activación**: muro enfrente + trampa propia, cooldown
  compartido 10 s; «surtió efecto» si alguna parte se colocó.
- **El muro rechaza** casilla con guardia vivo o cierre de rutas (A\* de patrulla
  + BFS de conectividad); ambos desenlaces emiten evento y el cliente refleja la
  casilla.
- **Trampa no daña a su dueño** (si no, Luis moriría al colocarla); sí a
  guardias.
- **Guardias muertos viajan con `hp=0`** hasta reaparecer; el cliente los oculta.
- **Trampas no se interpolan**; guardias sí, sin cruzar muerte/respawn.
- **Cono del cliente = guía visual** con LOS local; la detección autoritativa es
  del servidor (`VisionSensor`).
- **Modo solo sin guardias** (solo `Room.startMatch` spawnea).
- **VERSION se queda en 4** en fases 1-5; la V4 se amplía sin bump (siguiente
  `4→5` en fase 7).
- **Contradicción 05 §2 vs 01 §4.5**: manda 05 (CHASE→SEARCH 1 s, SEARCH→
  PATROL 3 s).
- **UML**: el diagrama de estados de guardias (3.10 parcial) se sincroniza en la
  **fase 8** (como el resto del UML de F3).

## SIN VERIFICAR

- Heredado: LAN real entre dos laptops (la prueba el usuario); fantasmas
  Tailscale; cobertura del cliente ~39 %; transitivas de osv-scanner.
- De esta fase: «el muro altera la ruta de patrulla» en vivo no se midió (la
  cámara no cubría el punto de recálculo de A\*); queda cubierto por
  `PathFinderTest` (cambia de ruta con muro artificial) y `AbilityTest`
  (rechazo por cierre de ruta). La patrulla en vivo se confirma de forma
  indirecta en la corrida final y directamente en la corrida 2.

**✅ Checkpoint 3 completado** (corrida final, FAIL=0). Siguiente: fase 4
(bonus, RF-18..20).