# 04 — Red y servidor

## 1. Principio central: servidor autoritativo

El cliente **no dice qué pasó**, dice **qué quiere hacer**. El servidor valida, simula y responde con el resultado.

| El cliente envía | El servidor decide |
|---|---|
| "Quiero moverme a la derecha" | Si hay muro, qué velocidad tiene por el peso, dónde queda |
| "Quiero disparar hacia arriba" | Si el cooldown lo permite, crea el proyectil, calcula el daño |
| "Quiero usar mi habilidad" | Si está lista, qué hace según la clase |
| "Quiero elegir Tanque" | Si el lobby lo acepta |

Esto cumple el requisito de que **"el servidor procesa el estado global"** y evita trampas.

## 2. Tecnología

- `java.net.ServerSocket` / `Socket` (TCP).
- `DataInputStream` / `DataOutputStream` para mensajes binarios **con prefijo de longitud**.
- **No usar `ObjectOutputStream`:** es frágil entre versiones, lento y un riesgo de seguridad al deserializar.
- Opcional si quieren menos código: la librería KryoNet. Pero el plan base no la necesita.

## 3. Hilos del servidor

```
Hilo principal        → arranca el servidor y espera conexiones (accept)
Hilo ClientHandler ×3 → lee mensajes de un cliente y los mete en una cola
Hilo GameLoop         → cada 33 ms: toma las intenciones, World.tick(dt), arma el snapshot
Hilo/Escritor ×3      → envía snapshots (o lo hace el GameLoop con colas de salida)
```

Reglas de seguridad de hilos:

1. **Solo el hilo `GameLoop` toca el `World`.** Los demás hilos solo escriben en colas `ConcurrentLinkedQueue`.
2. Los mensajes de salida van a una `BlockingQueue` por cliente; un cliente lento no frena el juego (si su cola se llena, se descartan snapshots viejos).
3. El reloj usa tiempo fijo (`dt = 1/30 s`), con acumulador para compensar retrasos.

### Esqueleto del game loop (referencia)

```java
final long TICK_NANOS = 1_000_000_000L / 30;
long previous = System.nanoTime();
long accumulator = 0;
while (running) {
    long now = System.nanoTime();
    accumulator += now - previous;
    previous = now;
    while (accumulator >= TICK_NANOS) {
        world.applyIntents(intentQueue.drain());
        world.tick(1f / 30f);
        accumulator -= TICK_NANOS;
    }
    // dormir un poco para no quemar CPU
    Thread.sleep(1);
}
```

## 4. Protocolo de mensajes

Implementado en `ve.ucab.crystalheist.net` (módulo `core`): `Protocol`, `MessageType`, `MessageCodec` y `HelloValidator`. F2 tiene 18 mensajes; **F3 fase 7 añadió 6 más** (salas múltiples: `QuickPlay`, `CreateRoom`, `JoinRoom`, `ListRooms`/`RoomList`, `Rematch`), **F4 fase 5 añadió 1 más** (`SetMatchOptions`, opciones M1-M9 del lobby) y **F4 fase 8 añadió 1 más** (`DashIntent`, la intención de esquiva M9 — 26 tipos en total, todos apéndiceados al final de `MessageType` con los ordinales de F2 intactos). Los de sala viven en `15` §6 (canónico para F3); **esta sección es canónica para el subconjunto de F2**.

### Framing

Cada mensaje viaja como `[int longitud][byte tipo][payload]`:

