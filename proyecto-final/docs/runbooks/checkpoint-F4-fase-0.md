# Checkpoint F4 — Fase 0: Preflight y línea base

Fecha: 27/12/2026. Rama `feat/F3-reglas-completas` (decisión de fase 0:
**seguir en esta rama** hasta que el usuario fusione F3; F4 appenda encima
y se pushea al final de cada fase — un solo push, sin bifurcar historia).
Fuente de verdad: `docs/PROMPT-F4.md`. Base: cierre de F3 (`d6071d9`).

## Qué es esta fase

Línea base de regresión para F4: el proyecto debe estar verde **antes** de
tocar código de F4, y el runbook DoD de F3 queda como red de regresión viva
(al final de cada fase de F4 debe seguir verde con `Features.NONE`).

## Resultados

### Build y tests (`mvn -q verify`, EXIT 0)

- **494 tests, 0 fallos, 0 errores, 0 skipped**: core **279**, server
  **60**, client **155** (reportes surefire frescos, recount tras el verify).
- Jars regenerados por el verify (`server.jar`/`client.jar`, 23:29).

### Runbook DoD de F3 (`demo-f3-dod`, dos corridas)

**Corrida 1 (línea base):** 14 checks OK + **FALLA check 4**
(`BONUS_SPAWNED=0`). Diagnóstico: **no es regresión** — el código no cambió
desde la corrida 3 de F3 (solo docs); esta partida (semilla aleatoria) tuvo
**2 bloques rotos** y el drop es 25 % por bloque: P(0 bonus | 2 bloques) =
0.75² = **56 %**, comportamiento esperado. El check estaba mal calibrado
(exigía ≥1 bonus independientemente de los bloques rotos). Los demás
checks confirmaron la línea base: sala ZDQR con 3 jugadores, guards=2,
42 cristales, **check 7a OK esta vez (256 px GUARD vistos en pantalla en
partida-5.png — guardias visibles bajo la niebla)**, título/stats/revancha
por píxeles y OCR.

**Corrección del runbook** (`fix(runbooks)`): el check 4 ahora es
probabilísticamente honesto —
- `BONUS_SPAWNED ≥ 1` → OK (con el nº de bloques rotos en el mensaje).
- `BONUS = 0` y `BLOCK_DESTROYED ≥ 20` → FALLA (P(0|20) ≈ 0.3 %: señal
  real de regresión del drop, RF-18).
- `BONUS = 0` y bloques < 20 → AVISO con la probabilidad calculada
  (`P(0|k) = 0.75^k`, aritmética entera en bash) y la evidencia del
  mecanismo (tests de dominio de F3 fase 4 + corridas 1 y 3: 6 y 4 bonus).

**Corrida 2 (post-corrección): FAIL=0.** Sala WQYF, 3 jugadores, guards=2,
42 recogidas / 21 depósitos / 38 eventos `CRYSTAL_DEPOSITED`,
**12 bonus de 30 bloques rotos** (check 4 OK con evidencia real),
18 `GUARD_ALERTED` / 10 `GUARD_LOST_TARGET` / 72 `HERO_DAMAGED`,
MatchEnd con ganador (winner=1), título GLOW 91 px (OCR «iGANO A!»),
stats WHITE 392 px, OCR «revancha» 454 px. 7a/7b AVISO por diseño (la
niebla no dejó ver guardias/bonus en las 12 capturas de esta semilla; la
evidencia sólida son los checks 2, 4 y 4b). Logs:
`~/.local/share/crystalheist/f3-dod/run-f4-f0.log` y `run-f4-f0b.log`.

### Herramientas del DoD de F4 (video)

- `ffmpeg` 8.0.1 con dispositivo `x11grab` disponible (grabación sobre
  Xvfb :95) — el DoD de video de F4 es viable sin instalar nada.

## Veredicto

**Línea base verde.** F4 puede empezar: `mvn verify` 494/494, DoD de F3
FAIL=0 con el runbook corregido, ffmpeg listo. La única corrección de esta
fase fue de calibración del runbook (check 4), con dato medido y justificado
en el propio script.

## SIN VERIFICAR

- Los visuales 7a/7b dependen de la semilla (niebla): en corridas distintas
  unos pasan y otros no; la evidencia del mecanismo son los eventos del
  servidor y los tests de dominio (así está diseñado el runbook).

## Pendientes

- Fase 1 (audio completo) según `docs/PROMPT-F4.md` §6.
