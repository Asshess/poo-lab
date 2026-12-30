# Checkpoint F4 — Fase 1: Audio completo

Fecha: 28/12/2026. Rama `feat/F3-reglas-completas` (decisión de fase 0:
seguir en esta rama; un push por fase). Fuente de verdad:
`docs/PROMPT-F4.md` §6 y doc `06-assets-y-audio.md` §6.2/§6.3.
Base: fase 0 (`384a741`).

## Qué es esta fase

El audio placeholder de F1–F3 (4 SFX reutilizados con el chime de
habilidad para cristales/bonus/cuenta) se sustituye por el catálogo
completo del doc `06`: 27 SFX + 3 pistas de música, 100 % síntesis
procedural (decisión de alcance (e) del 27/12 en `decisiones.md`), con
mezcla persistible, ducking de la cuenta final y ambientes por proximidad.

## Qué se construyó

### Síntesis (clases puras, deterministas, testeables)

- **`SfxSynth`** (ampliado): +23 SFX del catálogo F4 — interfaz
  (`ui_hover`, `ui_click`, `ready`, `count_tick`, `match_start`,
  `victory`, `defeat`), héroes (`death`, `respawn`, `shield_on`,
  `pierce_shot`), sabotaje (`trap_place`, `trap_explode`), cristales
  (`crystal_spawn`, `crystal_pickup`, `crystal_drop`, `deposit`), bonus
  (`bonus`), guardias (`guard_alert`, `guard_lost`) y mapa (`core_hum`,
  `final_alarm`). **Eliminados como código muerto**: `shieldOff` (ningún
  evento lo engancha), `dash` (vuelve en la fase 8 con M9) y `guardHit`
  (lo cubre `HERO_DAMAGED`→`hit`). Los loops (`guard_chase` 1.5 s,
  `core_hum` 3 s) casan en las fronteras (señal 0 o ciclos enteros): el
  corte no suena como clic.
- **`MusicSynth`** (nuevo): 3 pistas — `menuLoop` 12 s (pad de La menor
  + arpegio + bajo), `matchLoop` 8 s (bajo en corcheas + arpegio) y
  `finalLoop` 2 s (pulso 8 Hz sobre 880 Hz + chirp 440→880 con 1320
  ciclos exactos + bombo). Sin costura: envolventes a 0 en las fronteras.
- **`AudioMixer`** (nuevo): master 0.8 / música 0.55 / SFX 0.9 + mute,
  clamp [0,1], volúmenes efectivos; persistencia en **`audio.properties`
  del directorio de trabajo** (convención `client.properties`/
  `LauncherConfig`; el PROMPT decía «config.json» — anotado en
  `decisiones.md`). Archivo ausente, corrupto o con `NaN` → defaults: la
  configuración de audio nunca rompe el arranque.
- **`SfxMap`** (nuevo): evento→cue con pitch y volumen. `eventCue` (red)
  y `domainCue` (dominio) son **espejo uno a uno** (test lo verifica con
  nombre/pitch/volumen). Los 20 `EventKind` tienen cue salvo
  `BONUS_SPAWNED` (silencioso por diseño: lo marca el snapshot). Bonus
  **genéricos** (`bonus`): el evento de red no viaja con el tipo — las 4
  variantes llegan con el bump V6 (fase 5). Pitch de recogida (S8):
  +6 %/cristal con tope 12 (+72 %). `SFX_NAMES` = 27.
- **`GameAudio`** (nuevo, único pegamento libGDX): carga los 27 SFX + 3
  pistas; música excluyente NONE/MENU/MATCH; ducking de la cuenta final
  (partida al 40 % + `final_loop` encima, doc 06 §6.3); ambientes por
  proximidad (`core_hum` <6 casillas del Núcleo, `guard_chase` con
  guardia en CHASE <10 casillas — radio de display del cliente, como
  `FogOfWar`). La posee `MainView` (dura toda la ventana), se pasa a las
  vistas por `setAudio` y **sin dispositivo de audio el juego sigue en
  silencio** (catch + log «audio no disponible»).
