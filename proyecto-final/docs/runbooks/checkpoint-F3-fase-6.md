# Checkpoint F3 — Fase 6: HUD del cliente (3.8)

Fecha: 27/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 5.

## Alcance (PROMPT-F3 fase 6)

HUD: HP (ya existe), cristales cargados/depositados (ya existe), cooldowns
(existían en solo; **se agregan en online**), cuenta regresiva final (fase 5),
brillo propio/ajenos (ya existe), **niebla de guerra = oscurecimiento simple**
(decisión 10) e **indicadores de alerta de guardia**. Verificación en vivo
Xvfb (pixel scan/OCR): «el HUD se ve, la cuenta se ve, la niebla oscurece».
Además, los diferidos de fases anteriores que la propia fase 6 recoge:
**indicadores de efectos** (fase 4: «la fase 6 pule el HUD») y **banner de
muerte súbita** (fase 5, decisión (e)).

## Implementado (todo con test)

**core** (commit `3d1a98d`)
- `event/SuddenDeathStarted`: record **sin payload** (estado global; la
  duración la conoce `GameConfig.SUDDEN_DEATH_SECONDS` en los dos extremos).
  Lo emite la rama de empate de `ExtractionVictory.checkTimeLimit`.
- `EventKind.SUDDEN_DEATH` **apéndiceado tras** `COUNTDOWN_CANCELLED`
  (ordinales intactos; V4 ampliada sin bump — el bump 4→5 es la fase 7).
  `GameEventMsg.suddenDeath()` + codec de ida y vuelta sin payload.
- Tests: `elEmpateEnElLimiteEmiteSuddenDeathStarted`,
  `elLimiteConLiderClaroNoEmiteSuddenDeathStarted` y round-trip.

**server** (commit `944cb7c`)
- `MatchSession.toMessage` traduce `SuddenDeathStarted` → `SUDDEN_DEATH`
  (+ test en `MatchSessionTest`).

**client** (commits `588460b` + fix `a80387d`)
- **Niebla de guerra** (decisión 10): `FogOfWar` (pura, sin libGDX):
  `RADIUS_FULL=6`, `RADIUS_MAX=10`, `MAX_ALPHA=0.8` — las constantes viven en
  el cliente: la niebla es solo display, el servidor no la conoce.
  Oscurecimiento simple por casilla (distancia euclídea al héroe local),
  dibujado tras todas las entidades del mundo y **antes del HUD** (HUD y
  banners son espacio de pantalla y no se oscurecen). En ambas vistas
  (`OnlineView` + `GameView`). La «oculto en la niebla» de RF-20 queda
  cubierta por el oscurecimiento + el α=0.35 del camuflaje (ocultarla por
  completo es A1, recortada por `03` §8).
- **Signos de alerta de guardia** (S9 de `07`, versión simple):
  `OnlineView.symbolFor(state)`: CHASE→«!», SEARCH→«?», PATROL→nada, sobre
  el guardia (los muertos no se dibujan). El estado ya viaja en el snapshot
  (`InterpolatedGuard.state`); la detección la decide el servidor (RF-09).
  Solo en `OnlineView` (el modo solo no dibuja guardias). La animada con
  rebote es F4.
- **Indicadores de efectos** (diferidos de la fase 4): `HeroEffects` (pura):
  orden fijo BOOSTER(0)/SUPERCHARGER(1)/CAMOUFLAGE(2); puntos de 6×6 px
  sobre la cabeza en los colores de `Palette.BONUS_*`.
  `SnapshotBuffer.InterpolatedHero` += `boosterTicks`/`superchargeTicks`
  (estado discreto del snapshot base, **no se interpola** — sin cambio de
  protocolo).
- **Banner de muerte súbita** (diferido de la fase 5, decisión (e)):
  «¡MUERTE SÚBITA! N…» con reloj local desde el evento `SUDDEN_DEATH`
  (**solo display**; la prórroga la lleva el servidor). Nunca se solapa con
  el banner de la cuenta final (ramas mutuamente excluyentes de
  `ExtractionVictory.update`).
- **Barra de cooldown en `OnlineView`**: el PROMPT la daba por existente pero
  solo estaba en `GameView` (modo solo). El snapshot no lleva el cooldown
  (cambiarlo sería cambio de protocolo y la VERSION 4 se queda hasta la
  fase 7), así que es una **estimación display-only** desde el último
  `AbilityIntent` enviado (`cooldownRemaining`, pura; mismo patrón que el
  reloj local del banner de cuenta final). El servidor rechaza lo que no
  toca; la estimación se reinicia con cada pulsación. El layout del HUD
  espeja a `GameView` (Cristales/Depositados/Respawn bajan una fila).
- **Fix** (`a80387d`): `iniciarPartida` reinicia también banners y cooldown
  en cada `MatchStart` nuevo (ver bugs).

## Bugs encontrados y corregidos

1. **El banner de muerte súbita sobrevivía una revancha** (`a80387d`,
   descubierto al revisar el flujo de revancha de la fase 5): el banner de la
   cuenta final estaba protegido por su guarda «restante ≤ 0» (la cuenta dura
   10 s y la revancha tarda más), pero el de súbita no — un ganador que
   depositó pronto + una revancha rápida dejaban «¡MUERTE SÚBITA! N…»
   pintado en la partida nueva. `abilitySentMillis` igual: la barra de
   cooldown arrancaba con la cuenta de la partida anterior. Sin prueba
   automatizada (`OnlineView` requiere contexto GL): cubierto por revisión
   del camino normal y el runbook.
