# Checkpoint F4 — Fase 6: M1 Ruido + M2 Sobrecarga del Núcleo

Fecha: 28/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F4.md` §Fase 6; `docs/plan/16` §M1/§M2. Base: fase 5b
(checkpoint anterior; el contrato V6 ya define `NOISE_EMITTED`,
`SURGE_WARNING` y `SURGE_FIRED` — esta fase los **emite**).

## Qué es esta fase

Las dos mecánicas de prioridad 1-2 del doc 16 §7: **M1 ruido** (disparar y
usar habilidades atrae a los guardias: cada disparo se vuelve una decisión)
y **M2 sobrecarga del Núcleo** (ráfaga de cristales + alarma que fuerza
encuentros). Ambas detrás de sus interruptores de `Features`
(`noise`/`surge`, encendidos en `Features.DEFAULT`): con
`Features.NONE` + `Mutator.NONE` el juego sigue siendo el exacto del PDF.

## Qué se construyó

### Core (`world`, `guard`, `item`, `map`, `rules`)

- `GameConfig` += constantes nuevas documentadas (el balance existente no se
  toca, decisión de F4 fase 1): radios `NOISE_RADIUS_SHOT=6` /
  `PIERCE=9` / `CHARGE=7` / `TRAP=10` / `BLOCK=5`,
  `GUARD_NOISE_REACTION_COOLDOWN_SECONDS=3`, códigos de fuente
  `NOISE_SOURCE_*` 1-5, y la programación de M2
  (`SURGE_FIRST_SECONDS=60`, `SURGE_INTERVAL_SECONDS=75`,
  `SURGE_MAX_PER_MATCH=4`, `SURGE_WARNING_SECONDS=5`,
  `SURGE_BURST_CRYSTALS=4`).
- `World` += campo `features` y **ctor de 4 args**
  `(map, random, rules, features)`; el de 3 delega en `Features.NONE`
  (compatibilidad hacia atrás: modo solo y tests siguen PDF-exactos).
  Accessor `features()`.
- **M1**: `emitNoise(heroId, point, baseRadius, source)` gateado por
  `features.noise()`; radio efectivo = base × `rules.noiseMul()`
  (OIDO_FINE ×2); **BFS flood-fill** desde la casilla del ruido por celdas
  transitables de la retícula viva (muros bloquean el sonido, doc 16 §M1;
  vecinos N→E→S→O en orden fijo — determinismo, regla de oro 4); los
  guardias alcanzados reaccionan vía `Guard.hearNoise(point)`. El evento
  `NoiseEmitted` se emite **siempre** con el flag ON (aunque nadie oiga):
  las ondas del cliente.
- `Guard` += `noiseCooldown` (bajado por `tickTimers`/`respawn`),
  `hearNoise(Vec2)` público (→ `alertTo` + cooldown de 3 s; un guardia
  muerto no reacciona) y `alertTo(Vec2)` público (Búsqueda forzada
  ignorando la espera — la usa la sobrecarga).
- Fuentes de ruido enganchadas: `World.shoot` (6, fuente 1),
  `PiercingShot.activate` (9, fuente 2), `TankShield.activate` (7, fuente
  3), `explodeTrap` (10, fuente 4, autor = dueño), `destroyBlockAt` (5,
  fuente 5, autor = breakerId). Escudo/caminar/recoger: 0 (nada).
- `Crystal` += flag `surge` (`markSurge`/`isSurge`); `World` +=
  `spawnSurgeCrystal` y `looseCrystalCountExcludingSurge()` — el check de
  tope del spawner normal usa el contador que **excluye** los de ráfaga
  (doc 16 §M2: «no cuentan para el tope de cristales sueltos»);
  `looseCrystalCount()` sigue contando todos (snapshot y tests ven la
  realidad).
- **M2**: la programación vive en `EnergyCore.tickSurge` (gateada por
  `features.surge()`): aviso a los 55 s (`SurgeWarning`, una vez por
  sobrecarga), ráfaga a los 60 (`SurgeFired` + 4 cristales en las celdas
  ortogonales transitables —si faltan, scatter en el centro, nunca en un
  muro— + `World.alertGuardsToPoint(centro)` a todos los guardias vivos).
  El reloj es de **mundo** (`world.now()`, regla de oro 5); tope de 4 por
  partida.
- Eventos nuevos: `NoiseEmitted(heroId, col, row, radius, source)`,
  `SurgeWarning(seconds)`, `SurgeFired()` (record sin payload, mismo
  criterio que `SuddenDeathStarted`).

### Servidor

- `Room.startMatch` pasa los `features` que conserva entre revanchas:
  `new World(map, new Random(seed), rules, features)`.
- `MatchSession.toMessage` += los 3 mapeos nuevos (antes lanzaba
  `IllegalArgumentException` al llegar el primer ruido de una partida
  online — el tick del hilo de sala habría caído).

### Cliente

- **`NoiseWaves` nueva (clase pura, sin libGDX)**: registro de las olas
  vivas con su edad (`spawn`/`update`/`active`/`clear`), reloj monotono
  por parámetro (un salto del reloj de pared no las borra ni congela),
  `WAVE_LIFETIME_SECONDS=1.1`, `RINGS=3`.
- `OnlineView`: `NOISE_EMITTED` → `dibujarOlasRuido` (círculos
  concéntricos GLOW que se expanden hasta el radio y se apagan; pase
  `ShapeRenderer` tras `batch.end()`, mismo patrón que la flecha de
  zona); `SURGE_WARNING` → banner «¡SOBRECARGA DEL NÚCLEO! N…» (reloj
  local, un peldaño bajo el de la súbita para no solaparse) +
  `dibujarLuzSobrecarga` (luz roja pulsante ~1.5 Hz sobre el Núcleo,
  sobre la niebla: «elegir ir o no ir» es la decisión del aviso);
  `SURGE_FIRED` limpia el aviso; reset en `iniciarPartida` y `resetMatch`
  (revancha). SFX (`noise_ping`, `surge_alarm`, `surge_burst`) ya
  cableados por `SfxMap` desde 5b.

## Resultados

### Build y tests (`mvn verify`, EXIT 0)

- **696 tests, 0 fallos, 0 errores**: core **328** (+15), server **67**,
  client **301** (+5). Nuevos: `WorldNoiseTest` (10: disparo→Búsqueda,
  muro bloquea el sonido, radio **por camino** ≠ recta, OIDO_FINE duplica
  el radio, flag apagado = PDF exacto, el evento se emite sin guardias,
  trampa, bloque lejos/cerca, perforante + embestida, cooldown de 3 s) y
  `WorldSurgeTest` (5: aviso a los 55 s, ráfaga a los 60, tope de 4 por
  partida, la ráfaga ignora el tope pero no lo ocupa —el generador normal
  sigue trabajando—, flag apagado) y `NoiseWavesTest` (5: nacimiento,
  expiración, progreso topeado en 1, orden de llegada, `clear`).
- **Bugs cazados por los tests** (rojo → corrección, patrón AGENTS.md):
  mapas de test no rectangulares (fila de 12), falta de spawns `a/b/c`
  (el héroe moría durante los ticks y `respawn` petaba con NPE), y un
  off-by-one por acumulación binaria de `1/30` en los umbrales de tiempo
  (margen de un peldaño en los tests).
- **SpotBugs 0 bugs** (parte de `verify`).

### Recorrido vivo (`demo-f4-fase-6`, solo bots, sin Xvfb): PASS

Sala `GNRQ` con 3 bots por QuickPlay (puerto 5561):

- **Check 0**: servidor + agrupación de los 3 bots en la misma sala.
- **Check 1**: `MATCHSTART` en los 3 bots (partida con `Features.DEFAULT`:
  ruido y sobrecarga prendidos de fábrica).
- **Check 2 (M1)**: **437 eventos `NOISE_EMITTED`** en el log de A — los
  bots disparan a guardias a ≤4.5 casillas y cada disparo suena; el
  servidor los difunde en vivo.
- **Check 2b (M2)**: partida de ~115 s de reloj → **1 `SURGE_WARNING` y 1
  `SURGE_FIRED`** (la ráfaga sale a los 60 s; el tope de 4 exige ≥285 s).
- **Check 3**: `MATCHEND` con ganador (`winner=3`, ids 1,2,3).

### Regresión DoD (`demo-f3-dod`): EXIT 0, FAIL 0

Sala `RCQH` con 3 jugadores sobre los jars de la fase: guards=2; **64
recogidas / 13 depósitos / 22 eventos `CRYSTAL_DEPOSITED`**; **6 bonus de
26 bloques rotos** (0 recogidos — la niebla); IA de guardias viva (100
`GUARD_ALERTED`, 22 `GUARD_LOST_TARGET`, 118 daños); ganador=1 con título
GLOW 91 px (OCR «iGANO A!»), stats WHITE 754 px, OCR «revancha».

La **corrida 1 falló solo el check 4** (22 bloques rotos y 0 bonus;
P(0)≈0.2 %): el drop **no se tocó** — el `random.nextFloat() <
BONUS_DROP_CHANCE` de `destroyBlockAt` sigue intacto y está testeado
(`WorldBonusTest` con semilla fija)—; la re-corrida confirmó que fue
aleatoriedad, no regresión.

### UML

- `02-clases-dominio-f0` → **v13**: `World` (ctor 4 args, `features()`,
  `emitNoise`, `alertGuardsToPoint`, `spawnSurgeCrystal`,
  `looseCrystalCountExcludingSurge`), `Guard` (`hearNoise`, `alertTo`),
  `Crystal` (`surge`, `markSurge`/`isSurge`), `EnergyCore` (programación
  de surge) y los 3 eventos nuevos. `destroyBlockAt` anotado con su
  firma real (`breakerId`, de 5b).
- `09-estados-guardia` → **v2**: transiciones **ruido → Búsqueda**
  (Patrulla/CHASE/SEARCH → Búsqueda vía `hearNoise`, cooldown 3 s) y
  **sobrecarga → Búsqueda** (alarma global vía `alertTo`).
- Re-exportados a SVG+PNG con mmdc (configs de /tmp recreados).

## Veredicto

**Fase 6 cerrada.** M1 y M2
implementadas en el servidor con su gate de `Features`, cableadas al
protocolo V6 ya existente, con display puro en el cliente y cobertura de
tests con casos que violan y cumplen cada regla. El modo solo y
`Features.NONE` siguen siendo el PDF exacto (el ctor de 3 args delega en
`NONE`; los ~50 call-sites existentes intactos).

## SIN VERIFICAR

- **Las olas y el banner en pantalla**: display puro; el ciclo de vida de
  las olas está cubierto por `NoiseWavesTest` y el banner por el patrón
  ya probado de la súbita (F3 fase 6), pero no se vio un frame en vivo.
- **Que un guardia concreto PASÓ a Búsqueda por ruido**: el estado viaja
  en el snapshot (no es evento); la geometría exacta (muros, radio por
  camino, cooldown, OIDO_FINE) está en `WorldNoiseTest`.
- **La sobrecarga con ≥285 s de partida** (tope de 4): el recorrido vivo
  duró ~115 s; el tope está cubierto determinísticamente por
  `WorldSurgeTest.nuncaSuperaCuatroSobrecargasPorPartida` (366 s de
  reloj).
- Heredados de fases anteriores: LAN real entre dos laptops, fantasmas
  Tailscale, cobertura JaCoCo del cliente (~33 %), audibilidad real,
  loops ambiente, visuales de guardias/bonus bajo niebla, signos
  «!»/«?» en vivo, banner súbita en vivo, reset en revancha jugada,
  «guardia pierde al camuflado» en vivo, fullscreen real, ajustes
  online (ESC→ENTER) en vivo, transitivas osv-scanner, rivales con
  brillo en vivo, pulso temporal del núcleo, panel `--dev` en vivo,
  mutador jugado de verdad, audibilidad de los SFX de 5b.

## Pendientes

- **Fase 7**: M4 (líder marcado) + M5 (cristal mayor).
- **Fase 8**: M8 (premios/rango) + M9 (esquiva) + pantalla S10.
- **Fase 9**: M6 (barriles) + M7 (guardias con variedad).
- **F10**: UML final + auditoría exhaustiva + DoD de F4 con video ffmpeg
  + `cierre-F4.md` + reevaluar RF-23 (Supervivencia, diferida).
- Arte final del equipo humano.