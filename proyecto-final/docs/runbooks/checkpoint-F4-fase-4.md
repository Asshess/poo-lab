# Checkpoint F4 — Fase 4: Ajustes (A4), descubrimiento UDP LAN y cierre de sala inactiva

Fecha: 28/12/2026. Rama `feat/F3-reglas-completas` (decisión de fase 0:
seguir en esta rama; un push por fase). Fuente de verdad:
`docs/PROMPT-F4.md` §8 fase 4. Base: fase 3 (`92bf7a7`).

## Qué es esta fase

Tres piezas de UX y red, todas con su capa pura testeable:

- **A4 — menú de ajustes/pausa local**: volumen master/música/SFX por pasos,
  silencio, pantalla completa y «ver controles». Accesible desde el menú
  principal (tecla **S**) y desde la partida online (ESC → pausa → **ENTER**).
  Es un modal (`SettingsView`, `InputProcessor`) que **no pausa el servidor**
  (el servidor manda; `NetSession` sigue recibiendo en su hilo).
- **Descubrimiento UDP LAN (doc `13` §4.4)**: el cliente anuncia partidas con
  un broadcast `CRYSTALHEIST|DISCOVER|1` al puerto UDP **5556** y el anfitrión
  responde `OFFER` (nombre/host/puerto TCP/jugadores). El menú de conexión
  muestra las partidas descubiertas + la ruta manual IP (ya existía).
- **Cierre de sala inactiva 10 min (doc `15` §3)**: una sala `OPEN` con
  jugadores pero sin actividad se cierra a los 10 min. El plazo vive en el
  game loop de la sala (reloj inyectado), no en un sweep del `RoomManager`.

## Qué se construyó

### Servidor

- **`ServerConfig`**: componente nuevo `inactiveRoomCloseMillis` (10 min por
  defecto; validación `> 0` en el record y en las fábricas). 14 componentes.
- **`Room`**: `lastActivityMillis` + `touchActivity()` (lo llaman `handle()`
  y `afterMatch()` — sin esto una sala con match largo se cerraría al instante
  al volver a `OPEN`). El check vive en `runOnce()`: solo con `state == OPEN`
  y sala no vacía, así **no pisa** al cierre de sala vacía a 10 s y una sala
  `IN_MATCH` nunca se cierra por esta vía. `closeRoom(String motivo)`
  (la de cero args delega con «vacía»).

### Cliente — LAN (clases puras, sin libGDX)

- **`ServerOffer`** (record + parseo/build estáticos): mensaje de valor de una
  partida descubierta; `parse` defensivo (vacío si el mensaje no es un OFFER
  válido o falta un campo numérico) y `buildOffer` para el anfitrión.
- **`LanDiscovery`**: `PORT=5556`, `VERSION=1`, `PREFIX=CRYSTALHEIST`,
  `discoverMessage()`, `scan()` (broadcast a `255.255.255.255` + cada
  interfaz, dedupe) y `scanOn(addr, port, timeout)` para loopback/puerto
  fijo (tests y runbook).
- **`LanResponder`** (`Runnable`/`AutoCloseable`): rescriptor **del anfitrión**
  (`MainView.startHosting()` vía `startLanResponder()`), **no** del servidor
  standalone (online/VPS no usa descubrimiento — doc `13` líneas 332 y
  341-342). Puerto UDP inyectable (los tests usan uno efímero).

### Cliente — cableado LAN

- **`ConnectForm`**: campo `LAN_SCAN` + `applyOffer(ServerOffer)` (cambia a
  modo OTRO y copia IP/puerto TCP) + `offerLabel(ServerOffer)` (pura).
- **`ConnectView`**: botón **BUSCAR LAN** + overlay (`SCANNING`/`RESULTS`/
  `EMPTY`) con navegación modal de ofertas; el scan corre en un hilo daemon
  (`lanScanGeneration` invalida un scan cancelado/reemplazado).

### Cliente — A4 ajustes (clases puras + modal)

- **`SettingsForm`** (pura, patrón `RoomMenuForm`): campos navegables, pasos
  de volumen (`VOLUME_STEP=0.1`), toggles; la fuente de verdad de los
  volúmenes es el `AudioMixer` inyectado.
