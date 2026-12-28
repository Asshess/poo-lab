# Checkpoint F4 — Fase 2: Efectos visuales (Tier S) y juiciness

Fecha: 28/12/2026. Rama `feat/F3-reglas-completas` (decisión de fase 0:
seguir en esta rama; un push por fase). Fuente de verdad:
`docs/PROMPT-F4.md` §7 y doc `07-juice-extras-y-personalidad.md`.
Base: fase 1 (`ee58585`).

## Qué es esta fase

La caja de jugos del doc `07`: sacudida de cámara, destello de daño,
partículas, números flotantes, copia roja retrasada de la vida, viñeta de
vida crítica con latido, rebote del signo de guardia y borde dramático de la
cuenta final. Todo **display puro**: la simulación no los conoce (mismo
patrón que `FogOfWar` de fase 6) — el servidor manda, el cliente solo pinta.

## Qué se construyó

### Clases puras (sin libGDX, testeables) + fachada

- **`ScreenShake`** (S2): sacudida por `trauma²` (`MAX_OFFSET_PX=9`), ruido
  de un `Random` **inyectado**; `addTrauma` acumula y decae con `dt`. Las
  vistas suman `offsetX/Y` a la cámara.
- **`Particles`** (S3): partículas con gravedad por tipo
  (`KIND_SHOT` fogonazo, `KIND_IMPACT` chispas de daño, `KIND_BLOCK`
  escombros, `KIND_EXPLOSION` estallido de trampa); capacidad fija y
  `Random` inyectado.
- **`FloatingTexts`** (A8): «-N» de daño y «cristal +1» que **suben**
  (`RISE_TILES_PER_SEC=0.9`) y se desvanecen (`LIFETIME_SECONDS=0.9`).
- **`DamageFlash`** (S1): sprite en blanco **80 ms** (`FLASH_SECONDS=0.08`,
  pico `PEAK_ALPHA=0.9`); re-disparar reinicia la cuenta (golpes encadenados
  mantienen al héroe «en blanco»).
- **`HpBarTrail`** (S6): copia roja **retrasada** de la barra de vida —
  espera un instante y luego desciende hasta alcanzar el HP real.
- **`Vignette`** (A11): viñeta roja de vida crítica. `HP_THRESHOLD=0.25`:
  `alphaAt` vale 0 por encima y sube linealmente a `MAX_ALPHA=0.42` con la
  vida a 0; `pulseAlpha` es un seno `[0,1]` (período 0.85 s la viñeta, 0.55 s
  el borde S7). Las constantes son de presentación del cliente (como las de
  `FogOfWar`); el HP lo manda el servidor.
- **`AlertBounce`** (S9): rebote vertical del signo «!»/«?» del guardia al
  pasar a Chase/Search.
- **`MatchEffects`** (fachada, único pegamento): ganchos **semánticos**
  (`onHeroDamaged`, `onHeroDied`, `onShot`, `onTrapExploded`,
  `onBlockDestroyed`, `onCrystalPicked`, `setHpTarget`) + dibujo
  (`drawWorld` tras la niebla, `drawFlash`, `drawVignette`,
  `drawCountdownBorder`). Composición: `ScreenShake`, `Particles`,
  `FloatingTexts`, `DamageFlash`, `HpBarTrail` y un `Map` de `AlertBounce`
  por guardia; `Vignette` se usa estático. Las **semillas se inyectan como
  `long`** y se derivan con splitmix64 (`mix64`) — determinismo sin
  `Math.random()` y sin exponer `Random` (SpotBugs).

### Cableado (las dos vistas)

- **`GameView`** (solo): `effects = new MatchEffects(System.nanoTime())`;
  ganchos por evento de dominio (`HeroDamaged`, `HeroDied`, `BlockDestroyed`,
  `TrapExploded`, `CrystalPicked`) y detección de disparo por **id** de
  proyectil (el `World` compacta con `removeIf`); sacudida sumada a la
  cámara; viñeta + latido.
