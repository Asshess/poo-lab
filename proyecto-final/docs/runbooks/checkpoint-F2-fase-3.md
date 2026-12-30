# Checkpoint — F2 fase 3: cliente de red (lobby, interpolación, partida)

Fecha: 24/12/2026. Rama `feat/F2-red-cliente-servidor` (base `15860fa`,
checkpoint fase 2). DoD de la fase: `docs/PROMPT-F2.md` §5, fase 3.

## 1. Qué quedó funcionando y cómo lo verifiqué

**El cliente libGDX ya juega en red: menú Solo/Online, conexión, lobby con 3
tarjetas, selección de clase, listo, countdown, partida con interpolación de
entidades remotas, predicción del héroe local con reconciliación, proyectiles,
HUD con barra de vida y ping, SFX por eventos, y el héroe dormido se pinta
translúcido.** El servidor sigue siendo el único que decide; el cliente solo
manda intenciones.

### Build y tests (medido, `mvn -q verify`)

- `mvn -q verify` → **EXIT 0**:
  - **core: 120 tests** (fase 2: 118; +2 en `ProjectileTest`),
  - **server: 29 tests** (sin cambios),
  - **client: 90 tests** (fase 2: 30; +60),
  - **total: 239 tests, 0 fallos, 0 errores**.
- **SpotBugs: 0 bugs**; 3 exclusiones nuevas justificadas en
  `spotbugs-exclude.xml` (`ClientSocket.<init>` `EI_EXPOSE_REP2`: el
  `Socket` es un recurso E/S vivo inyectado; `NetSession.snapshotBuffer`
  `EI_EXPOSE_REP`: estado vivo que el hilo de render lee cada fotograma,
  igual que `LocalSession.world()`; `SnapshotBuffer.Sample`
  `EI_EXPOSE_REP/REP2`: record de valor con listas nuevas por
  interpolación y elementos inmutables).
- **Cobertura jacoco** (medido al cierre): core 90,8 % líneas (78,2 % ramas),
  server 81,7 % (77,0 %), client 38,7 % (31,3 %). En el cliente la parte
  pura —`NetSession`, `SnapshotBuffer`, `HeroPrediction`, `CollisionGrid`,
  `ClientSocket`, `LauncherConfig`— está testea; las vistas libGDX
  (`MainView`, `OnlineView`, `GameView`) se verifican en vivo (GL no corre
  en tests unitarios), como fija el PROMPT-F2 §4.

### Archivos de la fase

- Nuevos en `client/src/main/java/ve/ucab/crystalheist/client/`:
  `ClientSocket` (framing con `MessageCodec`, `Ping` cada 2 s,
  `TCP_NODELAY`), `NetConnection` (puerta de escritura serializada),
  `NetSession` (CONNECTING → LOBBY → COUNTDOWN → MATCH → DISCONNECTED;
  hilo de red lee y publica, el render consume), `SnapshotBuffer` (buffer
  de ~3 snapshots, interpolación lineal, retardo de 100 ms configurable
  hasta 200), `HeroPrediction` (predicción local por tick + reconciliación),
  `CollisionGrid` (colisión AABB contra la cuadrícula de `MatchStart`),
  `MainView` (menú Solo/Online), `OnlineView` (pantalla de conexión, lobby,
  countdown, partida, HUD, SFX de eventos).
- Modificados: `DesktopLauncher` (arranca `MainView`; menú por defecto),
  `LauncherConfig` (`--mode` solo/online/menu, `--key`, carga de
  `client.properties` con argumentos que lo anulan).
- Nuevo `client.properties.example`; `.gitignore` (+ `client.properties`).
- Tests nuevos (8 archivos, 60 tests): `ClientSocketTest` (6),
  `CollisionGridTest` (7), `HeroPredictionTest` (14), `LauncherConfigTest`
  (8), `NetSessionTest` (16), `OnlineViewTest` (1), `SnapshotBufferTest`
  (7), `MainViewTest` (1). Regresión en `ProjectileTest` (+2).
