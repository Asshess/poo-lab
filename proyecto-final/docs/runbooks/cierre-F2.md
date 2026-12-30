# Informe de cierre — F2: Red cliente-servidor

Fecha: 25/12/2026. Rama `feat/F2-red-cliente-servidor` (base `c6f99c9`,
checkpoint fase 5). Alcance: `docs/PROMPT-F2.md` (fases 1-6). DoD final de la
fase (plan `03` línea 94): *«tres clientes se mueven, disparan y se hacen
daño, en LAN real o con localhost»*.

**Estado: F2 cerrada y verificada en vivo (localhost + VPS en fase 5).
PARADA OBLIGATORIA hasta el OK para pasar a F3.** Queda un hallazgo de
robustez del VPS (§4.3) y la LAN real entre dos laptops pendiente de la prueba
del usuario (§5).

---

## 1. Qué quedó funcionando y cómo se verificó (cifras reales)

### 1.1 Build, tests y auditoría estática (`scripts/auditar.sh`, exit 0)

- `mvn -q verify` → **EXIT 0**, **312 tests, 0 fallos, 0 errores, 0 skipped**:
  - **core: 157** tests (dominio puro + protocolo, sin libGDX).
  - **server: 35** tests (salas, game loop, snapshots, integración con sockets).
  - **client: 120** tests (lógica de red/predicción/HUD de `OnlineView`).
- **SpotBugs: 0 bugs** (exclusiones justificadas en `spotbugs-exclude.xml`,
  p. ej. `EI_EXPOSE_REP2` en `LaggySocket`).
- **gitleaks: 108 commits, 0 fugas** de secretos (la clave del VPS sólo vive en
  el archivo del servicio systemd; `client.properties` en `.gitignore`).
- **osv-scanner 2.8.1: 0 vulnerabilidades** en los 3 paquetes directos
  (`--no-resolve`). Las **12 transitivas** se auditaron a mano contra la API de
  OSV (el enriquecedor no resuelve los `SNAPSHOT` del reactor): **0**.
- **zizmor** (análisis de workflows de GitHub): 6 hallazgos `medium
  (artipacked)` en `ci.yml` — **informativos, no son de este proyecto**: el
  workflow vive en la raíz del repo y lo comparten los labs. Ver §4.1.

### 1.2 Cobertura JaCoCo (medida, por módulo)

| Módulo | Cobertura | Nota |
|---|---|---|
| `core` | **91,8 %** | F1 cerró en 90,9 %; el denominador crece con `net`/`rules` nuevos |
| `server` | **82,9 %** | |
| `client` | **39,4 %** | UI/render libGDX no testeable unitariamente; se cubre con el recorrido vivo en Xvfb (§5) |

Cobertura de las **clases nuevas de F2** (el objetivo de la fase), todas
sólidamente cubiertas:

| Clase | Cob. | Clase | Cob. |
|---|---|---|---|
| `GameServer` | 79 % | `MatchSession` | 95 % |
| `RoomManager` | 91 % | `ClientSession` | 75 % |
| `Room` | 80 % | `GameLoop` | 97 % |
| `EmbeddedServer` (client) | 82 % | | |

### 1.3 Reglas de arquitectura verificadas (greps de `scripts/auditar.sh`)

- `Math.random` / `ObjectOutputStream`: **solo en Javadoc** (prohibidos en
  código; el determinismo usa `Random`/`Rng` con semilla inyectada).
- `System.out`: **solo** en `dev/SfxGenerator.java` (herramienta de dev, no de
  producción). Producción usa `java.util.logging`.
- `synchronized` dentro de `Room`: **ninguno** (un hilo por sala; los hilos de
  red solo meten comandos en la inbox).
- Iteraciones de `HashMap`/`HashSet` sobre estado de juego: conformes
  (`World` BFS solo membership; `RoomManager` `ConcurrentHashMap`; `OnlineView`
  `nombresPorId`/`seenProjectiles` sin iteración dependiente del orden).
- Código muerto: `ServerConfig` sin campos sin efecto; los **18 `MessageType`**
  con usos; sockets cerrados (`GameServer`/`ClientSocket`/`LaggySocket`);
  `MATCH_END` definido y decodificado por el codec pero **no enviado** — es
  código reservado a F3 (victoria), correcto según «qué NO es F2» (§6 del
  PROMPT). Documentado, no es bug.

