# Checkpoint F4 — Fase 9: M6 Barriles explosivos + M7 Guardias con variedad

**Fecha:** 29/12/2026 · **Rama:** `feat/F3-reglas-completas` (worktree
`~/Projects/Uni/POO_lab-F2/proyecto-final`) · **Puerto de runbook:** 5564

## Qué es esta fase

Las dos últimas mecánicas de F4 (`docs/PROMPT-F4.md` §Fase 9, doc
`16` §M6/§M7):

- **M6 — Barriles explosivos:** un tipo de bloque (`B`) que, al romperse,
  explota: 30 de daño en radio 1.5, rompe bloques vecinos (cadena con 0.2 s
  de retraso visible), ruido radio 10 (M1) y daña a quien esté cerca
  **incluido quien disparó**. El generador convierte 2-4 bloques en barriles
  (con su espejo) sin cambiar ninguna regla de validación.
- **M7 — Guardias con variedad:** **Sabueso** (subclase de `Guard`: no ve,
  detecta por brillo y ruido ×1.5, 40 HP, daño 15, persecución 5.0; aparece
  pasados los 3 min) y **Cámara** (fija en un muro, cono de 120° × 7 casillas
  que gira; al detectar alerta a los 2 guardias más cercanos; desde el
  inicio).

Ambas mecánicas van detrás de interruptores (`barrels` bit 6 y
`guardVariety` bit 7), **apagados en `Features.DEFAULT`**: con el default el
juego es el exacto del PDF (el grid nunca muestra barriles, no hay sabuesos
ni cámaras).

## Qué se construyó

### Core — M6 (`map`, `event`, `World`)

- **`ExplosiveBarrel`** (nueva): subclase de `Tile` —no de
  `DestructibleBlock`: el `Tile` es interfaz y `fromCode` es estático— con
  `GameConfig.BARREL_HP = 1`, código **4** y char **`B`**; `onHit` propio
  (polimorfismo para el informe).
- **`BarrelExploded(col, row)`** (nuevo evento de dominio).
- **`World`**:
  - `stripBarrels()`: con el flag apagado convierte los barriles a bloques
    destructibles **antes** de construir el mundo — el grid de `MatchStart`
    nunca muestra un 4 y `crateCount` no cambia (PDF exacto).
  - `scheduleBarrelExplosion` + cola `PendingBarrel`: la detonación NO
    revienta en el golpe — se programa con **retardo 0.2 s visible** (doc
    16 §M6: «cadena con 0.2 s de retraso para que se vea») y dedup por
    celda; `updateBarrels()` corre tras los proyectiles en el tick.
  - `explodeBarrel`: 30 de daño en radio 1.5 (`BARREL_DAMAGE`/
    `BARREL_RADIUS`) que **incluye al que rompió** — `takeDamage(30, -1)`
    deja `lastAttackerId` limpio (suicidio, no baja atribuida); el daño a
    rivales se atribuye al rompedor (`creditDamage` + `addTrapDamage`: el
    MISMO contador que trampas, M8 «El Artificiero» — comentario explícito;
    a los guardias no se les acredita nada). Rompe bloques vecinos
    encadenando `scheduleBarrelExplosion` (los barriles vecinos detonan;
    los bloques normales se rompen). Ruido radio 10 fuente
    `NOISE_SOURCE_TRAP` (M1).
- **Generador** (`RuleBasedMapGenerator`): `convertBlocksToBarrels` (tras
  los bloques y antes del relleno de callejones) convierte 2-4 bloques con
  **regla par-o-nada**: cada conversión lleva su espejo o no se hace (la
  simetría izquierda/derecha es invariante de test; `BARREL_MAX = 4`).
  `MapLoader` cuenta barriles en `crateCount` vía `isDestructible()`;
  `Tile.fromChar('B')` los produce y `fromCode(4)` los acepta.
