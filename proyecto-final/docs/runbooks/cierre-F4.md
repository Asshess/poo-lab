# Informe de cierre — F4: Juice, audio, UX y mecánicas M1-M9

Fecha: 29/12/2026. Rama `feat/F3-reglas-completas` (base: cierre de F3).
Alcance: `docs/PROMPT-F4.md` (fases 0-10). DoD final de la fase (plan `03`
línea 138): *«grabar el video de 2 minutos y que se vea como un juego»*.

**Estado: F4 cerrada y verificada en vivo** (auditoría EXIT 0, 794 tests,
recorridos vivos por fase, regresión DoD FAIL 0 en cada fase y video del
DoD). El objetivo permanente del usuario («todo completo salvo el arte del
equipo humano») queda **a un paso**: falta el arte final (equipo humano),
la compuerta arcade del playtest A/B (decisión del equipo) y F5 (endurecer
y entregar: merge a `main`, tag, README/CREDITS — decisión del usuario).

Decisiones de alcance cerradas con el usuario el 27/12 (no re-litigar):
M1-M9 **todas, sin recortes**, tras el sistema `Features`/`MatchRules` con
`Features.NONE` = comportamiento exacto del PDF; arte = placeholders;
audio 100 % síntesis procedural; Supervivencia (RF-23) diferida y reevaluada
al cierre (ver §4).

---

## 1. Qué quedó funcionando y cómo se verificó (cifras reales)

### 1.1 Build, tests y auditoría estática (`scripts/auditar.sh`, EXIT 0)

- `mvn -q verify` → **EXIT 0**, **794 tests, 0 fallos, 0 errores**:
  - **core: 404** (dominio puro + protocolo, sin libGDX).
  - **server: 74** (salas, game loop, snapshots, integración con sockets).
  - **client: 316** (red/predicción/HUD/audio/display puro, testeable).
  - F3 cerró en 494: **F4 añadió 300 tests**.
- **SpotBugs 4.10.5: 0 bugs** (los 9 hallazgos de la fase 4 se corrigieron
  o justificaron en `spotbugs-exclude.xml`).
- **gitleaks 8.30.1: 171 commits, ~30,8 MB de histórico, 0 fugas** (la
  clave del VPS solo vive en el servicio systemd; `client.properties`,
  `audio.properties` y `profile.json` en `.gitignore`).
- **osv-scanner 2.8.1: 0 vulnerabilidades** en dependencias directas. F4 no
  añadió dependencias; las transitivas se auditaron a mano en `cierre-F2.md`.
- **zizmor v1.33.1: sin hallazgos.**
- **Greps de prohibidos conformes:** `Math.random`/`ObjectOutputStream` solo
  en Javadoc; `System.out` solo en `dev/SfxGenerator`; sin `synchronized`
  dentro de `Room`; los dos candidatos de iteración de `HashMap`/`HashSet`
  revisados a mano son seguros (`World.activeBonuses` es `LinkedHashMap`;
  `RoomManager.newCode` solo hace `contains()` sobre el `ConcurrentHashMap`).

### 1.2 Cobertura JaCoCo (medida, por módulo)

| Módulo | F3 | F4 | Nota |
|---|---|---|---|
| `core` | 93,6 % | **94,2 %** (18540/19681) | todo lo nuevo de F4 es testeable |
| `server` | 87,0 % | **86,1 %** (4748/5514) | |
| `client` | 33,1 % | **37,2 %** (9999/26880) | subió: F4 añadió lógica pura testeable (ajustes, LAN, mezcla de audio, efectos display, `SfxMap`, `NoiseWaves`); el render libGDX sigue cubierto con recorrido vivo |

### 1.3 Qué se construyó (por fase)