- **API de libGDX 1.14.2** (verificada con `javap` sobre el jar):
  `Sound.play/loop` devuelven `long` — no existe `SoundId` (la API de
  F1 usaba `play()` sin retorno). Los loops ambiente gestionan su
  manjador con `stop(long)`.

### Cableado (las tres vistas)

- **`MainView`**: carga la mezcla (`AudioMixer.load`), construye
  `GameAudio` (null si falla), música de menú, hover al mover el cursor
  y click al confirmar; `setAudio` a `GameView`/`OnlineView` antes de
  `create()`; `audio.dispose()` al final de `dispose()`.
- **`GameView`** (solo): eventos del mundo vía `playDomain` (carried
  leído tras el tick), disparo por diferencia de proyectiles, música
  MENU→MATCH + fanfarria en `startMatch`, ambiente por distancia
  héroe↔Núcleo y guardias en CHASE (en solo no hay guardias: loop
  inerte). Fuera los 4 `Sound` sueltos de F1.
- **`OnlineView`** (online): eventos de red vía `playEvent` con el
  carried del snapshot local; música/sting por transición de estado con
  guarda `lastAudioState` (una sola vez por corte: MATCH+fanfarria,
  COUNTDOWN→tic, GAME_OVER→unduck+sin música+VICTORY/DEFEAT según
  `winnerId` vs `localId`, resto→MENU); tic-tac por segundo del banner
  de cuenta final (`lastCountdownSeg`); ducking en `COUNTDOWN_STARTED`/
  `SUDDEN_DEATH` y unduck en `COUNTDOWN_CANCELLED`; lobby con CLICK
  (elegir clase) y READY; ambiente sobre el último snapshot; reset de
  audio en `resetMatch`/`iniciarPartida` (una revancha empieza sin
  ducking ni tic-tac pendiente).

### Assets

- `dev/SfxGenerator` ampliado: genera los 27 SFX + 3 pistas (WAV 16-bit
  mono 44100) en `sfx/` y `music/`. **26 filas nuevas en `CREDITS.md`**
  (formato propio/sintetizado con la receta de cada sonido).
- **`beep.wav` borrado** (recurso muerto del spike F0: nada lo cargaba;
  su fila de `CREDITS.md` también fuera).
- Test de integridad (`SfxMapTest`): todo nombre de cue ∈ `SFX_NAMES` y
  los 30 recursos existen en el classpath — regenerar olvido = test rojo.

## Bugs cazados en la fase

1. **`AudioMixer` aceptaba `NaN`** (test rojo → corrección):
   `Float.parseFloat("NaN")` no lanza `NumberFormatException` y el NaN
   se colaba en los volúmenes efectivos (`NaN × 0.8 = NaN` → libGDX
   recibiría un volumen inservible). Fix: `Float.isNaN` → default, con
   test (`propiedadesVaciasOInvalidasCaeADefaults`).
2. **`AudioMixer.save` duplicaba `file.getParent()`** (SpotBugs
   `NP_NULL_ON_SOME_PATH_FROM_RETURN_VALUE`): variable local.
3. **`GameAudio.mixer()` fuera**: getter muerto (nadie lo llamaba; el
   menú de ajustes de volúmenes no existe en F4 — la mezcla se edita a
   mano en `audio.properties` hasta que haya UI).

## Resultados

### Build y tests (`mvn -q verify`, EXIT 0)

- **521 tests, 0 fallos, 0 errores**: core **279**, server **60**,
  client **182** (+27: `SfxSynthTest` +3, `MusicSynthTest` 6,
  `AudioMixerTest` 10, `SfxMapTest` 8).
- SpotBugs 0 bugs: las 3 inyecciones del motor vivo (`GameAudio` ctor,
  `GameView/OnlineView.setAudio`, `EI_EXPOSE_REP2`) quedan excluidas con
  porqué en `spotbugs-exclude.xml` (mismo patrón que `ClientSocket`,
  `RoomMenuView`, `LaggySocket`: recursos vivos compartidos, no valores);
  el resto se arregló en el código.

### Runbook DoD de F3 (`demo-f3-dod` sobre jars frescos): FAIL=0