- **Cliente**: barril pintado rojo óxido (`GameView.Palette.BARREL`
  `#c2452d` — distinto del CRATE marrón y del TANK naranja) y la celda
  queda calcinada (piso) al llegar `BARREL_EXPLODED`
  (`OnlineView`: `grid.setTile(floor)` + `effects.onTrapExploded`).

### Core — M7 (`guard`, `map`, `World`)

- **`Guard` deja de ser final** y los estados (`PatrolState`/`ChaseState`/
  `SearchState`) preguntan por **hooks** en vez de usar `VisionSensor` fijo:
  `detectTarget(world)`, `chaseSpeed()`, `contactDamage()` (protegidos) y
  `noiseSensitivity()`/`kindCode()` (públicos). Herencia + polimorfismo sin
  duplicar la máquina de estados (diagrama `09` compartido).
- **`Sabueso`** (nueva): subclase de `Guard`. No ve — detecta por brillo
  ×1.5 (`SABUESO_SENSE_RADIUS_MUL`, mismo límite de muros
  `GUARD_GLOW_WALL_LIMIT = 2`) y por ruido ×1.5. `World.emitNoise` escala la
  sensibilidad **por guardia** con BFS por celdas transitables (muros
  bloquean; sin corte por radio). 40 HP (`SABUESO_MAX_HP`), daño 15
  (`SABUESO_CONTACT_DAMAGE`), persecución 5.0 (`SABUESO_CHASE_SPEED`);
  patrulla y búsqueda a la velocidad del común. Entra por `scaleGuards`
  pasados `SABUESO_AFTER_SECONDS = 180` s de reloj de mundo, con el **mismo
  intervalo y tope** que los comunes (`World.spawnGuardAt(cell, sabueso)`).
  El cliente lo pinta violeta (`Palette.SABUESO` `#c44dff`) y **salta el
  cono** (no tiene).
- **`Camera`** (nueva): NO es un `Guard` (no patrulla, no persigue, no muere
  por hp) — clase propia tickada por el `World` tras los guardias
  (`updateCameras`). Fija en su casilla de muro, cono de 120°
  (`CAMERA_CONE_HALF_ANGLE_DEGREES = 60`) × 7 casillas (`CAMERA_RANGE`) que
  gira a 60°/s (`CAMERA_ROTATE_SPEED_DEGREES`); al detectar un héroe vivo
  con LOS alerta a los **2 guardias más cercanos** (`alertTo` +
  `GuardAlerted` + `addGuardAttracted` — cuenta para el título «Cebo» de
  M8) con cooldown `CAMERA_ALERT_COOLDOWN_SECONDS = 5`.
- **`WorldMap.cameraSpawns()`** + char **`K`**: la casilla del montaje queda
  `IndestructibleWall` en el grid y `Tile.fromChar('K')` devuelve null
  (marcador, como los spawns) — el cliente la pinta desde `cameras[]`, no
  desde el grid.
- **Generador** `placeCameras`: va **al final** de la lista de colocación
  (doc 16 §M7: su casilla ya era muro, la transitabilidad no cambia);
  coloca 1-2 cámaras en muros interiores que miren al menos un piso
  ortogonal (`looksAtFloor` — un cono sin nada que mirar es decoración
  muerta), en **par espejo o casilla sola de la columna central**
  (simetría). `Room.spawnCameras()` las siembra al arrancar la partida solo
  con `guardVariety` prendido (sin guardias no alertaría a nadie).
  **900/900 mapas generados traen 1-2 cámaras** (escaneo con el generador
  real: el caso degenerado «mapa sin muros interiores» no sale).

### Protocolo — bump V9 (sin tipos nuevos)

- Los 26 ordinales V8 quedan intactos. Cambios de payload:
  - el grid de `MatchStart` admite el **código 4** (barril);
  - `SnapshotGuard` += **`kind`** al final (0 = común, 1 = sabueso); el
    codec rechaza `kind > 1` con `ProtocolException` (mismo criterio que el
    cristal y el bonus);
  - `Snapshot` += **`cameras[]`** como noveno componente
    (`SnapshotCamera(id, xTenths, yTenths, angleTenths)` — ángulo en décimas
    de grado; no se interpola, va del `reference()` como las trampas).