- `longitud` = número de bytes que siguen (el byte de tipo **más** el payload). Nunca es 0; tope `Protocol.MAX_MESSAGE_BYTES = 64 * 1024`.
- `tipo` = `ordinal()` de `MessageType`.
- `payload` = campos en big-endian con `DataOutputStream`/`DataInputStream` (**prohibido `ObjectOutputStream`**).
- `MessageCodec.write(Message, DataOutputStream)` / `read(DataInputStream)`. El `read` devuelve `null` ante un EOF ordenado (desconexión limpia) y lanza `ProtocolException` ante longitud inválida (≤0 o >64 KB), tipo desconocido, frame truncado o payload corrupto (código de enum fuera de rango, cadena UTF inválida) → se cierra **esa** conexión y el servidor sigue (§7).
- `Protocol.VERSION = 9` (1 en la fase 1–3 de F2; 2 en la fase 4 al añadir `seed` a `RoomUpdate`; 3 en la fase 5 al añadir `SERVIDOR_CERRADO` a `ErrorCode`; 4 en la fase 1 de F3 al añadir `crystals[]` y `carried` al `Snapshot`; 5 en la fase 7 de F3 al añadir los mensajes de salas y `visibility` a `RoomUpdate`; 6 en la fase 5 de F4 — contrato V6: `SetMatchOptions`, `devMode` en `HelloAccepted`, `mutator`/`features` en `RoomUpdate` y `MatchStart`, `GameEventMsg` de 12 componentes con `awards`, `PlayerResult` con stats S10 y 8 `EventKind` nuevos para M1-M9; 7 en la fase 7 de F4 (M5, doc 16 §M5): `SnapshotCrystal` viaja con `kind` (1 = normal, 3 = mayor de la sobrecarga) y el `carried` del `SnapshotHero` pasa a ser **unidades de peso** (el cristal mayor cuenta 3); 8 en la fase 8 de F4 (M9, doc 16 §M9): `DashIntent` (ordinal 25, sin payload); **9 en la fase 9 de F4 (M6/M7, doc 16 §M6-§M7)**: la cuadrícula de `MatchStart` admite el código 4 (barril explosivo), `SnapshotGuard` += `kind` (0 = común, 1 = sabueso; lo valida el codec) y el `Snapshot` += `cameras[]` (`SnapshotCamera(id, xTenths, yTenths, angleTenths)`) — ver `docs/decisiones.md`); todo cambio de mensaje la sube y actualiza esta sección y `15` §6.
  - **Excepción F3 (decisión de `docs/PROMPT-F3.md` §4):** las fases 1–5 comparten un único bump `3→4`. Las fases intermedias de F3 (p. ej. la 2, que añade `deposited`/`respawnTicks` al `Snapshot` y los eventos de muerte/depósito) **amplían la V4 sin volver a subirla**, porque ninguna build V4 se publica fuera de la rama `feat/F3-reglas-completas` (servidor y cliente se construyen juntos). El bump `4→5` llegó en la fase 7 (mensajes de salas). Cada mensaje modificado o nuevo lleva aun así su test de ida y vuelta y esta sección al día.

### Mensajes de F2 (18)