### 1.4 Transporte y protocolo (medido)

- `Protocol.VERSION = 3`; protocolo binario con prefijo de longitud
  (`DataInputStream`/`DataOutputStream`), máx. 64 KB por mensaje.
- Tamaños en el alambre (ida y vuelta OK, `MessageCodecRoundTripTest`):
  `MatchStart` (cuadrícula 31×19 real) **669 bytes**; `Snapshot` típico
  (3 héroes, 1 proyectil, tick 90) **63 bytes**; `MoveIntent` 13; `Ping`/`Hello`
  13/16; `GameEventMsg` 11-14.
- Tasas: `TICK_RATE = 30` Hz, `SNAPSHOT_RATE = 20` Hz ⇒ un snapshot típico de
  ~63 bytes a 20/s ≈ **1,3 KB/s de bajada por cliente** en estado medio de
  partida (orden de magnitud; el tamaño real crece con proyectiles/crates).
- Endurecimiento: `Hello` obligatorio en 5 s, cierre a los 10 s de inactividad
  (`idleTimeoutMillis`), rate-limit 60 msg/s (el `Ping` no consume cuota),
  keep-alive ping/pong, tope 16 conexiones / 6 por IP, `--lag 200` para probar
  latencia y pérdida (5 % de `Snapshot` perdido con semilla inyectada).

### 1.5 Generación de mapas (medido)

- `RuleBasedMapGenerator`: **7,38 ms de media por mapa** (90 muestras), con el
  requisito (g) `< 200 ms` holgado (`tiempoMedioDeGeneracionMenorADoscientosMs`).
- **900/900 mapas sin respaldo** (fase 4); 300 semillas por estilo (plan `14`);
  reglas R1-R8 con test de caso-que-la-viola y caso-que-la-cumple.

### 1.6 Recorridos en vivo (Xvfb `:95`, ventanas 768×448, pixel scans + OCR)

**DoD final de F2 — «tres clientes se mueven, disparan y se hacen daño»**
(localhost; script `docs/runbooks/cierre-f6/run-dod-combate.sh`):

| Medición | Resultado |
|---|---|
| Intento | **1 de un máximo de 20** (fila 9 sin muros a la primera) |
| Sala / semilla / estilo | semilla `3354655185147011426`, **ABIERTO** (anfitriona pulsó `M`), sin respaldo |
| Fila 9 (col 3..27) | `......+...........+......` — 2 crates, sin muros; la descarga los abrió |
| **Barra Luis (TANK, 140 HP)** | **160 → 137 px (−23 px = −20 HP = 2 impactos × 10 del SABOTEUR)** |
| **Barra Sofi (SABOTEUR, 100 HP)** | **160 → 122 px (−38 px = −24 HP = 3 impactos × 8 del TANK)** |
| Proyectil en vuelo | **27 px blancos** en la ventana de Luis (`dod-shot-vuelo.png`) |
| Disparos | los 3 clientes (Ana SHOOTER al este, Sofi al oeste tras giro con `A`, Luis al este) |
| **Movimiento de los 3** | livecheck de fase 5 (sala QREK): **1019/1073/417 px**; re-verificado hoy (sala HJPN, mapa **930/934 = 99,57 %**, semilla `9165190014583957832`, LABERINTO): **1061/1073/417 px** |

La barra de vida se mide contando píxeles de relleno `FLOOR_A #223047`
(`measure_hp.py`, filas y 21..26, x 8..168 relativos a la ventana). Con el daño
de este escenario los HP quedan por encima de `maxHp/3`, así que el relleno no
cambia de color y la medición es estable. Geometría validada contra capturas de
fase 5 (barra llena = 160 px en las 3 ventanas).

**VPS (verificado en fase 5, servicio fresco; re-chequeo el 26/12 tras reiniciar
el servicio — §4.3, desenlace):**

| Comprobación | Resultado (fase 5) |
|---|---|
| `ping -c 20` al VPS (Tailscale) | **20/20, 0 % pérdida**, rtt **39,9/40,1/40,5 ms** (min/avg/max) |
| 3 clientes por `<vps-ip>:5555` | lobby con código de sala, 3/3, **partida empezó** (sala **BWUX**, semilla `3566692783517656797`, LABERINTO) |
| Mapa verificado por pixel scan | **929/934 = 99,46 %** (Ana 100 %, Luis 99,0 %, Sofi 99,4 %) |
| HUD del cliente (OCR) | **PING 40 ms** (coincide con el ping medido) |
| Servicio | `systemctl is-active = active`; `journalctl` sin excepciones; `ufw` solo 5555/tcp |

