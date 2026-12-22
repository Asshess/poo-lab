# Checkpoint — F2 fase 2: servidor headless de sala

Fecha: 22/12/2026. Rama `feat/F2-red-cliente-servidor`
(commits `16ba2b2`, `5ceb2f8`, `874ce3d`, `27961f3`, `04c1939`, `a3dac03`).
DoD de la fase: `docs/PROMPT-F2.md` §5, fase 2.

## 1. Qué quedó funcionando y cómo lo verifiqué

**El servidor headless de Crystal Heist arranca, acepta 3 clientes, los lleva
por el lobby (elegir clase, marcar listo), inicia la partida con countdown
de 3 s y corre el game loop a 30 Hz con snapshots a 20 Hz.** Todo el estado
lo decide el servidor; el cliente solo envía intenciones.

### Build y tests (medido, `mvn clean verify` completo)

- `mvn clean verify` → **BUILD SUCCESS** (16,6 s):
  - **core: 118 tests, 0 fallos** (F2 fase 1: 115; los +3 son los de
    `World.removeHero`).
  - **server: 29 tests, 0 fallos** (F2 fase 1: 6; los +23 son los de la
    fase 2: 10 integración de red sobre sockets reales, 4 `GameLoopTest`
    (incl. determinismo), 7 `MatchSessionTest`, 5 `ServerConfigTest`,
    3 `MessageRateLimiterTest`).
  - **client: 30 tests, 0 fallos** (sin cambios).
  - **SpotBugs: 0 bugs** (los 4 que bloqueaban al empezar la fase: 1 bug
    real arreglado — dead store en `RoomManager.dispatch` — y 3 exclusiones
    documentadas en `spotbugs-exclude.xml`).
- Cobertura jacoco:
  - **core: 90,8 %** (F2 fase 1: 90,7 %).
  - **server: 81,7 %** (nuevo módulo con tests; las clases con menos
    cobertura son `ClientSession` — el hilo escritor y el cierre
    simultáneo del lector son difíciles de forzar sin sockets reales —
    y `Room` — el estado `FINISHED` se cubre en el test de desconexión
    pero el camino de `endMatch` por `matchEnded()` no se ejercita
    porque en F2 no hay victoria por cristales).

### DoD línea por línea (PROMPT-F2 §5, fase 2)

| Punto | Estado |
|---|---|
| (a) determinismo: `GameLoop` + reloj inyectado + semilla fija + misma secuencia → dos `World` idénticos tick a tick | ✅ `GameLoopTest.mismaSemillaYMismaSecuenciaDeIntencionesDanMundosIdenticos` |
| (b) integración 3 clientes falsos: Hello→RoomJoined→clases→listos→MatchStart (cuadrícula vault01)→MoveIntent→Snapshot con posiciones esperadas | ✅ `ServerIntegrationTest.tresClientesJueganUnaPartidaCompleta` |
| (c) matar un cliente a mitad de partida: el servidor y los otros 2 siguen | ✅ `ServerIntegrationTest.unClienteQueSeVaDejaSuHeroeDormidoYLoRetiraAlCumplirElPlazo` |
| (d) `Hello` versión vieja / clave incorrecta / nombre inválido → `ErrorMsg` correcto y cierre | ✅ `ServerIntegrationTest.unHelloInvalidoRecibeElErrorCorrespondienteYElServidorCierra` |
| (e) 17ª conexión → `SERVIDOR_LLENO` | ✅ `ServerIntegrationTest.laConexionQueNoCupoEnElTopeTotalRecibeServidorLleno` + por-IP |
| (f) sala vacía se cierra a los 10 s (reloj inyectado) | ✅ `ServerIntegrationTest.laSalaVaciaSeCierraAPasadosDiezSegundos` + reinicio del plazo |
| (g) `ConfigureMatch` de no-anfitrión → `NO_ERES_ANFITRION` | ✅ `ServerIntegrationTest.configurarLaPartidaSinSerAnfitrionRecibeError` |
| (h) anfitrión que se va transfiere el rol al siguiente | ✅ `ServerIntegrationTest.cuandoElAnfitrionSeVaElRolPasaAlSiguientePorOrdenDeLlegada` |
| `mvn verify` verde | ✅ (cifras arriba) |
| Audit de hilos: ningún `synchronized` dentro de `Room` | ✅ `grep -n synchronized Room.java` → solo en Javadoc (líneas 33, 107); el campo `closed` es `volatile` y `thread.interrupt()` despierta la espera |
| `java -jar server/target/server.jar --port 5555` arranca headless y loguea el código de sala y cada conexión | ✅ verificado en vivo (abajo) |

### Recorrido en vivo (arranque headless, sin Xvfb)

Arranque del jar empaquetado (`mvn package` → `server/target/server.jar`)
en 2º plano, puerto 5556, log en `/tmp/opencode/server5555b.log`:

```
Dec 22, 2026 1:51:39 PM ve.ucab.crystalheist.server.GameServer start
INFO: Crystal Heist escuchando en el puerto 5556 (código de sala: CJHD)
Dec 22, 2026 1:51:39 PM ve.ucab.crystalheist.server.ServerMain main
INFO: Listo para conexiones (Ctrl-C para detener)
Dec 22, 2026 1:51:55 PM ve.ucab.crystalheist.server.Room startMatch
INFO: sala CJHD: partida empezó con 3 jugadores
```

Sondeo con 3 `FakeClient` reales (puerto TCP, sockets reales, no mocks):