| Dirección | Mensaje | Campos del `record` | Uso |
|---|---|---|---|
| C→S | `Hello` | `protocolVersion`, `name` (1–16: letras, números, espacio, `_`, `-`; se recorta, doc 15 §7), `serverPassword` | Primer mensaje obligatorio (5 s) |
| S→C | `HelloAccepted` | `yourId`, `devMode` (F4 fase 5, V6: el servidor arrancó con `--dev`; el anfitrión ve el panel de interruptores M1-M9 en el lobby) | Conexión aceptada |
| S→C | `RoomJoined` | `code`, `hostId`, `slot` (0–2 por orden de llegada) | Al conectar se entra en la sala única |
| S→C | `RoomUpdate` | `code`, `players[]` (`id`, `name`, `slot`, `heroClass` ó nulo, `ready`, `isHost`), `mapStyle`, `mode`, `state`, `seed` (semilla del próximo mapa, fase 4), `visibility` (F3 fase 7: `PUBLIC`/`PRIVATE`; en la sala única de F2 siempre viaja `PUBLIC`), `mutator` y `features` (F4 fase 5, V6: opciones elegidas en el lobby; `features` viaja como máscara de 9 bits) | Cualquier cambio del lobby |
| C→S | `ChooseClass` | `heroClass` | Elegir clase en el lobby |
| C→S | `ReadyToggle` | `ready` | Marcar listo |
| C→S | `ConfigureMatch` | `mapStyle`, `mode` | Solo el anfitrión; si no → `NO_ERES_ANFITRION` |
| C→S | `SetMatchOptions` | `features` (máscara 9 bits), `mutator` (F4 fase 5, V6) | Solo el anfitrión y solo en lobby abierto; con M3 apagado la sala normaliza el mutador a `NONE`; si no es anfitrión → `NO_ERES_ANFITRION` |
| S→C | `MatchStart` | `seed`, `mapStyle`, `cols`, `rows`, `grid` (byte por casilla), `core`, `spawns`, `zonas`, `hostId`, `features` y `mutator` (F4 fase 5, V6: las opciones con las que se juega) | El mapa lo genera el servidor (fase 4; antes, `vault01`) |
| C→S | `MoveIntent` | `mask` (bitmask de 4 direcciones: `NORTH_BIT`…`WEST_BIT`), `sequence` | Movimiento (el servidor decide velocidad y muro) |
| C→S | `ShootIntent` | `direction` | Disparo primario |
| C→S | `AbilityIntent` | `direction` (ó nulo) | Habilidad |
| C→S | `DashIntent` | — (sin payload) | Esquiva M9 (F4 fase 8, V8): el servidor valida interruptor `dash`, clase (el Tanque no lo tiene), peso y cooldown; responde con `DASH_USED` solo si ejecutó |
| S→C | `Snapshot` | `tick`, `heroes[]` (`id`, `xTenths`, `yTenths`, `hp`, `alive`, `state`, `heroClass`, `carried` — **unidades de peso desde V7** (F4 M5: el cristal mayor cuenta 3; con `bigCrystal` apagado = número de cristales), `deposited`, `respawnTicks`), `projectiles[]` (`id`, `xTenths`, `yTenths`, `direction`), `crystals[]` (`id`, `xTenths`, `yTenths`, `carrierId` −1 si suelto, `kind` 1 = normal / 3 = mayor — **desde V7, F4 M5**; lo valida el codec al decodificar), `guards[]` (`id`, `xTenths`, `yTenths`, `hp`, `state`, `facingX`, `facingY` — F3 fase 3; los muertos viajan con `hp=0` hasta reaparecer y el cliente los oculta; **desde V9, F4 M7**: `kind` al final — 0 = común, 1 = sabueso; el sabueso no lleva cono, el cliente lo salta), `traps[]` (`id`, `col`, `row` — F3 fase 3; no se interpolan, viajan del `Snapshot.reference()`), `cameras[]` (`id`, `xTenths`, `yTenths`, `angleTenths` — **desde V9, F4 M7**: cámaras de seguridad fijas en su muro con el ángulo actual de su cono en décimas de grado; **no se interpolan**, van del `Snapshot.reference()` como las trampas; vacía con `guardVariety` apagado) | 20 Hz, posiciones **absolutas** |
| S→C | `GameEventMsg` | `kind`, `heroId`, `guardId`, `damage`, `ability`, `col`, `row`, `bonusType` (V6: 0..3 en `BONUS_*`, −1 en el resto), `radius` (V6 M1: radio del ruido en casillas), `seconds` (V6 M2: aviso de sobrecarga), `source` (V6 M1: 1 disparo, 2 perforante, 3 embestida, 4 trampa, 5 bloque), `awards` (V6 M8: `List<Award(heroId, titleCode 0-5)>`, solo `AWARDS_COMPUTED`) — **12 componentes desde V6**; `guardId` solo en `GUARD_ALERTED`/`GUARD_LOST_TARGET`, `col`/`row` en `BLOCK_DESTROYED`/`WALL_*`/`TRAP_*`/`NOISE_EMITTED`/`BARREL_EXPLODED`; los campos que no usa cada tipo van a 0/`null`/−1. F3 fase 3 añade al final del enum `GUARD_ALERTED`, `GUARD_LOST_TARGET`, `TRAP_PLACED`, `TRAP_EXPLODED` y `WALL_PLACED`; fase 4 `BONUS_SPAWNED`/`BONUS_PICKED`; fase 5 `COUNTDOWN_STARTED`/`COUNTDOWN_CANCELLED`; fase 6 `SUDDEN_DEATH` (sin payload; el banner del cliente lleva reloj local con `GameConfig.SUDDEN_DEATH_SECONDS`); **F4 fase 5 (V6) `NOISE_EMITTED`, `SURGE_WARNING`, `SURGE_FIRED`, `LEADER_MARKED`, `LEADER_CLEARED`, `BARREL_EXPLODED`, `DASH_USED` y `AWARDS_COMPUTED`** (los emite el servidor desde la fase de F4 que implementa cada mecánica; aquí ya viajan definidos para que el bump sea único) — ordinales previos intactos; ver `02` §6 y `16` §6 | Efectos y sonido |
| S→C | `MatchEnd` | `winnerId` (ó `NO_WINNER = −1`), `results[]` (`playerId`, `kills`, `crystals`, `deaths`, `blocksBroken`, `damageDealt` — stats S10 desde V6; el daño de guardias no cuenta) | **Se envía en F3 fase 5**: cuando `ExtractionVictory` termina (cuenta final superada, límite de tiempo o muerte súbita) o cuando la partida se queda sin héroes; una sola vez por encuentro |
| C→S | `Ping` | `timestamp` | Cada 2 s |
| S→C | `Pong` | `timestamp` (eco) | Latencia |
| C→S | `Leave` | — | Salir (lobby o partida) |
| S→C | `ErrorMsg` | `code` (`VERSION_INCOMPATIBLE`, `CLAVE_INCORRECTA`, `NOMBRE_INVALIDO`, `SERVIDOR_LLENO`, `SALA_LLENA`, `SALA_EN_PARTIDA`, `NO_ERES_ANFITRION`, `DEMASIADAS_SOLICITUDES`, `SERVIDOR_CERRADO` (fase 5: el anfitrión cerró el servidor embebido o el servidor se apaga), `SALA_NO_EXISTE` (en uso desde F3 fase 7: `JoinRoom` con un código inexistente o una sala ya cerrada)) | Rechazos y avisos de cierre |