- Herramientas de verificación en `docs/runbooks/demo-f2-fase-3/`
  (`stack.sh`, `xd.py`, `find_blobs.py`, `asciiview.py`,
  `locate_heroes.py`) y capturas con la galería en
  `docs/runbooks/demo-f2-fase-3/capturas/galeria.html`.

### DoD línea por línea (PROMPT-F2 §5, fase 3, en vivo Xvfb localhost)

Stack: `server.jar --port 5555` + 3 × `client.jar --mode online --name
Ana/Luis/Sofi` en Xvfb `:95` (2400×520, ventanas 768×448 en x=0/768/1536,
y=36). Salas de las corridas: `YJTT` y `TRNW` (reinicios con los jars nuevos).

| Punto | Evidencia medida | Estado |
|---|---|---|
| (1) 3 ventanas muestran el lobby con 3 tarjetas y el código | OCR: «SALA YJTT · Puesto 1 · Ana Luis Sofi · A/D: clase · J o ENTER: elegir · R: listo»; 3 tarjetas (Ana/Luis/Sofi) | ✅ |
| (2) cada ventana elige clase distinta y marca listo → countdown → `MatchStart` | Pixel scan de las tarjetas: Tanque 107 px (0xff9a3d), Saboteador 167 px (0xb07cff), Tirador 102 px (0x46e0ff); `R` → marco GLOW (168,243,255) y OCR «¡Comenzando!»; log: `sala YJTT: partida empezó con 3 jugadores` | ✅ |
| (3) las 3 ventanas dibujan el mismo mapa | Comparación celda por celda contra `vault01.txt` (paleta A·Cryo): A 317/317, L 307/307, S 307/307 = **100 %** en las tres (cámaras según spawn: (112,160), (0,80), (224,80)) | ✅ |
| (4) mover con WASD en la ventana 1 → el héroe 1 se mueve en las otras 2 (interpolado, no saltos) | Ana con `S` 4 capturas a ~0,1 s: tanque en A y=48→70→91→112→164; en L (cámara fija) aparece en (495,5)→(495,23)→(495,83): mismas distancias, avance monótono. También W (subió a Zona de Escape) y D (avance al este) | ✅ |
| (5) `J` en una ventana → proyectil visible en las 3 | Ana dispara al sur: t2 blanco 6×6 en A (383,233), L (495,153), S (271,153); t3 en A (383,274), L (495,194), S (271,194). El servidor sigue respondiendo tras el disparo (movimiento posterior ok) | ✅ |
| (6) un disparo que daña a un rival → la barra del rival baja en su ventana | Sofi (Tirador, daño 10) dispara al oeste a Luis (Saboteador, 100 HP). Barra en la ventana de Luis (x=8..167, y=22): **160 px → 144 px** (−16 px = −10 %) | ✅ |
| (7) `kill -9` a un cliente → las otras 2 siguen y el héroe dormido se ve translúcido | Sofi `kill -9`: conexiones 3→2; Ana y Luis se mueven y se ven entre sí; en la ventana de Ana el héroe de Sofi pasa de color pleno a la mezcla 0,4·(70,224,255)+0,6·fondo ≈ (48,118,145) (360 px), y a los +6 s sigue igual | ✅ |

Extras del alcance verificados en vivo:
- **Menú Solo/Online** (`MainView`): tarjetas SOLO / ONLINE, pistas, «Online:
  localhost:5555 como Jugador» (OCR).
- **Error en pantalla**: `--mode online --port 5999` (sin servidor) → «No se
  pudo conectar a localhost:5999 · DECONEXION · R: reintentar · ESC: salir».
- **Ping en el HUD**: OCR de la esquina superior derecha → «PING 1 ms».
- **SFX por `GameEventMsg`**: `OnlineView` drena los eventos del `NetSession`
  y reproduce `hit`/`ability`/`block_break`; `NetSessionTest` comprueba que
  se drenan en orden y una sola vez. (En F2 no hay cristales ni bonus, así
  que el único evento del mundo que viaja en vivo es `HeroDamaged`.)
