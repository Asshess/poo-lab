# Checkpoint F3 — Fase 5: Victoria Extracción (RF-21, 22)

Fecha: 27/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 4. **Compuerta de la fase 7**
(partida completa de 3 jugadores punta a punta en una sola sala).

## Alcance (PROMPT-F3 fase 5)

`ExtractionVictory` (3.7; RF-21/22): el primero en depositar
`CRYSTALS_TO_WIN` (10) dispara una cuenta regresiva final de 10 s visible
para todos (`CountdownStarted`); los depositados quedan en la «bóveda» de su
zona; un rival que entre a esa zona roba 1 cristal cada 2 s
(`CountdownCancelled` si el total baja de 10); la cuenta llega a 0 → gana ese
jugador. Límite global `MATCH_SECONDS` (8 min): gana el de más depositados;
empate → muerte súbita de 30 s (ambig. 3 de `01` §3). El servidor evalúa la
victoria y envía `MatchEnd` (ganador u `NO_WINNER` + stats por jugador).
Cliente: pantalla de ganador con resultados y semilla.

## Implementado (todo con test)

**core** (commit `dd00c03` + fix `2854276`)
- `rules/ExtractionVictory`: **clase con estado** (no la interfaz
  `VictoryCondition` del UML `02` — decisiones (a)); colaborador tick-eado
  por `World` tras `updateDeposits()` (precedente: `EnergyCore.tick`). Orden
  de `update()`: cuenta activa (robo + decremento; **pausa** el límite) →
  muerte súbita → disparador (algún héroe ≥10 → `CountdownStarted(leaderId)`)
  → límite de tiempo (único líder gana; empate → súbita).
- **Robo**: el líder pierde 1 depositado (`addDeposited(-1)`), NO se transfiere;
  timer global `stealTimer` solo con rival **vivo** en la celda del centro de
  la zona del líder; a `STEAL_SECONDS=2` roba 1 y resetea; total <10 →
  `CountdownCancelled(stealerId)`; líder removido → cancela en silencio.
- **Muerte súbita** (`SUDDEN_DEATH_SECONDS=30`): baseline de `depositedCount`;
  quien lo supere gana (orden de registro); timer agotado → `NO_WINNER`.
- **Crédito de bajas** (stats del `MatchEnd`): `Character.lastAttackerId` +
  overload `takeDamage(int, int attackerId)` (la de 1 arg delega con −1; sigue
  siendo la única puerta del daño — regla 5); `Hero.killCount`; `World.die()`
  acredita al último atacante identificado (proyectil por `ownerId`, trampa por
  dueño; el contacto de guardia queda en −1); `restore()` limpia el rastro.
- Eventos de dominio `CountdownStarted(leaderId)`/`CountdownCancelled(stealerId)`;
  `EventKind` += `COUNTDOWN_STARTED`/`COUNTDOWN_CANCELLED` **apéndiceados al
  final** (ordinales intactos), payload en `heroId`, round-trip de codec.
- `GameConfig`: `STEAL_SECONDS=2f`, `SUDDEN_DEATH_SECONDS=30`.
- **Fix** (`2854276`): el proyectil se pierde al salir de la retícula (bug de
  producción cazado por el runbook — ver abajo).

**server** (commit `33172c0`)
- `MatchSession`: flag `matchOver` + `tick()` con early-return; al terminar
  (`victory().isFinished()` o sin héroes) `finishMatch(winnerId)` difunde
  `buildMatchEnd` **una sola vez** (ganador + stats: bajas y cristales por
  jugador); `matchEnded()` cubre también la victoria. Los héroes retirados por
  dormidos **archivan sus stats en `retiredStats` antes de `removeHero`** —
  sin eso la pantalla final daba 0/0 a quien se fue habiendo hecho
  kills/depósitos (bug cazado por test). `toMessage` mapea los 2 eventos nuevos.

**client** (commit `69576e2`)
- `NetSession`: estado `GAME_OVER` (entre MATCH y DISCONNECTED): `MatchEnd`
  guarda + transiciona; solo se alcanza desde MATCH; el `RoomUpdate(OPEN)` de
  la sala reabierta **no pisa** la pantalla (pegajoso); `dismissGameOver()` →
  LOBBY para la revancha.