**LAN embebida (`EmbeddedServer`, fase 5):** «Alojar partida» desde el menú ⇒
servidor local en 5555 + panel con IP local (sin puentes `br-`); 2 clientes a
`127.0.0.1:5555` ⇒ `3/3`; partida de 3 (sala QREK, semilla `6159890029966296765`,
mapa **932/934 = 99,79 %**); cierre del anfitrión con SIGTERM ⇒ **«El anfitrión
cerró la partida»** en ambos invitados (shutdown hook + `close()` idempotente).

**Latencia (`--lag 200`, fase 5):** HUD **LAG 200 ms**, **PING 201 ms** (el Ping
atraviesa `LaggySocket`), los 3 entran y juegan.

Capturas y galerías (datos sintéticos, en local):
`docs/runbooks/cierre-f6/capturas/` (DoD combate + `galeria.html`),
`docs/runbooks/demo-f2-fase-5/capturas/` (livecheck y VPS de fase 5).

### 1.7 UML final (coherente con el código)

`docs/uml/`: `05-despliegue`, `06-secuencia-lobby-partida`,
`07-secuencia-desconeccion`, `08-secuencia-latencia` (.mmd/.svg/.png, exportados
con mmdc 12.2.0). `README.md` actualizado. Diagrama de clases del servidor y de
`core.net` ya existían (fases 1-2) y coinciden con el código.

---

## 2. Bugs encontrados y corregidos (con su test de regresión)

| Fase | Bug | Causa | Fix y regresión |
|---|---|---|---|
| 2 | `Pong` no respondía | El lector de `ClientSession` no interceptaba `Ping`→`Pong` antes del rate limiter | `readLoop` responde `Pong` antes del rate limiter; el `Ping` no consume cuota |
| 2 | Countdown nunca vencía | El hilo de la sala dormía en `waitForWork()` sin re-evaluar plazos | `waitForWork()` duerme 10 ms y re-evalúa contra el `Clock` cada iteración |
| 2 | Tope por IP contaba cada conexión como IP distinta | `remoteAddress()` devolvía la dirección con puerto | Extrae solo `InetAddress.getHostAddress()`; tests dedicados |
| 3 | **Bucle infinito en `Projectile.update`** (sala congelada al disparar al sur, hilo al 100 % CPU) | `nextBoundary` usaba `floor` también para dirección negativa ⇒ `remaining` no avanzaba | `ceil(coord)-1` para dirección negativa + `cellAt` con `CELL_EPS=1e-4`; tests `proyectilHaciaElOeste/NorteCruzaUnaFronteraEnteraYMuereEnElMuro` (en rojo: colgaba hasta el timeout) |
| 3 | Reconciliación con doble conteo (jitter de cámara, ~0,6 casillas) | En sintonía se sumaba el delta del servidor sobre una predicción que ya se había movido | En sintonía no se toca x/y; tests `enSintoniaNoSumaElDeltaDelServidorSobreLaPrediccionLocal`, `avanceContinuoConSnapshotsNoDaSaltosAtras` |
| 3 | Héroes dormidos no translúcidos | Opacidad decidida con `alive()`, pero DORMANT sigue `alive=true` | `alphaFor(HeroState)` (0,4 para DORMANT/DEAD); `OnlineViewTest` |
| 3 | Menú: SOLO con J/ENTER saltaba la selección de clase | `MainView` abría `GameView` en el mismo frame del `KeyDown` | `pendingMode`; abre la vista cuando ya no se pulsa; `MainViewTest` |
| 4 | `vault01` violaba R3/R4 (justicia de spawns) | Spawn de P1 en fila 1 (no 2) y ruta más corta | Muro en `(col 15, fila 5)`; pasa R1-R8 + densidad + simetría + 14 tests |
| 4 | R7 fallaba tras colocar bloques (callejones sin salida) | `fillDeadEnds` corría antes de los bloques | Segundo `fillDeadEnds` tras los bloques; 900/900 sin respaldo |
| 5 | Glifos fuera de Latin-1 en la UI (`★ — … ↑↓←→` como cuadros) | La `BitmapFont` por defecto de libGDX solo trae Latin-1 | Textos en ASCII; verificado por OCR |
| 5 | `localIpv4()` tapaba la IP WiFi (mostraba puentes Docker) | Se listaban todas las interfaces | Filtra `docker*`/`br-*`/`veth*`/… y ordena físicas primero; 2 tests |
| 5 | Cierre brusco del anfitrión sin aviso a los invitados | Solo `dispose()` llamaba a `EmbeddedServer.close()` | Shutdown hook en `start()` + `close()` con `AtomicBoolean` idempotente; verificado con SIGTERM en vivo |
| 5 | `--lag 200` medía ~100 ms | El hilo de ping de `ClientSocket` escribía directo al socket real, esquivando `LaggySocket` | `routePingsThrough(laggy)`; `EmbeddedServerTest` exige ping 150-450 ms; en vivo 201 ms |

