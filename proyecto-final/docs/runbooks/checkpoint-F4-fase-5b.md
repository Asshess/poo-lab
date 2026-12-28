# Checkpoint F4 — Fase 5b: contrato V6 (bump único de protocolo) + lobby con mutador + panel `--dev` + stats S10

Fecha: 28/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F4.md` §5 (bump único V6) y §8 fase 5b; `docs/plan/04` §4 y
`15` §6 (contrato); `docs/plan/16` §2 (interruptores). Base: fase 5a
(checkpoint anterior).

## Qué es esta fase

La fase 5 de F4 se dividió en 5a (Strategy de balance en `core` + refactor de
inyección, cerrada) y **5b**: el contrato V6 completo del protocolo —el **único
bump** de F4, `Protocol.VERSION` 5→6—, la selección de opciones en el lobby
(mutador con **V**, panel de interruptores `--dev` con **P**), las stats S10
(muertes/bloques/daño) en `MatchEnd` y el cableado del mutador elegido
`Room`→`MatchRules`→`World`/`Hero` (cierre de la plomería de 5a). El
protocolo ya **define** los 8 eventos de M1-M9 y los campos de sus mecánicas
para que el bump sea único; el servidor los **emite** en las fases 6-9.

## Qué se construyó

### Protocolo (`core/net`)

- `Protocol.VERSION` = **6**; `MessageType` += `SET_MATCH_OPTIONS` (apéndice
  ordinal **24**; 25 tipos en total, ordinales de F2 intactos).
- `SetMatchOptions(features, mutator)` nuevo: solo anfitrión (si no →
  `NO_ERES_ANFITRION`), solo en lobby abierto (si no → `SALA_EN_PARTIDA`); con
  el flag M3 (`mutators`) apagado la sala normaliza el mutador a `NONE` antes
  de difundir (el lobby no miente).
- `HelloAccepted` += `devMode` (el servidor arrancó con `--dev`).
- `RoomUpdate` y `MatchStart` += `mutator` + `features` (tras los componentes
  existentes). `Features` viaja como **máscara de 9 bits**
  (`Features.mask()`/`fromMask()`); los bits altos se ignoran al leer (un
  emisor nuevo no rompe receptores vieos — `FeaturesTest`).
- `GameEventMsg` 7→**12** componentes: +`bonusType` (−1 = no aplica),
  +`radius` (M1), +`seconds` (M2), +`source` (M1: 1 disparo, 2 perforante,
  3 embestida, 4 trampa, 5 bloque), +`awards` (record anidado
  `Award(heroId, titleCode 0-5)`, M8; `null` salvo `AWARDS_COMPUTED`).
- `EventKind` 20→**28**: +`NOISE_EMITTED`, +`SURGE_WARNING`, +`SURGE_FIRED`,
  +`LEADER_MARKED`, +`LEADER_CLEARED`, +`BARREL_EXPLODED`, +`DASH_USED`,
  +`AWARDS_COMPUTED` (apéndiceados al final).
- `MatchEnd.PlayerResult` 3→**6**: +`deaths`, +`blocksBroken`,
  +`damageDealt` (stats S10; el daño a guardias **no** cuenta).
- `MessageCodec`: encode/decode completo de todo lo anterior; `bonusType`
  validado `0..CODE_CAMOUFLAGE` al decodificar (helper `readBonusType`, mismo
  criterio que el snapshot).

### Servidor

- `ServerConfig` += `devMode` (15.º componente; `defaultConfig` en false,
  `lanConfig` hereda; helper `withDevMode`). `ServerMain` parsea `--dev` como
  bandera suelta (el bucle de args se reestructuró: `--port`/`--password`
  siguen pidiendo valor).
- `Room`: campos `features` (arranca en `Features.DEFAULT`) y `mutator`
  (arranca en `NONE`), conservados entre revanchas; `handleSetMatchOptions`
  (reglas de arriba) difunde por `RoomUpdate`; `startMatch` inyecta
  `MatchRules.of(mutator)` en el `World` (3 args) y en `HeroFactory.create`
  (5 args) — **cierre del cableado de 5a**; `MatchSession` pasa a 8 args y
  viaja features/mutator en `MatchStart` y las 3 stats en `MatchEnd`, incluidas
  las de héroes retirados por dormidos.

### Stats S10 (`core`)

- `Hero` += 3 contadores (`deaths`, `blocksBroken`, `damageDealt`) con
  accessors de solo lectura.
- `World.die` cuenta la muerte; `destroyBlockAt(col, row, breakerId)` y
  `breakDestructibleBlocksIn(Rect, breakerId)` acreditan bloques (proyectil →
  `ownerId`; embestida del Tanque → su propio id).
- `World.creditDamage(attackerId, amount)` desde `Projectile` (impacto a un
  héroe) y desde trampas (acredita al dueño). Se conta el **golpe que alcanza**,
  no la mitigación.

### Cliente

- `NetSession` expone `devMode()`.
- **Lobby**: línea de mutador (tecla **V**, solo anfitrión y solo con M3
  encendido) + **panel de interruptores `--dev`** (tecla **P**; anfitrión +
  servidor `--dev`; A/D recorre, W/S/J/ENTER alterna el bit, P cierra, ESC
  sigue saliendo) con hints dinámicos de cada interruptor.
- **Pantalla final**: columnas Muertes / Bloques / Daño (S10).
- **Niebla y visión**: `OnlineView` construye `matchRules =
  MatchRules.of(matchStart.mutator())` y la niebla ×`glowMul` en sus 3 sitios
  y el cono de guardia ×`guardVisionRange` — es display: el servidor manda.
- `GameView` dibuja las trampas del mundo (gap anotado en fase 2, cerrado).

### Audio (catálogo 28→38)

- 4 **variantes de bonus**: `bonus_health` (cálida), `bonus_booster` (veloz),
  `bonus_supercharger` (contundente), `bonus_camouflage` (esquivo); un código
  desconocido (o −1, «no aplica») cae al genérico (`bonusCue(int)`).
- 6 cues de eventos M1-M9: `noise_ping`, `surge_alarm`, `surge_burst`,
  `leader_ping`, `dash_whoosh`, `awards`.
- 10 recetas nuevas en `SfxSynth`, `SfxGenerator` regenera los WAV, 10 filas
  nuevas en `CREDITS.md`. `BONUS_SPAWNED` sigue **silencioso por diseño** (lo
  marca el snapshot).

## Resultados

### Build y tests (`mvn verify`, EXIT 0)

- **676 tests, 0 fallos, 0 errores**: core **313** (+11), server **67** (+2),
  client **296** (+1). Nuevos: `WorldStatsTest` (7: muertes, bloques con/sin
  autor, embestida del Tanque, `creditDamage`, proyectil con
  `SHOOTER_PRIMARY_DAMAGE`, trampa con `TRAP_DAMAGE`) y
  `setMatchOptionsSoloAnfitrionYPropagaPorRoomUpdate` en
  `MultiRoomIntegrationTest` (sockets reales: no anfitrión →
  `NO_ERES_ANFITRION`, propagación por `RoomUpdate`, normalización con M3
  apagado). Round-trip V6 completo en `MessageCodecRoundTripTest` (helloAccepted
  ×2, roomUpdate ×3, matchStart ×2, setMatchOptions ×3, los 8 eventos nuevos,
  bonus con tipo, matchEnd con 6 ints); `MessageCodecRejectTest` +=
  bonusTypeFueraDeRango; `FeaturesTest` += máscara ida-y-vuelta y bits altos;
  `ServerConfigTest` += devMode; `MatchSessionTest` (ctor 8 args ×3 +
  aserciones S10); `SfxMapTest` += variantes de bonus y fallback (payload de
  12 args). Todos los call-sites de los records actualizados en server y
  client (HelloAccepted ×2 args, RoomUpdate/MatchStart/ServerConfig/
  GameEventMsg/PlayerResult con sus campos nuevos).
- **SpotBugs 0 bugs** (parte de `verify`).

### Recorrido vivo (regresión DoD `demo-f3-dod`): EXIT 0, FAIL 0

Sala `GPHK` con 3 jugadores (2 bots por socket real + cliente gráfico en
Xvfb :95) sobre los **jars V6**: guards=2; **32 recogidas / 14 depósitos /
24 eventos `CRYSTAL_DEPOSITED`**; 4 bonus de 16 bloques rotos (0 recogidos —
la niebla); IA de guardias viva (12 `GUARD_ALERTED`, 6 `GUARD_LOST_TARGET`,
108 daños); ganador=1 con título GLOW 91 px (OCR «iGANO A!»), stats WHITE
750 px, OCR «revancha». AVISO 7b (bonus visual bajo niebla) es el de siempre.
Con `Mutator.NONE` + `Features.DEFAULT` la partida juega **idéntica** al
contrato V5 —regla dura de F4— y el cliente nuevo habla V6 con servidor nuevo.

### UML

`docs/uml/13-clases-red-protocolo.mmd` → **v13**: VERSION 6, MessageType 25
valores (SET_MATCH_OPTIONS anotado), EventKind 28 valores, `GameEventMsg` 12
componentes + record anidado `Award`, `PlayerResult` 6 componentes,
`SetMatchOptions` con sus reglas, relaciones y notas V6 (máscara 9 bits,
campos sin usar → 0/null/−1). Re-exportado a SVG+PNG con mmdc.

## Veredicto

**Fase 5b cerrada.** El contrato V6 existe completo (protocolo + codec +
tests de ida y vuelta y de rechazo), el lobby elige mutador e interruptores,
el panel `--dev` funciona con servidor `--dev`, las stats S10 viajan en
`MatchEnd`, el mutador elegido se inyecta en la partida (cierre de 5a) y la
regresión DoD vive en vivo con FAIL=0. **El bump de protocolo de F4 happened
una sola vez**: los eventos y campos de M1-M9 ya viajan definidos; las fases
6-9 los emiten.

## SIN VERIFICAR

- **Panel `--dev` en vivo**: el recorrido visual (tecla P, recorrido, toggles)
  no se reprodujo en el DoD (los bots no abren paneles); está cubierto por los
  tests de codec y de sala. Queda para el playtest humano.
- **Mutador jugado de verdad en una partida completa**: la propagación por
  `RoomUpdate`/`MatchStart` está testeada (integración real) y el inyecto
  `MatchRules.of(mutator)` en `World`/`HeroFactory` está testeado en 5a, pero
  falta una partida jugada con, p. ej., FRENESI de principio a fin.
- **Audibilidad de los 10 SFX nuevos**: generados y en catálogo (test de
  integridad de recursos), sin escuchar.
- Heredados de fases anteriores: LAN real entre dos laptops, fantasmas
  Tailscale, cobertura JaCoCo del cliente (~33 %), audibilidad real, loops
  ambiente, visuales de guardias/bonus bajo niebla, signos «!»/«?» en vivo,
  banner súbita en vivo, reset en revancha jugada, «guardia pierde al
  camuflado» en vivo, fullscreen real, ajustes online (ESC→ENTER) en vivo,
  transitivas osv-scanner, rivales con brillo/showsRival en vivo, pulso
  temporal del núcleo, flecha al líder (M4).

## Pendientes

- **Fases 6-9 de F4**: M1 (ruido) + M2 (sobrecarga) → M4 (líder) + M5
  (cristal mayor) → M8 (premios/rango) + M9 (esquiva) + pantalla S10 → M6
  (barriles) + M7 (guardias con variedad).
- **F10**: UML final + auditoría exhaustiva + DoD de F4 con video ffmpeg +
  `cierre-F4.md` + reevaluar RF-23 (Supervivencia, diferida).
- Arte final del equipo humano.