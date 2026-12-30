# UML — Crystal Heist 2D

Diagramas en Mermaid (`.mmd`) + SVG y PNG exportados para el informe. Regla del repo:
**un diagrama que no coincide con el código cuenta como bug** — si una PR
cambia una clase pública, actualiza el `.mmd` correspondiente en la misma PR.

## Versiones

| Archivo | Diagrama | Fase |
|---|---|---|
| `01-casos-de-uso.mmd` | Casos de uso (**v2 final**, F5): v1 del núcleo del Extracción + los modos de entrada (solo, alojar, descubrimiento LAN), ajustes, mutador, esquiva (M9) y cierre de partida (premios/rango M8 y revancha) | F0, v2 final en F5 |
| `02-clases-dominio-f0.mmd` | Clases del dominio `core` + **mapas procedurales** + capa cliente (modo solo y red) + **cliente de red** + **servidor headless** (v18; F3 fase 8: F3 completo — cristales/`Inventory` y `EnergyCore` (fase 1), muerte/respawn (fase 2), `Guard` con patrón State (`GuardState`/`PatrolState`/`ChaseState`/`SearchState`), `PathFinder` (A*), `VisionSensor`, `PatrolRoute`, `GuardSpawner`, `Trap` (fase 3), jerarquía `Bonus` (4 subclases) y `BonusFactory` (fase 4), `ExtractionVictory` con cuenta final, robo y muerte súbita (fases 5-6), `RoomManager` multi-sala con `RoomCommand_RematchMsg` y `ServerConfig.maxRooms` (fase 7); cliente: `RoomMenuView`/`RoomMenuForm`, `FogOfWar`, `HeroEffects`, `NetSession` con 7 estados y `request*`, `SnapshotBuffer$InterpolatedGuard`). F4: v10 jugos (`MatchEffects` + piezas puras), v11 niebla con luces + `Minimap` + `EdgeArrow` + ajustes + LAN UDP, v12 Strategy de balance (`Features`/`Mutator`/`MatchRules`/`MatchOptions`), v13 M1 ruido + M2 sobrecarga, v14 M4 líder + M5 cristal mayor, v15 M8 premios (`AwardsComputer`/`AwardTitle`) + M9 esquiva, v16 M6 barriles (`ExplosiveBarrel`) + M7 (`Sabueso`/`Camera`), v17 cierra el checklist 16 §9 (`SfxMap`, `NoiseWaves`), v18 (F5) retira `MatchOptions` (record nunca cableado — el protocolo usa `SetMatchOptions` y `MatchStart` lleva sus campos aparte) y `RoomManager.liveConnections` (duplicado de `playersConnected`); `GameServer` siembra su `Random` con el reloj y `ServerMain` acepta `--seed` (regla 4); el límite de guardias alertados por cámara pasa a `GameConfig.CAMERA_ALERT_LIMIT` (regla 3) | F0, se actualiza cada fase |
| `03-estados-partida.mmd` | Estados de la partida (v2): Lobby → CuentaInicial → EnJuego → CuentaFinal → MuerteSubita → Fin → (revancha) Lobby (implementados en `Room` y `ExtractionVictory`) | F2, v2 en F3 fase 8 |
| `04-secuencia-tick.mmd` | Secuencia de un fotograma del modo solo: input → `LocalSession.advance` → `World.tick` → eventos → render (un solo hilo) | F1 |
| `05-despliegue.mmd` | Despliegue: Online (VPS systemd 24/7), LAN anfitrión embebido (IP manual), local — solo TCP 5555; el descubrimiento UDP es F4 (doc 13 §11) y no se representa | F2 |
| `06-secuencia-lobby-partida.mmd` | Secuencia lobby → partida: `Hello` → `HelloAccepted`/`RoomUpdate` → `ChooseClass`/`ReadyToggle` → countdown → `MatchStart` → `Snapshot`/`GameEventMsg` + `Ping`/`Pong` (el servidor manda, regla 1) | F2 |
| `07-secuencia-desconeccion.mmd` | Desconexión a mitad de partida: invitado caído → héroe dormido 30 s (`MatchSession.dormantSinceTick`); anfitrión cierra → `RoomManager.shutdown()` + `ErrorMsg(SERVIDOR_CERRADO)` | F2 |
| `08-secuencia-latencia.mmd` | Latencia e interpolación: `LaggySocket` (+100 ms/sentido, 5 % pérdida de `Snapshot`), `SnapshotBuffer` (dibuja t−100 ms interpolando), `HeroPrediction`, ping ruteado por el socket laggy | F2 |
| `09-estados-guardia.mmd` | Estados del guardia: Patrulla → Persecución → Búsqueda → Patrulla (`VisionSensor` con cono + brillo, timings del doc 05 §2). v2 (F4 fase 6) + nota F9 en el `.mmd`: el `Sabueso` comparte la máquina (hooks cambian el cómo detecta y sus números) y las `Camera` no son guardias | F3 fase 8, v2 en F4 |
| `10-secuencia-partida.mmd` | Secuencia de una partida de Extracción: lobby → `MatchStart` → tick con `EnergyCore`/cristales/depósitos → cuenta final/robo → `MatchEnd` → revancha | F3 fase 8 |
| `11-secuencia-salas.mmd` | Salas múltiples: `QuickPlay`/`CreateRoom`/`JoinRoom`/`ListRooms` → dos salas paralelas con `MatchEnd` disjunto → `Rematch` | F3 fase 8 |
| `12-estados-heroe.mmd` | Estados del héroe: Vivo → Muerto → Invulnerable → Vivo (muerte y respawn orquestados por `World`; RF-14..17) | F3 fase 8 |
| `13-clases-red-protocolo.mmd` | Clases de red/protocolo: `Protocol` (VERSION 9), `Message`/`MessageType` (26), `MessageCodec`, los records C↔S y S→C, `RoomInfo`/`RoomVisibility` (F3 fase 7), `Snapshot` (9 componentes: +`cameras[]` en V9) y `GameEventMsg`/`EventKind` (28) | F2, v16 en F4 fase 9 |
| `14-secuencia-disparar.mmd` | Secuencia: disparar (`ShootIntent` → cola de sala → `World.shoot` → `Projectile` DDA → `HeroDamaged`/`BlockDestroyed`) | F3 fase 8 |
| `15-actividad-partida.mmd` | Actividad (v1): flujo completo de una partida de Extracción — lobby → cuenta 3-2-1 → `MatchStart` → bucle de ticks (servidor autoritativo) → cuenta final con robo / límite de 8 min con muerte súbita → `MatchEnd` + premios → revancha. Fiel a `Room` y `ExtractionVictory` | F5 |

Todo el diagramado pedido en `docs/plan/02` sección 7 está completo (casos de
uso, clases, secuencias, estados, despliegue y actividad).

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

**Ojo con `02`**: Mermaid (v12) rechaza cualquier diagrama de más de 50 000
caracteres (`maxTextSize`, límite global de `mermaidAPI`) y exporta un SVG
casi vacío con el texto «Maximum text size in diagram exceeded». El v9 del
diagrama de clases supera ese límite, así que se exporta con un config
adicional que lo sube (y `--size` para el PNG):

```bash
# /tmp/opencode/mmdc-big-config.json  →  { "maxTextSize": 1000000 }
mmdc -i 02-clases-dominio-f0.mmd -o 02-clases-dominio-f0.svg \
  -p /tmp/opencode/mmdc-config.json -c /tmp/opencode/mmdc-big-config.json
mmdc -i 02-clases-dominio-f0.mmd -o 02-clases-dominio-f0.png \
  -p /tmp/opencode/mmdc-config.json -c /tmp/opencode/mmdc-big-config.json --size 2800
```