Cada bug deja su prueba de regresión, y las de daño/concurrencia se vieron **en
rojo revirtiendo el arreglo** antes de darlas por buenas (regla del proyecto).

---

## 3. Qué debe hacer el usuario (comandos exactos)

Requiere Java 21 (`JAVA_HOME=/home/ashes/tools/temurin-21`) y Maven.

### 3.1 Jugar en local (localhost, 3 clientes)

```bash
cd ~/Projects/Uni/POO_lab-F2/proyecto-final
mvn -q clean package                       # genera server/target/server.jar y client/target/client.jar
java -jar server/target/server.jar --port 5555
# en otras 3 terminales (o ventanas):
java -jar client/target/client.jar --host localhost --port 5555 --name Ana
java -jar client/target/client.jar --host localhost --port 5555 --name Luis
java -jar client/target/client.jar --host localhost --port 5555 --name Sofi
```

En el lobby: `A/D` elige clase, `J`/`ENTER` confirma, `R` pone listo, el
anfitrión pulsa `M` para cambiar estilo de mapa. En partida: flechas/WASD mueve,
`J` dispara, `K` habilidad.

### 3.2 Alojar partida (LAN embebida, sin servidor aparte)

Desde el menú del cliente: **«Alojar partida»** ⇒ arranca el servidor local en
5555 y muestra la IP local. Los otros dos clientes se unen con
`--host <esa-ip> --port 5555`. (El botón usa `EmbeddedServer`, la única
excepción aprobada de la dependencia `client → server`.)

### 3.3 Desplegar al VPS

```bash
cd ~/Projects/Uni/POO_lab-F2/proyecto-final
VPS_HOST=crystal@<ip-o-tailscale-del-vps> bash deploy.sh          # compila y sube
VPS_HOST=crystal@<ip> bash deploy.sh --no-build                    # solo sube el jar ya compilado
```

El `sudo` del VPS (mv/chown/`systemctl restart`) lo ejecuta y monitorea el dueño
de la cuenta (doc `10` §4). La clave del servidor sólo vive en el archivo del
servicio systemd — no se pega en el chat ni se versiona.

### 3.4 Probar LAN real entre dos laptops (pendiente — §5)

1. En la laptop A: «Alojar partida» (o `java -jar server/target/server.jar --port 5555`).
2. Anotar la IP local de A (el panel «Aloja LAN» la muestra; o `ip addr`).
3. En la laptop B (y una C si se quiere 3 jugadores):
   `java -jar client/target/client.jar --host <ip-de-A> --port 5555 --name <nombre>`.
4. En el lobby de B: `R` para listo. Si A y B están en la misma red, la partida
   arranca con los 3 listos.

### 3.5 (Opcional) Re-ejecutar el chequeo del VPS limpio

Si se quiere evidencia fresca del VPS para el informe (la de fase 5 ya vale —
§4.3), reinicie el servicio para limpiar la sala atascada y relance el chequeo:

```bash
ssh <vps> 'sudo systemctl restart crystalheist'
cd ~/Projects/Uni/POO_lab-F2/proyecto-final
VPS_KEY=$(ssh <vps> "sed -nE 's/.*--password ([^ ]+).*/\1/p' /etc/systemd/system/crystalheist.service") \
  VPS_HOST=<ip-del-vps> bash docs/runbooks/demo-f2-fase-5/run-vpscheck.sh
```

