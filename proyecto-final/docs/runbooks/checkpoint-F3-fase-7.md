# Checkpoint F3 — Fase 7: Salas múltiples, partida rápida y revancha (3.12–3.15)

Fecha: 27/12/2026. Rama `feat/F3-reglas-completas`. Fuente de verdad:
`docs/PROMPT-F3.md`. Base: checkpoint fase 6.

## Alcance (PROMPT-F3 fase 7)

`Protocol.VERSION` 4→5 con `QuickPlay`, `CreateRoom(visibility)`,
`JoinRoom(code)`, `ListRooms`, `RoomList(rooms[])` y `Rematch`; `RoomUpdate`
+= `visibility`; error `SALA_NO_EXISTE` en uso. `RoomManager` multi-sala
(`maxRooms = 4` online; LAN/embebido sigue `maxRooms = 1` sin menú de salas).
Cliente: menú de salas, lista de públicas con refresco ~3 s, lobby con código
enorme, pantalla de fin con revancha y salir. DoD: **2 partidas simultáneas
sin mezclarse (6 clientes en 2 salas, en vivo) y partida rápida funcionando**.

## Implementado

**Protocolo (commit `b466a26`)**
- 6 mensajes apéndiceados al final de `MessageType` (ordinales de F2
  intactos): `QuickPlay`/`ListRooms`/`Rematch` (singletons `INSTANCE`),
  `CreateRoom(RoomVisibility)`, `JoinRoom(String)`, `RoomList(List<RoomInfo>)`;
  `RoomInfo(code, players, maxPlayers, mapStyle, state)` — `maxPlayers` viaja
  para que el cliente no asuma el tope (el servidor manda) y `joinable()` es
  deducida (`state == OPEN && players < maxPlayers`). `RoomUpdate` +=
  `visibility` (en F2 la sala única era pública y no lo llevaba).
- `Protocol.VERSION = 5`; `SALA_NO_EXISTE` sale de «reservado para F3» (lo
  usan `RoomManager` en join con código inexistente o sala cerrada).
- Test de ida y vuelta de los 6 (`MessageCodecRoundTripTest`).

**Servidor (commit `57e30ee`)**
- `RoomManager` con modos single/multi (`ServerConfig.maxRooms`: LAN/embebido
  1, online 4): `createRoom`/`joinByCode`/`quickPlay`/`listPublic`.
  `quickPlay` = la pública `OPEN` más antigua con puesto libre
  (`createdAt`+código) o crea una. Códigos de 4 letras del alfabeto
  `ABCDEFGHJKLMNPQRSTUVWXYZ` (sin I ni O), normalizados (mayúsculas, sin
  espacios); `do/while` hasta código no usado (15 §4).
- Límites de 15 §7: crear 2 salas seguidas desde la misma conexión →
  `DEMASIADAS_SOLICITUDES`; tope de salas → `SERVIDOR_LLENO`.
- Revancha (15 §2): `Rematch` marca `ready=true` del remitente
  (`Room.handleRematch`); `afterMatch` reabre la sala (`ready=false`, semilla
  nueva, `OPEN`); todos listos → cuenta regresiva por la misma ruta que
  `ReadyToggle`; en `IN_MATCH` → `SALA_EN_PARTIDA`; en `COUNTDOWN` se ignora.
- La sala vacía sigue cerrando a los 10 s (F2). **Diferido**: el cierre de
  sala inactiva a 10 min (15 §3) — anotado en `docs/decisiones.md` (la sala
  vacía ya cierra a los 10 s y una sala con jugador presente no queda colgada;
  se reevalúa en F4/F5).

**Cliente (commit `139bb29`)**
- Estado `ROOM_MENU` con `RoomMenuForm` **pura** (testeable sin libGDX:
  navegación, cursor de lista, código de 4 chars tolerante a minúsculas y
  espacios, toggles) + `RoomMenuView` (libGDX): Partida rápida, Crear (P
  alterna pública/privada), Unirse con código, lista de públicas que se
  refresca sola ~3 s (las en partida se ven pero no se unen).
