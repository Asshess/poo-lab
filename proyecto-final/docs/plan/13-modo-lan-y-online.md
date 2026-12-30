# 13 — Modo LAN y Modo Online

> Decisión del equipo (29/11): el juego ofrece **dos formas de conectarse**.
> - **Online:** los 3 clientes se conectan al servidor del **VPS** (ver `10`).
> - **LAN:** uno de los jugadores **aloja** la partida en su propia laptop y los otros dos se unen por la red local.
>
> Es el mismo juego, el mismo protocolo y el mismo `GameServer`. Eso es lo que hace barato tener los dos.
>
> **Actualización (29/11):** el "código de sala" de este documento pasa a llamarse **clave del servidor** (`serverPassword`). Las salas múltiples, su código de 4 letras y el saludo `Hello` están en `15`. En LAN se usa el mismo `GameServer` con `maxRooms = 1` y una sala ya creada.

## 1. Idea de diseño en una imagen

```mermaid
flowchart TB
  subgraph Cliente[client.jar]
    M[Menú principal]
    M -->|Online| T1[ConnectionTarget<br/>VPS + clave del servidor]
    M -->|LAN: Alojar| H[EmbeddedServer<br/>arranca GameServer en esta PC]
    H --> T2[ConnectionTarget<br/>localhost]
    M -->|LAN: Unirse| B[LanDiscovery<br/>lista partidas / IP manual]
    B --> T3[ConnectionTarget<br/>IP del anfitrión]
  end
  T1 --> NC[NetworkClient]
  T2 --> NC
  T3 --> NC
  NC -->|mismo protocolo TCP| GS[(GameServer)]
```

- `GameServer` es **una sola clase**. `ServerMain` (VPS, sin ventana) y el botón "Alojar partida" (dentro del cliente) llaman al mismo `new GameServer(config).start()`.
- `NetworkClient` **no sabe** si habla con el VPS o con una laptop: recibe un `ConnectionTarget`. Esto es polimorfismo y bajo acoplamiento, y queda bonito en el UML.

## 2. Comparación de los dos modos

| | **Online (VPS)** | **LAN (anfitrión)** |
|---|---|---|
| Quién corre el servidor | VPS (systemd, 24/7) | La laptop de un jugador, mientras dura la partida |
| Latencia típica | 50 a 150 ms | 1 a 10 ms |
| Qué necesita la red | Que el **puerto saliente** del juego pase | Que las laptops **se vean entre sí** (sin aislamiento de clientes) |
| Clave del servidor | Opcional pero recomendada | No se usa |
| Salas | Varias, con código de 4 letras (ver `15`) | Una sola, ya creada |
| Cómo se encuentra el servidor | Nombre de host guardado en `client.properties` | Descubrimiento UDP automático o IP escrita a mano |
| Si falla | Cambiar a LAN, hotspot o modo local | Cambiar a Online o hotspot |
| Ventaja en la demo | Cualquier PC con internet puede jugar | Funciona sin internet |

> **Aviso importante sobre el salón:** muchas redes WiFi de universidades activan **aislamiento de clientes** (las laptops no pueden hablarse entre sí) y bloquean *broadcast*. Si es el caso, **LAN fallará aunque el código sea perfecto**, y Online será el modo fiable. Por eso hay que probar ambos en el salón antes del 17/12 (sección 8). Un **hotspot de teléfono** casi siempre permite LAN entre los dispositivos conectados.

## 3. Flujo de menús

```mermaid
stateDiagram-v2
  [*] --> Menu
  Menu --> Online: "Jugar online"
  Menu --> LanMenu: "Jugar en LAN"
  Menu --> Ajustes
  Online --> Conectando: servidor + sala
  LanMenu --> Alojar: "Alojar partida"
  LanMenu --> Unirse: "Unirse a partida"
  Alojar --> Conectando: arranca servidor local y se conecta a localhost
  Unirse --> Conectando: elige partida o escribe IP
  Conectando --> Lobby: HelloAccepted
  Conectando --> Menu: error con mensaje claro
  Lobby --> EnJuego
```

Pantallas mínimas:

