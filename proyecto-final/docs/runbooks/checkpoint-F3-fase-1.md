# Checkpoint F3 — Fase 1: Cristales y Núcleo de Energía

Fecha: 26/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 0 (`decc561`).

## Alcance (PROMPT-F3 fase 1)

Cristales (RF-10…RF-13): el Núcleo de Energía genera cristales periódicamente;
los héroes los recogen por colisión (punto-vs-AABB); el peso baja la velocidad
(`effectiveSpeed`); el botín se manifiesta con halo de brillo (RF-13) y contador
en el HUD. Protocolo **V4** (`Snapshot` += `crystals[]` + `carried`). El
depósito en zona de escape, el derrame al morir y el respawn son **fase 2**;
esta fase cierra recogida + peso + brillo + protocolo.

## Implementado (todo con test)

**core**
- `item/Crystal`: mutable (id, posición, `carrierId`; centinela `LOOSE=-1`).
  `setPosition` / `assignTo` / `release` / `isLoose`.
- `item/Inventory<T>`: inventario genérico (recoger / contar); lo usa `Hero`.
- `map/EnergyCore`: generador periódico (`CRYSTAL_SPAWN_SECONDS=6`), tope
  `MAX_LOOSE_CRYSTALS=8` con *ready latch* (el temporizador se congela al
  llegar al tope, no crece sin límite), dispersión determinista
  ±`CRYSTAL_SPAWN_SCATTER`/2 con el `Random` **inyectado** del mundo (regla
  de oro 4: misma semilla → misma secuencia de cristales).
- Eventos `CrystalSpawned` (sin payload) y `CrystalPicked(crystalId, heroId)`.
- `World`: paso 6 del orden fijo (recolección): los cristales llevados siguen
  a su portador (y se sueltan si este se va); los sueltos se recogen
  punto-vs-AABB **en el orden de la lista** (determinista). `spawnCrystal`,
  `updateCrystals`. El `EnergyCore` solo se crea si el mapa tiene casilla de
  Núcleo (los mapas de test sin `C` no generan cristales).
- `Hero`: `pickUp`, `crystalCount`, velocidad con peso
  `GameConfig.effectiveSpeed = base/(1+0.15·n)`, `glowRadius`, `detectRadius`.
- `GameConfig`: +`CRYSTAL_SPAWN_SCATTER=0.7`.
- **Protocolo `VERSION=4`**: `Snapshot` += `crystals[]` (id, x, y, carrierId)
  y `carried` por héroe; `EventKind` / `GameEventMsg` / `MessageCodec`
  (eventos de cristal + ida y vuelta del codec).

**server**
- `MatchSession.buildSnapshot`: `carried = hero.crystalCount()` y `crystals[]`
  con su `carrierId`.
- `toMessage`: mapea `CrystalSpawned` / `CrystalPicked` (bug 1 abajo).

**client**
- `SnapshotBuffer`: transporta `carried` y `crystals[]`.
- `GameView` / `OnlineView`: cristales dibujados con **borde negro** (RF-10:
  visibles aun sobre la loseta del Núcleo, que ya es color CRYSTAL), halo de
  brillo alrededor del portador (RF-13, GLOW alfa 0.35, radio
  `glowRadius(n)·tile`) y HUD «Cristales: N» en cian solo si `carried>0`.
  Los cristales **no se interpolan** (se mueven con el portador; la
  interpolación es solo para héroes).

## Bugs encontrados y corregidos (test en rojo primero)

1. **`MatchSession.toMessage` no mapeaba los eventos de cristal.** Al añadir
   `CrystalSpawned`/`CrystalPicked` al `World` sin extender `toMessage`, cada
   tick del hilo de sala lanzaba `IllegalArgumentException` («evento sin
   mensaje de protocolo») → `SEVERE: sala XXXX: fallo en runOnce`. Síntoma en
   el vivo: el servidor generaba cristales pero el cliente no los veía. Fix:
   mapear ambos eventos + `MatchSessionTest` (7 tests) asevera la conversión.
   Ojo: `CrystalPicked` lleva `crystalId` primero y `heroId` después.