- Lobby con **código enorme** (fuente 2.3×, esquina superior derecha) + chip
  de visibilidad; pantalla de fin `GAME_OVER` con revancha (R/ENTER/SPACE) y
  salir de la sala (ESC); guarda del `RoomUpdate` rancio (la sala reabierta
  no pisa el `GAME_OVER`).

**Tests de 15 §9** — `MultiRoomTest` (códigos sin colisión en 1000
generaciones y solo del alfabeto, `normalizeCode`, carrera al último puesto:
4 joins a sala sola → 3 sientos y el cuarto espera, `quickPlay` elige la más
antigua, modo sala única reintenta) + `MultiRoomIntegrationTest` (6 clientes
falsos en 2 salas juegan partidas separadas, la caída de un cliente no afecta
a la otra sala, `SALA_NO_EXISTE`/`SALA_LLENA`/`SALA_EN_PARTIDA`, privadas
fuera de la lista pero unibles con código, tope de salas, rate-limit, sala
vacía se retira y el código queda libre, `hostId` por sala) +
`RoomMenuFormTest` + `NetSessionTest` (+19). Transferencia de anfitrión:
cubierta por `ServerIntegrationTest` (F2, sigue verde) + aserciones `hostId`.

`mvn -q verify` verde: **494 tests** (core 279 / server 60 / client 155).

## Verificación en vivo — runbook `demo-f3-fase-7` (corrida 6, FAIL=0)

`run-fase7.sh`: servidor online (multi-sala) + 6 clientes (5 bots headless
`BotFase7` por sockets reales + Ana gráfica en Xvfb :95) + OCR/pixel scan.
**24 checks (0→12b), todos OK**, capturas en `demo-f3-fase-7/capturas/`:

- Check 0: servidor multi-sala (máx. 4). Checks 1/6/6b: QuickPlay agrupó
  A+B+Ana en ZWAC con host=A (id 1). Checks 3/3b/8/8b: D creó JVEP ≠ ZWAC
  (id 4) y ambas salas arrancaron con **anfitriones distintos**.
- Check 2: menú OCR exacto «Elige una sala» (GLOW=175 px). Check 4: la lista
  creció con JVEP (WALL_TOP 258→508 px; OCR orientativo lee ambos códigos).
- Checks 5a/5b/5c: código enorme ZWAC visible (GLOW=392 px) y leído por OCR
  **4/4** (`OCR_PSM=8`, ver bugs), chip «PÚBLICA» en CRYSTAL (72 px).
- Checks 7a/7b: QuickPlay puso a E y F en JVEP (ZWAC llena/en partida).
- Checks 9a–9e/10: **MatchEnd disjuntos por sala** — ZWAC=[1 2 3],
  JVEP=[4 5 6],ids disjuntos (las partidas NO se mezclaron), B y E/F
  registraron el mismo resultado que A y D; el servidor reportó ambos fines.
- Check 11: OCR lee «revancha» en la pantalla de fin de Ana (GLOW=454 px).
- Checks 12a/12b: revancha en vivo de D/E/F con **semilla nueva**
  (771089823400471537 → 771666449452866672) y **2.º «partida empezó»** en
  JVEP en el log del servidor.

Historial de corridas: 1–2 fallaron por logs rancios de una corrida previa
(el script ahora borra `bot*.log`/`client-*.log` y pidfiles al empezar); 3
llegó a los checks 0–8 y luego reventó el hilo de la sala con el bug de
`GuardSpawner` (abajo); 4 llegó a check 11 y falló la revancha (el runbook
lanzaba a D/E/F sin el argumento `rematch` — bug del script, no del juego);
5 falló solo el umbral del check 5a (calibrado con glifos redondos); 6 verde.

## Bugs encontrados y correcciones

