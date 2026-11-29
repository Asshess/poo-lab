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

Cada mensaje: `[int longitud][byte tipo][payload]`.

### Cliente → Servidor

| Tipo | Campos | Uso |
|---|---|---|
| `Hello` (antes `JoinRequest`; ver `15`) | versión, nombre, clave del servidor | Entrar al servidor |
| `ChooseClass` | `HeroClass` | Elegir clase |
| `ReadyToggle` | boolean | Marcar listo |
| `ConfigureMatch` | modo, tiempo (solo anfitrión) | Modo Extracción/Supervivencia |
| `MoveIntent` | direcciones presionadas (bitmask), número de secuencia | Movimiento |
| `ShootIntent` | dirección | Disparo primario |
| `AbilityIntent` | dirección opcional | Habilidad |
| `Ping` | marca de tiempo | Medir latencia |
| `Leave` | — | Salir |

### Servidor → Cliente

| Tipo | Campos | Uso |
|---|---|---|
| `HelloAccepted` (antes `JoinAccepted`) | tu id | Respuesta |
| `RoomUpdate` (antes `LobbyUpdate`; ver `15`) | código, jugadores, clases, listos, opciones | Lobby de la sala |
| `MatchStart` | mapa, semilla, spawns, config | Inicio |
| `Snapshot` | tick, héroes, guardias, proyectiles, cristales, bonus, trampas, marcador | Estado (20 Hz) |
| `GameEventMsg` | evento (ver `02` sección 6) | Efectos y sonido |
| `MatchEnd` | ganador, estadísticas | Fin |
| `Pong` | eco | Latencia |
| `ErrorMsg` | código | Rechazos |

**Reglas de snapshot:** mandar **posiciones absolutas** (no deltas) para tolerar pérdidas de estado; comprimir posiciones a `short` en décimas de casilla si el tráfico molesta.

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

```mermaid
sequenceDiagram
  participant C as Cliente
  participant S as Servidor
  C->>S: Hello(versión, nombre, clave)
  S-->>C: HelloAccepted(id)
  C->>S: QuickPlay
  S-->>C: RoomJoined(código)
  S-->>C: RoomUpdate
  C->>S: ChooseClass(Tank)
  C->>S: ReadyToggle(true)
  S-->>C: RoomUpdate (todos)
  Note over S: 3 listos, cuenta 3-2-1
  S-->>C: MatchStart
  loop 30 Hz
    C->>S: MoveIntent / ShootIntent
    S-->>C: Snapshot (20 Hz) + GameEventMsg
  end
  S-->>C: MatchEnd(ganador)
```

## 7. Desconexiones y errores (aquí es donde se ve ingeniería real)

| Caso | Comportamiento esperado |
|---|---|
| Cliente se cierra de golpe | `IOException` capturada, se elimina su `ClientHandler`, su héroe queda "dormido" 30 s y luego sale |
| Mensaje con tipo desconocido o longitud absurda | `ProtocolException`, se cierra esa conexión, el servidor sigue |
| Un cuarto cliente intenta entrar | `LobbyFullException` → `ErrorMsg(LOBBY_LLENO)` |
| Servidor cae | El cliente muestra "Conexión perdida" y vuelve al menú |
| Cliente envía intenciones a ritmo exagerado | Límite de mensajes por segundo; se ignora el exceso |
| Cooldown manipulado | Imposible: el cooldown vive en el servidor |

## 8. Cómo probar la red sin sufrir

- **Modo 3 ventanas en una PC:** `server` + 3 `client` con `--name`. Ideal para desarrollar.
- **Latencia simulada:** un decorador `LaggySocket` o una cola con retraso en el cliente para probar con 150–250 ms y 5 % de pérdida de snapshots.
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

- [ ] El `core` no importa nada de `java.net` ni de gráficos, salvo la capa `net`.
- [ ] Cada `Message` tiene test de ida y vuelta.
- [ ] El servidor jamás confía en coordenadas enviadas por el cliente.
- [ ] Hay límite de tamaño para mensajes (por ejemplo 64 KB).
- [ ] Todos los `Socket` se cierran en `finally` o con `try-with-resources`.
- [ ] El servidor sobrevive a que se desconecten los 3 clientes y acepta una nueva partida.
- [ ] Documentado en un diagrama de secuencia y de despliegue.

## 10. Si el servidor vive en un VPS

Ver `10-vps-y-despliegue.md`: prueba de puertos del salón, `TCP_NODELAY`, timeouts, clave del servidor, systemd y modo local de respaldo. Los modos **Online y LAN**, y los campos nuevos de `Hello` y `ErrorMsg`, están en `13-modo-lan-y-online.md`. **Las salas múltiples, el saludo `Hello` (que reemplaza a `JoinRequest`) y los mensajes `QuickPlay`, `CreateRoom` y `JoinRoom` están en `15-salas-y-matchmaking.md`**, y el mapa generado viaja en `MatchStart` (ver `14`).
