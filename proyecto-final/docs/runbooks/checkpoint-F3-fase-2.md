# Checkpoint F3 — Fase 2: Zonas, depósito, puntaje y muerte/respawn

Fecha: 26/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 1.

## Alcance (PROMPT-F3 fase 2)

Zonas de Escape individuales y depósito (RF-11); muerte por daño con derrame
del inventario en el sitio (RF-14); respawn a los 5 s en el Spawn Point con
invulnerabilidad de 2 s (RF-17). El estado `DEAD` usa `respawnTicks` en el
`Snapshot`. Protocolo **V4 ampliado sin bump** (decisión de `PROMPT-F3` §4:
las fases 1–5 comparten el bump `3→4`; el siguiente es `4→5` en la fase 7).

## Implementado (todo con test)

**core**
- Eventos nuevos: `HeroDied(heroId)`, `HeroRespawned(heroId)`,
  `CrystalDropped(crystalId, heroId)`, `CrystalDeposited(heroId, count)`.
- `Character`: invulnerabilidad (`invulnerableSecondsLeft`, decrece con el tick
  —reloj inyectado, no de pared—), `isInvulnerable()`,
  `setInvulnerable(seconds)`, `takeDamage` la ignora por completo (puerta
  única de daño, regla 5) y `restore()` (HP completo al renacer).
- `Hero`: estado muerto (`isDead`), cuenta de respawn
  (`respawnSecondsLeft`, `beginDeath`/`finishDeath`), puntaje
  (`depositedCount`, `addDeposited`) y `drainInventory()` (lo usan el derrame
  y el depósito; el `World` reubica o retira cada cristal).
- `World`:
  - `addHero(hero, playerIndex)` — el héroe lleva su **índice de jugador
    (1..3)**, el mismo que usa `MatchStart` para spawns/zonas; define dónde
    renace (RF-17) y en qué Zona de Escape deposita (RF-11). Rechaza índices
    fuera de 1..3. `playerIndexOf(heroId)`.
  - Paso de vida `updateHeroesLife` (procesa muertes nuevas y respawn vencidos,
    en orden de registro — determinista, regla de oro 4).
  - `die(hero)`: emite `HeroDied`, vacía el inventario y derrama cada cristal
    **en el sitio exacto** de la muerte (`CrystalDropped`), **sin dispersión**
    («en el sitio» literal del RF-14; una casilla contigua puede ser muro y un
    cristal irrecuperable se perdería del juego).
  - `respawn(hero)`: `finishDeath` + `restore()` (HP completo), reubica al
    Spawn Point (`map.spawnCenter(playerIndex)`), invulnerabilidad de spawn
    (`SPAWN_INVULNERABLE_SECONDS`), emite `HeroRespawned`.
  - `updateDeposits` / `deposit(hero)`: un héroe vivo que pisa **su** Zona de
    Escape con cristales los deposita **en lote** — salen del mapa y suman al
    puntaje `deposited`— y emite `CrystalDeposited`. Solo cuenta la casilla del
    **centro** del héroe y solo la zona **propia**.
- **Protocolo V4 ampliado** (`Protocol.VERSION` sigue en 4): `Snapshot` gana
  `deposited` y `respawnTicks` por héroe; `EventKind` / `GameEventMsg` /
  `MessageCodec` += los 4 eventos nuevos (ida y vuelta del codec).

**server**
- `MatchSession.buildSnapshot`: `deposited = hero.depositedCount()` y
  `respawnTicks(hero)` (ticks, no segundos; el cliente los convierte).
- `MatchSession.toMessage`: mapea `HeroDied` / `HeroRespawned` /
  `CrystalDropped` / `CrystalDeposited`.
- `MatchSession.respawnTicks(hero)` (package-private, testeable): ticks de
  respawn de un héroe muerto, 0 si está vivo.
- `Room`: crea los héroes con `addHero(hero, i+1)` — el índice casa con el
  spawn y la zona que `MatchStart` manda para ese puesto.

**client**
- `SnapshotBuffer`: transporta `deposited` y `respawnTicks`. **Guarda de
  estado**: si el estado cambió entre los dos snapshots (p. ej. `DEAD→ACTIVE`
  por un respawn), la posición salta — no se interpola (evita que el héroe
  «deslice» a través del mapa entre la muerte y el spawn); se usa la posición
  del snapshot base tal cual.
- `OnlineView`: héroe muerto translúcido; HUD «Depositados: N» (color ZONE,
  solo si `deposited>0`) y «Respawn en N s» (color GUARD, ticks→segundos
  redondeando hacia arriba) leídos del héroe local del snapshot.
- `LocalSession`: el modo solo juega el puesto 1 (`addHero(hero, 1)`).

## Bugs encontrados y corregidos

Ninguno en el código de producción de esta fase: los 10 tests nuevos de
`WorldLifeTest` y los de codec/servidor pasaron desde la primera ejecución.
El trabajo fino de la fase fue la **calibración del recorrido vivo** (ver
abajo): la detección de muerte por OCR era frágil y el walk open-loop del
depósito derivaba en el laberinto.

## Verificación en vivo (runbook `demo-f3-fase-2`, Xvfb :95, 3 clientes)

**Corrida final 12/12/2026: FAIL=0** (semilla `2135704562874903452`, estilo
LABERINTO; plan BFS: disparo de Sofi desde (16,9) con LOS al Núcleo,
INVULN=(15,3) mirando arriba, ruta de Luis al Núcleo y a su zona (0,9)).