| Pantalla | Contenido |
|---|---|
| **Online** | Servidor (lista: "Servidor del equipo" / "Otro"), puerto, clave del servidor (opcional), nombre, botón Conectar (después viene el menú de salas de `15`), estado ("Conectando…", "Sala llena", "Código incorrecto", "Versión distinta") |
| **LAN – Alojar** | Nombre, puerto (5555 por defecto), **tus direcciones IP** (para dictárselas a los demás), botón Alojar y luego "Esperando jugadores 1/3" |
| **LAN – Unirse** | Lista de partidas encontradas (nombre del anfitrión, jugadores x/3), botón Actualizar, campo "IP manual" + puerto |
| **Lobby** | Igual en los dos modos (clase, listo, modo de partida; solo el anfitrión configura) |

## 4. Código base (para el rol de red y el de cliente)

### 4.1 `ConnectionTarget` (en `core.net`)

```java
public record ConnectionTarget(Kind kind, String host, int port, String serverPassword) {
    public enum Kind { ONLINE, LAN_HOST, LAN_JOIN }

    public ConnectionTarget {
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Puerto inválido");
        serverPassword = serverPassword == null ? "" : serverPassword.trim();
    }
}
```

### 4.2 `EmbeddedServer` (en `client`, envuelve el mismo `GameServer`)

```java
public final class EmbeddedServer implements AutoCloseable {
    private GameServer server;

    public void start(int port, String serverPassword) throws IOException {
        server = new GameServer(ServerConfig.of(port, serverPassword));
        server.start();                // crea sus propios hilos (GameLoop, lectores)
    }

    public int playersConnected() { return server == null ? 0 : server.playersConnected(); }

    @Override public void close() { if (server != null) server.stop(); }
}
```

Reglas para que no cause problemas dentro del cliente:

1. **Hilos del servidor como `daemon`** (o `stop()` en `dispose()` de libGDX): cerrar la ventana no debe dejar un servidor huérfano.
2. **Solo el hilo `GameLoop` toca el `World`** (igual que en `04`). El hilo de render de libGDX **nunca** toca el `World` del servidor; el anfitrión recibe los snapshots como cualquier otro cliente, por `localhost`.
3. Escuchar en todas las interfaces (`0.0.0.0`), no solo en `localhost`, o los demás no podrán entrar.
4. Si el puerto está ocupado, mostrar "Puerto en uso" (captura de `BindException`) y no un error técnico.
5. Si el anfitrión cierra el juego, los demás reciben `ErrorMsg(SERVIDOR_CERRADO)` y vuelven al menú.

### 4.3 Mostrar las IP locales del anfitrión

```java
static List<String> localIpv4() throws SocketException {
    List<String> out = new ArrayList<>();
    for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
        if (!ni.isUp() || ni.isLoopback()) continue;
        for (InetAddress a : Collections.list(ni.getInetAddresses())) {
            if (a instanceof Inet4Address && a.isSiteLocalAddress()) {
                out.add(ni.getDisplayName() + ": " + a.getHostAddress());
            }
        }
    }
    return out;
}
```

> Si una laptop tiene VPN, VMware, WSL, Docker o similares, aparecerán **varias** direcciones. Muestren **todas** con el nombre del adaptador y que el anfitrión elija la de su WiFi (suele empezar por `192.168.` o `10.`). Es la causa número uno de "no me encuentra" en LAN.

### 4.4 Descubrimiento automático por UDP

Protocolo mínimo, texto plano con campos separados por `|` (no necesita la jerarquía `Message` del TCP):

| Mensaje | Dirección | Contenido |
|---|---|---|
| `CRYSTALHEIST\|DISCOVER\|1` | Cliente → *broadcast* al puerto 5556 | "¿Hay partidas? (versión 1)" |
| `CRYSTALHEIST\|OFFER\|1\|Ana\|5555\|1\|3` | Anfitrión → quien preguntó | nombre del anfitrión, puerto TCP, jugadores actuales, máximo |

**Anfitrión (responde):**

