# UML — Crystal Heist 2D

Diagramas en Mermaid (`.mmd`) + SVG y PNG exportados para el informe. Regla del repo:
**un diagrama que no coincide con el código cuenta como bug** — si una PR
cambia una clase pública, actualiza el `.mmd` correspondiente en la misma PR.

## Versiones

| Archivo | Diagrama | Fase |
|---|---|---|
| `01-casos-de-uso.mmd` | Casos de uso (v1; versión final en F5) | F0 |
| `02-clases-dominio-f0.mmd` | Clases del dominio `core` + **mapas procedurales** (v7: `MapGenerator`, `RuleBasedMapGenerator`, `FixedMapGenerator`, `MapValidator`, `MapRule` y las 8 reglas R1–R8, `MapStyle`, `GeneratedMap`, `MapGraph`, `ProtectedCells`, `MapTemplate`) + capa cliente (modo solo) + **cliente de red** (v8, F2 fase 5: `MainView` con Solo/Online-LAN/Alojar, `ConnectView`/`ConnectForm`, `ConnectionTarget` (record `core.net`, PUBLIC/LOCAL/OTHER), `EmbeddedServer`, `LaggySocket`, `OnlineView`, `NetSession`, `NetConnection`, `ClientSocket`, `SnapshotBuffer`, `HeroPrediction`, `CollisionGrid`, `LauncherConfig` con `--lag`, `DesktopLauncher`) **+ servidor headless** (`Room`, `MatchSession`, `GameLoop`, `RoomManager` con `shutdown()`/`playersConnected()`, `GameServer`, `ClientSession`, `ServerConfig`, `MessageRateLimiter`, `RoomCommand`, `Clock`/`SystemClock`) | F0, se actualiza cada fase |
| `03-estados-partida.mmd` | Estados de la partida: Lobby → CuentaInicial → EnJuego → CuentaFinal → Fin (implementados en `Room`, F2) | F2 |
| `04-secuencia-tick.mmd` | Secuencia de un fotograma del modo solo: input → `LocalSession.advance` → `World.tick` → eventos → render (un solo hilo) | F1 |
| `05-despliegue.mmd` | Despliegue: Online (VPS systemd 24/7), LAN anfitrión embebido (IP manual), local — solo TCP 5555; el descubrimiento UDP es F4 (doc 13 §11) y no se representa | F2 |
| `06-secuencia-lobby-partida.mmd` | Secuencia lobby → partida: `Hello` → `HelloAccepted`/`RoomUpdate` → `ChooseClass`/`ReadyToggle` → countdown → `MatchStart` → `Snapshot`/`GameEventMsg` + `Ping`/`Pong` (el servidor manda, regla 1) | F2 |
| `07-secuencia-desconeccion.mmd` | Desconexión a mitad de partida: invitado caído → héroe dormido 30 s (`MatchSession.dormantSinceTick`); anfitrión cierra → `RoomManager.shutdown()` + `ErrorMsg(SERVIDOR_CERRADO)` | F2 |
| `08-secuencia-latencia.mmd` | Latencia e interpolación: `LaggySocket` (+100 ms/sentido, 5 % pérdida de `Snapshot`), `SnapshotBuffer` (dibuja t−100 ms interpolando), `HeroPrediction`, ping ruteado por el socket laggy | F2 |

Faltan (según `docs/plan/02`, sección 7):

- Secuencia: disparar (`ShootIntent` → `Projectile` → `HeroDamaged`) — F3
- Secuencia: recolectar y depositar — F3
- Estados del guardia — F3
- Plantillas de issue y PR — ver issue 12 del doc 12

## Cómo exportar los SVG y PNG

Los diagramas se exportan en **SVG** (vectorial, se lee bien al hacer zoom) y en **PNG**.
El `mmdc` del sistema usa el Chromium de la caché de Puppeteer. El fichero
`-p` se asigna **plano** sobre `LaunchOptions` (no anidado bajo `puppeteer`),
y en este sandbox hace falta `--no-sandbox`:

```bash
# /tmp/opencode/mmdc-config.json
# { "args": ["--no-sandbox", "--disable-setuid-sandbox", "--disable-dev-shm-usage"] }
mmdc -i <archivo>.mmd -o <archivo>.svg -p /tmp/opencode/mmdc-config.json
mmdc -i <archivo>.mmd -o <archivo>.png -p /tmp/opencode/mmdc-config.json
```