2. **Color del HUD: `batch.setColor` no afecta a `font.draw`.** `OnlineView.hud()`
   usaba `batch.setColor(CRYSTAL)` antes de `font.draw("Cristales: N")`, pero
   libGDX pinta el texto con el color de la **fuente** (`font.setColor`), no el
   del batch. Resultado: el contador salía del color de la clase (TANK
   naranja) e invisible al OCR/escaneo cian. Se diagnosticó con corrida viva +
   logging temporal (servidor `carried=6` pero cliente mostraba 0; el escaneo
   de píxeles reveló texto naranja en la posición del contador). Fix:
   `font.setColor(CRYSTAL)`. Efecto colateral: el texto cian ahora sí lo lee el
   OCR del runbook. El logging temporal se **revirtió** antes de commitear.

## Verificación en vivo (runbook `demo-f3-fase-1`, Xvfb :95, 3 clientes)

Corrida final (semilla 6670297104557110061, estilo LABERINTO), **FAIL=0**:

| Comprobación | RF | Resultado medido |
|---|---|---|
| Test A: cristal suelto en el Núcleo | RF-10 | borde oscuro 92 px en Ana y Luis |
| Recogida: HUD «Cristales: N» | RF-11 | «Cristales: 2» (OCR + 154 px cian) |
| Glow del botín en otra ventana | RF-13 | halo 3803 px (> 2000) |
| Velocidad con peso | RF-12 | base 108.8 px/s → con 2 cristales 84.7 px/s, **ratio 0.778** ∈ [0.55,0.85] |

La base 108.8 px/s es la velocidad TANK exacta (3.4 c/s × 32 px); el ratio 0.778
casa con lo esperado para n=2 (1/1.3 = 0.769). Método: `run-fase1.sh` (ruta BFS
con centrado por casilla, sostén de teclas atómico vía `xd key`, centrado en
lazo cerrado, medición base/con botín como velocidad). Capturas y escáner en
`docs/runbooks/demo-f3-fase-1/`.

## Tests y build

- `mvn -q verify` → **EXIT 0**, **331 tests** (core 176 / server 35 / client
  120), 0 fallos, 0 errores. SpotBugs limpio.
- Tests nuevos: `EnergyCoreTest` (8), `WorldCrystalTest` (7, incluye
  n=10 → 40 % de velocidad), `InventoryTest` (4), ida y vuelta del codec para
  `crystalSpawned`/`crystalPicked`, `MatchSessionTest` (eventos de cristal).

## Decisiones de diseño (documentadas, no en silencio)

- **El cristal no se interpola** en el cliente: sigue la posición del portador
  (interpolarlo doble-interpolaría); los sueltos son estáticos.
- **`LOOSE=-1`** como centinela de `carrierId` (evita `null` en ruta caliente y
  en el protocolo).
- **Dispersión ±0.35/casilla**: ~26 % de los cristales nacen fuera del AABB de
  recogida (±0.3) aunque el héroe esté centrado — es a propósito (los apilados
  se distinguen), no un bug. La prueba viva exige centrar al héroe en la
  casilla del Núcleo.
- **EnergyCore «ready latch»**: al llenar el tope el temporizador se congela;
  el cristal pendiente sale en el primer tick con hueco.
- **UML**: la sincronización se difiere a la **fase 8** (plan PROMPT-F3); las
  clases públicas nuevas (Crystal, Inventory, EnergyCore, eventos) se reflejan
  allí. Un diagrama desfasado entre fases de la misma rama es esperable.

## SIN VERIFICAR (heredado)

- LAN real entre dos laptops (la prueba el usuario).
- Mecanismo runtime de fantasmas Tailscale (reiniciar el servicio = arreglo).
- Cobertura del cliente 39.4 % (UI libGDX; justificada con el recorrido vivo).
- Dependencias transitivas de osv-scanner.

**✅ Checkpoint 1 completado.** Siguiente: fase 2 (zonas de escape, depósito,
derrame al morir, respawn e invulnerabilidad de spawn).