| Paso | Resultado medido |
|---|---|
| 3 `Hello` + `RoomJoined` | ids 1–3; Ana (id 1) es anfitrión (slot 0) |
| `ChooseClass(TANK)` + 3 × `ReadyToggle(true)` | — |
| `MATCH_START` | **llega en 3024 ms** (countdown 3000 ms + overhead); seed=12345, cols=31, rows=19, grid=589 bytes, spawns=3, zonas=3, hostId=1 |
| Cierre del proceso (`kill`) | limpio; sin procesos huérfanos; puertos 5555/5556 libres |

El log no se inunda: el cierre de sala vacía (que cicla cada 10 s mientras
no hay jugadores, por diseño — test (f) lo exige) se loguea a `FINE`, no a
`INFO`; los eventos que importan al operador (código de sala, inicio de
partida) siguen en `INFO`.

### Documentación

- `docs/uml/02-clases-dominio-f0.mmd` → **v5**: agrega las clases del
  servidor headless (`Room`, `MatchSession`, `GameLoop`, `RoomManager`,
  `GameServer`, `ClientSession`, `ServerConfig`, `MessageRateLimiter`,
  `RoomCommand` y sus 9 subtipos, `Clock`/`SystemClock`) y elimina el
  paquete `spike` (retirado del código en esta fase). PNG regenerado.
- `docs/uml/03-estados-partida.mmd` (nuevo): máquina de estados de la
  partida (Lobby → CuentaInicial → EnJuego → CuentaFinal → Fin), exportada
  desde `docs/plan/02` §7. PNG generado.
- `docs/uml/README.md`: actualizado (v5, quitar spike, añadir estados de
  partida; la lista de "Faltan" se actualiza).
- `AI-LOG.md`: fila de la fase 2.
- `spotbugs-exclude.xml`: 3 exclusiones nuevas justificadas
  (`MatchSession` `EI_EXPOSE_REP`/`REP2` — el `World` es la simulación
  viva, `GameLoop` lee `tickCount()`; `Room` `AT_NONATOMIC_64BIT_PRIMITIVE`
  — `countdownStartedAt` es single-thread por "un hilo por sala").

## 2. Bugs encontrados (arreglados en la fase)

| Bug | Síntoma | Causa | Fix |
|---|---|---|---|
| Pong no respondía | El lector de `ClientSession` no interceptaba `Ping` → `Pong` antes del rate limiter; el `Ping` llegaba a `RoomManager.dispatch` que no lo reconocía y lo ignoraba | El lector no distinguía `Ping` del resto de mensajes | `ClientSession.readLoop` intercepta `Ping` → `send(new Pong(timestamp))` antes del rate limiter; el `Ping` no consume cuota de 60 msg/s (keepalive, doc 15 §7) |
| Countdown nunca vencía | Tras el 3º `ReadyToggle` el estado pasaba a `COUNTDOWN` pero el hilo de la sala dormía en `waitForWork()` sin despierto → el countdown no se evaluaba nunca | `waitForWork()` solo despertaba con inbox no vacía; el countdown no genera comandos | `waitForWork()` ahora duerme `Thread.sleep(10)` (sin busy-wait) para re-evaluar los plazos contra el `Clock` en cada iteración |
| Tope por IP contaba cada conexión como IP distinta | `ClientSession.remoteAddress()` devolvía la dirección con puerto (`InetSocketAddress.toString()`) → cada conexión tenía un puerto local distinto → el `connectionsPerIp` crecía sin límite | `remoteAddress()` no extraía solo la IP | `remoteAddress()` ahora extrae `InetSocketAddress.getAddress().getHostAddress()` (IP sin puerto) |
| SpotBugs dead store en `RoomManager.dispatch` | La variable `ability` se declaraba pero no se usaba (patrón `instanceof` sin binding en `AbilityIntent` — la dirección del mensaje se ignora, el mundo resuelve la habilidad por la mirada del héroe, F1) | Patrón de tipo sin binding | Se cambió a `message instanceof AbilityIntent` sin binding; la dirección se ignora explícitamente (comentario en el código) |

## 3. SIN VERIFICAR

- **LAN real (otra máquina)**: el DoD de F2 (plan 03) dice "en LAN real o
  con localhost". Se verificó en localhost (3 `FakeClient` sobre sockets
  TCP reales, mismo host). LAN entre dos máquinas queda para el DoD final
  de F2 (fase 6).
- **`endMatch` por `matchEnded()`**: el estado `FINISHED` de `Room` se
  cubre en el test de desconexión (3 jugadores se van → `matchEnded()`
  true → `endMatch()` → `OPEN`), pero el camino de victoria por cristales
  (10 cristales depositados) no se ejercita en F2 (no hay cristales en el
  mapa de F2; es F3).
- **Cliente real con libGDX**: la fase 3 (cliente de red) no existe aún;
  el recorrido en vivo se hizo con `FakeClient` (sockets reales, sin
  gráficos). La verificación visual (3 ventanas, interpolación, SFX) es
  fase 3.

## 4. Lo que debe hacer el usuario

Dar el OK para arrancar la **fase 3** (cliente de red: `NetSession`,
lobby visual, interpolación, predicción, `GameEventMsg` → SFX/efectos;
`docs/PROMPT-F2.md` §5, fase 3). Para verificarlo todo en local:

```
mvn -q verify          # 177 tests (core 118 + server 29 + client 30)
java -jar server/target/server.jar --port 5555   # arranque headless
```

## 5. Decisiones pendientes

Ninguna propia de esta fase. Las decisiones de diseño del servidor
(topes 16/6 por IP, 60 msg/s, countdown 3 s, héroes dormidos 30 s,
sala única con re-apertura) ya están fijadas en `docs/PROMPT-F2.md` §2
y `docs/decisiones.md`.