| Fase | Qué | Commit |
|---|---|---|
| 0 | Línea base + runbook DoD de F3 recalibrado | `384a741` |
| 1 | **Audio completo** (doc 06): 27 SFX + 3 pistas sintetizados (`SfxSynth`/`WavWriter`), `AudioMixer` (volumen por canal + mute, persiste en `audio.properties`), `SfxMap` puro (evento → cue, espejo red/solo), `GameAudio` único pegamento libGDX | `ee58585` |
| 2 | **Caja de jugos** (doc 07): 7 clases puras display + fachada `MatchEffects` (S1-S9, A8, A11: destello, sacudida, partículas, números flotantes, copia roja de vida, viñeta, rebote del signo), semillas inyectadas `long` + splitmix64 | `bdb07e4` |
| 3 | **Niebla con luces** (A1, reescrita `FogOfWar`), **minimapa** (A2) y **flecha de zona** (A3, `EdgeArrow` genérica) | `92bf7a7` |
| 4 | **UX**: menú de ajustes (`SettingsForm`/`SettingsView`, tecla S, modales online), **descubrimiento UDP LAN** (5556; `ServerOffer`/`LanDiscovery`/`LanResponder`, el rescriptor va en el anfitrión), **cierre de sala inactiva 10 min** (`Room.runOnce`) | `ed4baf4` |
| 5a | **Strategy de balance** (doc 16 §M3): `Features` (9 interruptores), `Mutator` (6 enum), `MatchRules` (valores finales inyectados), `MatchOptions` | `8193ac7` |
| 5b | **Contrato V6**: `SET_MATCH_OPTIONS` (ordinal 24), `devMode` (15.º componente de `ServerConfig`, bandera `--dev`), stats S10 (`PlayerResult` 3→6), `GameEventMsg` 7→12, `EventKind` 20→**28**, panel dev (tecla P) | `c1a3759` |
| 6 | **M1 ruido** (BFS por celdas transitables, 5 fuentes, cooldown 3 s) + **M2 sobrecarga** (aviso 55 s, ráfaga 60 s, tope 4, cristales de ráfaga no cuentan para el tope) | `21d23af` |
| 7 | **M4 líder marcado** (total ≥ 6, empates dejan firme al vigente) + **M5 cristal mayor** (`kind` 1/3, `weightUnits`, vale y pesa 3) + bump **V7** | `b5101a2` |
| 8 | **M8 premios/rango** (contadores en `Hero`, `AwardsComputer` puro con desempates deterministas, 6 títulos, un título por jugador, `ProfileStore` local + rangos) + **M9 esquiva** (dash en `Hero`, distancia exacta, sin invulnerabilidad, tecla Shift) + bump **V8** (`DashIntent` ordinal 25) | `7ae6a8c` |
| 9 | **M6 barriles explosivos** (`ExplosiveBarrel` Tile código 4, 30 de daño radio 1,5 que incluye al rompedor, cadena con 0,2 s, ruido radio 10; generador 2-4 barriles par-o-nada) + **M7 variedad de guardias** (`Sabueso` subclase de `Guard` con hooks — no ve, detecta por brillo/ruido ×1,5; `Camera` no-es-Guard con cono rotatorio que alerta a los 2 guardias más cercanos) + bump **V9** | `02ff056` |
| 10 | UML v17 (checklist `16` §9 completo), auditoría, video del DoD, este cierre | (este commit) |

**Protocolo:** `VERSION` 5→**9** (cuatro bumps en F4: V6 contrato de
mecánicas, V7 cristal mayor, V8 dash, V9 barriles/cámaras — uno por fase,
nunca intermedio). `MessageType` 24→**26**, `EventKind` 20→**28**,
`ErrorCode` **10**. Cada mensaje nuevo con su test de ida y vuelta; framing
`[int longitud][byte tipo][payload]`, máx. 64 KB, `ObjectOutputStream`
prohibido.

**Regla de oro cumplida en todo F4:** con `Features.NONE` y mutador Ninguno
el juego es **idéntico al PDF** (prueba automática por mecánica: cada clase
de tests tiene su caso «flag apagado»). Los flags de prioridad 6-9
(`bigCrystal`, `barrels`, `guardVariety`, `dash`) quedan **apagados en
`Features.DEFAULT`** hasta el playtest A/B del equipo humano (§3.2).

### 1.4 UML coherente (v17)

`docs/uml/` con 14 diagramas, todos exportados SVG+PNG (mmdc 12.2.0).
`02-clases-dominio-f0` → **v17** con toda la API pública de F4: caja de
jugos, niebla con luces, `Minimap`/`EdgeArrow`, ajustes, LAN UDP, Strategy
de balance (`Features`/`Mutator`/`MatchRules`/`MatchOptions`), M1-M9
(`ExplosiveBarrel`, `Sabueso`, `Camera`, hooks de `Guard`, contadores M8,
dash), audio (`AudioMixer`, `SfxMap`), efectos (`NoiseWaves`) y los 8
eventos nuevos. `13-clases-red-protocolo` → **v16** (`VERSION = 9`,
`SnapshotCamera`, `SnapshotGuard.kind`, grid código 4). `09-estados-guardia`
→ v2 con la nota del sabueso/cámara. `docs/uml/README.md` actualizado.

### 1.5 Verificación en vivo (recorridos reales, no solo build verde)

