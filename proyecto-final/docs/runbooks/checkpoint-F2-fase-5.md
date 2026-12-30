# Checkpoint — F2 fase 5: endurecimiento, LAN embebida y VPS

Fecha: 24-25/12/2026. Rama `feat/F2-red-cliente-servidor` (base `a3ac2a2`,
checkpoint fase 4). DoD de la fase: `docs/PROMPT-F2.md` §5 líneas 144-151.
**Estado: código, LAN embebida y VPS cerrados y verificados en vivo. Pendiente
solo la LAN real entre dos laptops (la prueba la hace el usuario).**

## 1. Qué quedó funcionando y cómo lo verifiqué

**El cliente puede alojar la partida (servidor embebido), conectarse por un menú
Online/LAN con tres destinos, y todo el transporte tiene endurecimiento
(timeouts, keep-alive, rate-limit, ping/pong) más un modo `--lag 200` para
probar latencia y pérdida.** `Protocol.VERSION = 3` (nuevo
`ErrorCode.SERVIDOR_CERRADO`).

### Build y tests (medido, `mvn verify`)

- `mvn verify` → **EXIT 0**:
  - **core: 157 tests** (fase 4: 149; +8),
  - **server: 35 tests** (fase 4: 30; +5),
  - **client: 120 tests** (fase 4: 90; +30),
  - **total: 312 tests, 0 fallos, 0 errores, 0 skipped**.
- **SpotBugs: 0 bugs** (una exclusión nueva justificada: `EI_EXPOSE_REP2` en
  `LaggySocket`).

### Archivos de la fase

- **core**: `net/ConnectionTarget` (record `PUBLIC/LOCAL/OTHER`),
  `ErrorCode.SERVIDOR_CERRADO`, `Protocol.VERSION = 3`,
  `MessageCodecRoundTripTest` (+`ConnectionTargetTest`).
- **server**: `RoomManager` (`shuttingDown`, `playersConnected()`, `shutdown()`
  que ordena sesiones y envía `ErrorMsg(SERVIDOR_CERRADO)`), `GameServer`
  (`playersConnected()`, `stop()`→shutdown, cierre del socket si el bind falla),
  `FakeClient.readWithin`, `ServerIntegrationTest` (+5 tests).
- **client**: `ClientSocket.setKeepAlive(true)` y `routePingsThrough()`,
  `LaggySocket` (100 ms por sentido con `DelayQueue`, 5 % de `Snapshot`
  perdido con semilla `lagMillis * 7919 + 17`), `NetSession.connect(host, port,
  name, password, lagMillis)` y `connect(ConnectionTarget, ...)`,
  `LauncherConfig` (`--lag`, alias `online.host`/`online.port`/`lan.port`/
  `online.serverPassword`/`player.name`, `isHost()`, `withConnection()`,
  `connectionTarget()`), `ConnectForm` + `ConnectView` (destino, host, puerto,
  clave, validación y error), `EmbeddedServer` (envuelve `GameServer`, hilo de
  arranque, `localIpv4()` sin puentes virtuales y con físicas primero, shutdown
  hook), `MainView` (3 opciones, `--mode host`, errores de hospedaje claros),
  `OnlineView` (panel de alojamiento, `LAG` en el HUD, textos ASCII),
  `DesktopLauncher` (tope de 60 FPS, `windowConfig()`), `client/pom.xml`
  (dependencia `server` para `EmbeddedServer`, excepción documentada).
  Tests nuevos/ampliados: `ConnectionTargetTest`, `LaggySocketTest`,
  `ConnectFormTest`, `EmbeddedServerTest`, `DesktopLauncherTest`,
  `LauncherConfigTest`, `MainViewTest`, `NetSessionTest`.
- **deploy**: `deploy.sh` (chmod +x; `VPS_HOST` del entorno, `--no-build`,
  `scp` + `sudo install/chown/systemctl restart`) y
  `deploy/crystalheist.service` (usuario `crystal`, `--port 5555 --password
  CAMBIAME`, `Restart=on-failure`, endurecimiento básico).
