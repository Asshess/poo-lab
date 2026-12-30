# Checkpoint F4 — Fase 7: M4 Líder marcado + M5 Cristal mayor

Fecha: 29/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F4.md` §Fase 7; `docs/plan/16` §M4/§M5. Base: fase 6
(checkpoint anterior). El contrato V6 ya definía `LEADER_MARKED`,
`LEADER_CLEARED` y el evento de M5 viaja con el snapshot — esta fase los
**emite** y añade el **bump V7** del snapshot.

## Qué es esta fase

Las mecánicas M4 (el que va ganando se vuelve el objetivo de los otros dos
—contrapeso natural a que el líder se escape—) y M5 (en cada sobrecarga
aparece un cristal grande que vale 3, pesa 3 y brilla como tres —la
decisión «me arriesgo o no»). Ambas tras sus interruptores: M4 viene
prendido en `Features.DEFAULT` (prioridad 4) y M5 queda **apagado** hasta el
playtest (prioridad 6). Con los flags apagados el juego sigue siendo el
exacto del PDF.

## Qué se construyó

### Core (`world`, `hero`, `item`, `map`, `rules`, `event`)

- `GameConfig` += `LEADER_MARK_TOTAL = 6` (constante nueva documentada; el
  playtest puede subirla a 8 — doc 16 §M4).
- **M4**: `World.updateLeaderMark()` (gateado por `features.leaderMark()`)
  recalcula cada tick tras `updateDeposits` el héroe con el mayor **total**
  (`depositedCount + weightUnits`) si ese total es ≥ 6. **Empates dejan
  firme al vigente** (comparación estricta: un retador necesita superarlo de
  verdad — determinismo, regla de oro 4); si la marca pasa de manos en un
  tick se emite `LeaderCleared` seguido del `LeaderMarked` del nuevo. Se
  cancela cuando el líder baja del umbral (derramó cristales al morir) o se
  queda sin nadie que la cumpla, y se recalcula si el líder marcado se va de
  la partida (dormido retirado). Accessor `markedLeaderId()`. Eventos nuevos
  de dominio: `LeaderMarked(heroId)` y `LeaderCleared()` (sin payload).
- **M5**: `Crystal` += `kind` (`KIND_NORMAL = 1`, `KIND_MAYOR = 3`;
  `markMayor()`/`isMayor()`/`kind()`). `Hero.weightUnits()` = suma de kinds
  del inventario — el doc 16 pedía `Inventory.weightUnits()`, pero
  `Inventory<T>` es genérico y solo cristales tienen valor, así que vive en
  `Hero` (anotado en `docs/decisiones.md`). Las fórmulas de `01` §4.3
  (`effectiveSpeed`, `glowRadius`, `detectRadius`) consumen `weightUnits`:
  **con el flag apagado todos los cristales son normales y coinciden con
  `crystalCount()`** (juego exacto del PDF). El depósito suma **unidades de
  peso** (`deposit` → `CrystalDeposited.count` en unidades; el cristal mayor
  deposita 3 — `CRYSTALS_TO_WIN = 10` sigue contando cristales normales) y
  el derrame por muerte conserva el valor (el cristal renace intacto).
- `EnergyCore.burstCrystals`: con `bigCrystal` prendido el **primer** cristal
  de la ráfaga es MAYOR (orden fijo N→E→S→O determinista); el flag queda
  apagado en `Features.DEFAULT` (prioridad 6: hasta el playtest del equipo
  humano).

### Protocolo — bump V7 (el único de la fase)

- `Protocol.VERSION` 6→**7**: el doc 16 §M5 exige «Snapshot: cristal lleva
  `kind`». `SnapshotCrystal` += `kind` al final (1 = normal, 3 = mayor) y el
  **codec lo valida al decodificar** (solo 1 y 3; `ProtocolException` claro
  si no, mismo criterio que el `bonusType` de V6).
- `SnapshotHero.carried` pasa a ser **unidades de peso** (suma de kinds):
  así el halo del cliente «brilla como tres» sin lógica extra y es coherente
  con `deposited` (que ya suma unidades desde esta fase). Con `bigCrystal`
  apagado ambos campos quedan idénticos al V6.
- `MatchSession.toMessage` += los mapeos de `LeaderMarked`/`LeaderCleared`
  (`GameEventMsg.leaderMarked/leaderCleared` ya existían desde 5b);
  `buildSnapshot` manda `weightUnits` y el kind de cada cristal.
- Docs `04` §4/§5 y `15` §6 actualizados (fila del `Snapshot` y nota de
  versión); round-trip del codec con cristal mayor y test de rechazo de kind
  inválido.

### Cliente

- `LEADER_MARKED`/`LEADER_CLEARED` anclan `leaderId` (reset en
  `iniciarPartida`/`resetMatch`). `dibujarMarcaLider`: objetivo «Marcado»
  pulsante GUARD sobre la cabeza del líder (anillo rojo + centro blanco) y,
  cuando queda fuera de pantalla, **flecha roja pulsante de borde** hacia él
  reutilizando `EdgeArrow` (la compartía desde F3 fase 3; la flecha de zona
  es blanca para distinguirlas). SFX `leader_ping` ya cableado por `SfxMap`
  (5b). Solo display: el total y el umbral los decide el servidor.
- Cristal mayor **suelto**: pintado ×1.6, luz de niebla ×1.4, punto de
  minimapa ×1.5. El llevado conserva su tamaño —su «brillo como tres» lo
  aporta el halo, que ya crece porque `carried` viaja en unidades.

## Resultados

### Build y tests (`mvn verify`, EXIT 0)

- **713 tests, 0 fallos, 0 errores**: core **345** (+17), server **67**,
  client **301**. Nuevos: `WorldLeaderTest` (8: umbral 6 exacto y 5 corto,
  el botín cargado cuenta para el total, retador estrictamente mayor toma la
  marca, empate deja firme al vigente sin parpadeo, la muerte cancela con
  `LeaderCleared`, el líder que se va recalcula con los que quedan, flag
  apagado = PDF exacto) y `WorldBigCrystalTest` (8: kind 1/3, brillo y
  detección cuentan el mayor como 3, mismo peso = misma velocidad, flag
  apagado = peso coincide con conteo, depósito +3 con `CrystalDeposited` en
  unidades, derrame conserva el valor, la ráfaga suelta exactamente 1 mayor
  con flag prendido y 0 con apagado) + el rechazo de kind inválido en
  `MessageCodecRejectTest` y el cristal mayor en el round-trip de
  `MessageCodecRoundTripTest`.
- **SpotBugs 0 bugs** en los tres módulos (parte de `verify`).

### Recorrido vivo (`demo-f4-fase-7`, solo bots, sin Xvfb): PASS

Sala `CZCU` con 3 bots (puerto 5562). El bot A (anfitrión) arranca con
`-Dbot.big=true` y manda `SetMatchOptions` con bigCrystal prendido **antes
de listarse** (el servidor procesa la cola en orden; `handleSetMatchOptions`
no tiene gate de devMode, así que el anfitrión bot puede mandarlo):

- **Check 0**: servidor + opciones de A (`OPCIONES big=true`) + agrupación
  de los 3 bots en la misma sala.
- **Check 1**: `MATCHSTART` en los 3 bots.
- **Check 2 (M4)**: **1 evento `LEADER_MARKED`** en el log de A — el líder se
  marcó en vivo (los bots depositan; al cruzar el total 6 la marca sale;
  `Features.DEFAULT` lo trae prendido).
- **Check 2b (M5)**: partida de 91 s → **1 cristal mayor `kind=3` visto en el
  snapshot** (marca `MAYOR id=…`) y **1 `SURGE_FIRED`** en vivo.
- **Check 3**: `MATCHEND` con ganador (`winner=1`, ids 1,2,3).

### Regresión DoD (`demo-f3-dod`): EXIT 0, FAIL 0

Sala `ZZPJ` con 3 jugadores sobre los jars de la fase: guards=2; **42
recogidas / 15 depósitos / 26 eventos `CRYSTAL_DEPOSITED`**; **6 bonus de 22
bloques rotos** (0 recogidos — la niebla); IA de guardias viva (80
`GUARD_ALERTED`, 18 `GUARD_LOST_TARGET`, 114 daños); ganador=1 con título
GLOW 91 px (OCR «iGANO A!»), stats WHITE 707 px y OCR «revancha». Solo el
AVISO heredado del check 7b (bonus no visible bajo la niebla — evidencia por
eventos y tests de dominio).

### UML

- `02-clases-dominio-f0` → **v14**: `LeaderMarked`/`LeaderCleared` nuevos,
  `Crystal` += `kind`/`KIND_*`/`markMayor`/`isMayor`, `Hero` +=
  `weightUnits` (y notas M5 en `glowRadius`/`detectRadius`/`addDeposited`),
  `World` += `markedLeaderId`, `CrystalDeposited.count` anotado en unidades y
  `EnergyCore.tick` con la nota del cristal mayor de la ráfaga.
- `13-clases-red-protocolo` → **v14**: clase `SnapshotCrystal` (con `kind`),
  `SnapshotHero.carried` anotado en unidades de peso y `VERSION = 7`.
- Re-exportados a SVG+PNG con mmdc (configs de /tmp recreados:
  `pptr-config.json` con `--no-sandbox` vía `-p` y `mmdc-big-config.json` con
  `maxTextSize:1000000` vía `-c` — el 02 necesita el config grande o sale
  roto).

## Veredicto

**Fase 7 cerrada.** M4 y M5 implementadas en el servidor con su gate de
`Features`, cableadas al protocolo (con el bump V7 único que exigía el doc
16 §M5), display puro en el cliente y cobertura de tests con casos que
violan y cumplen cada regla. Con los flags apagados (y con `bigCrystal`
apagado incluso en `DEFAULT`) el juego sigue siendo el exacto del PDF: los
tests de flag apagado lo verifican.

## SIN VERIFICAR

- **La flecha pulsante y el ícono «Marcado» en pantalla**: display puro; los
  datos viajan en eventos y snapshot y la marca se emite en vivo (check 2 del
  runbook), pero no se vio un frame en vivo.
- **El cristal grande pintado**: el `kind` viaja validado por el round-trip
  del codec y se vio en el snapshot en vivo, pero el pintado ×1.6 no se
  capturó.
- **El mayor recogido y depositado en vivo**: el bot lo ve en el snapshot
  pero no persigue cristales mayores; el depósito +3 y el derrame con valor
  están cubiertos determinísticamente por `WorldBigCrystalTest`.
- **`leaderId` del cliente en vivo** (la flecha/ícono dependen de él).
- Heredados de fases anteriores: LAN real entre dos laptops, fantasmas
  Tailscale, cobertura JaCoCo del cliente (~33 %), audibilidad real, loops
  ambiente, visuales de guardias/bonus bajo niebla, signos «!»/«?» en vivo,
  banner súbita y de sobrecarga en vivo, olas de ruido en pantalla, reset en
  revancha jugada, «guardia pierde al camuflado» en vivo, fullscreen real,
  ajustes online en vivo, transitivas osv-scanner, rivales con brillo, pulso
  del núcleo, panel `--dev` en vivo, mutador jugado de verdad, audibilidad de
  los SFX de 5b.

## Pendientes

- **Fase 8**: M8 (premios/rango) + M9 (esquiva) + pantalla S10.
- **Fase 9**: M6 (barriles) + M7 (guardias con variedad).
- **F10**: UML final + auditoría exhaustiva + DoD de F4 con video ffmpeg +
  `cierre-F4.md` + reevaluar RF-23 (Supervivencia, diferida).
- Arte final del equipo humano.