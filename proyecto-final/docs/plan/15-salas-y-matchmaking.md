# 15 — Salas múltiples y partida rápida (estilo Among Us)

> Decisión del equipo (29/11): el servidor online aloja **varias salas a la vez**. Se entra con un **código corto**, con **partida rápida** o desde una **lista de salas públicas**. Así otros equipos (o compañeros) se pueden encontrar en el mismo servidor sin coordinarse por fuera.
> Cada sala sigue siendo **una partida de 3 jugadores independientes** (cada quien contra todos; ver `01`). Lo que se agrega no es "equipos", es **un lugar donde encontrarse**.

## 1. Dos conceptos que no hay que mezclar

En `10` y `13` hablé de un "código de sala" que era en realidad una clave de acceso al servidor. Con salas múltiples se separan:

| Concepto | Qué es | Dónde se configura | Ejemplo |
|---|---|---|---|
| **Clave del servidor** (`serverPassword`) | Opcional. Evita que desconocidos de internet usen el VPS | `--password` al arrancar el servidor y campo en la pantalla Online | `--password CAMBIAME` |
| **Código de sala** (`roomCode`) | 4 letras que identifican **una sala**, se muestran grandes en el lobby y se dicen en voz alta | Lo genera el servidor al crear la sala | `KQTR` |

Para la demo de clase: pueden dejar la clave vacía y confiar en que el servidor solo está encendido ese rato (ver `10`, sección 7), o dársela a quien se quiera sumar.

## 2. Qué ve el jugador

```mermaid
stateDiagram-v2
  [*] --> Conexion: Online (servidor + clave)
  Conexion --> MenuSalas: Hello aceptado
  MenuSalas --> Sala: "Partida rápida"
  MenuSalas --> Sala: "Crear sala" (pública o privada)
  MenuSalas --> Sala: "Unirse con código"
  MenuSalas --> ListaSalas: "Salas públicas"
  ListaSalas --> Sala: elegir una
  ListaSalas --> MenuSalas: volver
  Sala --> Partida: todos listos
  Partida --> Sala: fin y revancha
  Sala --> MenuSalas: salir
```

| Pantalla | Contenido |
|---|---|
| **Menú de salas** | Tres botones (Partida rápida, Crear sala, Unirse) y un campo de 4 letras; las letras se aceptan en minúscula o mayúscula |
| **Crear sala** | Interruptor Pública / Privada |
| **Lista de salas públicas** | Código, jugadores x/3, estilo de mapa, estado (esperando / en partida); se refresca cada ~3 s; las salas en partida se ven pero no se pueden unir |
| **Sala (lobby)** | **Código enorme** y botón "copiar", 3 tarjetas de jugador (nombre, clase, listo), opciones del anfitrión (estilo de mapa, mutador), botón Listo, botón Salir |
| **Fin de partida** | Resultados y botones "Revancha" (misma sala) y "Salir" |

Detalles de comodidad que se notan:

- El color y el puesto (P1 arriba, P2 izquierda, P3 derecha) se asignan por **orden de llegada**; si alguien se va en el lobby, su puesto queda libre para el siguiente.
- "Revancha" vuelve a la sala con los mismos jugadores y **mapa nuevo** (o el mismo, si el anfitrión elige repetir la semilla; ver `14`).
- Si la sala se llena o cierra mientras se escribe el código, el mensaje es claro ("Sala llena", "Esa sala ya empezó", "No existe una sala con ese código").

## 3. Reglas de las salas