```java
public final class LanResponder implements Runnable, AutoCloseable {
    private final DatagramSocket socket;
    private final String hostName; private final int tcpPort;
    private final IntSupplier players;
    private volatile boolean running = true;

    public LanResponder(String hostName, int tcpPort, IntSupplier players) throws SocketException {
        this.hostName = hostName; this.tcpPort = tcpPort; this.players = players;
        this.socket = new DatagramSocket(null);
        this.socket.setReuseAddress(true);
        this.socket.bind(new InetSocketAddress(LanDiscovery.PORT));
    }

    @Override public void run() {
        byte[] buf = new byte[256];
        while (running) {
            try {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                socket.receive(p);
                String msg = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                if (msg.startsWith("CRYSTALHEIST|DISCOVER|" + LanDiscovery.VERSION)) {
                    byte[] reply = ("CRYSTALHEIST|OFFER|" + LanDiscovery.VERSION + "|" + hostName
                            + "|" + tcpPort + "|" + players.getAsInt() + "|3").getBytes(StandardCharsets.UTF_8);
                    socket.send(new DatagramPacket(reply, reply.length, p.getAddress(), p.getPort()));
                }
            } catch (IOException e) { if (running) { /* registrar y seguir */ } }
        }
    }

    @Override public void close() { running = false; socket.close(); }
}
```

**Cliente (busca durante ~1.5 s):**

```java
public static List<ServerOffer> scan() throws IOException {
    List<ServerOffer> found = new ArrayList<>();
    try (DatagramSocket s = new DatagramSocket()) {
        s.setBroadcast(true);
        s.setSoTimeout(300);
        byte[] req = ("CRYSTALHEIST|DISCOVER|" + VERSION).getBytes(StandardCharsets.UTF_8);

        // 255.255.255.255 solo sale por la interfaz por defecto: se envía también
        // al broadcast de cada interfaz activa.
        sendTo(s, req, InetAddress.getByName("255.255.255.255"));
        for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!ni.isUp() || ni.isLoopback()) continue;
            for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                if (ia.getBroadcast() != null) sendTo(s, req, ia.getBroadcast());
            }
        }

        long end = System.currentTimeMillis() + 1500;
        byte[] buf = new byte[256];
        while (System.currentTimeMillis() < end) {
            try {
                DatagramPacket p = new DatagramPacket(buf, buf.length);
                s.receive(p);
                ServerOffer.parse(new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8), p.getAddress())
                           .ifPresent(found::add);
            } catch (SocketTimeoutException ignored) { }
        }
    }
    return found;
}
```

Detalles que evitan bugs:

- Validar que el mensaje empiece por `CRYSTALHEIST` y que **cada campo exista y sea numérico donde corresponda** antes de crear el `ServerOffer` (si no, ignorarlo; nunca lanzar excepción por un UDP raro de la red).
- **Eliminar duplicados** (la misma partida puede responder por varias interfaces).
- El descubrimiento usa el puerto **UDP 5556**, el juego el **TCP 5555**. Son dos reglas de firewall distintas.
- **Siempre debe existir la ruta manual** (escribir IP y puerto). El descubrimiento es comodidad; si la red filtra *broadcast*, la IP manual salva la demo.

## 5. Cambios en el protocolo (ver `04`)

> Esta tabla es el diseño original de F2 (algunos nombres no se implementaron: `SALA_INCORRECTA`/`LOBBY_LLENO` nunca existieron; el protocolo de salas de F3 —implementado en fase 7, `VERSION 5`— está en `15` §6 con su nota de estado, y la tabla canónica del subconjunto F2 en `04` §4).

| Mensaje | Campo nuevo | Para qué |
|---|---|---|
| `Hello` (reemplaza a `JoinRequest`, ver `15`) | `protocolVersion`, `name`, `serverPassword` | Rechazar cliente desactualizado o clave incorrecta |
| `ErrorMsg` | códigos `VERSION_INCOMPATIBLE`, `SALA_INCORRECTA`, `LOBBY_LLENO`, `SERVIDOR_CERRADO` | Mensajes claros en el menú |
| `RoomUpdate` (antes `LobbyUpdate`) | `hostId` | Saber quién configura la partida (el primero en entrar) |
| `ConfigureMatch` | — | Solo se acepta si viene del anfitrión del lobby |

Reglas del servidor, **iguales en los dos modos** (así se prueba una vez):