---

## 4. Decisiones pendientes (preguntas concretas con recomendación)

### 4.1 `ci.yml` compartido: 6 hallazgos `artipacked` de zizmor (medium)

El workflow `.github/workflows/ci.yml` vive en la raíz del repo
`POO_lab-F2` y **lo comparten los labs** (no es sólo `proyecto-final`). Zizmor
avisa de `persist-credentials: true` por defecto en el `actions/checkout` (el
token de GitHub queda en el runner).

- **Recomendación:** añadir `persist-credentials: false` al paso `checkout` del
  job `proyecto-final` (no se necesita push desde el CI). Es un cambio de una
  línea que silencia los 6 avisos.
- **Por eso es decisión del equipo:** tocar el `ci.yml` afecta a los otros labs
  que comparten el workflow. **Pregunta:** ¿aprobar el
  `persist-credentials: false` (y avisar al equipo), o lo dejamos informativo?

### 4.2 Puerto definitivo tras la prueba del salón

El puerto por defecto es **5555** (decisiones 9 y 10, doc `10`). Tras la prueba
en el salón (¿el WiFi del aula bloquea puertos?), puede haya que fijar otro.

- **Recomendación:** mantener 5555 salvo que el salón lo bloquee; en ese caso,
  cambiar el default en `ServerConfig.defaultConfig` y en los runbooks (un solo
  lugar). **Pregunta:** ¿lo dejamos en 5555 o probamos primero en el salón?

### 4.3 Sala del VPS atascada por asientos fantasma (hallazgo **CONOCIDO** de fase 5)

**No es nuevo.** `checkpoint-F2-fase-5.md` (líneas 112-120) ya documenta que tras
un `kill -9` de un cliente **sobre Tailscale** la sala queda con *asientos
fantasma* (jugadores desconectados pero no liberados) y un cliente nuevo entra en
espera; en **loopback** el mismo corte abrupto sí se limpia (la sala se vacía,
cierra y re-abre con código nuevo). Se resolvió reiniciando el servicio, y el
chequeo del VPS usa `kill -9` al terminar.

**Hoy (fase 6) se corroboró.** La re-ejecución del chequeo del VPS no arrancó
partida. La semilla del lobby era **idéntica** (`7188486030596049235`) en dos
corridas 20 min apartes, y esa semilla se fija en `endMatch` de fase 5 (06:47):
la sala **no se recicló en 13 h**. Los asientos fantasma de fase 5 seguían
ocupados, las corridas nuevas entraron como **esperadores** (mismos nombres
Ana/Luis/Sofi ⇒ el OCR no los distingue de los fantasmas) y su `R` (listo) se
ignoró. En cambio el DoD de localhost (§1.6) sí arrancó partida: en loopback el
corte sí libera asientos.

**Matiz respecto a fase 5.** El checkpoint sugería «reiniciar el servicio *o
esperar el cierre por inactividad*». Hoy el cierre por inactividad (10 s) **no
liberó** los fantasmas de Tailscale en 13 h, así que para el VPS el reinicio es
el arreglo fiable. Los caminos de liberación (EOF → `close()` → `clientLeft` →
`Disconnect` → `removeSeat`), el timeout de inactividad y la re-apertura con
`Room` nueva son correctos en papel (verificado leyendo el código); el mecanismo
por el que el idle-timeout no libera los fantasmas de Tailscale **quedó SIN
VERIFICAR** (haría falta `jstack`/logs del proceso del VPS, que corren como
usuario `crystal` y necesitan sudo; el JRE headless no trae jstack).

- **Arreglo inmediato (conocido):** `sudo systemctl restart crystalheist` (§3.5).
- **No bloquea F2:** el DoD se cumple en localhost/loopback (§1.6) y el VPS ya
  quedó verificado en fase 5 con servicio fresco (sala BWUX, 99,46 %, ping 40 ms).
- **Recomendación (anotada):** re-ejecutar el chequeo del VPS exige reiniciar el
  servicio antes (el `kill -9` deja fantasmas en Tailscale). Opcional: tarea de
  backlog para que el servidor libere los fantasmas sin reinicio (p. ej. un
  heartbeat de aplicación que el idle-timeout sí capture).