- **docs**: `client.properties.example` reescrito, `README.md`, `docs/plan/02`,
  `04` (v3 + §8 LaggySocket), `15`, `AGENTS.md`, `docs/uml/02-*` v8 (`.mmd`,
  `.svg`, `.png`), `docs/decisiones.md`, `AI-LOG.md`.

### Verificación en vivo (Xvfb `:95`, 3 ventanas 768×448, `run-livecheck.sh all`)

Resultado: **`LIVECHECK FASE 5: TODO OK`** (exit 0). Cifras reales:

| Escenario | Qué se comprobó | Resultado |
|---|---|---|
| MENU | 3 opciones del menú, pantalla Conectar (PÚBLICO/LOCAL/OTRO, CONECTAR), puerto vacío → «Puerto inválido (1-65535)», OTRO con host editable (`127.0.0.1`), ESC cierra | 11/11 OK |
| HOST | «Alojar partida» desde el menú: log `servidor embebido escuchando en el puerto 5555`, puerto 5555 a la escucha, panel `Aloja LAN · puerto 5555 · 1/3 jugadores` con IP local (sin `br-`), 2 clientes a `127.0.0.1:5555` → `3/3 jugadores`; partida de 3 (sala QREK, semilla 6159890029966296765, LABERINTO, 1 intento, sin respaldo); pixel scan del mapa **932/934 = 99,79 %** (las 2 celdas que tapa el HUD); movimiento de Luis/Sofi **1019/1073/417 px** cambiados; cierre del anfitrión con SIGTERM → **«El anfitrión cerró la partida»** en ambos invitados | todo OK |
| LAG | Servidor suelto + Ana con `--lag 200`: HUD **LAG 200 ms**, **PING 201 ms** (el Ping atraviesa `LaggySocket`), los 3 entran y juegan | todo OK |
| ERRORS | Puerto 5558 ocupado → **«Puerto en uso»**; clave mala contra servidor con clave → **«Clave incorrecta»** | todo OK |

- Galería local: `docs/runbooks/demo-f2-fase-5/capturas/galeria.html`
  (13 capturas, `map-host.txt`).
- **Limpieza**: el script mata clientes, servidor y `Xvfb :95` al terminar (no
  quedan procesos).

### Consumo de CPU (medido con los 3 clientes jugando)

| Momento | CPU por cliente Java | Tctl (CPU) |
|---|---|---|
| Antes (sin tope de FPS) | **360–480 %** cada uno (~11 núcleos los 3) | **88,0 °C** |
| Después (`setForegroundFPS(60)`, `setIdleFPS(15)`) | **22–26 %** cada uno | **≤ 66,4 °C** |

Causa: con Xvfb/GL por software no hay vsync y libGDX corría el render sin
límite; en una máquina con GPU real el vsync ya lo limitaba, pero el tope de 60
FPS lo garantiza también sin vsync (y es lo correcto para la lógica a 30 Hz).
Aparte hubo un proceso ajeno al proyecto, `/usr/local/bin/openrgb`, al 97 % de
CPU durante 33 min (arrancado desde KDE por el usuario); se le avisó y el
usuario lo cerró.

### Verificación en vivo contra el VPS (`run-vpscheck.sh`, 25/12/2026)

Resultado: **`VPSCHECK FASE 5: TODO OK`** (exit 0). Cifras reales:

> `<vps-ip>` es la IP real del VPS (alias `vps` en `~/.ssh/config`); por la regla
> de `AGENTS.md` no se versiona, así que las evidencias y este runbook la dejan
> como placeholder. La clave (`--password`) vive en el unit del VPS y tampoco se
> versiona.