Runbooks commitados en `docs/runbooks/` (cada fase con su checkpoint):
`demo-f4-fase-2` … `demo-f4-fase-9`, más la regresión **`demo-f3-dod`**
(FAIL 0 en cada fase sobre los jars de la fase).

- **Fase 2** (puerto 5559): efectos de daño/curación verificados por píxeles
  en cliente online real (solo-no tiene guardias → no hay daño).
- **Fase 3** (solo): niebla con luces (ratio de rejilla > 3), minimapa y
  flecha de zona por píxeles.
- **Fase 6** (puerto 5561): sala GNRQ — 437 `NOISE_EMITTED`, 1 aviso y
  1 sobrecarga en ~115 s.
- **Fase 7** (puerto 5562): sala CZCU — 1 `LEADER_MARKED`, 1 cristal mayor
  kind=3 en snapshot, 1 sobrecarga (91 s), ganador=1.
- **Fase 8** (puerto 5563): sala JXLV — 57 `DASH_USED`, premios difundidos
  **antes** del `MatchEnd` (línea 670 < 671).
- **Fase 9** (puerto 5564): dos runbooks. `run-fase9.sh` (solo bots, sala
  GSTP): cámaras en snapshot, cono girando (ang0 60→3040), 2
  `BARREL_EXPLODED`, sabueso hp=40 a t=185. `run-graphical.sh` (cliente
  libGDX real en Xvfb, sala HSTS): **1856 px de barril en pantalla real**,
  cliente 200 s sin excepciones.
- **Regresión DoD por fase**: 48 recogidas / 15 depósitos / 26 eventos en
  la corrida de F9 (sala XZMG), guardias y bonus **vistos** por píxeles,
  título OCR «iGANO A!», `MatchEnd` con ganador.
- **Video del DoD** (`demo-f4-video`, puerto 5565, servidor `--dev`):
  guion grabado con `ffmpeg -f x11grab` sobre Xvfb :95 — menú principal →
  ajustes → conexión LAN → lobby con el mutador **FRENESI** → partida con 3
  jugadores (bots que ejercitan bigCrystal/dash/barriles/guardias-variedad
  vía `SetMatchOptions`) → detonación de barril → pantalla de fin con
  premios y rango. Verificado con `ffprobe` (duración 100-140 s, h264,
  1024×520), brillo medio de fotogramas y checks de píxeles/OCR sobre las
  capturas de fidelidad (menú WHITE, ajustes GLOW, lobby CRYSTAL con
  mutador, barril BARREL, fin GLOW + stats WHITE + Rango BONUS_BOOSTER).
  Resultado: **PASS** (cifras de la corrida final en
  `checkpoint-F4-fase-9.md` y el log del runbook; el video queda en
  `docs/runbooks/demo-f4-video/video-f4.mp4`).

---

## 2. Bugs encontrados y corregidos (con su prueba)

**De producción** (cada uno con test que lo reproduce en rojo primero):

1. **`HpBarTrail.update` perdía el tiempo sobrante de la espera** (fase 2):
   el sobrante ahora cae al descenso (test rojo → corrección).
2. **`Vignette.alphaAt` no aplastaba HP negativo** (fase 2): clamp con
   `Math.min`.
3. **Mapas de test no rectangulares + spawns `a/b/c` ausentes** (fase 6): el
   héroe moría durante los ticks y `respawn` petaba con NPE; corregido en
   los tests y en el orquestador.
4. **Off-by-one por acumulación binaria de `1/30`** (fase 6): los umbrales
   de tiempo comparaban con margen de un peldaño.
5. **`fillDeadEnds` muraba barriles en silencio** (fase 9): el relleno de
   callejones contaba los barriles «piso» y un barril en callejón sin
   salida se convertía en muro perdiendo conversión (ABIERTO semilla 14:
   1 barril de 4; LABERINTO semilla 109 también). El test del generador a
   300 semillas lo cazó; el relleno ahora salta las celdas `B`. Rojo
   demostrado revirtiendo el fix.

**De runbook/sonda** (calibración; el app estaba bien): el check de daño
contaba `HERO_DAMAGED` antes del primer impacto (fase 2); bandas de
escaneo fuera de imagen y tolerancias que casaban con bordes atenuados por
la niebla (fases 2-3); `-Dbot.big` a secas parsea `false` (fase 7, hace
falta `=true`); carrera con el primer latido y `exit` disparando `END` en
awk (fase 9); checks de píxeles corridos sobre fotogramas h264 comprimidos
en vez de las capturas PNG (este cierre: la compresión degrada la fuente
bitmap). Lista completa en los checkpoints de cada fase.

