# Checkpoint — F2 fase 1: protocolo binario en `core.net`

Fecha: 22/12/2026. Rama `feat/F2-red-cliente-servidor` (commits `707f4cd`,
`361f4fd`, `78632c8`). DoD de la fase: `docs/PROMPT-F2.md` §5, fase 1.

## 1. Qué quedó funcionando y cómo se verificó

**Los 18 mensajes de F2 existen como `record` en `core.net` y viajan por
alambre binario** con framing `[int longitud][byte tipo][payload]`
(longitud = byte de tipo + payload, tope 64 KB, `DataOutputStream`/
`DataInputStream`, `ObjectOutputStream` prohibido). `Protocol.VERSION = 1`.

### Build y tests (medido, `mvn verify` completo)

- `mvn verify` → **exit 0** (log: `/tmp/opencode/ch-f1/verify-cierre-f2-1.log`):
  tests + SpotBugs + jacoco, los 4 módulos.
- **151 tests, 0 fallos**: core 115 · server 6 · client 30 (F1 cerró en 111;
  los +40 son 37 del protocolo — 17 ida y vuelta, 9 rechazo, 11 validador —
  y 3 de `Tile.code`/`fromCode`).
- Cobertura jacoco: **core 90,7 %** (F1: 90,9 %; el denominador crece con los
  `equals`/`hashCode`/`toString` que el compilador genera para ~27 records).
  Las clases nuevas de `net` están entre 93–100 % (`MessageCodec` 99 %,
  `HelloValidator` 100 %, `MoveIntent`/`Ping`/`Leave`/`MessageType` 100 %).
- SpotBugs: 0 bugs nuevos; la única exclusión de la fase es `MatchStart`
  (`EI_EXPOSE_REP`), justificada en `spotbugs-exclude.xml`: la cuadrícula es
  `byte[]` natural del alambre, el accessor de record es `final` y la zona
  solo se lee.

### Contraste DoD línea por línea (tabla §4 de PROMPT-F2 vs. `record`)

18/18 mensajes presentes en `core/src/main/java/ve/ucab/crystalheist/net/`
(verificado por grep de las declaraciones, 22/12) con los campos de la tabla:
`Hello(protocolVersion, name, serverPassword)`, `RoomUpdate(code, players[],
mapStyle, mode, state)`, `MatchStart(seed, mapStyle, cols, rows, grid, core,
spawns, zonas, hostId)`, `Snapshot(tick, heroes[], projectiles[])` en
décimas de casilla, `MoveIntent(mask, sequence)` con `NORTH_BIT`…`WEST_BIT`,
`ErrorMsg` con los 9 códigos (8 de F2 + `SALA_NO_EXISTE` reservado para F3).
`core` no importa `java.net` fuera de `net` (regla 04 §9, verificado).

### Recorrido en vivo (fuera de JUnit, con el mapa real `vault01`)

Demo `DemoProtocolo` (fuente:
`proyecto-final/docs/runbooks/demo-fase-1-protocolo/DemoProtocolo.java`), corriendo
contra `core/target/classes` con `MapLoader.loadVault01()`:

| Mensaje | Resultado medido |
|---|---|
| `MatchStart` con la cuadrícula real de vault01 (31×19) | **669 bytes** en el alambre (cuadrícula: 589 bytes); ida y vuelta OK |
| Cuadrícula reconstruida por el "cliente" | **589/589** casillas con el mismo código de tile |
| Bloques destructibles reconstruidos | **48/48** con HP = `GameConfig.CRATE_HP` (3) |
| `MoveIntent` (N+O, sec 7) | 13 bytes, ida y vuelta OK |
| `Snapshot` (3 héroes, 1 proyectil, tick 90) | 63 bytes, ida y vuelta OK |
| `GameEventMsg` `HERO_DAMAGED` (id 1, 25 de daño) | 14 bytes, OK |
| `GameEventMsg` `ABILITY_USED` (muro del Saboteador) | 11 bytes, OK |
| `Ping` / `Hello("Ana")` | 13 / 16 bytes, OK |
| `HelloValidator` | acepta `"Ana"`; versión 2 → rechaza `VERSION_INCOMPATIBLE` |

Esto cubre el DoD de la fase ("tests de ida y vuelta y de rechazo verdes,
`mvn verify` verde, docs 04/15 coherentes con el código") con el mapa real,
no solo con fixtures.

### Documentación (parte del DoD)

- `docs/plan/04` §4 **reescrito**: framing implementado, tabla canónica de
  los 18 mensajes de F2 con los campos reales de los `record`, codificación
  del mapa byte a byte (`Tile.code()`/`fromCode`), reglas de snapshot
  (posiciones absolutas, `short` en décimas de casilla, 20 Hz). Secuencia §6
  al flujo real de F2 (sala única, entrada automática, sin `QuickPlay`);
  checklist §9 actualizado (3/7 verificado, el resto es F2-F3).
- `docs/plan/15` §6: nota de alcance — en F2 no hay `QuickPlay`/`CreateRoom`/
  `JoinRoom`/`ListRooms`; `ConfigureMatch` reemplaza a `SetRoomOptions` (sin
  `mutator`); `Leave` reemplaza a `LeaveRoom`; `RoomUpdate` sin
  `visibility` y opciones planas.
- `docs/decisiones.md`: `protocolVersion = 1` fijado en F2.
- `AI-LOG.md`: fila de la fase.

## 2. Bugs encontrados

Ninguno en el protocolo. Los 2 fallos que el recorrido en vivo pilló fueron
de la demo, no del código: los índices de spawn de `WorldMap` son **1-based**
(1..3, no 0..2) y Java no hace narrowing `int`→`short` en invocación de
método (cast explícito). Ambos ya estaban documentados en el Javadoc de
`WorldMap` y en `AGENTS.md` respectivamente.

## 3. Qué debe hacer el usuario

Dar el OK para arrancar la **fase 2** (servidor headless: `ServerConfig`,
`GameServer`, `RoomManager`, `Room`, `MatchSession` + `GameLoop`, flujo de
lobby, desconexiones, tests de integración con 3 clientes falsos;
`docs/PROMPT-F2.md` §5 fase 2). Para verificarlo todo en local:

```
mvn -q verify        # 151 tests
```

## 4. Decisiones pendientes

Ninguna propia de esta fase. (Las decisiones de F2 quedaron cerradas en
`docs/PROMPT-F2.md` §2 el 10/12.)

## 5. SIN VERIFICAR

- Nada bloqueante. Lo que el DoD de la fase pide y **no** se hizo: correr la
  demo contra el jar empaquetado (en F2 `core` no empaqueta jar propio; el
  jar del servidor llega en la fase 2).