- **Reconciliación**: Ana se mueve al este por la fila 1 y se comparan la
  cámara local (ventana A, por los crates de la fila 2) y la posición del
  servidor (ventana L, cámara fija): camX 107→117→128→138→149→150 y tanque
  489→490→500→513→522→534 — ambas series avanzan lo mismo (Δ ≈ 43–45 px),
  monótonas, sin retroceso, y coinciden al píxel al final (534 − 384 = 150).

### Documentación

- `docs/uml/02-clases-dominio-f0.mmd` → **v6** (capa cliente de red) + `.svg`
  y `.png` regenerados; `docs/uml/README.md` actualizado.
- `AI-LOG.md`: fila de la fase 3.
- `docs/decisiones.md`: nota de la reconciliación por tolerancia (ver §5).
- `docs/runbooks/demo-f2-fase-3/capturas/galeria.html`: capturas del
  recorrido con las cifras de cada punto.

## 2. Bugs encontrados (arreglados en la fase)

| Bug | Síntoma | Causa | Fix y regresión |
|---|---|---|---|
| Bucle infinito en `Projectile.update` | Al disparar hacia el sur, la sala entera se congelaba (sin snapshots ni intents; hilo `sala-*` al 100 % de CPU: 203 s CPU en 573 s) | Al cruzar una frontera en coordenada entera hacia O/N, `nextBoundary` devolvía 0 (usaba `floor` también para dirección negativa) y `remaining` no avanzaba | `nextBoundary` usa `ceil(coord) - 1` para dirección negativa; nuevo `cellAt(coord, dir)` con `CELL_EPS = 1e-4` para pertenecer a la celda recién cruzada. Tests `proyectilHaciaElOeste/NorteCruzaUnaFronteraEnteraYMuereEnElMuro` (en rojo: el test colgaba hasta el timeout) |
| Reconciliación con doble conteo (`HeroPrediction.onSnapshot`) | La posición local se adelantaba hasta ~0,6 casillas respecto al servidor y saltaba atrás cada pocos snapshots (jitter de cámara) | Estando en sintonía se sumaba `x += serverX - lastServerX` sobre una predicción que `advance()` ya había movido lo mismo | En sintonía no se toca x/y (solo se corrige si diverge más de 0,5 casillas). Tests `enSintoniaNoSumaElDeltaDelServidorSobreLaPrediccionLocal` y `avanceContinuoConSnapshotsNoDaSaltosAtras` (en rojo con el código anterior: `expected <10.6> but was <11.2>`, fallo en el tick 4) |
| Héroes dormidos no translúcidos (`OnlineView`) | Tras la desconexión de un cliente su héroe se seguía viendo opaco | La opacidad se decidía con `alive()`, pero un héroe dormido sigue `alive=true` con `state=DORMANT` | `alphaFor(HeroState)` (0,4 para DORMANT/DEAD) usado en el render de remotos y locales; `OnlineViewTest` |
| Menú: SOLO con J/ENTER saltaba la selección de clase | Al elegir SOLO con J, se entraba directo a la partida con la clase por defecto (Tirador) | `MainView` abría `GameView` en el mismo frame del `KeyDown` y `GameView` confirma la clase con `isKeyPressed` (`confirmWasDown` empieza en `false`) | `MainView` guarda `pendingMode` y abre la vista cuando ya no se pulsan J/ENTER; `MainViewTest`. Verificado en vivo: antes mostraba la partida, ahora «Elige tu clase» con las 3 tarjetas |
| (herramienta) `stack.sh` dejaba pids que no eran los de los procesos | Tras `setsid` el `$!` era el de la subshell; `pkill` mató a la propia shell al coincidir con su línea de comandos | `echo $!` tras `( … & )` + patrón de `pkill` demasiado amplio | pids con `pgrep -n -f` tras un `sleep` y `pkill` anclado a `java -jar …` |