| Comprobación | Resultado |
|---|---|
| `systemctl is-active crystalheist` | `active` (PID 21910, usuario `crystal`, JRE 21, puerto 5555) |
| `journalctl -u crystalheist` | sin excepciones; «Crystal Heist escuchando en el puerto 5555» |
| `ping -c 20` al VPS (Tailscale `<vps-ip>`) | **20/20 recibidos, 0 % pérdida**, rtt 39,9/40,1/40,5 ms (min/avg/max) |
| 3 clientes por `<vps-ip>:5555` | lobby con código de sala, 3/3, **partida empezó** (sala BWUX, semilla 3566692783517656797, LABERINTO, 4 intentos) |
| Mapa verificado por pixel scan (3 clientes) | **929/934 = 99,46 %** (Ana 100 %, Luis 99,0 %, Sofi 99,4 %; las celdas que no clasifican/que tapa el HUD) |
| Movimiento en la partida remota | Luis **1072 px**, Sofi **1080 px** cambiados (mínimo 300) |
| HUD del cliente (OCR, texto invertido+binarizado) | **PING 40 ms** (coincide con el ping medido) |

- Evidencias: `capturas/13-vps-systemctl.txt`, `14-vps-journal.txt`,
  `15-vps-ping.txt`, `16/17/17b/17c-vps-*.png`, `18-vps-partida.txt`,
  `map-vps.txt` (mapa regenerado por semilla) y la galería
  `capturas/galeria.html` (sección VPS).
- **Hallazgo (red Tailscale, no bug del servidor):** tras un `kill -9` de un
  cliente sobre Tailscale, la sala quedó con *asientos fantasma* (3 jugadores
  desconectados pero no liberados) y un cliente nuevo quedaba en espera sin
  código de sala. En local (loopback) el mismo corte abrupto sí se limpia: la
  sala se vacía, cierra y reabre con código nuevo. Se resolvió reiniciando el
  servicio (`sudo systemctl restart crystalheist`, lo hizo el usuario). El
  script de verificación usa `kill -9` al terminar, así que si vuelve a quedar
  una sala atascada en el VPS hay que reiniciar el servicio o esperar el cierre
  por inactividad.
- `ufw` del VPS solo permite 5555/tcp (probado desde fuera: otros puertos
  bloqueados), por lo que no se pudo verificar una instancia de prueba en otro
  puerto; la verificación se hizo contra la sala real del servicio.

## 2. Bugs encontrados y desviaciones (arreglados en la fase)

| Bug / desviación | Síntoma | Causa | Fix y regresión |
|---|---|---|---|
| Glifos fuera de Latin-1 en la UI | `★`, `—`, `…` y flechas `↑↓←→` salían como cuadros en tarjetas, botón y ayuda de `ConnectView`/`OnlineView` | La `BitmapFont` por defecto de libGDX solo trae Latin-1 | Textos en ASCII: `(anfitrión)`, `-`, `...`, ayuda en palabras; verificado por OCR en capturas |
| `localIpv4()` tapaba la IP WiFi | El panel de alojamiento mostraba primero `br-1720…`, `br-8cc…` (puentes Docker) y la IP real no aparecía entre las 3 primeras | Se listaban todas las interfaces | Filtra `docker*`/`br-*`/`veth*`/`virbr*`/`vmnet*`/`vboxnet*` y ordena físicas (`en*`/`eth*`/`wl*`) primero; test `localIpv4OmiteLoopbackIPv6YPuentesVirtualesYOrdenaFisicasPrimero` + `clasificaAdaptadoresFisicosYPuentesVirtuales` |
| Cierre brusco del anfitrión sin aviso | Si el proceso del anfitrión muere (`kill`, cierre de ventana sin `dispose`), los invitados no recibían `SERVIDOR_CERRADO` | Solo `dispose()` llamaba a `EmbeddedServer.close()` | Shutdown hook en `start()` (se quita en `close()`), `close()` con `AtomicBoolean` idempotente; verificado con SIGTERM en vivo (`09-host-closed.png`) y en `EmbeddedServerTest` |
| `--lag 200` medía ~100 ms | El HUD mostraba `PING 101 ms` con RTT 200 ms | El hilo de ping de `ClientSocket` escribía directo al socket real, esquivando el `LaggySocket` (solo la vuelta tenía 100 ms) | `ClientSocket.routePingsThrough(laggy)` en `NetSession.connect` con lag; `EmbeddedServerTest.laPartidaSigueConLatenciaDe200MsYPerdidaDeSnapshots` exige ping 150–450 ms; en vivo **201 ms** |
| CPU en Xvfb | 3 clientes a 360–480 % y 88 °C | Render sin tope al no haber vsync | `DesktopLauncher.windowConfig()` con `setForegroundFPS(60)` y `setIdleFPS(15)`; test `DesktopLauncherTest` con reflexión sobre la configuración |
| `client → server` | — | `EmbeddedServer` (pedido por PROMPT-F2 §5 y doc 13 §4.2) envuelve `server.GameServer` | Dependencia `server` en `client/pom.xml` como única excepción; documentada en `AGENTS.md`, `docs/plan/02` y `decisiones.md` (**✅ aprobada por el usuario 25/12/2026**, opción A) |