- Los componentes nuevos van al final del wire; los constructores de
  conveniencia de las fases 2/3/4 quedan intactos (guardias de conveniencia
  viajan `kind=0`; snapshots sin cámaras, lista vacía). Docs `04` §4/§5 y
  `15` §6 actualizados.

### Cliente

- `Palette.BARREL` y `Palette.SABUESO`; `drawGuardsAndCones` salta el cono
  y pinta cuerpo violeta para `kind = 1`; `drawCameras` (cono blanco
  translúcido + cuerpo) desde `Snapshot.cameras()`; `SnapshotBuffer`
  interpola el `kind` del guardia.

## Resultados

### Build y tests (`mvn clean verify`, EXIT 0)

- **794 tests, 0 fallos, 0 errores** (core 404 / server 74 / client 316);
  +26 respecto a F8 (768):
  - `WorldBarrelTest` **9** (nuevo): detonación con daño y cadena, daño al
    rompedor sin crédito, atribución al que rompió (`creditDamage` +
    `trapDamage`), ruido radio 10 alerta guardias, guardias también reciben
    daño, dedup por celda, flag apagado = sin barriles en el grid
    (`stripBarrels`).
  - `SabuesoTest` **6** (nuevo): no ve (solo brillo ×1.5 y ruido ×1.5),
    hp 40, daño 15, persecución 5.0, `kindCode` 1, sensibilidad 1.5.
  - `WorldGuardVarietyTest` **8** (nuevo): una cámara por casilla `K` y
    solo una vez, el cono gira, alerta a los 2 guardias más cercanos con
    cooldown 5 s, sin guardias no alerta a nadie, el sabueso entra a los
    180 s con el mismo tope, flag apagado = sin cámaras ni sabuesos.
  - Generador **+2** (ahora a **300 semillas por estilo**, como pide el
    PROMPT): 2-4 barriles por mapa (≥2 si hay ≥2 bloques) y cámaras en muro,
    simétricas y mirando algo.
  - Codec: round-trip con `kind=1` y cámaras + rechazo de `kind=2`;
    `TileTest` actualizado (código 4, `fromChar('B')`, `'K'` en marcadores,
    `fromCode` 0..4 y rechaza 5/−1).
  - `ServerIntegrationTest`: el código 4 esperado del generador se convierte
    a bloque 2 antes de comparar (el servidor juega con `Features.DEFAULT`,
    barriles apagados).
- SpotBugs 0 (sin cambios de firma que lo afecten).

### Recorrido vivo de evidencia (`demo-f4-fase-9`, solo bots, sin Xvfb): PASS

`run-fase9.sh` (puerto 5564): bot A (anfitrión) con `-Dbot.barrels=true
-Dbot.gvar=true` manda `SetMatchOptions` con barrels (bit 6) y guardVariety
(bit 7) prendidos **antes de listarse**; los 3 bots con
`-Dbot.barrelplay=true` **cazan barriles** (van al más cercano con vecino
pisable y le disparan) y, tras la primera detonación confirmada, esperan en
el Núcleo. **Por qué cazar barriles y no jugar normal**: los bots normales
depositan y la partida termina en ~100 s — antes de los 180 s del sabueso;
con la caza nadie deposita, la partida se mantiene viva y el sabueso es
**siempre** observable (además la detonación queda garantizada sin depender
de que el bot tropezue con un barril).

Corrida 3 (oficial, sala GSTP):

| Check | Resultado |
|---|---|
| 0a/0b/0c/1 servidor, opciones y sala | OK — `OPCIONES barrels=true gvar=true`, sala GSTP con 3 |
| 2 (M7) cámaras en el snapshot | OK — `CAMS n=1 t=5` (1-2 según mapa; 900/900 tienen ≥1) |
| 3 (M7) rotación del cono | OK — `ang0` 60→3040 entre latidos (60°/s mod 360) |
| 4 (M6) detonación | OK — 2 `EV BARREL_EXPLODED` (col=9 row=4 t=6, 2 `BARREL_SHOT`) |
| 5 (M7) sabueso | OK — `SABUESO id=4 hp=40 t=185` |
| 6 no regresión | OK — sin marcas de fallo, servidor sin SEVERE |