| Regla | Valor |
|---|---|
| Jugadores por sala | exactamente 3 para jugar (**configurable**: `minPlayersToStart` baja a 1 con un flag de desarrollo para probar solo) |
| Anfitrión | el primero que entra; si se va, pasa al siguiente por orden de llegada |
| Qué configura el anfitrión | estilo de mapa, mutador (ver `16`) y modo; **nadie más** |
| Inicio | cuando **los 3 están listos**: cuenta 3-2-1 y empieza (no hace falta botón de inicio) |
| Visibilidad | Pública (sale en la lista y la usa "Partida rápida") o Privada (solo con código) |
| Salas abiertas a la vez | `maxRooms` = **4** por defecto |
| Sala vacía | se cierra a los 10 s |
| Sala abierta sin actividad | se cierra a los 10 min |
| Jugador que se desconecta en el lobby | libera su puesto de inmediato |
| Jugador que se desconecta en partida | su héroe queda "dormido" 30 s y luego sale (ver `01`, ambigüedad 6); la partida sigue |
| Todos se van en partida | la partida se termina y la sala se cierra a los 10 s |

**Partida rápida:** busca la sala **pública abierta más antigua** con puesto libre; si no hay ninguna, crea una pública y espera. Así los primeros que pulsan el botón terminan juntos.

## 4. Códigos de sala

```java
private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ";   // sin I ni O (se confunden con 1 y 0)

static String newCode(Set<String> inUse, Random rnd) {
    String code;
    do {
        StringBuilder sb = new StringBuilder(4);
        for (int i = 0; i < 4; i++) sb.append(ALPHABET.charAt(rnd.nextInt(ALPHABET.length())));
        code = sb.toString();
    } while (inUse.contains(code));
    return code;
}
```

- 24⁴ = 331 776 códigos posibles; con 4 salas abiertas no hay colisiones prácticas, y el `do/while` las evita igual.
- Al comparar, el servidor pasa lo recibido a **mayúscula y sin espacios** (`" kqtr "` → `KQTR`).
- Usar un `Random` normal (no hace falta seguridad criptográfica: el código identifica una sala, no protege nada).

## 5. Arquitectura en el servidor

```mermaid
classDiagram
  class GameServer {
    -RoomManager rooms
    -ServerConfig config
    +start()
    +stop()
  }
  class RoomManager {
    -Map~String, Room~ rooms
    -int maxRooms
    +createRoom(Visibility v, ClientSession host) Room
    +joinByCode(String code, ClientSession c) Room
    +quickPlay(ClientSession c) Room
    +listPublic() List~RoomInfo~
    +closeIfEmpty(Room r)
  }
  class Room {
    -String code
    -Visibility visibility
    -RoomState state
    -List~ClientSession~ players
    -BlockingQueue~RoomCommand~ inbox
    +submit(RoomCommand c)
    +run()
  }
  class MatchSession {
    -World world
    -GameLoop loop
    +tick()
  }
  class ClientSession {
    -String name
    -Socket socket
    -Room room
    -BlockingQueue~Message~ outbox
  }
  class RoomState {
    <<enumeration>>
    OPEN
    COUNTDOWN
    IN_MATCH
    FINISHED
    CLOSED
  }
  GameServer o-- RoomManager
  RoomManager o-- Room
  Room o-- ClientSession
  Room --> MatchSession : crea al empezar
  Room --> RoomState
```

### La regla que evita casi todos los bugs de hilos: un hilo por sala

- **Cada `Room` tiene su propio hilo.** Ese hilo hace todo lo de la sala: atiende los comandos del lobby y, cuando empieza la partida, corre el `GameLoop` a 30 Hz sobre **su** `World`.
- Los hilos de lectura de cada cliente **no tocan la sala**: solo meten un `RoomCommand` en su `inbox` (cola concurrente) o responden cosas de antes de entrar a una sala.
- Así, el estado de una sala **solo lo modifica un hilo**; no hacen falta `synchronized` dentro de la sala.
- `RoomManager` es lo único compartido entre salas. Usa `ConcurrentHashMap` y **un solo candado** para las operaciones que deben ser atómicas (unirse a "la sala más antigua con puesto" sin que dos jugadores tomen el último puesto a la vez).