**Sobre el protocolo**: `ErrorCode.SERVIDOR_CERRADO` y `Protocol.VERSION = 3`
es un cambio de protocolo que AGENTS.md manda preguntar; PROMPT-F2 §5 pide
"cierre limpio con mensaje claro" al cerrar el anfitrión/servidor, y se anotó
en `docs/decisiones.md`, `04` §4 y `15` §6.

## 3. SIN VERIFICAR

- **LAN real entre dos laptops** con WiFi/switch y `ufw` del anfitrión: **SIN
  VERIFICAR** (en esta máquina la verificación fue loopback `127.0.0.1`; el
  panel muestra `enp14s0: 192.168.0.88` y bindea en `0.0.0.0`). La prueba la
  hace el usuario (ver §4.4).
- **Clave real del servidor VPS** (`--password CAMBIAME` en la plantilla): la
  eligió el usuario y vive en `/etc/systemd/system/crystalheist.service` del
  VPS; no se versiona ni se pega en el chat.
- **Clave del hospedaje LAN**: "Alojar partida" usa la clave de arranque
  (`--key`/`key`, vacía por defecto); en vivo se probó sin clave. Si se arranca
  con `--key`, el anfitrión la envía solo; SIN VERIFICAR en vivo ese caso
  (cubierto por `EmbeddedServerTest` con `""`).
- **Pantalla de pausa/cierre dentro de la partida**: en partida ESC pausa; no
  hay tecla para salir al menú/cerrar sesión desde el HUD (se cierra la
  ventana). F3 puede añadir "salir al menú" si se quiere.
- **UML** exportado con `mmdc` (`.mmd` → `.svg` y `.png`); sin validador de UML
  aparte.

## 4. Lo que debe hacer el usuario

### 4.1 Valorar y dar OK a lo pendiente de confirmación — RESUELTO

- **✅ Excepción `client → server`** (dependencia `server` en `client/pom.xml`
  solo para `EmbeddedServer`, exigido por PROMPT-F2 §5 y doc 13 §4.2):
  **aprobada por el usuario el 25/12/2026 (opción A).** Queda documentada en
  `AGENTS.md`, `docs/plan/02` y `docs/decisiones.md` como excepción consciente:
  el enunciado pide que el cliente aloje, `server` es headless y sin libGDX (no
  hay contaminación gráfica) y no hay ciclo de dependencias. No se movió a
  reflexión/subprocess (opción B) ni se renunció al botón (opción C).

### 4.2 VPS: comandos con sudo (EJECUTADOS por el usuario, 25/12/2026)

El usuario eligió una clave real para `--password` (no se pega en el chat ni se
versiona) y ejecutó los comandos con sudo: JRE 21 headless, usuario `crystal`,
`/opt/crystalheist`, unit `crystalheist` (puerto 5555, `Restart=on-failure`,
`NoNewPrivileges`, `PrivateTmp`, `ProtectSystem=strict`, `ProtectHome`),
`ufw allow 5555/tcp`. Yo desplegué con `deploy.sh` (scp del `server.jar` +
`sudo install` + `systemctl restart`) y verifiqué con `run-vpscheck.sh`
(ver §1, «Verificación en vivo contra el VPS»).

Comandos de referencia (por si hay que reinstalar el servicio):