**Desenlace (26/12):** el usuario reinició el servicio (nuevo PID 34849) y la
re-ejecución de `run-vpscheck.sh` **pasó**: sala nueva **ECTU** (semilla
`1337667550616529213`, LABERINTO, `attempts=24`, sin respaldo — ya no la semilla
fijada de fase 5), **partida empezó con 3 jugadores**, mapa verificado por pixel
scan **932/934 = 99,79 %** (Ana 100 %, Luis/Sofi 99,7 %), movimiento Luis 1058 /
Sofi 1091 px, HUD **PING 39 ms**, journal sin excepciones. **Confirma el
diagnóstico:** la sala atascada era el efecto de los fantasmas de Tailscale y el
reinicio la limpia. El único «fallo» del chequeo fue el **ping 19/20 (5 % de
pérdida)**; un ping diagnóstico de 50 paquetes midió **49/50 (2 %)**, rtt avg
38,7 ms: pérdida **intermitente del enlace Tailscale, no un bug del servidor**
(la partida funcionó por ese mismo enlace). Evidencia fresca:
`demo-f2-fase-5/capturas-vps-recheck-26-12/` (+ `README.md`); las capturas de
fase 5 quedan intactas. El mecanismo exacto por el que el idle-timeout no libera
los fantasmas sigue **SIN VERIFICAR** (§5).

---

## 5. Lo que quedó SIN VERIFICAR (dicho explícitamente)

- **LAN real entre dos laptops:** la prueba la hace el usuario después
  («lo hago después»). La LAN **embebida** (localhost, `EmbeddedServer`) sí
  está verificada (§1.6); falta el tramo físico entre dos máquinas.
- **Mecanismo exacto de los fantasmas de Tailscale (§4.3):** se observó el
  síntoma (semilla idéntica, ready ignorado), se verificó que los caminos de
  código son correctos en papel y el reinicio del servicio **confirmó el
  diagnóstico** (re-chequeo del 26/12 con sala nueva ECTU y partida completa —
  §4.3 desenlace), pero el estado en runtime exacto (por qué el idle-timeout no
  liberó los fantasmas) sigue sin diagnosticarse: haría falta `jstack`/logs del
  proceso del VPS (usuario `crystal`, requiere sudo; el JRE headless no trae
  jstack). Queda como tarea opcional de backlog.
- **Pérdida intermitente de ping al VPS (Tailscale):** 19/20 (5 %) en el
  chequeo y 49/50 (2 %) en el diagnóstico del 26/12 (rtt avg ~39 ms). Es
  condición del enlace, no del servidor (la partida funcionó), pero el umbral
  0 % del script la marca FALLA; en fase 5 fue 20/20. Anotado, no bloquea.
- **Cobertura del cliente (39,4 %):** el resto es UI/render de libGDX (ventanas,
  `SpriteBatch`, input, audio) no testeable unitariamente; se cubre con el
  recorrido vivo en Xvfb (§1.6), no con JaCoCo. Aceptado y documentado.
- **osv-scanner transitivas vía enriquecedor:** el enriquecedor de transitivas
  no resuelve los `SNAPSHOT` del reactor (sale con código 127); las 12
  transitivas se auditaron **a mano contra la API de OSV** (0 vulnerabilidades),
  no con el enriquecedor automático.
- **`MATCH_END` no se envía:** definido y decodificado por el codec, pero no se
  envía todavía — código reservado a F3 (victoria), correcto según «qué NO es
  F2». No es un bug; queda para F3.

---

## 6. Regla de recorte aplicada

Nada de la fase 6 tiró hacia F3/F4: no se implementaron cristales, victoria,
guardias con IA, bonus, salas múltiples ni `MatchEnd` enviado. El `MATCH_END`
del codec es código preexistente reservado (no se tocó). Las mecánicas extra
quedan detrás de `Features`/mutadores con `Features.NONE` ≡ PDF (§6 del PROMPT).

---

*Informe generado en la fase 6 de F2. Cifras de `scripts/auditar.sh` (exit 0),
surefire, JaCoCo, gitleaks, osv-scanner, zizmor y los recorridos en vivo
(`run-dod-combate.sh`, livecheck y VPS de fase 5). Lo no verificado se marca
SIN VERIFICAR.*