1. **`GuardSpawner` ofrecía casillas que reventaban el hilo de la sala**
   (SEVERE `sala ZQGJ: fallo en runOnce — IllegalArgumentException: el origen
   de la patrulla (21,10) no es pisable`, ~90 s del escalado, corridas 3).
   Causa raíz: `WorldMap.grid()` devuelve copia defensiva y el `World` muta
   la suya al romper bloques — una casilla cuyo bloque rompió un proyectil es
   pisable en la retícula **viva** pero sigue siendo bloque en la **generada**,
   y `PatrolRoute.compute` valida el origen sobre la generada. Bug latente
   desde fase 3, dependiente de semilla, destapado por el runbook (más
   semillas). Fix: las candidatas deben ser pisables en **ambas** retículas
   (`GuardSpawner.candidates`), con test de regresión sobre la semilla que
   revivió el bug (24026702172814420, LABERINTO — verificado que (21,10) es
   `DestructibleBlock` en la generada). Test escrito primero (rojo con el
   mensaje exacto de producción), luego la corrección.
2. **Bots sin keep-alive recibían EOF** (corridas 1–2: `READER_END`): el
   servidor cierra conexiones silenciosas a los 10 s (`SO_TIMEOUT` de
   `ClientSession`) y en el lobby la partida puede tardar decenas de segundos
   en arrancar. `BotFase7` pinguea cada 2 s mientras espera (el cliente
   gráfico ya pinguea vía `NetSession`).
3. **Runbook sin `rematch` en D/E/F** (corrida 4): tras el `MatchEnd` salían
   en silencio (`System.exit(0)`) y nunca enviaban `Rematch` — el check 12
   esperaba en vano. El servidor y el bot estaban bien (`handleRematch`
   verificado leyendo el código); era el script.
4. **OCR del código enorme inestable**: psm 6 (bloque) no lo lee a ningún
   escalado; psm 8 (palabra suelta) + 4× + `eng` lo lee exacto (confusión
   Q↔O tratada aceptando ≥3/4 letras; el GLOW >100 ya prueba el bloque).
   `ocr_region.py` += `OCR_SCALE`/`OCR_LANG`/`OCR_PSM` (backward compatible).
5. **Umbral del check 5a frágil**: calibrado con `ZQGJ` (397 px, glifos
   redondos); `UYDP` (letras finas) daba 192 px y fallaba el >250. Umbral
   >100 (dibujado = cientos de px; no dibujado = 0), con la legibilidad
   prueba el OCR 5b.
6. **Layout y color del cliente** (cazados en las corridas 3–5, fixes sin
   test visual propio — los checks del runbook los cubren): `RoomMenuView`
   con cajas de 44 px y hints dentro, lista en h-288, `>` en vez de `▶` (la
   fuente default no trae glifos de flecha/triángulo: saldrían □) y ayuda con
   palabras; `OnlineView` con el color GLOW del código grande puesto en
   `codeFont` (`font.setColor` no afecta a otra instancia — el código salía
   en blanco) y espaciado SALA 20 / código 48 / chip 92.

## SIN VERIFICAR

- Banner de súbita en vivo, signos de guardia e indicadores de efectos en
  vivo, reset de banners/cooldown en revancha jugada, «el guardia pierde al
  camuflado» en vivo: diferidos de fases anteriores (cubiertos por tests).
- LAN real entre dos laptops y el embebido `maxRooms=1` sin menú de salas:
  cubierto por tests (`EmbeddedServerTest`, `MultiRoomTest`,
  `ServerConfigTest`), no ejercitado en vivo.
- Cierre de sala inactiva a 10 min: **diferido** (decisión en
  `docs/decisiones.md`).

## Pendientes

- Fase 8: UML (estados de guardias, secuencia lobby→cristales→victoria,
  salas múltiples), auditoría exhaustiva, DoD de F3 e informe `cierre-F3.md`.
- F4: balance (sesiones de playtest — requieren el equipo humano), arte
  final (equipo humano; placeholders documentados), audio, efectos, UX,
  descubrimiento LAN.