- `OnlineView`: **pantalla de ganador** (nombre del ganador o «¡EMPATE!»,
  stats por jugador —bajas + cristales— y semilla; ENTER/ESC/SPACE la
  descarta) + **banner de cuenta final** desde eventos («¡NOMBRE debe
  conservar! N…»: restante = `FINAL_COUNTDOWN_SECONDS` − transcurrido con
  reloj local, **solo display**; la cuenta la lleva el servidor; SFX
  placeholder hasta F4). `renderMatch` reinicia retícula y predicción cuando
  llega un `MatchStart` nuevo (la revancha dibujaba el mapa viejo).

## Bugs encontrados y corregidos

1. **Runbook (corrida 1): `ArrayIndexOutOfBoundsException` que congelaba la
   sala.** Un disparo hacia el **oeste desde la columna del borde** sale de la
   retícula (col=−1): los mapas generados no tienen borde completo de muro,
   `isWalkable` da el exterior por muro (false) pero `hitTile` llamaba después
   a `tileAt(−1, …)` fuera de rango. El hilo de la sala catch-eaba y seguía →
   el mismo veneno caía **en cada tick** (33 099 SEVERE en el log) y la
   simulación quedaba congelada: los snapshots envejecían, los bots se
   quedaron con `carried=1` eternos y ningún cliente recibía `MatchEnd`.
   Corrección (`2854276`): comprobación de límites en `Projectile.update` —
   fuera de la retícula el proyectil se pierde. Test de regresión
   `ProjectileTest.unDisparoDesdeLaColumnaBordeSePierdeAlSalirDelMapa`:
   **rojo antes** (mismo AIOOBE de producción), **verde después**. Además el
   runbook ahora falla temprano si el servidor reporta SEVERE (en vez de
   gastar el timeout completo contra un servidor muerto).
2. **Runbook (corrida 2): check 4 mal calibrado (el app estaba bien).** Tras
   el dismiss la captura del lobby resultó **píxel a píxel idéntica** a la
   captura de referencia del lobby de fase 2 (`demo-f2-fase-5/06-host-lobby-3.png`):
   el dismiss funciona. Lo que fallaba era la región/umbral del check:
   «CRYSTAL HEIST» se renderiza en las filas 27–36 de la ventana (no 8–40) y
   aporta ~112 px WHITE a tolerancia 25 (el antialiasing sobre el fondo oscuro
   consume el resto del umbral 200). Check recalibrado contra la referencia:
   filas 20–44, umbral >80, y control de que en la pantalla de ganador esa
   esquina está vacía (medido: 0 px).

## Verificación en vivo (runbook `demo-f3-fase-5`, Xvfb :95, online 3 jugadores)

Partida **completa de 3 jugadores sobre sockets reales** (el DoD-compuerta de
la fase 7): Ana (cliente gráfico en Xvfb, espectadora) + 2 bots headless
`BotFase5` (SHOOTER, mismo protocolo que el cliente: lobby → ready →
`MatchStart` → BFS sobre la cuadrícula → recoge del Núcleo → deposita →
dispara a guardias cercanos). La sala arranca sola a las 3 listas
(`Room.SLOTS=3`, countdown del servidor 3 s). Checks de píxel en la ventana de
Ana (`scan_fase5.py`, modos `count`/`mean`).

Corrida 3 (final) — cifras medidas:

| Check | Verifica | Medición |
|---|---|---|
| 0 | la partida empezó con 3 jugadores sobre sockets reales | `MATCHSTART` en los 3 logs |
| 1 | sin banner antes de la cuenta | GLOW=0 px, media=58,1 |
| 2a | **RF-22**: cuenta final declarada por el servidor | `EVENTO COUNTDOWN leader=3` |
| 2b | banner «¡NOMBRE debe conservar!» visible en Ana | GLOW=262 px |
| 3a | `MatchEnd` con ganador y stats | `MATCHEND winner=3 1:0:0 3:1:10 2:1:10` |
| 3b | el overlay oscurece la pantalla | media 58,1 → 4,4 |
| 3c | título del ganador en GLOW | 122 px |
| 3d | **RF-21**: stats por jugador (bajas + cristales) | WHITE=486 px |
| 4 | dismiss → lobby («CRYSTAL HEIST» WHITE; en ganador 0) | WHITE=112 px (>80) |
| 5 | el servidor cerró el encuentro y reabrió la sala | log del servidor |

