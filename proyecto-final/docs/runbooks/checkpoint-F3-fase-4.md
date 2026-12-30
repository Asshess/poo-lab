# Checkpoint F3 — Fase 4: Bonus (RF-18..20)

Fecha: 27/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 3.

## Alcance (PROMPT-F3 fase 4)

Sistema de bonus (3.6; RF-18..20): romper un bloque suelta un bonus con
probabilidad 25 % (`BONUS_DROP_CHANCE`, `Random` con semilla inyectada —
determinista); recogida por colisión AABB; cuatro efectos (`01` §4.3/§4.4):
`HEALTH` +30 HP instantáneo, `BOOSTER` 6 s (coeficiente de peso 0,075 y
+25 % de velocidad), `SUPERCHARGER` (cooldown a cero), `CAMOUFLAGE` 5 s
(`glowRadius=0`, `detectRadius=0`, invisible a guardias — RF-20). Eventos
`BonusSpawned`/`BonusPicked`; `Snapshot` += `bonuses[]` + efectos activos por
héroe; cliente dibuja bonus e indicadores (el pulido del HUD es fase 6).
**DoD:** tests verdes; en vivo: romper bloques suelta bonus, se recoge y el
efecto se ve (p. ej. camuflaje → translúcido y el guardia lo pierde).

## Implementado (todo con test)

**core** (commit `583bffa`, 22 archivos, +1298/−33)
- Paquete `item` (6 clases nuevas): `Bonus` (**abstract**, extiende
  `GameObject` — no enum: el UML de `02` §3/§5 exige `apply(Hero)`/
  `expire(Hero)`/`getDuration()`; ver decisiones (a)), `HealthPotion`
  (`heal(30)` instantáneo, `expire` no-op), `SpeedBooster` (peso con
  coeficiente 0,075 y ×1,25 de velocidad), `Supercharger` (**ventana de 5 s**:
  cooldown a cero y `useAbility` no consume dentro de la ventana),
  `Camouflage` (α=0.35 en cliente; `glowRadius`/`detectRadius` a 0 vía
  `Hero`), `BonusFactory` (eligencia del tipo con el `Random` inyectado).
- Eventos `BonusSpawned(bonusId, bonusType)` y `BonusPicked(heroId, bonusType)`.
- `World`: `destroyBlockAt` sigue siendo la única puerta de rotura (drop 25 %
  — RF-18); `updateBonuses` (recogida AABB, **un efecto a la vez**: recoger un
  bonus de duración reemplaza al activo llamando a su `expire()`); el **reloj
  de los activos vive en el `World`** (`LinkedHashMap<Integer,ActiveBonus>`
  determinista) y `Hero` solo guarda primitivos (`camouflaged`/
  `boosterActive`/`supercharged`) — resuelve SpotBugs EI_EXPOSE_REP sin
  excluir.
- Red **V4 ampliada sin bump**: `Snapshot` += séptimo componente `bonuses[]`
  (`SnapshotBonus(id, xTenths, yTenths, typeCode 0..3)`; **no se interpolan**,
  van del `Snapshot.reference()` como las trampas) y `SnapshotHero` +=
  `camouflaged`/`boosterTicks`/`superchargeTicks` al final (las conveniencias
  de las fases 2/3 quedan intactas); `GameEventMsg` += `BONUS_SPAWNED` (sin
  payload) y `BONUS_PICKED(heroId)` apéndiceados (ordinales intactos).
- `GameConfig`: `BONUS_DROP_CHANCE`, `HEAL_AMOUNT=30`, coeficientes/
  multiplicadores/duraciones del booster, `SUPERCHARGER_DURATION_SECONDS=5`,
  `CAMOUFLAGE_DURATION_SECONDS=5`, colores placeholder de bonus.

**server** (commit `ceece83`, 2 archivos, +101/−2)
- `MatchSession`: `buildSnapshot` lleva `bonuses[]` y los efectos activos por
  héroe; `toMessage` mapea `BonusSpawned`/`BonusPicked` a los eventos de red.

**client** (commit `7f22d71`, 4 archivos, +119/−12)
- `GameView`/`OnlineView`: bonus dibujados con borde negro y color por tipo
  (`bonusColor` compartido, placeholder — arte final es F4/equipo); héroe
  camuflado α=0.35 **sin halo de brillo** (local y remoto, RF-20).
- `SnapshotBuffer.InterpolatedHero` += `camouflaged` (los efectos no se
  interpolan; el camuflaje viaja como flag del snapshot).

## Bugs encontrados y corregidos