Sala JQUJ, 3 jugadores, guards=2; 50 recogidas / 19 depósitos / 34
`CRYSTAL_DEPOSITED`; **10 bonus de 38 bloques rotos** (check 4 OK con
evidencia); 38 `GUARD_ALERTED` / 22 `GUARD_LOST_TARGET` / 132
`HERO_DAMAGED`; MatchEnd winner=2; título GLOW 89 px (OCR «iGANO B!»),
stats WHITE 404 px, OCR «revancha» (GLOW 454 px); **check 7a OK: 256 px
GUARD vistos en pantalla** (partida-4.png); 7b AVISO por diseño (niebla;
evidencia = check 4 + tests). Log:
`~/.local/share/crystalheist/f3-dod/run-f4-fase-1.log`.

### Audio verificado en vivo (doble recorrido)

- **Online (runbook DoD):** los 11 tipos de evento que recibió Ana
  pasaron por `playEvent`→`SfxMap`→`GameAudio.play` sin una sola
  excepción (34 depósitos, 38 alertas, 22 pérdidas, 132 daños, 24
  muertes, 22 respawns, 10 derrames, 50 recogidas, 42 nacimientos, 38
  bloques, 10 bonus-silenciosos). **El ducking corrió en vivo**:
  `COUNTDOWN leader=2` → Ana procesó `COUNTDOWN_STARTED` →
  `setCountdownDucking(true)` (partida al 40 % + `final_loop`) y la
  partida terminó sin SEVERE. Las transiciones de música
  MENU→MATCH→GAME_OVER (+sting VICTORY/DEFEAT) y el tic de COUNTDOWN
  también.
- **Prueba de que el audio inicializó de verdad:** el log de Ana
  (stdout+stderr capturados, `2>&1`) no contiene «audio no disponible»
  ni ningún error en toda la partida. Verificado que esa ausencia es
  evidencia y no un log mudo: `Lwjgl3ApplicationLogger` escribe a
  `System.out` (bytecode del jar 1.14.2), el `logLevel` por defecto (2)
  pasa el gate del `log()` de `MainView`, y el warning de PipeWire en la
  primera línea confirma que la pila de audio se inicializó.
- **Solo (smoke Xvfb, `/tmp/opencode/smoke-f4-fase-1.sh`, evidencia en
  WORK):** menú (música MENU) → ENTER (click) → selección de clase →
  ENTER (MATCH + fanfarria) → movimiento → disparo (`playDomain` +
  shoot por proyectil). Sin errores ni «audio no disponible».

## Veredicto

**Fase 1 cerrada.** Catálogo completo del doc `06` sintetizado, mapeado
y cableado en los dos modos; regresión DoD FAIL=0; audio inicializado y
caminos de evento/ducking/música verificados en vivo. El equipo humano
podrá intercambiar los WAV por un pack CC0 después sin tocar código
(los nombres viven en `SfxMap.SFX_NAMES` + `CREDITS.md`).

## SIN VERIFICAR

- **Audibilidad y calidad del sonido**: este entorno renderiza por
  PipeWire a un sink virtual (nadie oye); la verificación es que la
  cadena corre sin excepciones y las señales son correctas por test
  (duraciones, picos, fronteras, rango 16-bit). La escucha real la hace
  el equipo humano.
- **Loops ambiente en vivo** (`loop()`/`stop(long)`): Ana fue espectadora
  (nunca a <6 casillas del Núcleo) y los guardias persiguen a los bots
  (no a Ana). La API está verificada con `javap` sobre libGDX 1.14.2 y
  la lógica es trivia; la prueba de oído queda para el humano.
- **Las 4 variantes de SFX por tipo de bonus**: el evento de red aún no
  viaja con el tipo (llega con el bump V6, fase 5).
- Heredados de fases anteriores: LAN real entre dos laptops (prueba del
  usuario), fantasmas Tailscale, cobertura JaCoCo del cliente (33,1 % en
  la auditoría de F3 fase 8; los tests nuevos la suben pero no se
  re-midió), visuales bajo niebla, signos «!»/«?», banner súbita, reset
  en revancha jugada, transitivas osv-scanner.

## Pendientes

- Fase 2 (efectos Tier S: screen shake, hit flash, partículas) según
  `docs/PROMPT-F4.md` §7.