- **`OnlineView`** (online): mismos ganchos por `GameEventMsg`
  (`efectoDeEvento`); el número flotante sale sobre la víctima (sea local o
  rival), destello y sacudida solo si la víctima es el héroe local; disparo
  por nacimiento de proyectil (`seenProjectiles`); viñeta + latido
  (`updateHeartbeat`, SFX `heartbeat`); **fix del signo de alerta**: ahora se
  dibuja **encima** del guardia (`gy + guardSize/2 + 10f - hop`) con rebote
  `AlertBounce` (antes quedaba encima del cuerpo y lo tapaba).
- **Latido (A11)**: SFX `heartbeat` (28.º del catálogo, 27→28) sintetizado
  (doble pulso grave 65 Hz «lub-dub», ciclo 0.8 s sin costura) + fila en
  `CREDITS.md`; `GameAudio.updateHeartbeat` lo activa con vida < 25 % y vivo.

## Correcciones y hallazgos de la fase

1. **El modo solo NO tiene guardias** (`World.spawnInitialGuards()` solo lo
   llama `Room.startMatch`, servidor — decisión de F3 fase 3). La premisa de
   sesiones previas («dibujar guardias en `GameView` porque hacen daño por
   contacto invisible») era **falsa** → el código de dibujo y alimentación de
   guardias se **eliminó de `GameView` como código muerto** (compila limpio).
   El bucle de guardias del ambiente en `updateAmbientAudio` (fase 1) se deja:
   dormente e inocuo en solo.
2. **En solo el héroe nunca recibe daño**: `trapTriggered` solo detona con
   rival o guardia y `explodeTrap` excluye al dueño; sin guardias ni rivales
   en solo, los efectos de daño (S1, A8, S6, A11) **no pueden activarse en
   modo solo**. La verificación viva de efectos se hace **en online**.
3. **Bugs cazados por los tests nuevos** (rojo → corrección):
   - `HpBarTrail.update` perdía el tiempo sobrante de la espera (el sobrante
     ahora cae al descenso).
   - `Vignette.alphaAt` no aplastaba HP negativo (clamp con `Math.min`).
4. **SpotBugs**: constructores por semilla `long` + `mix64` splitmix64
   (evita `EI_EXPOSE_REP2` y `DMI_RANDOM_USED_ONLY_ONCE`).
5. **Gap anotado para F5/seguimiento**: `GameView` (solo) **no dibuja
   trampas** (`OnlineView` sí). Fuera del alcance de esta fase.

## Resultados

### Build y tests (`mvn -q verify`, EXIT 0)

- **586 tests, 0 fallos, 0 errores**: core **279**, server **60**, client
  **247** (+65: `ScreenShakeTest`, `ParticlesTest`, `FloatingTextsTest`,
  `DamageFlashTest`, `HpBarTrailTest`, `VignetteTest`, `AlertBounceTest`,
  `MatchEffectsTest`).
- SpotBugs 0 bugs.

### Recorrido vivo de efectos (`demo-f4-fase-2/run-fase2.sh`, corrida 2: EXIT 0, FAIL 0)

Escenario online (la sala spawnea guardias y el daño de rivales es real):
Bot A = `BotAggro` (persigue a Ana por BFS y le dispara hasta ~15 % de vida y
**se detiene** para sostener la viñeta), Bot B = `BotDod` (juega Extracción),
Ana = cliente gráfico en Xvfb (Tirador, id 3, en su spawn 28.5/9.5). Sala
**SSFX**, 3 jugadores.

- **Check 2 (aggro real):** 10 disparos de A a Ana y **16 eventos
  `HERO_DAMAGED hero=3`** (daño del servidor sobre Ana).
- **Check 3 (viñeta A11 — check duro):** máx **32016 px** GUARD en el borde
  (`burst-39.png`) ≥ umbral 500. **Verificado visualmente**: marco rojizo en
  los cuatro bordes (captura recortada).
- **Check 4 (números A8):** banda sobre el nombre pasó de 94 (base, solo la
  etiqueta «Ana» WHITE) a **145 px** (`burst-06.png`), **+51**. Verificado
  visualmente: glifos blancos adicionales sobre la etiqueta (los «-N» que
  suben).
- **Check 5 (destello S1):** caja del sprite 0 (base) → **374 px**
  (`burst-02.png`), +374 (mezcla destello + chispas GLOW).