```java
// Esqueleto del hilo de la sala (referencia)
public void run() {
    while (state != RoomState.CLOSED) {
        switch (state) {
            case OPEN, FINISHED -> handleLobby(inbox.poll(100, TimeUnit.MILLISECONDS));
            case COUNTDOWN      -> tickCountdown();
            case IN_MATCH       -> runMatchLoop();      // 30 Hz hasta que termine la partida
            default             -> { }
        }
        closeIfAbandoned();
    }
}
```

### El servidor LAN es lo mismo, con un tope distinto

En modo LAN (ver `13`) el anfitrión arranca el **mismo** `GameServer` con `maxRooms = 1` y una sala creada de antemano: no hay menú de salas, solo se entra. Una sola implementación, dos configuraciones.

## 6. Cambios en el protocolo (reemplazan lo de `13`, sección 5)

> **Alcance de F2 (decidido 10/12, ver `docs/PROMPT-F2.md`):** en F2 el servidor tiene **una sola sala pre-creada** al arrancar (`maxRooms = 1`): no hay `QuickPlay`, `CreateRoom`, `JoinRoom`, `ListRooms`, `RoomList` ni `Rematch` (son F3, tareas 3.12–3.15). El jugador entra **automáticamente** al conectarse: `Hello` → `HelloAccepted` → `RoomJoined`, y el lobby usa `ChooseClass`, `ReadyToggle`, `ConfigureMatch` (reemplaza a `SetRoomOptions` en F2: sin `mutator`, que llega con `16`) y `Leave` (reemplaza a `LeaveRoom`). El `RoomUpdate` de F2 no lleva `visibility` (la sala única es pública) y sus opciones son planas: `mapStyle`, `mode`, `state`, `seed` (la semilla del próximo mapa, añadida en la fase 4; `Protocol.VERSION = 2`). Los campos exactos implementados están en `04` §4 (canónico para F2); esta sección es canónica para F3.

> **Estado implementado (F3 fase 7, `Protocol.VERSION = 5`):** de la tabla de diseño se implementaron `QuickPlay`, `CreateRoom(visibility)`, `JoinRoom(code)`, `ListRooms` → `RoomList` y `Rematch`. Dos desviaciones deliberadas (decisión 25/12 en `docs/decisiones.md`): **no** se implementó `LeaveRoom` —se conserva `Leave` de F2 para salir de la sala— ni `SetRoomOptions` —se conserva `ConfigureMatch`; el `mutator` llega con F4 (doc 16)—. `RoomUpdate` += `visibility` (en F2 la sala única era pública y no lo llevaba). `RoomInfo` viaja como `(code, players, maxPlayers, mapStyle, state)`: `maxPlayers` viaja para que el cliente no asuma el tope, y `joinable()` es deducida (`state == OPEN && players < maxPlayers`). Los 6 tipos van apéndiceados al final de `MessageType` (ordinales de F2 intactos); la tabla canónica del subconjunto F2 está en `04` §4.

> **Estado implementado (F4 fase 5, contrato V6, `Protocol.VERSION = 6`):** el `mutator` que este doc anunciaba para F4 llega como `SetMatchOptions(features, mutator)` (apéndice ordinal 24): solo el anfitrión y solo en lobby abierto; con el flag M3 (`mutators`) apagado la sala normaliza a `Mutator.NONE` antes de difundir. `HelloAccepted` += `devMode` (servidor arrancado con `--dev`: el anfitrión ve el panel de interruptores M1-M9 en el lobby; sin `--dev` solo se eligen mutador y estilo — doc 16 §2). `RoomUpdate` y `MatchStart` += `mutator` + `features` (máscara de 9 bits con `Features.mask()`/`fromMask()`; bits altos ignorados al leer). El estilo de mapa y el modo siguen en `ConfigureMatch`. Detalle completo del contrato en `04` §4.
>
> **Estado implementado (F4 fase 7, `Protocol.VERSION = 7`):** el snapshot cambia por M5 (doc 16 §M5): `SnapshotCrystal` += `kind` (1 = normal, 3 = mayor de la sobrecarga; el codec lo valida al decodificar) y el `carried` del `SnapshotHero` pasa a ser **unidades de peso** (suma de kinds: el cristal mayor cuenta 3, así el halo del cliente «brilla como tres» sin lógica extra). Con el flag `bigCrystal` apagado ambos campos quedan idénticos al V6 (juego exacto del PDF). Detalle en `04` §4/§5.