- **`ControlsHelp`** (pura): lista de teclas del juego (`07` §6: WASD/flechas
  mover, J disparar, K habilidad, ESC pausa/menú) + `oneLiner()` para el lobby.
- **`SettingsView`** (modal `InputProcessor`): dibuja el menú y la pantalla de
  controles; al cerrar guarda la mezcla (`AudioMixer.save` → `audio.properties`)
  e intenta aplicar la pantalla completa (best effort, try-catch).
- **`MainView`**: tecla **S** abre ajustes; `menuInputLock` (2 fotogramas)
  evita que la tecla de cierre la lea el menú como «confirmar modo»/«salir».
  La mezcla (`audioMixer`) se conserva aunque `audio` (GameAudio) sea null
  (sin dispositivo de audio) para que ajustes siempre tenga qué editar/guardar.
- **`OnlineView`**: desde la pausa online, **ENTER** abre el mismo
  `SettingsView` sobre la partida (`openMatchSettings`/`closeMatchSettings`);
  `renderMatch` hace early-return mientras el menú está abierto (dibuja el
  menú; el servidor manda) y `updateMatch` deja de leer entrada (con
  `matchInputLock` al cerrar). La overlay de pausa ahora muestra «Enter:
  ajustes». El lobby muestra la línea compacta de controles
  (`ControlsHelp.oneLiner()`).

## Resultados

### Build y tests (`mvn -q verify`, EXIT 0)

- **639 tests, 0 fallos, 0 errores**: core **279**, server **65** (+5:
  `ServerIntegrationTest` 3 —cierra a 10 min, la actividad reinicia, una sala
  en partida no se cierra—, `ServerConfigTest` 2 —inválido ≤0, defecto 10
  min—), client **295** (+30: `ServerOfferTest` 11, `LanDiscoveryTest` 2,
  `ConnectFormTest` +4, `SettingsFormTest` 9, `ControlsHelpTest` 4).
- **SpotBugs 0 bugs**. Los 9 hallazgos de la fase se resolvieron así: el NPE
  real de `ServerOffer.parseIntOrEmpty` (capturar `NullPointerException`
  tapaba un bug; `split(..., -1)` nunca devuelve null → solo
  `NumberFormatException`); el código muerto `SettingsForm.audio()` (getter sin
  usos) eliminado; y exclusiones de diseño documentadas con su porqué en
  `spotbugs-exclude.xml` (`ServerOffer`/`ConnectView.lanSelected`/la mezcla
  inyectada en `OnlineView`/`SettingsForm`/`SettingsView`), siguiendo la regla
  del archivo («un bug real se arregla; solo se filtra una decisión de diseño»).

### Recorrido vivo (`demo-f4-fase-4/run-fase4.sh`: EXIT 0, FAIL 0)

Escenario 1 — **Ajustes desde el menú principal** (cliente sin `--mode`,
Xvfb :95, ventana 768×448 en (0,36)):

- **Check 1 (menú principal):** OCR «CRYSTAL HEIST Elige un modo», sin
  «Volumen».
- **Check 2 (S abre ajustes):** OCR contiene «Volumen» y «Ajustes».
- **Check 3 (barras de volumen, mejor esfuerzo):** **6930 px** brillantes en
  las tres regiones de barra (master 2464 + música 1694 + SFX 2772 — casan
  exacto con los defaults 0.8/0.55/0.9 × 14 px de alto; geometría de
  `scan_fase4.py`).
- **Check 4 (navegar a «Ver controles»):** 5×↓ + ENTER → OCR «Controles
  WASD / flechas Mover J Disparar K Habilidad ESC Pausa/ menú».
- **Check 5 (ESC + ESC cierra):** vuelta al menú principal («Elige un modo»,
  ya sin «Volumen»; el cierre guardó `audio.properties`).

Escenario 2 — **Descubrimiento LAN en loopback**:

- **Check 6:** `LanLoopback.java` (compilado contra `client.jar`; usa las
  clases **reales** `LanResponder` + `LanDiscovery`, no una reimplementación)
  cierra el ciclo DISCOVER → OFFER → parse en `127.0.0.1` con puerto UDP
  efímero: `LAN_LOOPBACK=OK host=Ana tcpPort=5555 players=1/3 addr=127.0.0.1`.

### Regresión DoD de F3 (`demo-f3-dod` sobre los jars de la fase): FAIL=0

Sala con 3 jugadores (2 bots por socket real + cliente gráfico en Xvfb),
guards=2; **46 recogidas / 21 depósitos / 38 eventos `CRYSTAL_DEPOSITED`**; 6
bonus de 28 bloques rotos; IA de guardias viva (42 `GUARD_ALERTED`, 22
`GUARD_LOST_TARGET`, 106 daños); ganador=1 con título GLOW 91 px (OCR
«iGANO A!»), stats WHITE 398 px, OCR «revancha». El AVISO 7b (bonus bajo
niebla) es el de siempre. Confirma que ajustes/LAN/cierre inactivo no rompieron
la partida completa.

### UML

`docs/uml/02-clases-dominio-f0.mmd` → **v11**: clases nuevas `AudioMixer`,
`SettingsForm` (+`SettingsForm_Field`), `SettingsView`, `ControlsHelp`
(+`ControlsHelp_Control`), `ServerOffer`, `LanDiscovery`, `LanResponder` y
`ConnectView_LanState`; `ServerConfig` += `inactiveRoomCloseMillis`; `Room` +=
`lastActivityMillis`/`touchActivity`/`closeRoom(String)`; `MainView`/
`OnlineView`/`ConnectForm`/`ConnectView` con la API de fase 4; relaciones de
fase 4. Re-exportado a SVG+PNG con mmdc 12.2.0 (config `maxTextSize=1000000`).
**Corrección de sintaxis**: el `;` dentro de una etiqueta de relación es
separador de sentencias en mermaid → se quitó de las dos relaciones nuevas
(los `;` dentro de `«...»` de miembros de clase son válidos y ya existían).

## Veredicto

**Fase 4 cerrada.** A4 (menú de ajustes navegable con teclado + OCR
«Volumen»/«Controles», el recorrido que exige la spec; ajustes desde el menú
principal y cableado sobre la partida online), descubrimiento UDP LAN (ciclo
loopback con las clases reales + tests de protocolo) y cierre de sala inactiva
10 min (reloj inyectado, no pisa al cierre de vacía) como código testeable (35
tests nuevos) y cableado; regresión DoD FAIL=0; UML v11 coherente.

## SIN VERIFICAR

- **Ajustes desde la pausa de la partida online (ESC → ENTER) en vivo**: reusa
  el mismo `SettingsView` verificado en el menú principal; el cableado de
  `OnlineView` sigue el patrón `RoomMenuView` (compila y pasa tests). Un
  recorrido online completo que lo abuse es de las fases DoD.
- **Broadcast LAN real entre dos laptops** y el aislamiento de clientes (doc
  `13` §4.5): los hace el usuario; aquí loopback + test de protocolo.
- **Pantalla completa aplicada de verdad**: `SettingsView.applyFullscreen` es
  best effort (el entorno Xvfb puede no soportar cambiar el modo de vídeo).
- **Audibilidad de nada** (Xvfb sin sink de audio).
- Heredados de fases anteriores: fantasmas Tailscale, cobertura JaCoCo del
  cliente (~33 %), audibilidad real, loops ambiente, visuales de
  guardias/bonus bajo niebla, signos «!»/«?» en vivo, banner súbita en vivo,
  reset en revancha jugada, «guardia pierde al camuflado» en vivo, transitivas
  osv-scanner, trampas en solo (gap F5), rivales con brillo/showsRival en vivo,
  pulso temporal del núcleo, flecha al líder (M4).

## Pendientes

- **Fase 5 de F4**: `Features`/`MatchRules` + panel `--dev` + **protocolo V6**
  (único bump; VERSION sigue en 5, esta fase no lo tocó).
- Fases 6+ de F4 y modo Supervivencia RF-23 según `docs/PROMPT-F4.md`.
- Arte final del equipo humano.