**F3 fase 7 (24 tipos en total):** apéndiceados al final de `MessageType` (ordinales de F2 intactos; round-trip de codec en `MessageCodecRoundTripTest`). Cliente → servidor: `QuickPlay` (—), `CreateRoom(visibility)`, `JoinRoom(code)`, `ListRooms` (—), `Rematch` (—). Servidor → cliente: `RoomList(rooms[])`, donde cada `RoomInfo` viaja como `(code, players, maxPlayers, mapStyle, state)` —`maxPlayers` viaja para que el cliente no asuma el tope (el servidor manda)— y `joinable()` es deducida (`state == OPEN && players < maxPlayers`). Campos, reglas y alcance de la desviación del diseño en `15` §6 (canónico para F3).

**F4 fase 5 — contrato V6 (25 tipos):** un único bump `5→6` para toda la superficie de F4 (decisión de `docs/PROMPT-F4.md` §5: las mecánicas M1-M9 se implementan en F6-F9, pero el protocolo ya las define). Cliente → servidor: `SetMatchOptions(features, mutator)` —ordinal 24, apéndiceado al final—; solo el anfitrión y solo en lobby abierto, y con el flag M3 (`mutators`) apagado la sala normaliza el mutador a `NONE` antes de difundir (el lobby nunca miente). Servidor → cliente: `HelloAccepted` += `devMode` (el servidor arrancó con `--dev`; sin él el panel de interruptores no se ofrece), `RoomUpdate` y `MatchStart` += `mutator` + `features` (la máscara de 9 bits viaja con `Features.mask()`/`fromMask()`; los bits altos se ignoran al leer, `FeaturesTest`). `GameEventMsg` pasa de 7 a 12 componentes y `MatchEnd.PlayerResult` de 3 a 6 (stats S10: `deaths`, `blocksBroken`, `damageDealt` —el daño de guardias no cuenta—). El `bonusType` de los eventos de bonus se valida `0..CODE_CAMOUFLAGE` al decodificar (mismo criterio que el snapshot; `MessageCodecRejectTest`).