| # | Prueba del DoD | Resultado medido |
|---|---|---|
| 1 | Ana recoge ≥2 cristales en el Núcleo (RF-10) | «Cristales: 2» en su HUD |
| 2 | Sofi abate a Ana a tiros (RF-14, muerte por daño) | 16 disparos; barra de Ana 140→0; línea «Respawn» roja = **194 px** (vivo: 0 px) |
| 3 | Respawn A a los 5 s con HP completo (RF-17) | barra **1285 px** (lleno medido) |
| 4 | Muerte B junto al spawn + respawn B | rojo **192 px**; respawn B con barra llena |
| 5 | Invulnerabilidad de 2 s (RF-17) | ráfaga de 2 disparos dentro de la ventana: barra **1285 px** intacta (t=+4,7 s) |
| 5b | Derrame en el sitio de la muerte (RF-14) | **367 px** de borde oscuro de cristales en el Núcleo (vista de Luis) |
| 6 | Luis recoge el derrame | «Cristales: 5» en su HUD |
| 7 | Depósito en la Zona de Escape (RF-11) | «Depositados: 5» tras el walk closed-loop |
| 8 | Control de geometría | 3 disparos fuera de la ventana: barra 1285→1013 px (**272 px ≈ 30 de daño**, esperado ~274) |

Detecciones (no OCR de palabras donde no es confiable):

- **Muerte** por píxeles: `dead_scan` cuenta el rojo GUARD `#ff4d5e` (±50) en
  y[55,95] x[4,240] de la ventana de Ana; umbral >50 px (vivo = 0, muerto =
  190–213). El HUD solo pinta «Respawn en N s» con el héroe muerto.
- **Depósito y recogida** por OCR del texto: «Depositados» en **WHITE** y
  «Cristales» en cian; el OCR del contador es confiable con texto blanco.
- **Walk closed-loop** por tramo con centroide del color de clase en la
  ventana de otro cliente (cámaras fijas): modos `ana` (naranja en ventana de
  Luis), `sofi` (cian en ventana de Luis, región y[0,200] para excluir el
  Núcleo) y `lui` (violeta en ventana de Sofi).

Calibración de la herramienta (no del juego — el código pasó todo desde la
primera ejecución):

1. **Walk open-loop derivaba** en el laberinto (corridas 7 y 10: Sofi se
   quedó en (19,5) tras 3 de 8 tramos; Luis a ~12 casillas de la zona). Se
   reemplazó por centrado closed-loop por casilla con el centroide del color
   de la clase.
2. **Velocidad efectiva con cristales**: `GameConfig.effectiveSpeed =
   base/(1+0.15n)` reduce la velocidad de Luis al caminar cargado (corrida
   11: el walk del depósito a 4,0 celdas/s base se quedó a Δ=11,5 px del
   objetivo). El runbook ahora calcula la velocidad efectiva con los
   cristales recogidos (corrida 12: 2,29 celdas/s con 5 → depósito OK).
3. **«Depositados» en WHITE**: el teal ZONE `#2c4a5e` era ilegible (ni el OCR
   lo leía); un puntaje debe leerse. Cambio aditivo en `OnlineView` y
   propagado a `GameView` (modo solo, mismo fondo y misma paleta); ningún
   test depende del color.

## Tests y build

- `mvn -q verify` → **EXIT 0**, **344 tests** (core 186 / server 36 / client
  122), 0 fallos, 0 errores. SpotBugs y JaCoCo limpios.
- Tests nuevos: `WorldLifeTest` (10: derrame en el sitio, eventos de muerte,
  otro héroe recoge el derrame, respawn a los 5 s en el spawn, el muerto no se
  mueve, invulnerabilidad ignora daño, depósito en zona propia, depósito en
  lote, zona ajena no deposita, `addHero` rechaza índice inválido),
  `MatchSessionTest` (`respawnTicks`), ida y vuelta del codec para los 4
  eventos, `SnapshotBufferTest` (guarda de estado).

## Decisiones de diseño (documentadas, no en silencio)

- **Índice de jugador (1..3) en el héroe**: el mismo que usa `MatchStart`;
  define spawn (respawn) y zona (depósito). `World.addHero(hero, playerIndex)`.
- **Derrame sin dispersión**: al sitio exacto de la muerte (RF-14 literal);
  dispersarlo arriesga cristales irrecuperables dentro de muros.
- **Depósito en lote**: pisar la zona propia deposita todos los cristales de
  una vez; el cristal **sale del mapa** y suma al puntaje `deposited` (la
  «bóveda» de la fase 5 es ese contador, no cristales físicos).
- **Invulnerabilidad con el tick** (`Character.tickTimers`), no con reloj de
  pared (regla de oro 4: determinismo).
- **`respawnTicks` en ticks** (30 Hz) en el snapshot, no en segundos.
- **V4 sin bump** en fases intermedias de F3 (excepción anotada en `04` §4 y
  `decisiones.md`); cada mensaje nuevo lleva su test de ida y vuelta.
- **UML**: la sincronización se difiere a la **fase 8** (plan PROMPT-F3).

## SIN VERIFICAR (heredado)

- LAN real entre dos laptops (la prueba el usuario).
- Mecanismo runtime de fantasmas Tailscale (reiniciar el servicio = arreglo).
- Cobertura del cliente ~39 % (UI libGDX; justificada con el recorrido vivo).
- Dependencias transitivas de osv-scanner.

**✅ Checkpoint 2 completado** (corrida 12, FAIL=0). Siguiente: fase 3
(guardias: A\*, visión, estados PATROL/CHASE/SEARCH, escalado y trampa del
Saboteador; manda `05` §2 sobre `01` §4.5).
