# Checkpoint F3 — Fase 8: UML, auditoría y DoD de F3

Fecha: 27/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 7 (`ec046e2`).

## Alcance (PROMPT-F3 fase 8)

Tres entregables: **UML coherente con el código** (un diagrama que no
coincide cuenta como bug), **auditoría exhaustiva** (skill
`auditoria-exhaustiva`, `scripts/auditar.sh`) y el **DoD de F3 en vivo**
(plan `03` línea 120, «el más importante»): *«una partida completa de
Extracción con 3 jugadores, guardias, bonus y pantalla de ganador. Si esto
está, el proyecto ya aprueba»*. Más el informe único `cierre-F3.md`.

## UML (commit `4e721f3`): 25 archivos, +1910/−66

**14 diagramas en `docs/uml/`**, todos exportados a SVG+PNG con mmdc 12.2.0
(viewBox válido, sin errores de parseo):

- **Nuevos (6):** `09-estados-guardia` (State: Patrol→Chase→Search, con
  tiempos de `GameConfig`), `12-estados-heroe` (spawn/invulnerable/muerto/
  respawn/camuflaje), `10-secuencia-partida` (hello→lobby→match→end),
  `11-secuencia-salas` (QuickPlay/CreateRoom/JoinRoom/Rematch),
  `14-secuencia-disparar` (intención→validación→daño→evento→snapshot),
  `13-clases-red-protocolo` (MessageType/codec/framing).
- **Actualizados:** `02-clases-dominio-f0` → **v9** (constantes F3 de
  `GameConfig`, API real de `Character`/`Hero`/`World`, jerarquía `Bonus`
  con 4 subclases + `BonusFactory`, `Guard` con su State, `PathFinder`,
  `VisionSensor`, `PatrolRoute`, `GuardSpawner`, `EnergyCore`,
  `ExtractionVictory`, `Crystal`/`Inventory`/`Trap`, `RoomManager`
  multi-sala, `NetSession` con 7 estados, `RoomMenuForm`/`RoomMenuView`/
  `FogOfWar`/`HeroEffects`, `SnapshotBuffer$InterpolatedGuard`);
  `03-estados-partida` → v2 (muerte súbita + revancha); `README.md`
  (tabla de diagramas + aviso de exportación).

**Hallazgo de herramienta (documentado en `docs/uml/README.md`):** Mermaid
v12 tiene un `maxTextSize` global de 50 000 caracteres; `02` (69,5 KB)
exportaba un SVG vacío con «Maximum text size in diagram exceeded». Solución:
`mmdc -c /tmp/opencode/mmdc-big-config.json` (`maxTextSize: 1000000`) y
`--size 2800` para el PNG. Sintaxis corregida sobre la marcha: `;` en
mensajes de secuencia se parsea como separador de sentencia (usar comas);
`note for X` exige texto entre comillas dobles; un `+` a mitad de mensaje de
secuencia rompe el parseo.

## Auditoría (`scripts/auditar.sh`, EXIT=0)

Herramientas al día al 27/12/2026 (verificadas, nada que instalar):
gitleaks 8.30.1, osv-scanner 2.8.1, SpotBugs 4.10.5, zizmor v1.33.1.

- **`mvn -q verify` → EXIT 0; 494 tests, 0 fallos, 0 errores, 0 skipped:**
  core **279**, server **60**, client **155** (F2 cerró en 312: +182 en F3).
- **SpotBugs 4.10.5: 0 bugs** (vía `mvn verify`; exclusiones justificadas en
  `spotbugs-exclude.xml`).
- **JaCoCo (medido, por módulo):**

  | Módulo | F2 | F3 | Nota |
  |---|---|---|---|
  | `core` | 91,8 % | **93,6 %** (14734/15749) | |
  | `server` | 82,9 % | **87,0 %** (4256/4892) | |
  | `client` | 39,4 % | **33,1 %** (4673/14118) | Bajó: lo nuevo de F3 en client es render libGDX, no testeable unitariamente; se cubre con recorrido vivo en Xvfb (runbooks de fases 2-7 y DoD) |

- **gitleaks 8.30.1:** 158 commits, 14,04 MB de histórico, **0 fugas**.
- **osv-scanner 2.8.1:** **0 vulnerabilidades** en dependencias directas
  (`--no-resolve`; F3 no añadió dependencias; las transitivas se auditaron a
  mano en `cierre-F2.md` §1.1).
- **zizmor v1.33.1:** sin hallazgos.
- **Greps de prohibidos (`auditar.sh`):** `Math.random`/`ObjectOutputStream`
  solo en Javadoc; `System.out` solo en `dev/SfxGenerator`; sin
  `synchronized` dentro de `Room`; sin iteración de `HashMap`/`HashSet` sobre
  estado de juego. Los 2 candidatos que salieron se revisaron a mano y son
  seguros: `World.java:896` itera `activeBonuses` (`LinkedHashMap`, orden de
  recogida, determinista y documentado) y `RoomManager.java:421` usa
  `rooms.keySet()` solo para `contains` (no para orden).

## DoD en vivo — runbook `demo-f3-dod` (corrida 3, FAIL=0)