```
ssh vps
sudo apt-get update && sudo apt-get install -y openjdk-21-jre-headless
sudo useradd --system --home-dir /opt/crystalheist --shell /usr/sbin/nologin crystal
sudo mkdir -p /opt/crystalheist
sudo chown crystal:crystal /opt/crystalheist
# sustituye CLAVE_REAL por la clave elegida:
sudo tee /etc/systemd/system/crystalheist.service >/dev/null <<'UNIT'
[Unit]
Description=Crystal Heist 2D game server
After=network-online.target
Wants=network-online.target

[Service]
User=crystal
WorkingDirectory=/opt/crystalheist
ExecStart=/usr/bin/java -Xms128m -Xmx256m -jar /opt/crystalheist/server.jar --port 5555 --password CLAVE_REAL
Restart=on-failure
RestartSec=3
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=true

[Install]
WantedBy=multi-user.target
UNIT
# (reemplaza CLAVE_REAL dentro del archivo:
#  sudo sed -i 's/CLAVE_REAL/la-clave-real/' /etc/systemd/system/crystalheist.service)
sudo systemctl daemon-reload
sudo systemctl enable --now crystalheist
sudo systemctl status --no-pager crystalheist
sudo ufw allow 5555/tcp
sudo ufw status
exit
```

Despliegue desde esta máquina (recompila, sube el jar y reinicia):

```
VPS_HOST=<vps-ip> bash deploy.sh
```

Verificación completa contra el VPS (3 clientes, capturas, mapa, ping):

```
KEY=$(ssh vps "sed -nE 's/.*--password ([^ ]+).*/\1/p' /etc/systemd/system/crystalheist.service" | tr -d '\r\n')
VPS_HOST=<vps-ip> VPS_KEY="$KEY" bash docs/runbooks/demo-f2-fase-5/run-vpscheck.sh
# esperado: "VPSCHECK FASE 5: TODO OK"
```

### 4.3 Para repetir la verificación en vivo en local

```
mvn -q verify                                        # 312 tests
mvn -q -DskipTests package
bash docs/runbooks/demo-f2-fase-5/run-livecheck.sh all
# galería: docs/runbooks/demo-f2-fase-5/capturas/galeria.html
```

### 4.4 LAN real entre dos laptops (opcional ahora, recomendado antes de la entrega)

En el laptop A: `java -jar client/target/client.jar --mode menu` → «Alojar
partida» → anotar la IP de WiFi que muestra el panel (`enp…`/`wlp…`).
En B y C: «Online / LAN» → `Otro (IP)` → la IP de A → puerto 5555 → CONECTAR.
Si A tiene `ufw`: `sudo ufw allow 5555/tcp`.

## 5. Decisiones pendientes

1. **✅ `client → server`** (ver §4.1): **resuelto — aprobado por el usuario
   (25/12/2026, opción A).** Excepción documentada en `AGENTS.md`, `plan/02` y
   `decisiones.md`.
2. **✅ Clave del VPS**: la fijó y aplicó el usuario (25/12); vive en el unit
   systemd del VPS, fuera del repo (`deploy/crystalheist.service` deja
   `CAMBIAME` como plantilla).
3. **✅ IP/hostname del VPS ya versionados en fases previas**: **resuelto — opción
   B (el usuario, 25/12/2026).** Se saniaron los dos `.java`
   (`LauncherConfigTest.java` fixture y `DesktopLauncher.java` Javadoc:
   `10.9.0.1` → `203.0.113.10`, rango TEST-NET-3 reservado a documentación;
   tests del cliente verdes, 120/120). Los `.md` (`docs/decisiones.md`,
   `docs/PROMPT-F2.md`) se **dejan tal cual** a petición del usuario: son su
   historial de decisiones y son IPs privadas RFC 1918 de un proyecto de curso
   (riesgo práctico bajo). Si algún día el VPS pasa a IP pública, sanearlos
   también.
4. Recordatorio fase 3 (sigue abierta, no bloquea): reconciliación por
   secuencia vs tolerancia — recomendación A (tolerancia en F2; añadir la
   secuencia al `Snapshot` cuando se toque el protocolo por otro motivo).
5. `docs/playtests.md` aún no existe (solo se menciona en checklists); se crea
   cuando haya una sesión de playtest real.