1. Máximo 3 jugadores.
2. Se verifica la versión del protocolo y, si el servidor tiene clave, que coincida.
3. El **primer jugador** conectado es el anfitrión del lobby; si se va, el siguiente toma el rol.
4. El servidor sigue siendo autoritativo. El jugador que aloja **no tiene ventaja**: se conecta por `localhost` y usa los mismos mensajes que los demás (su ping es bajo, pero no puede hacer trampa).

## 6. Ajustes de sensación de juego según el modo

El mismo código se adapta a la latencia que mide:

| Parámetro | LAN (ping bajo) | Online (ping alto) |
|---|---|---|
| Retraso de interpolación | 100 ms | entre 100 y 200 ms, subiendo con el ping medido |
| Predicción del jugador local | Opcional | **Recomendada** (ver `04`, sección 5) |
| Indicador de ping | Visible, pero casi siempre verde | Visible y útil para diagnosticar |

Fórmula sencilla para el retraso de interpolación (en `ClientWorldView`):

```java
// ping suavizado con media móvil exponencial
float interpDelayMs = Math.max(100f, Math.min(200f, 50f + smoothedPingMs));
```

## 7. Configuración del cliente (`client.properties`, sin la IP en el repo)

```
# Se lee al iniciar. El nombre de host del VPS NO va hardcodeado en el código.
online.host=CAMBIAR-por-nombre-de-host
online.port=5555
online.serverPassword=
lan.port=5555
player.name=Jugador
```

- Con la IP o el nombre real, **no commitear** el archivo. Subir `client.properties.example` con valores de ejemplo y añadir `client.properties` al `.gitignore`.
- Si el archivo no existe, el menú Online pide servidor y puerto a mano.
- El **README** debe decir en menos de 10 líneas cómo se juega en cada modo.

## 8. Reglas de firewall de cada PC

La primera vez que alguien aloja, el sistema operativo preguntará si permite a Java recibir conexiones. **Hay que aceptar para redes privadas.**

```
# Windows: si el aviso no apareció o se negó, abrir PowerShell como administrador
New-NetFirewallRule -DisplayName "Crystal Heist TCP" -Direction Inbound -Protocol TCP -LocalPort 5555 -Action Allow -Profile Private
New-NetFirewallRule -DisplayName "Crystal Heist UDP" -Direction Inbound -Protocol UDP -LocalPort 5556 -Action Allow -Profile Private

# Linux con ufw
sudo ufw allow 5555/tcp
sudo ufw allow 5556/udp

# macOS: aceptar el cuadro de diálogo de "permitir conexiones entrantes" para Java
```

> Windows clasifica muchas redes WiFi como **Públicas** por defecto; con `-Profile Private` la regla no se aplicaría. Si es el caso, cambien el perfil de la red a Privada en Configuración o añadan `Public` a la regla **solo mientras dure la demo**, y quítenla después.

## 9. Pruebas de conectividad (hacerlas antes del 17/12)

### 9.1 Prueba de LAN entre dos laptops

```
# Laptop A (anfitrión): obtener su IP y esperar una conexión
ipconfig            # Windows
ip -4 addr          # Linux
nc -l 5555

# Laptop B: ¿ve a A?
ping IP_DE_A
nc -vz IP_DE_A 5555          # Linux/macOS
Test-NetConnection IP_DE_A -Port 5555   # Windows (PowerShell)
```

| Resultado | Interpretación |
|---|---|
| `ping` falla pero ambas tienen internet | Probable **aislamiento de clientes** en el WiFi: LAN no servirá en esa red; usar Online o hotspot |
| `ping` funciona y el puerto no | Firewall de la laptop A: aplicar sección 8 |
| Todo funciona pero el juego no lista partidas | *Broadcast* filtrado: usar **IP manual** |

### 9.2 Matriz de pruebas finales