Corridas 1 y 2: mismos checks verdes salvo el 3 — bugs del **runbook**
cazados y corregidos (ver abajo). La partida dura ~176-185 s de reloj (el
sabueso entra a los 180 s de reloj de mundo; el HB lo reporta en t=185).

### Humo gráfico (`run-graphical.sh`, Xvfb :95): PASS

`run-graphical.sh` (puerto 5564, capturas en `capturas/`): 2 bots + Ana
(cliente libGDX real, ventana 768×448) en la sala HSTS con barrels y
guardVariety prendidos:

- **Check 2 (M6): 1856 píxeles `#c2452d` (BARREL) en la vista inicial de
  Ana** — el barril se pinta en el grid real (captura
  `capturas/graph-01-inicio.png`).
- **Check 3a (M7): sabueso en el snapshot** a t≈185 (`SABUESO` en el log de
  A) y el cliente lo renderiza sin romperse.
- **Check 3b (M7, mejor esfuerzo): 0 px `#c44dff` en las 3 capturas** — el
  sabueso patrulla lejos del spawn de Ana (fuera de vista). El kind viaja en
  el snapshot (codec validado) y la lógica en `SabuesoTest`/
  `WorldGuardVarietyTest`. **Queda anotado en SIN VERIFICAR.**
- Check 4: el cliente de Ana sigue vivo tras ~200 s, **sin excepciones**
  renderizando barriles, cámaras y sabueso; servidor sin SEVERE; bots sin
  fallo; 1 detonación vista por A.
- Capturas: `graph-01-inicio.png` (barriles en vista), `graph-02..04-sabueso.png`
  (tras el sabueso; 0 px — fuera de vista, honesto).

### Regresión DoD (`demo-f3-dod`): EXIT 0, FAIL 0

Sobre los jars de la fase (puerto 5558, Xvfb :95), sala XZMG: 3 jugadores
(A, B y Ana gráfica), **48 recogidas / 15 depósitos / 26 `CRYSTAL_DEPOSITED`**,
guards=2, **4 bonus de 18 bloques rotos** (drop 25 %), IA viva (**106 alertas,
20 pérdidas de objetivo, 100 daños**), `MatchEnd` con 3 ids y ganador=1,
título OCR «iGANO A!» (91 px GLOW), stats 927 px WHITE, «revancha» OCR,
**guardias VISTOS** (291 px GUARD) y **bonus VISTO** (351 px `#f5e663`).
La regresión confirma que M6/M7 no tocaron el juego PDF-exacto (los flags
quedan apagados en `Features.DEFAULT`).

### UML v16

- `02-clases-dominio-f0` += `ExplosiveBarrel`, `Sabueso`, `Camera`,
  `BarrelExploded`, API de `World` (`spawnCameras`/`cameras`), `WorldMap`
  (`cameraSpawns`), hooks de `Guard`, `Tile.code()`/`fromCode()` (el
  diagrama estaba incompleto: la interfaz ya los tenía) y relaciones
  (trampa de mermaid recurrente: **prohibido `:` y `;` en etiquetas de
  relación** — el parseo se rompió y se corrigió con `—`).
- `13-clases-red-protocolo` += `SnapshotCamera`, `SnapshotGuard` (kind),
  `cameras[]`, grid código 4 y `VERSION = 9`.
- `09-estados-guardia` += nota: el sabueso comparte la máquina (hooks
  cambian el CÓMO detecta y sus números); las cámaras no son guardias.
- Re-exportados SVG+PNG con mmdc 12.2.0 (configs de `/tmp/opencode`:
  `pptr-config.json` con `--no-sandbox` vía `-p`, `mmdc-big-config.json`
  con `maxTextSize:1000000` vía `-c`; PNG con `-s 3`).