**F4 fase 8 — contrato V8 (26 tipos):** bump `7→8` por un único mensaje: `DashIntent` (ordinal 25, apéndiceado al final, **sin payload** — el wire mide exactamente el prefijo + el byte de tipo, lo fija `MessageCodecRoundTripTest`). Es la intención de esquiva M9 (doc 16 §M9): el cliente la manda al pulsar Shift; el servidor valida todo (`World.dash`: interruptor `dash` encendido, héroe vivo, clase ≠ Tanque, cooldown vencido) y solo entonces ejecuta y difunde `DASH_USED`. Un `DashIntent` inválido (jugador fuera de la partida) lanza dentro del hilo de la sala, que lo captura por comando: la sala sigue viva. Los premios M8 no cambiaron el protocolo: `AWARDS_COMPUTED` y `Award(heroId, titleCode 0-5)` ya viajaban definidos desde V6; la fase 8 los **emite** (gateado por `features.awards()`, justo antes del `MatchEnd` — orden TCP del mismo broadcaster).

**F4 fase 9 — contrato V9 (sin tipos nuevos):** bump `8→9` sin ordinales nuevos (los 26 tipos V8 quedan intactos): M6 añade el **código de tile 4** (barril explosivo) a la cuadrícula de `MatchStart` — `Tile.fromCode` lo acepta y `fromChar('B')` lo produce; con `barrels` apagado el servidor convierte los barriles a bloques antes de anunciar el mapa, así el grid nunca muestra un 4 en una partida PDF-exacta. M7 añade `kind` al final de `SnapshotGuard` (0 = común, 1 = sabueso; el codec rechaza `kind > 1` con `ProtocolException`, mismo criterio que el cristal y el bonus) y `cameras[]` como noveno componente del `Snapshot` (`SnapshotCamera(id, xTenths, yTenths, angleTenths)`; el cono gira a `GameConfig.CAMERA_ROTATE_SPEED_DEGREES`). Los constructores de conveniencia de las fases 2/3/4 quedan intactos (los guardias de conveniencia viajan con `kind=0`; los snapshots sin cámaras, con lista vacía).

Validación del `Hello` (orden fijo, `HelloValidator`, puro y testable sin socket): versión → clave → nombre.

### Codificación del mapa en `MatchStart`

- La cuadrícula viaja **byte a byte, sin longitud explícita**: exactamente `cols`×`rows` bytes, en orden fila a fila. El byte es `Tile.code()` (0 piso, 1 muro fijo, 2 bloque destructible, 3 muro artificial, **4 barril explosivo — desde V9, F4 M6**; el barril es destructible como el bloque y cuenta en `crateCount`) y el cliente reconstruye los tiles con `Tile.fromCode` (el bloque sale con su HP de `GameConfig.CRATE_HP`). La casilla `K` (montaje de cámara, F4 M7) **no viaja**: en el grid queda muro fijo (código 1); las cámaras viven en `cameras[]` del snapshot.
- Núcleo, spawns y zonas no son tiles: viajan como celdas `(col, row)` de 2 bytes cada una; las zonas van como una lista por jugador con su tamaño.
- El cliente nunca genera mapas (plan 14 §7).

### Reglas de snapshot