## 3. SIN VERIFICAR

- **LAN real entre dos máquinas y VPS**: es de la fase 5 (no hay despliegue
  todavía). Todo el recorrido es localhost.
- **Reconciliación con número de secuencia** (ver §5): el protocolo de F2 no
  lleva la secuencia en `Snapshot`; la reconciliación es por tolerancia.
- **Pérdida de snapshots / latencia simulada (200 ms, 5 %)**: es de la
  fase 5 (`LaggySocket`); la interpolación con un snapshot perdido tiene test
  unitario (`SnapshotBufferTest.snapshotPerdidoSeCruzaConElRatioDeTiemposReales`)
  pero no se probó en vivo con red degradada.
- **Campos editables de host/puerto/clave en la UI**: en F2 van por
  `client.properties`/argumentos y el menú muestra «Online: host:puerto como
  nombre»; los campos y las opciones LAN/público son de la fase 5 (PROMPT-F2
  §5).
- **Códigos de error de red distintos de «no se pudo conectar»**: solo ese
  se vio en pantalla; los demás (versión, clave, nombre, sala llena) tienen
  test unitario en `NetSessionTest` con `ErrorMsg` falsos, no recorrido en
  vivo.
- **La opacidad del héroe dormido**: `OnlineViewTest` cubre la función
  pura; la versión anterior (con `alive()`) no es expresable como test
  unitario porque el render es GL (la regresión se ve en vivo, no en un test
  en rojo).
- Las series de capturas en vivo no tienen reloj exacto (cada `import`
  tarda ~0,1–0,2 s): son cualitativas y monótonas, no una medición de
  latencia.

## 4. Lo que debe hacer el usuario

Revisar y dar el OK para pasar a la **fase 4** (mapas procedurales; PROMPT-F2
§5). Para probarlo en tu máquina:

```
mvn -q verify                                                   # 239 tests
mvn -q package -DskipTests
java -jar server/target/server.jar --port 5555                  # sala + código
# en 3 terminales (o en 3 ventanas):
java -jar client/target/client.jar --mode online --name Ana
java -jar client/target/client.jar --mode online --name Luis
java -jar client/target/client.jar --mode online --name Sofi
```

Sin `--mode online` abre el menú Solo/Online. Valores por defecto
opcionales en `client.properties` (copia `client.properties.example`).
Para repetir el recorrido automatizado en Xvfb:
`bash docs/runbooks/demo-f2-fase-3/stack.sh` y luego
`docs/runbooks/demo-f2-fase-3/capturas/galeria.html`.

## 5. Decisiones pendientes

**Reconciliación: ¿por secuencia o por tolerancia?**
La decisión 5 de `docs/PROMPT-F2.md` y el plan 04 §5 dicen reconciliar «con
el número de secuencia del `MoveIntent`». El `MoveIntent` de F2 sí lleva
`sequence` y el cliente lo envía, pero **el `Snapshot` del protocolo F2 no lo
devuelve** (campo no previsto en 04 §4), así que el cliente no puede saber
qué intents están confirmados. En esta fase la reconciliación funciona por
tolerancia (0,5 casillas): en sintonía no se toca la posición y si diverge se
pega a la del servidor. Verificado en vivo (§1).

- **A (recomendada):** dejarlo así en F2 y, cuando se toque el protocolo por
  otro motivo (fase 3/5: `Supervivencia`, `QuickPlay`, etc.), añadir a
  `SnapshotHero` la secuencia procesada por el servidor (`protocolVersion++`,
  docs 04 y 15, codec, ida y vuelta, y el cliente reaplica los intents no
  confirmados).
- **B:** añadirlo ya: cambio de protocolo en esta fase (`SnapshotHero` con
  `lastProcessedSequence`, `MatchSession` guarda el último seq aplicado por
  héroe, `HeroPrediction` reaplica intents desde ese seq).

Cambiar el protocolo requiere tu OK (AGENTS.md «Pregunta primero»); no
bloquea el cierre de esta fase.