Además, verificado de refuerzo por los logs de los bots: **crédito de bajas
en vivo** (cada bot anotó 1 kill al abatir un guardia — las stats del
`MatchEnd` lo reflejan), cuenta completada sin robo (nadie entró a la zona del
líder → gana el líder, semántica correcta del PROMPT), y la carrera hasta 10
depósitos duró ~2 min (1 cristal cada 6 s, tope 8 sueltos).

### Historial de corridas (mismo script, 3 corridas)

- **Corrida 1 — FAIL**: bug 1 (AIOOBE que congeló la sala; 33k SEVERE).
- **Corrida 2 — 10/11**: bug 2 (check 4 mal calibrado; el app correcto, la
  captura idéntica a la referencia). Las capturas se sobrescriben con la
  corrida final (mismos nombres de archivo).
- **Corrida 3 — FAIL=0**: los 10 checks verdes con las cifras de la tabla.
  Capturas en `demo-f3-fase-5/capturas/`.

## Tests y build

`mvn -q verify` verde: **439 tests, 0 fallos** (core 270 / server 41 /
client 128). Tests nuevos de la fase 5: `ExtractionVictoryTest` (10 casos
sobre `vault01`: disparo de cuenta, cuenta gana, robo cancela, robo sin bajar
de 10 no cancela, rival fuera de zona no roba, límite global, súbita con y sin
depósitos), `WorldKillCreditTest` (5: daño atribuido, proyectil dueño, guardia
no acredita, suicidio no acredita, atacante se fue), round-trip de codec de los
2 eventos, `MatchSessionTest` +3 (MatchEnd una sola vez con stats, victoria
cierra con ganador, rivales fuera → el que queda sigue solo) y
`ServerIntegrationTest` +1, `NetSessionTest` +3 (GAME_OVER pegajoso con
`RoomUpdate` semilla 999, dismiss, solo desde MATCH) y
`ProjectileTest.unDisparoDesdeLaColumnaBordeSePierdeAlSalirDelMapa`
(regresión del bug 1).

## Decisiones de diseño (documentadas en `docs/decisiones.md`, fila 27/12)

`ExtractionVictory` como clase con estado y no `VictoryCondition` (UML se
sincroniza en fase 8); robo = el líder pierde (no se transfiere); orden de
`update()` con la cuenta pausando el límite; timer de robo global con rival
vivo en la celda del centro; muerte súbita con baseline y `NO_WINNER`;
crédito de bajas con `lastAttackerId` (contacto de guardia no acredita);
`MatchSession` cierra el encuentro una sola vez y archiva stats de dormidos
retirados; `GAME_OVER` pegajoso en el cliente; banner con reloj local (solo
display); protocolo V4 ampliado sin bump (el bump 4→5 es la fase 7); runbook
con 2 bots headless por sockets reales (3 plazas reales, `allReady` exige las
3 listas).

## SIN VERIFICAR

- **Robo en vivo**: en la corrida final ningún rival entró a la zona del líder
  (los bots depositan en su propia zona) — la cuenta se completó sin robo.
  Cubierto por `ExtractionVictoryTest` (robo cancela, robo sin bajar de 10 no
  cancela, rival fuera de zona no roba, timer de 2 s, líder removido cancela).
- **Muerte súbita en vivo** (empate en el límite de 8 min): cubierta por
  `ExtractionVictoryTest` (con y sin depósitos); una corrida real de 8 min con
  empate es inviable en un runbook.
- **Cancelación de cuenta en vivo** (robo que baja de 10): idem, cubierta por
  tests (`CountdownCancelled`).
- **Bonus durante la partida de 3 jugadores**: el recorrido verifica la cadena
  de victoria (cristales → guardias con bajas creditadas → depósito → cuenta →
  ganador); el drop/recogida de bonus ya se verificó en el runbook de fase 4
  (mismo camino de servidor) y está cubierto por `WorldBonusTest`.
- **«El guardia pierde al camuflado» en vivo** y **LAN real entre dos
  laptops**: heredados de fases 3/4, sin cambios.
- Cobertura del cliente ~39 % (JaCoCo) sin cambios; dependencias transitivas
  (osv-scanner) sin re-auditar — la auditoría exhaustiva es la fase 8.