- Posiciones **absolutas** (no deltas) para tolerar pérdidas de estado, comprimidas a `short` en **décimas de casilla**.
- Frecuencia 20 Hz (`GameConfig.SNAPSHOT_RATE`); la simulación corre a 30 Hz (§3).
- En F2 el snapshot lleva héroes (con `HeroState` activo/dormido/muerto) y proyectiles. En F3 se amplía por fases: fase 1 `crystals[]` (`carrierId` −1 = suelto; los llevados siguen la posición de su portador) y `carried` por héroe; fase 2 `deposited` y `respawnTicks`; fase 3 `guards[]` (los muertos viajan con `hp=0` hasta reaparecer; el cliente los oculta) y `traps[]` (no se interpolan, van del `Snapshot.reference()`); fase 4 `bonuses[]` (séptimo componente: `SnapshotBonus(id, xTenths, yTenths, typeCode 0..3)`; **no se interpolan**, van del `Snapshot.reference()` como las trampas) y efectos activos por héroe — `SnapshotHero` += `camouflaged`, `boosterTicks`, `superchargeTicks` al final (las conveniencias de las fases 2/3 quedan intactas). **`VERSION` se quedó en 4** durante las fases 1–5; el bump 4→5 llegó en la fase 7 (mensajes de salas). **F4 fase 7 (V7, M5):** `SnapshotCrystal` += `kind` al final (1 = normal, 3 = mayor de la sobrecarga; lo valida el codec) y el `carried` del `SnapshotHero` pasa a ser **unidades de peso** (suma de kinds) para que el halo del cliente «brilla como tres» sin lógica extra; con el flag `bigCrystal` apagado ambos quedan idénticos al V6. **F4 fase 9 (V9, M6/M7):** `SnapshotGuard` += `kind` al final (0 = común, 1 = sabueso; lo valida el codec) y el `Snapshot` += `cameras[]` como noveno componente (las cámaras no se interpolan, van del `Snapshot.reference()`); con `guardVariety` apagado la lista viaja vacía. Los componentes nuevos van **al final** de cada mensaje (el wire solo crece) y los constructores de conveniencia de las fases 2/3/4 quedan intactos (los guardias de conveniencia viajan con `kind=0`); como siempre, un cliente de otra versión no conecta: el `Hello` lo rechaza con `VERSION_INCOMPATIBLE`.

## 5. Suavizar el movimiento en el cliente

Con 20 snapshots por segundo, un rival se vería a saltos. Solución simple y suficiente para esta materia:

### Interpolación de entidades remotas
- El cliente guarda los últimos snapshots (buffer de ~3).
- **Dibuja el estado de hace 100 ms** (2 snapshots atrás) e interpola linealmente entre dos snapshots.
- Los proyectiles y guardias también se interpolan.

### Predicción del jugador local (recomendada: el servidor estará en un VPS)
- Aplicar el movimiento localmente al instante y **reconciliar** cuando llegue el snapshot (usar el número de secuencia del `MoveIntent`).
- Con el servidor en un VPS el retraso ya no es de milisegundos. Si falta tiempo, omitirla y subir el buffer de interpolación a 150 ms; aun así, intenten implementarla (ver `10`, sección 5).

## 6. Fase de lobby y arranque

Flujo de F2 (sala única pre-creada, `maxRooms = 1`; ver `15` §5 y la nota de alcance de `15` §6): al conectarse el jugador entra **automáticamente** en la sala, sin `QuickPlay` ni menú de salas (eso es F3).

```mermaid
sequenceDiagram
  participant C as Cliente
  participant S as Servidor
  C->>S: Hello(versión, nombre, clave)
  S-->>C: HelloAccepted(id)
  Note over S: sala única pre-creada al arrancar
  S-->>C: RoomJoined(código, slot)
  S-->>C: RoomUpdate
  C->>S: ChooseClass(Tanque)
  C->>S: ReadyToggle(true)
  S-->>C: RoomUpdate (todos)
  Note over S: 3 listos → estado COUNTDOWN (3-2-1)
  S-->>C: MatchStart(mapa, spawns, zonas)
  loop 30 Hz
    C->>S: MoveIntent / ShootIntent / AbilityIntent
  end
  loop 20 Hz
    S-->>C: Snapshot + GameEventMsg
  end
  Note over C,S: MatchEnd al terminar el encuentro (F3 fase 5: victoria, límite o sin héroes)
```

## 7. Desconexiones y errores (aquí es donde se ve ingeniería real)

