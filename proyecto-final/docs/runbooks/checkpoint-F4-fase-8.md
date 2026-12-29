# Checkpoint F4 — Fase 8: M8 Premios y rango + M9 Esquiva

Fecha: 29/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F4.md` §Fase 8; `docs/plan/16` §M8/§M9. Base: fase 7
(checkpoint anterior). El contrato V6 ya definía `DASH_USED` y
`AWARDS_COMPUTED` — esta fase los **emite**, añade el **bump V8** del
protocolo y el perfil local del cliente.

## Qué es esta fase

Las dos mecánicas que cierran la compuerta arcade de F4:

- **M8 — premios y rango**: al cerrar la partida el servidor calcula
  estadísticas y asigna **un título por jugador** (El Codicioso, El
  Fantasma, El Demoledor, El Artificiero, El Cebo, El Superviviente) en la
  categoría donde más destaca; el cliente guarda un **perfil local**
  (`profile.json`, editable a mano, sin cuentas) con partidas, victorias y
  cristales, y muestra un nivel con nombre (Ratero → Carterista → Atracador
  → Cerebro). Es lo que hace que alguien diga «una más».
- **M9 — esquiva**: tecla **Shift**, salto corto de 2,5 casillas en 0,15 s
  con cooldown de 4 s, **más corto cuanto más peso** y **sin
  invulnerabilidad**; el **Tanque no la tiene** (su embestida es su versión).
  Queda **apagada** en `Features.DEFAULT` hasta el playtest (prioridad 8),
  igual que el cristal mayor de M5.

Con los flags apagados el juego sigue siendo el exacto del PDF: los tests de
interruptor apagado lo verifican (M9) y el gateado de premios lo cubre
`MatchSessionTest` (M8).

## Qué se construyó

### Core (`hero`, `world`, `guard`, `rules`, `event`)

- **Contadores M8 en `Hero`** (puros, sin dependencias — los acumulan el
  `World` y el `Guard`, pero viven en el héroe porque son «lo que hizo»):
  - `maxWeightUnits`: peso máximo cargado a la vez — solo **sube** al
    recoger (`pickUp` hace `max(actual, weightUnits())`); depositar o morir
    baja el peso pero no este récord («El Codicioso» gana el que más cargó).
  - `camouflageSeconds`: segundos con Camuflaje activo — el `World` los
    acumula en `updateActiveBonuses` mientras el bonus está activo (tick
    completo; caduca justo al vencer).
  - `guardsAttracted`: detecciones de guardias — `Guard.startChase` acredita
    **antes** de emitir `GuardAlerted` (una fuente, dos lecturas); seguir
    persiguiendo no vuelve a contar.
  - `trapDamage`: daño con trampas acreditado al dueño — `explodeTrap` lo
    suma **aparte** del `damageDealt` general (el golpe de la trampa cuenta
    en los dos; el daño normal solo en el general).
- **`AwardTitle`** (enum, `core/rules`): códigos 0-5 en el orden de la tabla
  del doc 16 §M8 (moverlos sería cambio de protocolo); `fromCode` devuelve
  `null` para código desconocido (defensivo contra servidor viejo/nuevo).
- **`AwardsComputer`** (puro y determinista, `core/rules`): record
  `Stats(heroId, maxWeightUnits, camouflageSeconds, guardsAttracted,
  blocksBroken, trapDamage, deaths)` → `List<Award(heroId, title)>`.
  - Desempates deterministas por categoría: Codicioso → más peso; Fantasma →
    más segundos de camuflaje y a igual **menos** guardias atraídos;
    Demoledor → más bloques; Artificiero → más daño de trampas; Cebo → más
    guardias; Superviviente → **menos** muertes. A igual estadística gana el
    **id más bajo** (orden de registro determinista, regla de oro 4).
  - Un título solo si el margen es **estrictamente positivo** (un empate «no
    destaca»; por eso El Fantasma y El Cebo pueden salir en la misma
    partida: menos guardias = Fantasma, más = Cebo, categorías distintas).
  - **Un título por jugador**: la categoría de mayor margen (empate de
    margen → ordinal menor de `AwardTitle`); **no se promueve al segundo
    puesto** (anotado en `docs/decisiones.md`). Menos de 2 jugadores → lista
    vacía.
- **M9 esquiva en `Hero`**: `tryDash(world)` valida vida + cooldown, consume
  el cooldown al arrancar (patrón `Cooldown` de ataque/habilidad, escalado
  por `rules.cooldownMul()` — TURBO acorta «cadencia y cooldowns», decisión
  documentada); distancia = `DASH_DISTANCE_TILES (2,5)` × factor de peso
  (`effectiveSpeed(1, weightUnits, weightCoefficient)`: Propulsor y PLOMO
  entran solos vía `weightCoefficient()`); dirección = intención de
  movimiento o la mirada si está quieto; emite `DashUsed(heroId)`.
  `update()` desliza a velocidad fija con colisión por eje **sin girar a
  mitad** y el último tick recorre solo la fracción restante
  (`min(dt, restante)`) — la distancia total es exactamente `dashDistance`
  aunque el tick no caiga en la frontera. **Sin invulnerabilidad** (doc 16
  §M9). `beginDeath()` cancela el dash (el respawn no hereda movimiento
  pendiente).
- **`World.dash(heroId)`**: valida el interruptor `features.dash()` y la
  clase (**el Tanque no lo tiene**, doc 16 §M9) y delega en `Hero.tryDash` —
  la sesión solo reenvía (regla 1 de `AGENTS.md`: el servidor manda). Un
  `playerId` inválido lanza `IllegalArgumentException` dentro del hilo de la
  sala, que lo captura por comando: la sala sigue viva.

### Protocolo — bump V8 (el único de la fase)

- `Protocol.VERSION` 7→**8**: `DashIntent` nuevo (apéndice ordinal **25**,
  **sin payload** — el wire mide exactamente el prefijo (4) + el byte de tipo
  (1), lo fija `MessageCodecRoundTripTest`).
- Los premios M8 **no cambiaron el protocolo**: `AWARDS_COMPUTED` y
  `Award(heroId, titleCode 0-5)` ya viajaban definidos desde V6; la fase 8
  los **emite**.
- Docs `04` §4 y `15` §6 actualizados (fila de `DashIntent`, nota de versión
  y párrafo del contrato V8).

### Servidor

- `RoomCommand.DashMsg` + `RoomManager.dispatch` + `Room.processCommand` →
  `MatchSession.applyDash` → `world.dash` (la sesión no decide nada).
- `MatchSession.toMessage` += el caso `DashUsed` → `GameEventMsg.dashUsed`.
- `finishMatch` difunde `GameEventMsg.awardsComputed(buildAwards())`
  **antes** del `MatchEnd` (mismo broadcaster, orden TCP), gateado por
  `features.awards()`. `buildAwards()` lee las stats de cada jugador con
  `statsOf(playerId)`: del `World` si el héroe sigue en la partida, de la
  instantánea `RetiredStats` (9 campos, refactorizada desde `int[]`) si se
  retiró dormido, o ceros si nunca registró — sin la instantánea, un jugador
  que se fue a mitad aparecería con 0 y perdería un título ganado.

### Cliente

- `NetSession` captura `AWARDS_COMPUTED` en un campo `awards` **aparte** (la
  cola de eventos se drena en MATCH y este evento puede llegar justo antes
  del GAME_OVER) y lo **descarta en cada `MatchStart`** (sin títulos rancios
  en otra partida). `awards()` devuelve copia defensiva (SpotBugs
  EI_EXPOSE_REP).
- `OnlineView`: tecla **Shift** → `DashIntent` (fija y documentada; el doc
  16 la da como tecla pero no la cablea); `DASH_USED` → `MatchEffects.onDash`
  (polvo `KIND_DASH` + SFX `dash_whoosh` ya cableado desde 5b — la
  predicción es display-only: el evento manda, no el pulsar).
- Pantalla de fin (`renderGameOver`) += columna **«Título»** (el nombre del
  `AwardTitle`, «-» ASCII si no hay — la fuente `lsans-15.fnt` no trae ★ ni
  —) y línea **«Rango: N»** del perfil.
- **`ProfileStore`** nueva (cliente, `profile.json` del directorio de
  trabajo, mismo patrón que `AudioMixer`): JSON plano **local y editable a
  mano** (doc 16 §M8: no hay cuentas ni servidor de perfiles), parser
  tolerante hecho a mano (clave + dos puntos + número, espacios y orden
  libres; negativo → 0; archivo roto o ausente → ceros — nunca revienta el
  cliente). Niveles por victorias: Ratero → Carterista (**5**) → Atracador
  (**15**) → Cerebro (**30**) — umbrales elegidos en `docs/decisiones.md`
  (el doc 16 no fija números: es cosmetología local). `MainView` lo carga al
  crear la ventana y lo guarda al terminar cada partida (guarda de identidad
  `profiledEnd`: un solo registro por pantalla de fin).
- `ControlsHelp` += línea **SHIFT «Esquiva»** + `oneLiner()`.
- `Particles` += `KIND_DASH`/`GRAVITY_DASH`/`burstDash` (8 partículas);
  `MatchEffects.onDash(x, y)` las siembra.

## Resultados

### Build y tests (`mvn verify`, EXIT 0)

- **768 tests, 0 fallos, 0 errores**: core **378** (+33), server **74** (+7),
  client **316** (+15). Nuevos:
  - `AwardsComputerTest` (11: Codicioso gana por peso, empate → sin título,
    un título por jugador con el mayor margen, <2 jugadores → vacía,
    Fantasma con desempate por guardias, Demoledor, Artificiero, Cebo,
    Superviviente con menos muertes, determinismo —orden y repetición—,
    códigos estables 0-5).
  - `WorldDashTest` (11: flag encendido ejecuta + evento + distancia
    exacta, flag apagado = PDF, Tanque excluido, Tirador sí, cooldown
    inmediato bloquea, cooldown vencido vuelve, el peso acorta la distancia
    con la fórmula de 01 §4.3, dirección intención/mirada, la muerte cancela
    el dash, sin invulnerabilidad, héroe inexistente lanza).
  - `WorldAwardCountersTest` (10: peso máximo solo sube, recogida por
    colisión real, camuflaje acumula ≈ duración, sin camuflaje → cero, cada
    detección acredita una vez, camuflado no acredita, la trampa acredita al
    dueño, trampa intacta no infla, daño de trampas distinto del general).
  - `ProfileStoreTest` (11: recordMatch, contadores solo suben, niveles con
    umbrales inclusivos, negativos → Ratero, guardar/cargar, memoria sin
    archivo, archivo roto/ausente → ceros, edición a mano con orden libre,
    negativos clamp a 0, parseInt tolerante).
  - Codec: round-trip de `DashIntent` sin payload (wire = prefijo + tipo).
  - `MatchSessionTest` (+7: applyDash reenvía y el Tanque no, flag apagado
    no hace nada, jugador fuera lanza, `DashUsed` → mensaje, premios antes
    del MatchEnd con el título correcto, sin flag no hay premios, las stats
    del héroe retirado alimentan los premios).
  - `NetSessionTest` (+2: premios capturados antes del MatchEnd y
    persistentes en GAME_OVER, descartados al empezar otra partida),
    `ParticlesTest` (+1: `burstDash` siembra 8 `KIND_DASH`),
    `MatchEffectsTest` (+1: `onDash` siembra polvo).
- **SpotBugs 0 bugs** en los tres módulos (parte de `verify`); el único
  hallazgo de la fase (`NetSession.awards()` EI_EXPOSE_REP) se arregló con
  copia defensiva.

### Recorrido vivo (`demo-f4-fase-8`, solo bots, sin Xvfb): PASS

Sala `JXLV` con 3 bots (puerto 5563). El bot A (anfitrión) arranca con
`-Dbot.dash=true` y manda `SetMatchOptions` con dash prendido **antes de
listarse**; los 3 con `-Dbot.dashplay=true` (DashIntent cada 5 s):

- **Check 0**: servidor + opciones de A (`OPCIONES big=false dash=true`) +
  agrupación de los 3 bots en la misma sala.
- **Check 1**: `MATCHSTART` en los 3 bots.
- **Check 2 (M9)**: **57 eventos `DASH_USED`** en el log de A — la esquiva se
  ejecutó en vivo (distancia exacta, peso, cooldown y falta de
  invulnerabilidad cubiertos por `WorldDashTest`).
- **Check 3 (M8)**: **premios difundidos antes del MatchEnd** (línea 670 <
  671 del log de A); `PREMIOS 3=2` = **El Fantasma** para el ganador (código
  1, categoría camuflaje).
- **Check 4**: `MATCHEND` con ganador (`winner=3`, ids 1,2,3), partida de
  ~103 s.

### Regresión DoD (`demo-f3-dod`): EXIT 0, FAIL 0

Sala `UDYP` con 3 jugadores sobre los jars de la fase: guards=2; **72
recogidas / 11 depósitos / 18 eventos `CRYSTAL_DEPOSITED`**; **8 bonus de 40
bloques rotos** (0 recogidos); IA de guardias viva (110 `GUARD_ALERTED`, 18
`GUARD_LOST_TARGET`, 72 daños); ganador=1 con título GLOW 91 px (OCR «iGANO
A!»), stats WHITE 924 px y OCR «revancha»; guardias y bonus **vistos en
pantalla** (checks 7a/7b: 189 px GUARD y 349 px #f5e663).

### UML

- `02-clases-dominio-f0` → **v15**: `AwardTitle` y `AwardsComputer` (con
  `Stats`/`Award`) nuevos, `DashUsed` nuevo, `Hero` += los 4 contadores M8 y
  los 4 campos de dash + `tryDash`/`isDashing`/`dashSecondsLeft`/accessors
  (y `beginDeath` anotado con la cancelación), `World` += `dash(heroId)` y
  sección de relaciones F8 (`Guard`/`World` → `Hero` por los contadores,
  `AwardsComputer` → `AwardTitle`, `World`/`Hero` → `DashUsed`).
- `13-clases-red-protocolo` → **v15**: `DashIntent` nuevo (record sin
  payload con la nota de validación del servidor), `MessageType` 26 valores
  (+`DASH_INTENT` apéndice 25), `VERSION = 8`, relación
  `DashIntent --> MessageType` y nota de `GameEventMsg` ampliada (emisión de
  premios antes del MatchEnd; `DASH_USED` solo si ejecutó).
- Re-exportados a SVG+PNG con mmdc (configs de /tmp: `pptr-config.json` con
  `--no-sandbox` vía `-p` y `mmdc-big-config.json` con `maxTextSize:1000000`
  vía `-c` — el 02 necesita el config grande o sale roto). **Trampa de
  mermaid recurrente**: el `;` dentro de una etiqueta de relación es
  separador de sentencias (roto el parseo); va con `—` (ya anotado en F4
  fase 4).

## Veredicto

**Fase 8 cerrada.** M8 y M9 implementadas en el servidor con su gate de
`Features`, cableadas al protocolo (con el bump V8 único), perfil local
tolerante en el cliente y cobertura de tests con casos que violan y cumplen
cada regla (incluidos los desempates deterministas de los premios). Con los
flags apagados el juego sigue siendo el exacto del PDF.

## SIN VERIFICAR

- **El polvo de partículas, el SFX del dash y la columna «Título»/«Rango» en
  la pantalla de fin**: display puro; los datos viajan en eventos y el
  round-trip del codec los valida, pero no se capturó un frame en vivo.
- **Que en una partida normal (dash apagado) NO haya esquiva** — el PDF
  exacto: cubierto por el caso de interruptor apagado de `WorldDashTest`,
  no recorrido en vivo.
- Heredados de fases anteriores: LAN real entre dos laptops, fantasmas
  Tailscale, cobertura JaCoCo del cliente (~33 %), audibilidad real, loops
  ambiente, visuales de guardias/bonus bajo niebla, signos «!»/«?» en vivo,
  banner súbita y de sobrecarga en vivo, olas de ruido en pantalla, reset en
  revancha jugada, «guardia pierde al camuflado» en vivo, fullscreen real,
  ajustes online en vivo, transitivas osv-scanner, rivales con brillo, pulso
  del núcleo, panel `--dev` en vivo, mutador jugado de verdad, audibilidad de
  los SFX de 5b, flecha/ícono de líder y cristal grande pintado (F7).

## Pendientes

- **Fase 9**: M6 (barriles) + M7 (guardias con variedad).
- **F10**: UML final + auditoría exhaustiva + DoD de F4 con video ffmpeg +
  `cierre-F4.md` + reevaluar RF-23 (Supervivencia, diferida).