---

## 3. Qué debe hacer el usuario (comandos exactos)

1. **Playtest A/B de balance** (doc `16` §3, 30 min, 3 integrantes): decide
   si `bigCrystal`, `barrels`, `guardVariety` y `dash` se encienden en
   `Features.DEFAULT` (hoy apagados = PDF exacto) y ajusta números de
   `GameConfig` sólo en estas sesiones.
2. **Arte final** (equipo humano): sustituir los placeholders siguiendo
   `06` §7 (un atlas por categoría, `AssetCatalog`, sin tocar la lógica).
   Los colores placeholder están documentados en `docs/decisiones.md`.
3. **Prueba LAN real entre dos laptops** (SIN VERIFICAR desde F2/F4): un
   equipo sirve (`--lan` o Alojar partida), el otro se conecta por
   IP/hotspot o por BUSCAR LAN (descubrimiento UDP 5556). Ojo con el
   aislamiento de clientes del WiFi del salón (`13` §4.5).
4. **Revisar y fusionar la rama** (decisión del usuario, no hecha por la
   IA): `git log main..feat/F3-reglas-completas --oneline` y luego merge o
   PR; después tag `proyecto-final/v1.0` (F5).
5. **VPS antes de cualquier prueba remota**: `sudo systemctl restart
   crystalheist` y `bash scripts/run-vpscheck.sh`.

---

## 4. Decisiones pendientes (preguntas concretas con recomendación)

1. **RF-23 Supervivencia** — diferida por decisión del usuario el 27/12 y
   reevaluada en este cierre. Estado: `GameMode.SUPERVIVENCIA` existe pero
   no es jugable. **Recomendación: dejarla diferida** (el trigger de `03`
   pide «rol B con capacidad» y «un Extracción pulido vale más»; F4 ya
   entregó las 9 mecánicas). Decisión final del usuario.
2. **Compuerta arcade** (`16` §3): ¿qué flags quedan ON por defecto tras el
   playtest? Es decisión del equipo humano con los datos del playtest (§3.1).
3. **Ambigüedad 1 del enunciado** (robo en la bóveda, `01` §3): sigue
   pendiente la confirmación de la profesora; la implementación actual está
   documentada en `decisiones.md`.

---

## 5. Lo que quedó SIN VERIFICAR (dicho explícitamente)

- **LAN real entre dos laptops** (prueba del usuario, §3.3).
- **Sabueso pintado violeta en pantalla real** (el humo gráfico de fase 9 no
  lo vio: patrulló lejos del spawn; el `kind` viaja en snapshot validado por
  codec y la lógica está en `SabuesoTest`/`WorldGuardVarietyTest`).
- **Cono de la cámara en pantalla** (translúcido y giratorio, difícil de
  discriminar por píxeles; rotación y alerta verificadas por `ang0` entre
  latidos y por test).
- **Cadena entre barriles vecinos en vivo** (`WorldBarrelTest` la cubre
  determinísticamente).
- **Visuales bajo niebla**: guardias/bonus fuera del radio de luz, signos
  «!»/«?», banner de sobrecarga, olas de ruido, marca «Marcado», cristal
  mayor recogido/depositado, polvo y SFX del dash, columna «Título»/«Rango»
  de la pantalla de fin (los datos viajan verificados por eventos/snapshot;
  el render se cubre con los recorridos vivos parciales).
- **Audibilidad real** (no hay sink en Xvfb; los SFX se verificaron por
  catálogo y tests) y loops ambiente.
- **Cobertura client 37,2 %**: medida y real; el render libGDX no es
  testeable unitariamente y se cubre con recorrido vivo.
- **osv-scanner transitivas**: el enriquecedor no resuelve los `SNAPSHOT`
  del reactor; auditadas a mano en `cierre-F2.md` (F4 no añadió deps).
- **Fantasmas Tailscale** en el VPS (limitación conocida del tunnel).
- **`--dev` panel y mutador jugados por un humano** (el video los ejercita
  por bot; la interacción real es del playtest).

---

## 6. Regla de recorte aplicada (`03` §8)

Nunca se recortó: las 9 mecánicas M1-M9 completas, audio, caja de jugos,
niebla con luces, minimapa, ajustes, descubrimiento LAN, cierre de sala
inactiva, premios y rango, ni el video del DoD. **Diferido con anotación**
(no recortado en silencio): Supervivencia (RF-23, §4.1 — decisión del
usuario reevaluada en este cierre). **Movido al equipo humano**: arte final,
playtest A/B de balance, LAN real y merge/tag (F5).