| # | Escenario | Modo | Esperado |
|---|---|---|---|
| 1 | 3 ventanas en una PC | LAN (localhost) | Funciona sin red |
| 2 | 2 laptops por WiFi de casa + 1 ventana en el anfitrión | LAN | Descubrimiento o IP manual |
| 3 | 3 laptops por hotspot de teléfono | LAN | Funciona |
| 4 | 3 clientes desde casa | Online | Entra con el código |
| 5 | 3 laptops desde la red del salón | Online | Depende del puerto elegido en `10` |
| 6 | 3 laptops en la red del salón | LAN | Puede fallar por aislamiento; documentarlo |
| 7 | Clave del servidor incorrecta | Online | Mensaje "Clave incorrecta" |
| 8 | Cuarto cliente intenta entrar | Ambos | "Lobby lleno" |
| 9 | El anfitrión cierra la ventana | LAN | Los otros vuelven al menú con mensaje |
| 10 | Cliente de versión vieja | Ambos | "Versión incompatible" |

Anoten los resultados en `docs/playtests.md`.

## 10. UML que se agrega (para el rol que lleve diagramas)

| Diagrama | Qué muestra |
|---|---|
| Clases del cliente | `ConnectionTarget`, `NetworkClient`, `EmbeddedServer`, `LanResponder`, `LanDiscovery`, `ServerOffer` |
| Secuencia "Alojar y unirse en LAN" | Anfitrión → `EmbeddedServer.start` + `LanResponder`; cliente B → `scan` → `OFFER` → conectar TCP → `Hello` → `HelloAccepted` |
| Despliegue (versión 2) | Dos escenarios: Online (VPS) y LAN (anfitrión) con sus puertos TCP 5555 y UDP 5556 |

Secuencia lista para copiar:

```mermaid
sequenceDiagram
  participant A as Anfitrión (cliente + servidor)
  participant B as Cliente B
  A->>A: EmbeddedServer.start(5555)
  A->>A: LanResponder escucha UDP 5556
  B->>B: LanDiscovery.scan()
  B-->>A: DISCOVER (broadcast UDP)
  A-->>B: OFFER (nombre, puerto, jugadores)
  B->>A: TCP connect + Hello(versión, nombre, clave)
  A-->>B: HelloAccepted + RoomUpdate
```

## 11. Tareas nuevas en el plan (entran en `03`)

| # | Tarea | Sugerido | Fase | Hecho cuando |
|---|---|---|---|---|
| 2.12 | `GameServer` reutilizable: `start()`, `stop()`, `playersConnected()` y `ServerConfig` | P1 | F2 | El mismo código lo arranca `ServerMain` y un test |
| 2.13 | `EmbeddedServer` y botón "Alojar partida" con IP locales visibles | P1 + P3 | F2 | Una laptop aloja y otra se une por IP |
| 2.14 | Menú de modos y pantalla de conexión Online/LAN con errores claros | P3 | F2 | Los 5 mensajes de error se ven bien |
| 2.15 | Roles de lobby: anfitrión, `hostId`, `ConfigureMatch` restringido | P1 | F2 | Test de rechazo si no es anfitrión |
| 4.x | Descubrimiento UDP (`LanResponder` y `LanDiscovery.scan`) + lista de partidas | P1 | F4 (se puede adelantar) | Aparece la partida sin escribir IP |
| 5.x | Matriz de pruebas de la sección 9.2 completa | Todos | F5 | Tabla rellenada en `docs/playtests.md` |

**Orden recomendado:** primero online y LAN **por IP manual** (F2); el descubrimiento automático es comodidad y se hace después. Si falta tiempo, se recorta **el descubrimiento**, nunca la IP manual ni el modo online.

## 12. Checklist del doble modo

- [ ] El mismo `GameServer` arranca desde `ServerMain` (VPS) y desde el botón "Alojar"
- [ ] `NetworkClient` solo conoce un `ConnectionTarget`
- [ ] El anfitrión se conecta por `localhost` y no tiene privilegios
- [ ] Hilos del servidor embebido cerrados al salir del cliente
- [ ] Se muestran todas las IPv4 locales con el nombre del adaptador
- [ ] Existe la ruta manual (IP y puerto) en el menú LAN
- [ ] Descubrimiento UDP valida mensajes y descarta duplicados
- [ ] Versión de protocolo y clave del servidor verificadas en el servidor
- [ ] `client.properties` fuera del repo y `.example` incluido
- [ ] Reglas de firewall probadas en Windows y Linux (lo que use el equipo)
- [ ] Matriz de pruebas de la sección 9.2 rellenada
- [ ] README explica cada modo en menos de 10 líneas