> **Estado implementado (F4 fase 8, `Protocol.VERSION = 8`):** un único mensaje nuevo por M9 (doc 16 §M9): `DashIntent` (apéndice ordinal 25, sin payload) — el cliente lo manda al pulsar Shift y el servidor valida todo antes de ejecutar (`World.dash`: interruptor `dash`, héroe vivo, clase ≠ Tanque, cooldown vencido), difundiendo `DASH_USED` solo si ejecutó. Con el flag `dash` apagado (default de `Features.DEFAULT` hasta playtest) el mensaje se ignora y el juego es el exacto del PDF. Los premios M8 no cambiaron el protocolo: `AWARDS_COMPUTED` ya viajaba definido desde V6; la fase 8 lo emite al cerrar la partida (gateado por `features.awards()`, justo antes del `MatchEnd`). Detalle en `04` §4.

> **Estado implementado (F4 fase 9, `Protocol.VERSION = 9`):** sin tipos nuevos (los 26 ordinales V8 quedan intactos). M6 (doc 16 §M6): el código de tile **4 = barril explosivo** entra en la cuadrícula de `MatchStart`; con `barrels` apagado (`Features.DEFAULT`) el servidor los convierte a bloques destructibles antes de anunciar el mapa, así el grid de una partida PDF-exacta nunca muestra un 4. M7 (doc 16 §M7): `SnapshotGuard` += `kind` al final (0 = común, 1 = sabueso; el codec rechaza `kind > 1`) y `Snapshot` += `cameras[]` como noveno componente (`SnapshotCamera(id, xTenths, yTenths, angleTenths)`, no se interpola); con `guardVariety` apagado la lista viaja vacía. Las cámaras nacen en el arranque de la partida (`Room` las siembra desde `WorldMap.cameraSpawns()` cuando el interruptor está prendido). Detalle en `04` §4/§5.

**Saludo (primer mensaje de toda conexión):**

| Mensaje | Campos | Uso |
|---|---|---|
| `Hello` (reemplaza a `JoinRequest`) | `protocolVersion`, `name`, `serverPassword` | Verificar versión, nombre y clave antes de cualquier otra cosa |

**Cliente → Servidor:**

| Mensaje | Campos | Uso |
|---|---|---|
| `QuickPlay` | — | Partida rápida |
| `CreateRoom` | `visibility` | Crear sala |
| `JoinRoom` | `code` | Unirse con código |
| `ListRooms` | — | Pedir la lista de públicas |
| `LeaveRoom` | — | Salir de la sala |
| `SetRoomOptions` | `style`, `mutator`, `mode` | Solo el anfitrión |
| `Rematch` | — | Volver al lobby tras la partida |

(`ChooseClass`, `ReadyToggle`, `MoveIntent`, etc. no cambian: ver `04`.)

**Servidor → Cliente:**

| Mensaje | Campos | Uso |
|---|---|---|
| `HelloAccepted` | `yourId` | Conexión aceptada |
| `RoomJoined` | `code`, `hostId`, `slot` | Entraste a una sala |
| `RoomUpdate` (reemplaza a `LobbyUpdate`) | `code`, `visibility`, `players[]`, `options`, `state` | Cualquier cambio en el lobby |
| `RoomList` | lista de `RoomInfo(code, players, style, state)` | Respuesta a `ListRooms` |
| `ErrorMsg` | código | Ver abajo |