2. **Calibración del runbook (el app estaba bien)**: las regiones planificadas
   para el nombre (y 415..435) y «K listo» (y 32..46) estaban mal — la fuente
   se pinta con el borde superior de la línea en `hudY-26`, de modo que
   «K listo» vive en las filas 40..54 (medido 57 px; la región original
   cortaba 16 px). Calibrado contra la captura del smoke de solo (mismo
   layout de HUD): barra en filas 34..41 (1264 px), texto en 40..54. El OCR
   del nombre quedó como **aviso** (fuente fina: lee «Pam…» por «Ana»); el de
   «K listo» es **check** (lee exacto).

## Verificación en vivo (runbook `demo-f3-fase-6`, Xvfb :95, online 3 jugadores)

Mismo escenario que fase 5: Ana (cliente gráfico en Xvfb, espectadora) + 2
bots headless `BotFase5` **reutilizados** (toleran eventos desconocidos como
el `SUDDEN_DEATH` nuevo). Corrida 1 — **FAIL=0** (10/10):

| Check | Verifica | Medición |
|---|---|---|
| 0 | la partida empezó con 3 jugadores sobre sockets reales | `MATCHSTART` + log del servidor |
| 1 | **la niebla oscurece las casillas lejanas** | rejilla 8×5: max=69.9 min=16.8 **ratio=4.15** |
| 2a | nombre «Ana (Tirador)» en CRYSTAL | 38 px (>20) |
| 2b | **barra de cooldown llena** en CRYSTAL | 1264 px (>500; en fase 5 la franja daba 0) |
| 2c | «K listo» en WHITE | 57 px (>20; en fase 5 daba 0) |
| 2d | OCR de «K listo» | lee exacto «K listo» |
| 2e | OCR suave del nombre (aviso) | lee «Pam…» — no es la puerta real |
| 3 | sin banner antes de la cuenta | GLOW=0 px |
| 4a | **RF-22**: cuenta final declarada por el servidor | `EVENTO COUNTDOWN leader=2` |
| 4b | banner «¡NOMBRE debe conservar!» visible en Ana | GLOW=333 px (>200) |

**El check de niebla está calibrado en las dos direcciones**: sin niebla
(captura de fase 5) da 82.7/50.7/**1.63** y falla en min y ratio; con niebla
(smoke de solo, mismo `FogOfWar`) da 59.9/15.0/**3.99** y pasa. El check
discrimina. Capturas en `demo-f3-fase-6/capturas/`.

## Tests y build

`mvn -q verify` verde: **449 tests, 0 fallos** (core 272 / server 41 /
client 136). Tests nuevos de la fase: `FogOfWarTest` (3: fronteras y rampa
monótona), `HeroEffectsTest` (2: orden fijo, efectos inactivos ausentes),
`OnlineViewTest` +2 (signo por estado, cooldown aplastado a [0, duración]),
`SnapshotBufferTest` +1 (los ticks viajan a la muestra interpolada), core +2
(súbita se emite/no se emite según el límite, round-trip del evento) y
`MatchSessionTest` +1.

## Decisiones de diseño (documentadas en `docs/decisiones.md`, fila 27/12)

Niebla como oscurecimiento simple con constantes en el cliente (solo display);
signos S9 simples solo en `OnlineView`; indicadores de efectos con ticks
discretos del snapshot (sin cambio de protocolo); `SUDDEN_DEATH` apéndiceado
sin payload; banner de súbita con reloj local y mutuamente excluyente con la
cuenta final; barra de cooldown como estimación display-only (VERSION 4 se
queda); reinicio de banners/cooldown en cada `MatchStart` nuevo.

## SIN VERIFICAR

- **Banner de muerte súbita en vivo**: exige empate en el límite de
  `MATCH_SECONDS=480` (los bots ganan en 2-4 min; cambiar la duración del
  match es balance y en F3 no se toca — decisión 7). Cubierto por
  `ExtractionVictoryTest` (súbita con y sin depósitos) y los tests del evento
  en core/server.
- **Signos «!»/«?» de guardia en vivo**: dependen de cazar un guardia en
  CHASE/SEARCH sobre cámara (inestable). Cubiertos por
  `OnlineViewTest.symbolFor` y por el estado que ya viaja en el snapshot
  (fase 3).
- **Indicadores de efectos en vivo**: los bots no rompen bloques
  destructibles de forma confiable. Cubiertos por `HeroEffectsTest` y
  `SnapshotBufferTest`.
- **Reinicio de banners/cooldown en revancha** (`a80387d`): exige una
  partida completa + revancha rápida; cubierto por revisión de código (sin
  prueba automatizada: `OnlineView` requiere contexto GL).
- **Heredados de fases 3/4**: «el guardia pierde al camuflado» en vivo y LAN
  real entre dos laptops.
- Cobertura del cliente ~39 % (JaCoCo) sin cambios; dependencias transitivas
  (osv-scanner) sin re-auditar — la auditoría exhaustiva es la fase 8.
- **UML**: `SuddenDeathStarted`, `FogOfWar` y `HeroEffects` (y las clases de
  las fases 1–5) aún no están en `docs/uml/` — la sincronización queda para
  la fase 8, igual que en las fases anteriores (fila 27/12 de
  `decisiones.md`).