1. **Runbook (corrida 1): los tramos de ruta separados por `;` se perdían.**
   `PATH_SEGS="down:1;left:1"` con `for seg in $PATH_SEGS` itera **una sola
   vez** (no hay espacios): `${seg##*:}` devolvía `1;left:1` y el `awk`
   quedaba con `1` → solo se ejecutó `down:1` y **Ana se quedó en la columna
   15**; el disparo chocó el muro indestructible (15,5): sin crate roto, sin
   bonus y sin consumo de `Random`. Diagnóstico por píxeles: el bbox marrón
   x[336,431] casaba con los 4 crates (14,3)/(16,3)/(14,5)/(16,5) bajo
   `camX=112` (columna 15). Corregido con `tr ';' ' '` y se **añadió el check
   2b**: la cuenta de cyan no distingue la columna (la cámara centra al
   héroe en x=384), así que se verifica que el crate (#7a5c3e) justo debajo
   de Ana llene BONUS±16 (medido 928 px; una columna de desvío dejaría ~30).
2. **Runbook check 4a: falso positivo del nombre.** Los bordes antialiasados
   del nombre «Ana» (blanco sobre piso) casaban con el filtro CAMO
   (#9fb8cc±35): 22 px en una región donde el bonus ya no estaba. Región
   movida por debajo del nombre (y ≥ BONUS_Y−6); el cuadrado del bonus sigue
   cubierto entero.
3. **(Durante el desarrollo) SpotBugs EI_EXPOSE_REP**: `Hero` guardaba una
   referencia mutable al `Bonus` activo. Rediseñado (no excluido): el reloj
   vive en el `World` y el héroe solo primitivos — decisiones 27/12 (b).

## Verificación en vivo (runbook `demo-f3-fase-4`, Xvfb :95, modo solo)

Por qué **solo** y no online: la semilla online es aleatoria por partida y
farmear camuflaje exige ~16 bloques (25 % de drop × 1/4 de tipos = 6,25 %/
bloque) — inviable en un recorrido. En solo: semilla fija 12345, mapa
`vault01` y **RNG congelado con N=8 cristales** (el `EnergyCore` llena el
tope a los ~48 s; lleno el tope el consumo cesa). La sonda headless
`PlanFase4` (se compila y corre al inicio del script) verifica el plan contra
las clases reales del juego: tope lleno, primer bloque del norte roto →
CAMOUFLAGE (`DROP_TIPO 3`), crate (14,3), celda de disparo (14,2) mirando
abajo, ruta `down:1;left:1` y geometría de pantalla.

Corrida 2 (final, **FAIL=0**) — cifras medidas:

| Check | Verifica | Medición |
|---|---|---|
| sonda | RNG congelado (8 cristales) y drop previsto | `CRISTALES 8`, `DROP_NOMBRE CAMOUFLAGE` |
| 0 | Ana (SHOOTER, RF-04) en el spawn | cyan 400 px |
| 1 | cristales en el Núcleo (RNG consumió y quedó congelado) | bordes oscuros 446 px (>150) |
| 2a | Ana en la celda de disparo (14,2) | cyan 380 px |
| 2b | columna correcta: el crate está justo debajo | marrón 928 px (>400) |
| 3 | **RF-18**: romper el bloque suelta el bonus | CAMOUFLAGE 110 px (>20); control: Ana sigue opaca (cyan 380 px) |
| 4a | recogida: el bonus desaparece de la casilla | 0 px (<5) |
| 4b | **RF-20**: el efecto se ve (translúcido α=0.35) | blend #2b6983 380 px (≥200) |
| 4c | ya no queda cyan opaco en la región | 0 px |
| 5a | **RF-19**: el camuflaje caduca | blend 0 px (<50) |
| 5b | Ana recupera su color (duración 5 s) | cyan 380 px (>100) |

### Historial de corridas (mismo script, 2 corridas)

- **Corrida 1 (02:45) — FAIL**: checks 3, 4a, 4b y 4c. Causa: bugs 1 y 2 de
  arriba (tramo `left:1` perdido; nombre como falso positivo). Las capturas
  de la corrida 1 se diagnosticaron en vivo y luego fueron sobrescritas por
  la corrida 2 (mismos nombres de archivo).
- **Corrida 2 (03:12) — FAIL=0**: los 11 checks verdes con las cifras de la
  tabla. Capturas en `demo-f3-fase-4/capturas/`.

## Tests y build

`mvn -q verify` verde (27/12 03:15): **417 tests, 0 fallos** (core 254 /
server 38 / client 125); SpotBugs limpio. Tests nuevos de la fase 4:
`BonusTest` (un caso por bonus — RF-19), `BonusFactoryTest` (elección con
`Random` inyectado), `WorldBonusTest` (drop con semilla fija — RF-18, recogida
AABB, un efecto a la vez con reemplazo por `expire()`, caducidad y **la
integración: un guardia NO detecta al camuflado con `VisionSensor`** — RF-20),
`MessageCodecRoundTripTest` (eventos BONUS_* + `Snapshot` con `bonuses[]`),
`MatchSessionTest` (snapshot con bonus y efectos) y `SnapshotBufferTest`
(héroe camuflado).

## Decisiones de diseño (documentadas en `docs/decisiones.md`, fila 27/12)

Bonus como jerarquía de clases y no enum (manda el UML `02` sobre el
«enum ×4» del PROMPT); reloj de activos en el `World` con un efecto por
héroe; Supercargador como ventana de 5 s (no reset único); colores
placeholder (arte final F4/equipo); protocolo V4 ampliado sin bump; runbook
en solo con RNG congelado N=8.

## SIN VERIFICAR

- **«El guardia lo pierde» en vivo**: el modo solo no spawna guardias
  (decisión de fase 3 (f)); la integración queda cubierta por
  `WorldBonusTest.unGuardiaNoDetectaAlCamufladoPorBonus` (con `VisionSensor`).
  El recorrido vivo verifica la parte visible del DoD: romper → suelta → se
  recoge → el efecto se ve → caduca.
- **BOOSTER/SUPERCHARGER/HEALTH en vivo**: solo el camuflaje tiene un cambio
  visible en pantalla farmeable de forma determinista; los otros tres quedan
  cubiertos por `BonusTest`/`WorldBonusTest`/`MatchSessionTest` (el snapshot
  lleva `boosterTicks`/`superchargeTicks`; el cliente aún no dibuja
  indicadores — el pulido del HUD es fase 6 según el PROMPT).
- **Bonus en partida online real de 3 jugadores**: es el DoD de la fase 5
  (partida completa en una sala) y la compuerta de la fase 7 (salas
  múltiples).
- Cobertura del cliente ~39 % (JaCoCo) sin cambios; dependencias transitivas
  (osv-scanner) sin re-auditar — la auditoría exhaustiva es la fase 8.