**Códigos de error nuevos:** `VERSION_INCOMPATIBLE`, `CLAVE_INCORRECTA`, `NOMBRE_INVALIDO`, `SERVIDOR_LLENO`, `SALA_NO_EXISTE`, `SALA_LLENA`, `SALA_EN_PARTIDA`, `NO_ERES_ANFITRION`, `DEMASIADAS_SOLICITUDES`, `SERVIDOR_CERRADO` (fase 5: cierre del servidor embebido o apagado del servidor).

```mermaid
sequenceDiagram
  participant A as Cliente A
  participant S as Servidor
  participant B as Cliente B
  A->>S: Hello(versión, nombre, clave)
  S-->>A: HelloAccepted
  A->>S: QuickPlay
  Note over S: no hay sala pública → crea KQTR
  S-->>A: RoomJoined(KQTR, host=A, slot 1)
  B->>S: Hello(...)
  S-->>B: HelloAccepted
  B->>S: QuickPlay
  Note over S: KQTR abierta con puesto libre
  S-->>B: RoomJoined(KQTR, host=A, slot 2)
  S-->>A: RoomUpdate(KQTR, 2 jugadores)
```

## 7. Validaciones y límites (para que un solo mal cliente no tumbe el VPS)

| Qué | Regla |
|---|---|
| Nombre | 1 a 16 caracteres, letras, números, espacio, `_` y `-`; se recorta y se rechazan caracteres de control |
| Conexiones totales | tope (por ejemplo 16) → `SERVIDOR_LLENO` |
| Conexiones por IP | tope (por ejemplo 6) |
| Crear sala | 1 cada 5 s por conexión; `maxRooms` ocupado → `SERVIDOR_LLENO` |
| Mensajes por segundo | tope por conexión (ya en `04`) |
| Tamaño de mensaje | máximo 64 KB (ya en `04`) |
| `Hello` | si no llega en **5 s**, se cierra la conexión |
| Comandos de anfitrión | `SetRoomOptions` de quien no es anfitrión → `NO_ERES_ANFITRION` |

## 8. Cuánto aguanta el VPS (estimación, **hay que medirla**)

Cálculo de orden de magnitud para decidir `maxRooms`:

| Recurso | Estimación | Cómo comprobarlo |
|---|---|---|
| Tráfico por jugador | un snapshot de ~1 KB a 20 Hz ≈ 20 KB/s | Medir bytes enviados en una partida real |
| Tráfico con 4 salas llenas | ≈ 12 jugadores × 20 KB/s ≈ 240 KB/s | Sumar con 12 clientes falsos |
| CPU | 4 hilos de 30 Hz con mundo pequeño: muy baja | `htop` durante una prueba con 4 salas |
| Memoria | `-Xmx256m` debería bastar | `systemctl status` y `jcmd` durante la prueba |

> Las cifras de la tabla son **estimaciones mías, no mediciones**. La prueba de carga (12 clientes falsos en 4 salas durante 5 minutos) es una tarea explícita del plan (4.w, sección 10) y se anota en `docs/playtests.md`.

## 9. Pruebas

```
RoomManager (unitarias):
  - crear sala devuelve un código de 4 letras sin I ni O
  - dos salas nunca comparten código (1000 creaciones con un Random fijo)
  - unirse por código acepta minúsculas y espacios
  - sala llena → SALA_LLENA; sala en partida → SALA_EN_PARTIDA; código inexistente → SALA_NO_EXISTE
  - partida rápida elige la sala pública abierta más antigua con puesto
  - partida rápida con todas llenas crea otra; con maxRooms alcanzado → SERVIDOR_LLENO
  - las privadas NO aparecen en listPublic ni las usa quickPlay
  - el anfitrión que se va transfiere el rol al siguiente por orden de llegada
  - sala vacía se cierra a los 10 s (reloj inyectado, sin sleep)
  - dos jugadores intentando tomar el último puesto a la vez: solo uno entra (prueba con hilos)

Integración (sockets reales, sin gráficos):
  - 6 clientes falsos en 2 salas terminan sus partidas sin mezclarse
  - un cliente que se cae a mitad de partida no afecta a la otra sala
  - Hello con versión vieja, clave incorrecta o nombre inválido → error correcto y cierre
  - 12 clientes falsos en 4 salas durante 5 minutos: sin excepciones y con el tráfico medido
```

