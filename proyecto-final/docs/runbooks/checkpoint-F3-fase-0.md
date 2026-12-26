# Checkpoint F3 — Fase 0: Preflight y línea base

Fecha: 26/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad: `docs/PROMPT-F3.md`.

## Entorno y línea base (medido)

- **Rama:** `feat/F3-reglas-completas` creada desde `feat/F2-red-cliente-servidor`
  en `b3916ee`. El PROMPT-F3 pedía `df47031`; la diferencia (`14a5141` CI,
  `460993d` PROMPT-F3, `b3916ee` re-chequeo VPS) es **solo docs** (`git diff
  df47031..HEAD -- '*.java' '*.xml'` vacío). Desviación inocente anotada.
- **Build:** `mvn -q verify` → **EXIT 0**, **312 tests** (core 157 / server 35 /
  client 120), 0 fallos. El `WARNING: mapa de respaldo` de la salida es del
  `EmbeddedServerTest` (semilla que cae al respaldo a propósito; ruta cubierta).
- **Toolchain:** Java 21.0.13.1 (temurin), Maven 3.9.16, Xvfb no corre (los
  runbooks lo levantan bajo demanda), `gitleaks`/`osv-scanner` en `~/tools/bin`,
  zizmor vía `uvx`.

## `GameConfig` contrastado con `01` §4

**Ya está** (no se toca en F3, decisión 7 del PROMPT): `MATCH_SECONDS=480`,
`FINAL_COUNTDOWN_SECONDS=10`, `CRYSTALS_TO_WIN=10`, `WEIGHT_COEFFICIENT=0.15`,
`GLOW_BASE=1.5`, `GLOW_PER_CRYSTAL=0.35`, `DETECT_BASE=4.0`,
`DETECT_PER_CRYSTAL=0.5`, `CRYSTAL_SPAWN_SECONDS=6`, `MAX_LOOSE_CRYSTALS=8`,
`RESPAWN_SECONDS=5`, `SPAWN_INVULNERABLE_SECONDS=2`, `BONUS_DROP_CHANCE=0.25`,
fórmulas `effectiveSpeed`/`glowRadius`/`detectRadius`, parámetros de mapa
(R3/R4/R6/R8).

**Falta (se añade en su fase, valores de `01` §4.5 / ambigüedades / `05`):**
guardias (inicio 2, máx 4, +1 cada 90 s; velocidades 2.5/4.0/3.0; cono 90° y
5 casillas; daño contacto 20; cooldown de golpe 1 s; invulnerabilidad del
héroe tras daño de guardia 0.5 s; HP guardia 80; reaparición de guardia 8 s),
trampa (35 de daño, radio 1,5 casillas), robo en la bóveda (1 cristal/2 s),
muerte súbita (30 s), propulsor (coeficiente 0.075 + 25 % de velocidad, 6 s),
camuflaje (5 s, brillo y detección a 0), poción (+30 HP), supercargador
(interpretación: reset del cooldown de habilidad — ambigüedad anotada, no
silenciosa), waypoints de patrulla (doc `14`).

## Hueco verificado: la trampa del Saboteador

- **Existe:** `ArtificialWallAbility` (F1) coloca un muro artificial en la
  casilla contigua, validado con BFS (`spawn→core`, `core→zona` ×3 jugadores;
  `WallRejected` si cierra la ruta) — esto ya satisface la **3.9**.
- **No existe:** la trampa con explosión (RF-06c «trampa **o** muro», RF-16
  «explosiones de trampas», ambigüedad 4 de `01` §3, `05` §5). El canónico de
  `02` §2 es `ability/PlaceTrap` y `combat/Trap`; el enunciado §4.2 dice
  «hasta 3 trampas activas».
- **Diseño a cerrar en la fase 3** (se documenta en `decisiones.md`, no en
  silencio): con una sola habilidad y un solo input, las opciones son (a) la
  habilidad coloca **solo la trampa** (camino que walked, se activa al entrar;
  el muro se retira — la trampa también «altera rutas» porque los guardias
  recalculan, `05` §4/§5) o (b) **doble efecto** a lo Tanque (escudo+embestida
  en una activación): muro en la casilla enfrente + trampa en la propia,
  conservando la 3.9 tal cual. Se decidirá al leer `World.tryPlaceArtificialWall`
  y los tests de F1; lo que NO se hace es dejar código muerto (la auditoría lo
  veta).

## Orden fijo de `World.tick` (`02` §8) — mapa de integración de F3

1 intenciones → 2 héroes (cooldowns, bonus, respawn) → 3 guardias (IA) →
4 proyectiles → 5 trampas → 6 recolección y depósito → 7 cristales del Núcleo →
8 `VictoryCondition` → 9 eventos + Snapshot. Las fases de F3 se enchufan en
esos pasos sin reordenar.

## Lectura obligatoria (estado)

Hechas: `AGENTS.md`, `decisiones.md`, `PROMPT-F2` §2–3, `cierre-F2.md`,
`plan/01` (completo), `plan/02` §2/§6/§7/§8, `plan/03` (tabla F3 + §8),
`plan/05` (completo), `plan/15` (completo), `plan/16` (completo).
Pendientes para sus fases: `plan/04` §4 (protocolo — antes de tocar `Snapshot`
en la fase 1), `plan/14` (waypoints — fase 3), `plan/00`/`10`/`13` (consulta).

## Decisiones del PROMPT-F3 (🟡 → tratadas como aprobadas)

El objetivo activo («proyecto completado faltando solo el arte del equipo
humano») autoriza a ejecutar el PROMPT-F3 sin parada entre fases; sus
decisiones cerradas (solo Extracción; mecánicas 16 → F4; `MATCH_END` se envía;
lobby conserva `ConfigureMatch`/`Leave`; ambigüedades como propuesto; balance
sin tocar; LAN `maxRooms=1`/online 4; niebla = oscurecimiento simple) se
asumen aprobadas. Cualquier cambio de diseño no previsto se anota en
`decisiones.md` y en el checkpoint de su fase.

**✅ Checkpoint 0 completado.** Sin código de producción (como pide la fase).