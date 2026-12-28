# Checkpoint F4 — Fase 5a: Strategy de balance (`Features`/`Mutator`/`MatchRules`/`MatchOptions`) + refactor de inyección

Fecha: 28/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F4.md` §8 fase 5 (dividida en 5a core+refactor y 5b
protocolo+panel, con checkpoint intermedio) y `docs/plan/16` §2/§M3.
Base: fase 4 (`ed4baf4`).

## Qué es esta fase

La fase 5 de F4 es la más grande y se divide en dos (lo permite §8 del
PROMPT): **5a** construye el patrón Strategy de balance en `core` y refactoriza
el `World` y sus subsistemas para leerlo; **5b** hará el protocolo V6
(`SET_MATCH_OPTIONS`, `EventKind` 20→28, stats S10, mutador en
`RoomUpdate`/`MatchStart`), la selección de mutador en el lobby y el panel
`--dev`. Esta fase **no toca el protocolo** (VERSION sigue en 5) ni cambia
ningún comportamiento visible: con `Mutator.NONE` (el default de todos los
constructores de conveniencia) el juego es idéntico a `GameConfig` —la regla
dura de F4.

## Qué se construyó

### Clases nuevas en `core/rules` (doc 16 §2/§M3)

- **`Features`** (record, 9 flags M1-M9): `noise`, `surge`, `mutators`,
  `leaderMark`, `bigCrystal`, `barrels`, `guardVariety`, `awards`, `dash`.
  `NONE` = todo apagado (PDF exacto); `DEFAULT` = prioridades 1-5 encendidas
  (mutadores, ruido, sobrecarga, líder marcado, premios); las 6-9 quedan
  apagadas hasta el playtest del equipo humano (doc 16 §3). El boceto del doc
  16 §2 tiene 6 flags y mete `seed` en `MatchOptions`: la semilla ya la
  transporta `MatchStart` aparte y M3/M7/M8 necesitan switch propio (decisión
  anotada en `docs/decisiones.md`).
- **`Mutator`** (enum, mayúsculas como `MapStyle`/`GameMode`): `NONE`,
  `APAGON` (glowMul 0.6), `FRENESI` (spawn ×0.5, sueltos ×1.5, duración ×0.75),
  `PLOMO` (weightMul 1.5), `OIDO_FINE` (visión ×0.5, ruido ×2), `TURBO`
  (speedMul 1.2, cooldownMul 0.8). 9 modificadores como multiplicadores sobre
  `GameConfig`. `randomPick(Random)`: «Aleatorio» da `NONE` el 40 %
  (`NONE_CHANCE`), el resto repartido en partes iguales entre `values()[1..]`
  (NONE declarado primero — sin campo estático, immune al orden de
  inicialización de enums). `Random` inyectado (regla de oro 4).
- **`MatchRules`** (record): valores finales **ya multiplicados**
  (`crystalSpawnSeconds`, `maxLooseCrystals`, `matchSeconds`,
  `guardVisionRange` absolutos; los `*Mul` se aplican en el punto de uso
  porque su base varía). `of(Mutator)` = `GameConfig` × modificadores; con
  `NONE` reproduce `GameConfig` exacto (test de equivalencia).
  **Alcance deliberado**: solo los valores que cambia un mutador; el resto del
  balance (trampas, escalado de guardias, drop, `HERO_SIZE`, …) se queda en
  `GameConfig` —moverlo sería una abstracción especulativa (AGENTS.md).
- **`MatchOptions`** (record): `features` + `mutator` + `style`, validado en el
  constructor (rechaza nulos). Lo decide el servidor; viaja en
  `MatchStart`/`RoomUpdate` en la fase 5b. La semilla **no** vive aquí.

### Refactor de inyección (compatibilidad hacia atrás)

- **`World`**: campo `rules` + ctor de 3 args (inyecta `MatchRules`, rechaza
  null) + `rules()`; el ctor de 2 args delega en `MatchRules.of(NONE)` —los
  ~20 tests que lo usan no se rompen.
- **`Hero`**: campo `rules` + ctor protegido de 6 args; los cooldowns nacen
  multiplicados ahí (`cooldownMul`); `glowRadius()` ×`glowMul`,
  `weightCoefficient()` ×`weightMul`, la velocidad de `update()` ×`speedMul`.
  El ctor de 5 args delega en `NONE`.
- **`HeroFactory`**: overload `create(id, name, class, pos, rules)`; el de 4
  args delega en `NONE` (~50 sitios de llamada intactos).
- **`Shooter`/`Tank`/`Saboteur`**: ctor con `rules` (el viejo sigue).
  La sonda de embestida del Tanque usa `world.rules().speedMul()` para que el
  alcance de rotura sea coherente con la velocidad del mutador.
- **Subsistemas que leen `world.rules()`**: `EnergyCore` (periodo y tope de
  cristales), `ExtractionVictory` (límite global de la partida), `VisionSensor`
  (alcance del cono). Los que aún leen `GameConfig` directo (`World` para
  trampas/guardias/muros, `EnergyCore` para `CRYSTAL_SPAWN_SCATTER`,
  `VisionSensor` para semiancho y límite de muros) son valores que **ningún
  mutador toca** —se quedan en `GameConfig` a propósito.

### Decisiones de diseño (detalle en `docs/decisiones.md`)

- **APAGON baja solo el brillo visual**, no `detectRadius`: el doc 16 §M3
  acota Apagón a «`glowRadius` y la capa de oscuridad del cliente», y
  `detectRadius` (`4.0 + 0.5·n`) es fórmula aparte. Tocar la detección sería
  decisión de balance del equipo humano.
- **`cooldownMul` se aplica en el ctor de `Hero`** (los cooldowns nacen ahí y
  son inmutables después); **`glowMul`/`weightMul`/`speedMul` en el punto de
  uso** (su base varía: cristales, propulsor, clase).
- **`MatchOptions` sin semilla** (ya viaja en `MatchStart`) y **`Features` con
  9 flags** (el boceto del doc 16 §2 es anterior a M3/M7/M8).

## Resultados

### Build y tests (`mvn -q verify`, EXIT 0)

- **662 tests, 0 fallos, 0 errores**: core **302** (+23: `MatchRulesTest` 7,
  `MutatorTest` 5, `FeaturesTest` 2, `MatchOptionsTest` 4,
  `MatchRulesWiringTest` 5), server **65**, client **295** —sin cambios: el
  refactor es retrocompatible y nadie más lee las clases nuevas todavía.
- Los tests nuevos cubren: equivalencia `NONE` ≡ `GameConfig` (caso que la
  viola: cualquier valor distinto bajo NONE), el valor final cambiado de cada
  mutador, la distribución 40 % del «Aleatorio» con semilla fija (20 000
  muestras, ventana 37-43 %), cobertura de todo el enum y **cableado real**
  (el Núcleo de FRENESI spawna a los 3 s; el héroe de TURBO tiene cooldowns
  ×0.8; el de APAGON brilla ×0.6; el de PLOMO pesa ×1.5) —no solo que
  `of()` calcule bien.
- **SpotBugs 0 bugs** (parte de `verify`).

### Recorrido vivo (regresión DoD `demo-f3-dod`): EXIT 0, FAIL 0

Sala `ANPH` con 3 jugadores (2 bots por socket real + cliente gráfico en
Xvfb :95), guards=2; **44 recogidas / 21 depósitos / 38 eventos
`CRYSTAL_DEPOSITED`**; 8 bonus de 26 bloques rotos (0 recogidos —la niebla);
IA de guardias viva (32 `GUARD_ALERTED`, 20 `GUARD_LOST_TARGET`, 62 daños);
ganador=2 con título GLOW 89 px (OCR «iGANO B!»), stats WHITE 401 px, OCR
«revancha». Los AVISOS 7a/7b (guardias/bonus bajo niebla) son los de siempre
(mejor esfuerzo, evidencia sólida en los checks 2/4/4b). Confirma que el
refactor de inyección **no cambió ningún comportamiento visible**: con
`Mutator.NONE` en todos los constructores de conveniencia, la partida completa
juega idéntica (regla dura de F4).

### UML

`docs/uml/02-clases-dominio-f0.mmd` → **v12**: clases nuevas `Features`,
`Mutator`, `MatchRules`, `MatchOptions`; `World` += ctor de 3 args y `rules()`;
`Hero` += campo `rules` y notas de multiplicadores en `glowRadius`/
`weightCoefficient`; `HeroFactory` += overload con reglas;
`Shooter`/`Tank`/`Saboteur` += ctor con reglas; `EnergyCore` con el periodo de
`world.rules()`; sección de relaciones F4 5a (`MatchRules ..> GameConfig`,
`MatchRules ..> Mutator`, `MatchOptions --> Features/Mutator/MapStyle`,
`Hero --> MatchRules`, `EnergyCore/ExtractionVictory/VisionSensor ..> World`).
Re-exportado a SVG+PNG con mmdc. **Trampa de mermaid recurrencia**: un `:`
dentro de la etiqueta de una relación (`A --> B : texto: más texto`) parte la
sentencia y rompe el parseo (igual que el `;` de la fase 4) —va con `—`.

## Veredicto

**Fase 5a cerrada.** El patrón Strategy de balance (doc 16 §M3) existe en
`core/rules` con sus 23 tests (equivalencia `NONE` ≡ `GameConfig`, el valor
final cambiado de cada mutador, la distribución 40 % del «Aleatorio» con
semilla fija y el cableado real en `World`/`Hero`/`EnergyCore`), el `World` y
sus subsistemas lo leen inyectado, la compatibilidad hacia atrás deja los ~50
sitios de llamada y los tests existentes intactos, la regresión DoD vive en
vivo con FAIL=0 y el UML v12 es coherente. El protocolo **no** se tocó
(VERSION 5): el bump V6 único y la selección de mutador son la fase 5b.

## SIN VERIFICAR

- **El mutador elegido de verdad en una partida**: 5a deja la plomería
  (clases + inyección + tests de cableado); quién elige el mutador en el lobby
  y cómo viaja por la red es la fase 5b (`SET_MATCH_OPTIONS`, VERSION 5→6).
- **`glowMul` en la niebla del cliente** (`OnlineView` usa
  `GameConfig.glowRadius` en 3 sitios): cable en 5b, cuando el mutador llegue
  en `MatchStart`. El cono de visión dibujado por `OnlineView` también usa el
  alcance fijo —mismo cable 5b (es display; el servidor manda).
- Heredados de fases anteriores: LAN real entre dos laptops, fantasmas
  Tailscale, cobertura JaCoCo del cliente (~33 %), audibilidad real, loops
  ambiente, visuales de guardias/bonus bajo niebla, signos «!»/«?» en vivo,
  banner súbita en vivo, reset en revancha jugada, «guardia pierde al
  camuflado» en vivo, fullscreen real, ajustes online (ESC→ENTER) en vivo,
  transitivas osv-scanner, trampas en solo (gap F5), rivales con
  brillo/showsRival en vivo, pulso temporal del núcleo, flecha al líder (M4).

## Pendientes

- **Fase 5b**: protocolo V6 (`EventKind` 20→28 apéndiceados,
  `SET_MATCH_OPTIONS` solo anfitrión, `MatchEnd.PlayerResult` +=
  muertes/bloques/daño S10, opciones en `RoomUpdate`/`MatchStart`), selección
  de mutador en el lobby, panel `--dev`, tests de codec, docs/plan/04 y 15,
  UML 13.
- Fases 6+ de F4 y modo Supervivencia RF-23 según `docs/PROMPT-F4.md`.
- Arte final del equipo humano.