### Docs y registros

- `docs/plan/04` §4 (VERSION 9, fila del `Snapshot`, grid código 4, `K` no
  viaja) y §5 (snapshot rules); `15` §6 (estado implementado V9); `16` §7
  (M6/M7 ✅ fase 9); `14` §4 (pasos 6c barriles y 8b cámaras del algoritmo).
- `docs/decisiones.md`: fila F4 fase 9 completa (decisiones: `ExplosiveBarrel`
  subclase de `Tile` no de `DestructibleBlock`, par-o-nada, daño propio sin
  crédito, atribución al rompedor, cámara no-es-Guard, `K` queda muro,
  flags fuera de DEFAULT, porqué del barrelplay del runbook).
- `AI-LOG.md`: fila F4 fase 9.

## Bugs encontrados (cada uno con su prueba)

1. **`fillDeadEnds` muraba barriles** (bug real de producción, cazado por
   el test nuevo del generador): el relleno de callejones sin salida
   contaba los barriles «piso» y un barril en callejón sin salida se
   convertía en muro **en silencio**, perdiendo conversión (ABIERTO semilla
   14: 1 barril de 4; el test `cadaMapaGeneraDe2A4Barriles` falló con
   «con ≥ 2 bloques debe quedar ≥ 2 barriles»). Fix: el relleno salta las
   celdas `B` (con comentario del porqué). El test falla en rojo al revertir
   el fix (verificado: sin el `continue`, la semilla 14 vuelve a dar 1).
2. **Runbook: carrera con el primer HB** (corrida 1): el check de rotación
   usaba `sleep 12` fijo y el primer `HB` sale en t≈0 (`ultimoLatido`
   arranca en 0) — midió un solo latido y dio «sin datos». Fix: espera por
   conteo de latidos (`grep -c` hasta ≥2).
3. **Runbook: `exit` dispara `END` en awk** (corrida 2): el check imprimía
   `SI` y el bloque `END` sacaba también `SINDATOS` (con `n < 2`), así que
   `ROT` quedaba en dos líneas y el `if` fallaba. Fix: bandera `stop`.

## SIN VERIFICAR

- **El sabueso pintado violeta en la pantalla real** (el humo gráfico no lo
  vio: patrulló lejos del spawn de Ana; el kind viaja en el snapshot — codec
  validado — y la lógica está cubierta por `SabuesoTest`).
- **El cono de la cámara en pantalla** (translúcido y giratorio, difícil de
  discriminar por píxeles; su rotación y alerta se verifican en
  `run-fase9.sh` — `ang0` entre latidos — y `WorldGuardVarietyTest`).
- La **cadena entre barriles vecinos en vivo** (la cubre
  `WorldBarrelTest` determinísticamente).
- El ruido del barril como **onda visible** en el cliente (el evento
  `NOISE_EMITTED` ya se verificó en fase 6; `SfxMap` engancha
  `BARREL_EXPLODED` → `trap_explode`).
- Heredados de fases previas (LAN real entre dos laptops, fantasmas
  Tailscale, cobertura del cliente ~33 %, transitivas de osv-scanner,
  visuales de guardias/bonus bajo niebla, audibilidad, etc. — lista completa
  en la memoria del proyecto).

## Pendientes

- Playtest A/B del equipo humano (doc `16` §3) para la compuerta arcade:
  decidir si `barrels` y `guardVariety` se encienden en `DEFAULT`.
- Arte final (placeholders: `#c2452d` y `#c44dff` los sustituirá el equipo
  vía `AssetCatalog`, doc `06` §7).

## Verificación manual (para el usuario)

Nada pendiente para esta fase: la verificación automática y los dos runbooks
(caro y gráfico) están verdes. Lo que sí queda del encargo global es la
**F10** (UML final, auditoría exhaustiva, DoD de video con ffmpeg,
`cierre-F4.md`, reevaluar RF-23 Supervivencia) y, después, el arte final del
equipo humano.