Escenario: **una sala, 3 jugadores** (bots A y B por `QuickPlay` + Ana,
cliente gráfico en Xvfb :95, puerto 5558). Los bots juegan de verdad (BFS a
cristales, depósito, disparo a guardias); `BotDod.java` (copia de
`BotFase7` + registro de **todos** los `GameEventMsg` como `EV <KIND>`) da la
evidencia servidor-lado. Log completo: `~/.local/share/crystalheist/f3-dod/run.log`.

| Check | Resultado |
|---|---|
| 0 — servidor arranca | OK (puerto 5558, máx. 4 salas) |
| 1a — QuickPlay agrupa | OK: sala **MGFC**, ids A=1 B=2 |
| 1b — partida con 3 jugadores | OK (log del servidor: «partida empezó con 3 jugadores») |
| 2 — guardias en el mundo | OK: `guards=2` en el latido HB (inicial 2, escala +1/90 s hasta 4) |
| 3 — ciclo de cristales | OK: **46** `CRYSTAL_PICKED`, **19** depósitos de bot, **34** eventos `CRYSTAL_DEPOSITED` (RF-11/13) |
| 4 — bonus | OK: **4** `BONUS_SPAWNED` (drop 25 % de bloques rotos, RF-18), 0 recogidos (los bots no los persiguen) |
| 4b — IA de guardias viva | OK: **56** `GUARD_ALERTED`, **38** `GUARD_LOST_TARGET`, **112** `HERO_DAMAGED` (patrulla→perseguición→búsqueda en vivo) |
| 5a/5b/5c — MatchEnd | OK: 3 ids [1 2 3], **ganador=2 (bot B)**, «partida terminó» en el log |
| 6a — título del ganador | OK: **89 px** GLOW en la franja del título (umbral calibrado >60; OCR «iGANO B!») |
| 6b — OCR del título | OK: lee «iGANO B!» |
| 6c — tabla de stats | OK: **392 px** WHITE |
| 6d — OCR «revancha» | OK: «R/ENTER/SPACE: revancha ESC: salir de la sala», 454 px GLOW |
| 7a/7b — visuales (mejor esfuerzo) | AVISO por diseño: 0 px GUARD/BONUS_* en 13 capturas — la niebla solo deja ver ~6 casillas alrededor de Ana y guardias/bonus no entraron a su campo. Evidencia sólida: checks 2, 4 y 4b + tests de dominio |

La partida duró ~2,5 min (el ganador depositó 10 → `ExtractionVictory`).
**Reproducibilidad:** 3 corridas con semillas distintas y ganadores
distintos (corrida 1: bot A; corrida 3: bot B); la corrida 2 también pasó
(EXIT=0, su log se perdió al limpiarse `/tmp` — artefactos verificados:
GLOW 91 px, WHITE 404 px).

## Bugs encontrados y correcciones (todos de runbook/sonda; 0 en producción)

1. **Umbral del check 6a sin calibrar** (corrida 1, EXIT=1): el título
   «¡GANÓ A!» (8 chars) mide 91 px GLOW y el umbral pedía >100. Calibrado
   contra la captura real (>60, con el dato medido en comentario): el resto
   de la imagen no aporta GLOW a la franja (545 px totales = 91 título +
   454 revancha).
2. **Falso positivo BONUS_CAMOUFLAGE en el escaneo visual** (corrida 1):
   `#9fb8cc` (gris azulado) casa a tol 30 con los neutros de la niebla —
   443 px en un bbox de 364×357 px, con píxeles reales como `#b2bcc4`
   (borde de niebla/antialiasing), no un sprite. **Excluido del escaneo**
   con comentario; los 3 colores vivos (verde/amarillo/rosa) no colisionan
   (0 px de falsos positivos en 13 capturas).
3. **Mensaje del check 7b** (corrida 1): imprimía `$BEST_BONUS` dos veces en
   lugar de `$BEST_COLOR`. Corregido.

Ningún cambio en `core`/`server`/`client`: la auditoría y el DoD no
encontraron bugs de producción.

## SIN VERIFICAR

- **Visuales de guardias/bonus en la pantalla de Ana** (7a/7b): la niebla
  impide verlos a distancia; cubiertos por eventos del servidor (checks 2,
  4, 4b) y tests de dominio. Los signos «!»/«?» existen en código (fase 6)
  pero no se cazaron en vivo.
- Heredados de checkpoints anteriores: banner de súbita en vivo, reset de
  banners/cooldown en revancha jugada, «guardia pierde al camuflado» en vivo,
  LAN real entre dos laptops (prueba del usuario), cobertura client 33,1 %
  (medida; el render no es testeable unitariamente).

## Pendientes

- **F4** (`docs/PROMPT-F4.md`, por escribir): audio completo, efectos
  (juice tier S/A de `07`), UX (ajustes de volumen, pausa, descubrimiento
  UDP LAN de `13` §4.4), cierre de sala inactiva 10 min (diferido de fase 7,
  anotado en `decisiones.md`), mecánicas M1-M9 de `16` tras compuerta
  arcade. Arte final, balance y playtest: equipo humano.
- **Merge a `main` y tag: decisión del usuario** (no hechos).