| Caso | Comportamiento esperado |
|---|---|
| Cliente se cierra de golpe | `IOException` capturada, se elimina su `ClientHandler`, su héroe queda "dormido" 30 s y luego sale |
| Mensaje con tipo desconocido o longitud absurda | `ProtocolException`, se cierra esa conexión, el servidor sigue |
| Un cuarto cliente intenta entrar a la sala | `ErrorMsg(SALA_LLENA)` |
| Servidor cae | El cliente muestra "Conexión perdida" y vuelve al menú |
| Cliente envía intenciones a ritmo exagerado | Límite de mensajes por segundo; se ignora el exceso |
| Cooldown manipulado | Imposible: el cooldown vive en el servidor |

## 8. Cómo probar la red sin sufrir

- **Modo 3 ventanas en una PC:** `server` + 3 `client` con `--name`. Ideal para desarrollar.
- **Latencia simulada (fase 5):** `client.LaggySocket` decora el `NetConnection` real: 100 ms de ida y 100 ms de vuelta (RTT 200 ms) con dos colas `DelayQueue`, y descarta el 5 % de los `Snapshot` con un `Random` con semilla inyectada (`--lag 200` en el cliente). Los mensajes de control (lobby, `Pong`, eventos) no se pierden y un snapshot perdido no congela al héroe porque las posiciones son absolutas.
- **Test de integración:** un test JUnit que arranca el servidor en un puerto aleatorio, conecta 3 clientes falsos (sin gráficos) y verifica que una partida termina.
- Para dejar corriendo **headless** el servidor en cualquier PC del salón: `java -jar server.jar --port 5555`.

```
# Ejemplo de ejecución local (3 ventanas)
java -jar server/target/server.jar --port 5555
java -jar client/target/client.jar --host localhost --port 5555 --name Ana
java -jar client/target/client.jar --host localhost --port 5555 --name Luis
java -jar client/target/client.jar --host localhost --port 5555 --name Sofi
```

## 9. Lista de verificación de red (para el rol A)

- [x] El `core` no importa nada de `java.net` ni de gráficos, salvo la capa `net` (verificado 22/12: solo `core.net`).
- [x] Cada `Message` tiene test de ida y vuelta (`MessageCodecRoundTripTest`, 18 tests, incluida una pasada por **todos** los `ErrorCode`) y el codec rechaza tipo desconocido, longitud inválida, frame truncado y payload corrupto (`MessageCodecRejectTest`, 9 tests).
- [x] El servidor jamás confía en coordenadas enviadas por el cliente (`MoveIntent` solo lleva máscara de dirección y secuencia; el `World` decide velocidad y colisión).
- [x] Hay límite de tamaño para mensajes: `Protocol.MAX_MESSAGE_BYTES = 64 KB`, aplicado y probado en `MessageCodec`.
- [x] Todos los `Socket` se cierran en `finally` o con `try-with-resources` (`ClientSession`, `GameServer.stop`, `ClientSocket`, `LaggySocket.close`).
- [x] El servidor sobrevive a que se desconecten los 3 clientes y acepta una nueva partida (tests de integración: héroe dormido, retiro, cierre de sala vacía y reapertura; `EmbeddedServerTest` y `ServerIntegrationTest`).
- [ ] Documentado en un diagrama de secuencia y de despliegue (fase 6).

## 10. Si el servidor vive en un VPS

Ver `10-vps-y-despliegue.md`: prueba de puertos del salón, `TCP_NODELAY`, timeouts, clave del servidor, systemd y modo local de respaldo. Los modos **Online y LAN**, y los campos nuevos de `Hello` y `ErrorMsg`, están en `13-modo-lan-y-online.md`. **Las salas múltiples, el saludo `Hello` (que reemplaza a `JoinRequest`) y los mensajes `QuickPlay`, `CreateRoom` y `JoinRoom` están en `15-salas-y-matchmaking.md`**, y el mapa generado viaja en `MatchStart` (ver `14`).