## 10. Calendario y reparto

Regla de oro: **primero una sala, después varias.** La abstracción `Room` existe desde F2 (la usa también LAN); multiplicarla es un cambio pequeño.

| # | Tarea | Sugerido | Fase | Tamaño | Hecho cuando |
|---|---|---|---|---|---|
| 2.20 | `Room`, `RoomState` y `RoomManager` con `maxRooms = 1`; el servidor y el modo LAN ya usan esa estructura | P1 | F2 | M | Una partida completa pasa por `Room` |
| 3.12 | `Hello` con versión, nombre y clave; códigos de error | P1 | F3 | S | Tests de rechazo en verde |
| 3.13 | Códigos de sala, `CreateRoom`, `JoinRoom`, `maxRooms` mayor que 1 | P1 | F3 | M | 2 partidas simultáneas sin mezclarse |
| 3.14 | `QuickPlay` y `ListRooms` | P1 | F3 | S | Pruebas de partida rápida en verde |
| 3.15 | Pantallas: menú de salas, lobby con código grande, lista de públicas | P3 | F3 a F4 | M | Se puede jugar sin tocar archivos |
| 4.w | Prueba de carga con 12 clientes falsos y medición en el VPS | P1 | F4 | S | Tabla de la sección 8 con números reales |
| 4.v | Kick del anfitrión, "copiar código" y revancha | P1 + P3 | F4 | S | Funciona en el lobby |

**Orden de recorte** si falta tiempo (de lo primero que se sacrifica a lo último):

1. Lista de salas públicas (se puede jugar solo con partida rápida y código)
2. Kick del anfitrión
3. Partida rápida (queda crear y unirse por código)
4. **No se recorta:** crear sala, unirse por código, una partida por sala, validaciones de `Hello`

## 11. Riesgos

| Riesgo | Mitigación |
|---|---|
| Más hilos y más casos de prueba | Un hilo por sala y `maxRooms = 4`; pruebas de integración con 2 y 4 salas |
| Salas "zombi" que nunca se cierran | Temporizadores de sala vacía (10 s) y sala inactiva (10 min), con prueba |
| Carrera al ocupar el último puesto | Un solo candado en `RoomManager` y prueba con hilos |
| Un cliente roto se queda esperando eternamente | Tiempo máximo para `Hello` y ping/timeout (ver `10`, sección 5) |
| Demasiado alcance antes del 12/12 | Compuerta: las tareas 3.13 a 3.15 empiezan **solo si** una partida completa en una sola sala ya funciona de punta a punta |

## 12. Checklist

- [ ] `Room` existe desde F2 y la usan Online y LAN
- [ ] Clave del servidor y código de sala son conceptos separados en el código y en la interfaz
- [ ] Un hilo por sala; nadie toca el `World` de una sala desde otro hilo
- [ ] Códigos de 4 letras sin I ni O, únicos y tolerantes a mayúsculas y espacios
- [ ] Partida rápida elige la sala pública abierta más antigua
- [ ] Límites de conexiones, nombre, creación de salas y tiempo de `Hello`
- [ ] 6 clientes falsos en 2 salas terminan sin mezclarse (test automático)
- [ ] Prueba de carga con 12 clientes anotada en `docs/playtests.md`
- [ ] UML de `RoomManager`, `Room`, `MatchSession`, `ClientSession` y secuencia de partida rápida