- **Check 6 (trail S6):** **1112 px** GUARD a la derecha de la barra de vida
  (`burst-32.png`) mientras la copia roja iba retrasada. Verificado
  visualmente: barra roja casi ancha (trail ~0.87) sobre HP real ~0.11.
- **Check 7:** Ana sobrevivió toda la corrida (el aggro se detuvo en ~15 %).

**Bugs del runbook cazados y corregidos en la fase** (la corrida 1 falló):
- El Check 2 contaba `HERO_DAMAGED` **en el primer disparo**, antes del
  primer impacto (~1 s después) → daba 0 aunque el daño ocurriera durante la
  ráfaga. Ahora se evalúa al final (marcas acumuladas).
- La banda de números estaba **demasiado arriba** (sobresalía del nombre pero
  ahí los números ya habían decaído a alfa < 0.2). Se ensanchó a todo el
  recorrido del «-N» (y∈[sy-56, sy-12]); la etiqueta «Ana» (WHITE) y el
  nombre del HUD (cian) se excluyen por el filtro neutral (spread) y por la
  comparación contra la captura base.

### Regresión DoD de F3 (`demo-f3-dod` sobre los jars de la fase): FAIL=0

Sala DLAX, 3 jugadores, guards=2; 40 recogidas / 20 depósitos; 10 bonus de 44
bloques; 26 `GUARD_ALERTED` / 14 `GUARD_LOST_TARGET` / 94 `HERO_DAMAGED`;
ganador=1 con título GLOW 91 px (OCR «iGANO A!»), stats WHITE 390 px, OCR
«revancha»; check 7a GUARD 360 px; 7b AVISO de bonus por diseño (niebla).
Confirma que los efectos no rompieron la partida completa.

### UML

`docs/uml/02-clases-dominio-f0.mmd` += las 8 clases de efectos (estereotipo
`<<PURA>>` para las 7 clases puras, fachada `MatchEffects` con composición y
relaciones `GameView/OnlineView --> MatchEffects`), re-exportado a SVG+PNG
con mmdc 12.2.0 (config `maxTextSize=1000000`, `--size 2800`).

## Veredicto

**Fase 2 cerrada.** Caja de jugos completa (S1, S2, S3, S6, S7-borde, A8,
A11, S9) como display puro testeable y cableado en los dos modos; verificación
viva con pixel scan de los efectos cazables (viñeta dura + números, destello y
trail mejor esfuerzo, todos confirmados visualmente); regresión DoD FAIL=0;
UML coherente.

## SIN VERIFICAR

- **Latido de vida crítica (audio)**: en Xvfb no hay sink; la lógica está
  cubierta por tests y la escucha real la hace el equipo humano.
- **Efectos de daño en modo solo**: no hay fuente de daño en solo (corrección
  1-2 de arriba); se verifican en online.
- **S7 dramático completo** (bigFont 2.6× + tic-tac de la cuenta final):
  requiere la cuenta final (RF-22), fuera del alcance de esta fase; la lógica
  de pulso está en `Vignette.pulseAlpha` (testeada) y el borde reutiliza
  `drawCountdownBorder`.
- **Sacudida (S2) y partículas de disparo (S3)**: transitorias / sub-píxel;
  la lógica está cubierta por `ScreenShakeTest`/`ParticlesTest` y los
  ganchos están cableados (código).
- **Dibujo de trampas en modo solo** (gap 5 de arriba): anotado para F5.
- Heredados de fases anteriores: LAN real entre dos laptops, fantasmas
  Tailscale, cobertura JaCoCo del cliente (~33 %), audibilidad real (sink
  virtual PipeWire), loops ambiente en vivo, visuales de guardias/bonus bajo
  niebla, signos «!»/«?» en vivo (más allá del rebote), banner súbita en vivo,
  reset en revancha jugada, «guardia pierde al camuflado» en vivo, transitivas
  osv-scanner.

## Pendientes

- Fases 3-5 de F4 según `docs/PROMPT-F4.md` (M1-M9 mecánicas extra con el
  bump de protocolo V6 en fase 5, modo Supervivencia RF-23, arte final del
  equipo humano).