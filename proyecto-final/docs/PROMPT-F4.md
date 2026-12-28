# PROMPT-F4 — Juice, audio, UX y mecánicas extra (M1-M9)

Prompt de ejecución para **Claude Opus**. Ejecutar fase por fase, con
checkpoint al final de cada fase y **parada solo en decisiones
irreversibles, caras o que solo sabe el usuario** (objetivo permanente del
usuario del 27/12/2026: «que el proyecto esté completado en su totalidad
solamente faltando implementar el arte por parte del equipo humano»). Este
documento es la fuente de verdad del encargo.

## 1. Rol y misión

Eres el desarrollador senior del proyecto **Crystal Heist 2D** (POO UCAB,
Java 21 + Maven multi-módulo + libGDX cliente / servidor headless). F3 está
cerrada y verificada (DoD superado en vivo). Tu misión en F4: que el juego
**se sienta y se vea como un juego** — audio completo, efectos (juice), UX
pulida — y que las **mecánicas extra M1-M9** del doc `16` queden
implementadas, testeadas y tras compuerta arcade, con el comportamiento por
defecto **idéntico al PDF**. El arte final y el balance son del equipo
humano: tú dejas todo listo para que sustituir placeholders sea mecánico.

## 2. Contexto verificado (estado real del código, 27/12/2026)

### 2.1 Lo que ya existe (no rehacer)

- **Audio:** `client/SfxSynth` (síntesis PCM 16-bit) con 4 SFX
  (`shoot`, `hit`, `blockBreak`, `ability`) + `WavWriter`; los `.wav` viven
  en `client/src/main/resources/sfx/` y `client/dev/SfxGenerator` los
  regenera. `GameView` (solo) y `OnlineView` (online) cargan los 4 con
  `Gdx.audio.newSound`. **No hay música, ni volúmenes, ni mute, ni SFX del
  resto del catálogo.**
- **Efectos:** ninguno más allá de los marcadores: signo «!»/«?» de guardia
  (`OnlineView` ~1109, fase 6), niebla = oscurecimiento simple
  (`client/FogOfWar`, decisión 10), barra de cooldown con color de clase
  (fase 6), halo de cristales y brillo propio. **Sin partículas, sin
  screenshake, sin números flotantes, sin destello de daño.**
- **UX:** `MainView` (menú), `ConnectForm`/`ConnectView` (IP/puerto a mano),
  `RoomMenuForm`/`RoomMenuView` (menú de salas), lobby con código enorme,
  pantalla de fin con stats (bajas + cristales + semilla) y revancha,
  indicador de ping, mensajes de error (`ErrorMsg`). Pausa solo en modo
  solo (`GameView`). **Sin menú de ajustes/volumen, sin pantalla de
  controles, sin descubrimiento UDP LAN, sin cierre de sala inactiva.**
- **Mecánicas:** `GameMode.SUPERVIVENCIA` existe (enum) pero no es jugable.
  **No existe `Features`/`MatchRules`/`Mutator`** (F3 los diferó
  explícitamente). M1-M9 sin implementar.
- **Protocolo:** `VERSION=5`, `MessageType` 24, `EventKind` 20,
  `ErrorCode` 10. Framing `[int longitud][byte tipo][payload]`, máx 64 KB.
- **Servidor autoritativo** con `World` de dominio puro, guardias con State
  (Patrol/Chase/Search), `PathFinder`, `VisionSensor`, bonus con
  `BonusFactory`, `ExtractionVictory`, muerte súbita, salas múltiples con
  revancha. 494 tests verdes; cobertura core 93,6 % / server 87,0 % /
  client 33,1 %.

### 2.2 Lo que falta (el encargo de F4)

1. **Audio** completo (catálogo `06` §6.2 + música `06` §6.3 + volúmenes).
2. **Efectos** Tier S de `07` §2 (S1-S9; S10 ya existe en F3) + el 80/20
   de `07` §8: A1 (niebla con luces), A2 (minimapa), A8 (números
   flotantes), A11 (latido + viñeta) + A3 (flecha a la zona, la comparte
   M4).
3. **UX**: A4 (menú de ajustes/pausa: volumen, fullscreen, controles),
   controles visibles en lobby, **descubrimiento UDP LAN** (`13` §4.4:
   `LanDiscovery`, DISCOVER/OFFER, puerto 5556), **cierre de sala inactiva
   10 min** (`15` §3, diferido de F3).
4. **Mecánicas M1-M9** (`16` §4) completas, tras sistema
   `Features`/`MatchRules` con panel `--dev` (`16` §2) y eventos nuevos
   (`16` §6). **Sin recortes** (decisión del usuario, §3.1).
5. **S10 ampliado**: `MatchEnd` con más stats (muertes, bloques, daño) —
   cambio de protocolo, se agrupa en el bump V6 (§3.4).
6. **DoD de F4** (plan `03`): «grabar el video de 2 minutos y que se vea
   como un juego».

## 3. Decisiones cerradas (no re-litigar)

1. **M1-M9 todas, sin recortes** (usuario 27/12: «no se recorta NADA, hay
   tiempo»), pese a la regla de `16` §7. Todas quedan tras `Features` con
   default OFF/`NONE`: con `Features.NONE` y mutador `NONE` el juego es
   **idéntico al PDF** (checklist `16` §9, prueba automática). La compuerta
   arcade (qué mecánica se queda encendida por defecto) la decide el equipo
   humano en playtest (`16` §3); la IA no puede jugar: implementa, testea,
   documenta y deja el flag.
2. **Supervivencia (RF-23) DIFERIDA**: se reevalúa al final de F4 si sobra
   tiempo real (RF-23 es «O» en `01`; decisión del equipo 29/11 en `07` §9).
   No es fase de este PROMPT salvo OK explícito del usuario.
3. **Arte = placeholders** (`06` §7): `AssetCatalog` con todas las rutas
   como constantes, un atlas por categoría, nombres `snake_case`; sustituir
   un placeholder no toca lógica. El arte final lo produce el equipo humano.
4. **S10 en el bump V6**: `MatchEnd` se amplía (muertes, bloques rotos,
   daño) junto con la superficie de protocolo de M1-M9 — un solo bump
   `VERSION 5→6` diseñado por completo en la fase 5.
5. **Balance = equipo humano**: NO se tocan los números existentes de
   `GameConfig` (los ajustes de `16` §5 se prueban en playtest). Las
   mecánicas nuevas **sí** añaden constantes nuevas a `GameConfig`
   (documentadas en `decisiones.md`): ruido, sobrecarga, barriles, sabueso,
   esquiva, cristal mayor, umbral de líder.
6. **Audio 100 % síntesis procedural** (extensión de `SfxSynth` + loops
   cortos en `.wav` con `Music.setLooping`): sin assets externos, sin
   licencias que declarar, testeable; el equipo humano puede intercambiar
   packs CC0 después vía `AssetCatalog` (fila en `CREDITS.md` cuando entre
   arte externo).
7. **Cierre de sala inactiva 10 min** (`15` §3): sí, en la fase 4 (diferido
   de F3 fase 7).
8. **Reglas de arquitectura de F3 siguen vigentes** (`AGENTS.md`): servidor
   manda; un hilo por sala; determinismo con `Rng` inyectado; `Hero.
   takeDamage` puerta única del daño; protocolo con tests de codec; sin
   Singleton; dependencias por constructor.

## 4. Reglas duras (violación = bug, no preferencia)

- **Nada de números mágicos de balance fuera de `GameConfig`/`MatchRules`.**
- **Determinismo:** aleatoriedad con semilla inyectada; prohibido
  `Math.random`; prohibido iterar `HashMap`/`HashSet` sobre estado de
  juego; temporizadores en ticks o reloj inyectado (nada de
  `System.currentTimeMillis` regado — salvo display puro de cliente como
  las partículas, que no afectan simulación).
- **El cliente nunca decide reglas:** ruido, sobrecarga, líder, barriles,
  esquiva y premios los decide el servidor; el cliente dibuja eventos.
  (Excepción: predicción/interpolación display-only ya establecida.)
- **`Features.NONE` + mutador `NONE` = PDF exacto:** el runbook
  `demo-f3-dod` debe seguir verde al final de cada fase (regresión).
- **Cada mensaje/evento nuevo:** test de ida y vuelta de su codec +
  actualizar `docs/plan/04` y `15` + bump de `protocolVersion` si cambia el
  contrato.
- **Cada bug de producción:** primero test que lo reproduce (rojo), luego
  la corrección.
- **Sin `System.out` en producción** (`java.util.logging`); sin Singleton;
  recursos cerrados (`try-with-resources`, `dispose()` en libGDX).
- **Javadoc** en clases públicas de `core` y API pública de `client`;
  nombres en inglés, comentarios/commits en español.
- **Nada de `Thread.sleep` en tests de dominio** (reloj inyectado).
- **Un commit por problema**, `tipo(área): qué`, y antes de cada commit
  `git diff --cached --stat`; push solo de la rama propia.
- **Fila en `AI-LOG.md` por fase** (y por mecánica si hubo IA en assets).
- **No tocar `docs/plan/`** para cambiar decisiones (anotar en
  `docs/decisiones.md`).

## 5. Protocolo de F4 (contrato V6, diseñado en la fase 5)

Superficie completa que se diseña y se bump-ea **una vez** en la fase 5
(`VERSION 5→6`), implementada por fases posteriores:

- **Eventos nuevos (`EventKind` 20→28, apéndiceados, ordinales intactos —
  `16` §6):** `NoiseEmitted(pos, radio, fuente)`, `SurgeWarning(
  segundosRestantes)`, `SurgeFired`, `LeaderMarked(heroId)`,
  `LeaderCleared`, `BarrelExploded(col, fila)`, `DashUsed(heroId)`,
  `AwardsComputed(listaDePremios)`.
- **Mensajes nuevos (`MessageType` 24→…, apéndiceados):** selección de
  mutador/estilo de mapa por el anfitrión (`SetMatchOptions` o similar —
  `15` §6 lo dejó pendiente: «el mutator llega con F4»), y stats ampliadas
  en `MatchEnd` (`PlayerResult` += muertes, bloques, daño; S10).
- **`Snapshot`:** solo si una mecánica necesita un campo estable (p. ej.
  cristal mayor `kind`, barriles en la cuadrícula — la cuadrícula ya viaja
  en `MatchStart`; el barril es un carácter nuevo, no un mensaje).
- Cada cambio con su test de codec y su fila en `docs/plan/04` §4 y `15` §6.

## 6. Fases, checkpoints y paradas

Cada fase termina con la skill `cerrar-checkpoint`: comprobaciones
automáticas (`mvn -q verify` verde + runbook `demo-f3-dod` verde con
`Features.NONE`), recorrido vivo cuando haya algo visible, informe en
`docs/runbooks/checkpoint-F4-fase-N.md`, fila en `AI-LOG.md`, commit y push.
**Checkpoint ≠ parada:** se continúa a la siguiente fase reportando; solo se
para en lo irreversible/caro/solo-del-usuario.

### Fase 0 — Preflight y línea base

- `mvn -q verify` verde (494 tests) y `bash docs/runbooks/demo-f3-dod/run-dod.sh`
  FAIL=0 sobre los jars actuales (línea base de regresión de F4).
- Verificar `ffmpeg` con `x11grab` (existente: 8.0.1) para el DoD de video.
- Crear rama de trabajo `feat/F4-juice-mecanicas` **o** seguir en
  `feat/F3-reglas-completas` hasta el merge del usuario — decidir y anotar
  (recomendación: seguir en la rama actual hasta que el usuario fusione F3;
  F4 appenda encima, un solo push al final de cada fase).
- Checkpoint: `checkpoint-F4-fase-0.md` con las cifras de línea base.

### Fase 1 — Audio completo

- **Catálogo `06` §6.2** vía extensión de `SfxSynth` (síntesis, misma
  técnica que los 4 actuales): interfaz (hover, click, listo, cuenta
  3-2-1, inicio, victoria, derrota), héroes (disparo, daño, muerte,
  respawn, escudo ON/OFF, embestida, perforante, trampa colocar/explosión),
  cristales (aparecer, recoger **con pitch creciente** S8, derramar,
  depositar, tic-tac de cuenta final), bonus (los 4 efectos), guardias
  (alerta «!», persecución loop suave, pérdida de objetivo, golpe), mapa
  (bloque roto ✓ existe, zumbido del núcleo, alarma de cuenta final).
- **Música `06` §6.3 (mínimo viable):** loop de menú, loop de partida
  (~8-16 s sintetizados, `Music.setLooping(true)`), sting de victoria y
  capa «más intensa» para la cuenta final (mezcla: bajar música a 40 % y
  subir en cuenta final).
- **Mixer:** `AudioMixer` (clase pura testeable) con volúmenes master /
  música / SFX + mute; persistencia local (`config.json` del cliente, al
  lado de `client.properties`); el menú de ajustes (fase 4) lo edita.
- **Mapeo evento→SFX en clase pura** (`SfxMap` o similar, sin libGDX:
  dado un `GameEventMsg`/estado, ¿qué sonar y con qué pitch?) — testeable.
- Enganchar en `GameView` y `OnlineView` (mismo mapeo para ambos) +
  regenerar `.wav` con `dev/SfxGenerator` (commit de los assets generados;
  fila en `AI-LOG.md`).
- Tests: síntesis no-silenciosa y de duración correcta por SFX; mixer
  (mute, rangos); `SfxMap` cubre todos los `EventKind`.
- Checkpoint con recorrido vivo (Xvfb): una partida con checks de píxeles
  no, pero con **verificación de que los Sound se disparan** (log de
  cliente + captura del HUD si hay icono de volumen).

### Fase 2 — Efectos visuales Tier S + A8/A11

- **S1 destello de daño** (sprite blanco 80 ms + número flotante),
  **S2 screenshake** (trauma², offset decreciente en cámara — lógica pura
  `ScreenShake` testeable), **S3 partículas** (bloque roto, disparo,
  impacto — sistema `Particles` puro con pool, sin libGDX), **S4 brillo
  del jugador proporcional a cristales**, **S6 barra de HP con retraso**
  (barra roja interpola detrás), **S7 cuenta regresiva final dramática**
  (borde rojo pulsante + tic-tac + texto grande), **S8 pitch de recoger**
  (audio, fase 1), **S9 alerta de guardia** (signo «!» ya existe: añadir
  rebote + sonido).
- **A8 números flotantes** (daño y «cristal +1»: texto que sube y se
  desvanece — parte de S1 pero vale como componente propio testeable).
- **A11 latido** cuando HP < 25 % (sonido en loop) + **viñeta roja**.
- Todo efecto de display puro **no toca simulación** (el servidor manda);
  la lógica temporal (vibración, partículas, flashes, barras) vive en
  clases puras del cliente testeables sin libGDX (patrón `FogOfWar`/
  `HeroEffects`).
- Tests por clase pura + recorrido vivo con pixel scan de los efectos
  cazables (destello, viñeta, número flotante).

### Fase 3 — Niebla con luces (A1), minimapa (A2) y flecha de zona (A3)

- **A1:** upgrade de `FogOfWar` de oscurecimiento simple a **capa de
  oscuridad con agujeros de luz** alrededor de cada jugador (radio
  `glowRadius`), cristales y Núcleo (resplandor con seno, `06` §5); los
  rivales sin brillo se ocultan (la detección por brillo ya existe en el
  servidor — esto es display). Mantiene la decisión 10 como base
  (oscurecimiento), le añade luces. `FogOfWar` sigue siendo pura.
- **A2 minimapa:** cuadro pequeño con posición propia, zonas y cristales;
  **rivales solo si brillan** (regla de `07` A2). Puro (dibujo a partir del
  snapshot).
- **A3 flecha en el borde de pantalla apuntando a la Zona de Escape**
  (lógica de dirección reutilizable — la comparte M4 en fase 7).
- Tests: `FogOfWar` con luces (celdas visibles/ocultas por radio),
  minimapa (qué se dibuja de cada entidad), flecha (ángulo/posición de
  borde). Recorrido vivo: la niebla con luces se ve (pixel scan del
  gradiente alrededor del héroe).

### Fase 4 — UX: ajustes, LAN UDP y cierre de sala

- **A4 menú de ajustes/pausa local:** volumen (master/música/SFX con
  sliders o pasos), fullscreen, ver controles; accesible desde el menú
  principal y con ESC/tecla en partida online (menú local, no pausa la
  partida — el servidor manda; en solo sí pausa, ya existe).
- **Pantalla de controles** visible en lobby (`07` §6: WASD, J, K, ESC…)
  y en menú.
- **Descubrimiento UDP LAN (`13` §4.4):** `LanDiscovery` cliente
  (broadcast `CRYSTALHEIST|DISCOVER|1` al 5556, escucha `OFFER`) +
  servidor responde OFFER (nombre de sala/host/versión/puerto) cuando corre
  en modo LAN; el menú de salas muestra las partidas descubiertas + IP
  manual (ya existe). **El broadcast no funciona en redes con aislamiento
  de clientes** (`13` §4.5): la prueba real LAN es del usuario; aquí se
  verifica en localhost (broadcast a loopback) y con tests de protocolo de
  mensajes UDP.
- **Cierre de sala inactiva 10 min (`15` §3):** `RoomManager` cierra salas
  `OPEN` sin actividad (sin jugadores listos/acciones) a los 10 min;
  temporizador en ticks del game loop del servidor (no `currentTimeMillis`);
  test con reloj inyectado (actividad la reinicia; sala con partida en
  curso no se cierra; vacía ya cierra a los 10 s — no pisar).
- Tests: `LanDiscovery` (parseo DISCOVER/OFFER, versión), cierre inactiva
  (rojo→verde), ajustes (persistencia, rangos). Recorrido vivo: menú de
  ajustes navegable con teclado (xd.py) + OCR de «Volumen»/«Controles».

### Fase 5 — `Features`/`MatchRules` + panel `--dev` + protocolo V6

- **`core/rules`:** `Features` (flags: `noise`, `surge`, `mutators`,
  `leaderMark`, `bigCrystal`, `barrels`, `guardVariety`, `awards`, `dash`
  — nombres finales al implementar), `MatchOptions` (mutador + estilo de
  mapa, inmutable), `Mutator` (enum con modifiers), `MatchRules` (record
  con valores finales ya multiplicados; `MatchRules.of(Mutator)`).
- **Refactor controlado:** `World` deja de leer `GameConfig` directo para
  balance y lee el `MatchRules` inyectado (Strategy). **Con mutador `NONE`
  los valores son idénticos a `GameConfig`** (test de equivalencia). No
  mover clases de paquete (eso es «preguntar primero»); solo inyectar.
- **Elección:** el anfitrión elige mutador/estilo en el lobby o «Aleatorio»
  (`NONE` 40 % — `Rng` con semilla de la sala); banner grande al empezar +
  ícono en HUD. Mensaje `SetMatchOptions` (apéndiceado) + `RoomUpdate`
  lleva las opciones.
- **Panel `--dev` (`16` §2):** servidor con `--dev` expone interruptores en
  el lobby del anfitrión (mensajes de control); sin `--dev` el jugador solo
  ve mutador y estilo.
- **Protocolo V6:** diseñar e implementar **toda** la superficie de §5
  (eventos 20→28 + `SetMatchOptions` + `MatchEnd` ampliado con stats
  S10: muertes, bloques rotos, daño — el servidor ya las tiene o las
  acumula desde aquí; `PlayerResult` += campos, con test de codec y
  actualización de `docs/plan/04`/`15`). **Un solo bump.**
- Tests: `MatchRules.of` por mutador (valor final cambiado — `16` §M3),
  equivalencia NONE≡GameConfig, 40 % aleatorio (semilla fija, distribución),
  codec V6 completo, `Features.NONE` = PDF (el runbook DoD lo verifica en
  vivo al final de la fase).
- Esta fase es la más grande: si hay que dividir, dividir en 5a (core+
  refactor) y 5b (protocolo+panel), con checkpoint intermedio.

### Fase 6 — M1 Ruido + M2 Sobrecarga del Núcleo

- **M1 (`16` §M1):** fuentes/radio (disparo 6, perforante 9, embestida 7,
  explosión trampa 10, bloque roto 5, resto 0); audición por BFS desde el
  punto hasta el radio **con muros bloqueando**; el guardia pasa a
  **Búsqueda** hacia el punto (no Persecución); límite de reacción 3 s;
  evento `NoiseEmitted`; cliente dibuja ondas concéntricas tenues + «!»
  sobre el guardia que oyó. Mutador «Oído fino» (visión ×0.5, ruido ×2)
  depende de M1 (flag encendido solo con M1).
- **M2 (`16` §M2):** primera sobrecarga a 60 s, intervalo 75 s, máx 4 por
  partida; aviso 5 s (`SurgeWarning`: banner + luz roja pulsante + sirena);
  ráfaga de 4 cristales alrededor del Núcleo (**no cuentan** para
  `MAX_LOOSE_CRYSTALS`); todos los guardias pasan a Búsqueda hacia el
  Núcleo; `SurgeFired`.
- Tests (`16` §M1/§M2): disparo cerca → Búsqueda; mismo disparo detrás de
  muro → no; límite 3 s; sobrecarga en los segundos esperados con reloj
  inyectado, máx 4, ráfaga ≤ tope. Recorrido vivo: ondas visibles (pixel
  scan) o al menos eventos en log del bot.

### Fase 7 — M4 Líder marcado + M5 Cristal mayor

- **M4 (`16` §M4):** líder = mayor total (depositados + cargados) si ≥ 6;
  demás ven flecha pulsante en el borde (reutiliza la lógica de A3/fase 3);
  él ve ícono «Marcado»; se cancela al ser superado o bajar de 6; eventos
  `LeaderMarked`/`LeaderCleared`. Umbral 6 en `GameConfig` (constante
  nueva documentada; el playtest puede subirlo a 8).
- **M5 (`16` §M5):** `Crystal.kind` (`NORMAL`=1, `MAYOR`=3);
  `Inventory.weightUnits()`; la fórmula de peso (`01` §4.3) pasa a
  `weightUnits()` (con flag apagado, idéntico); cristal grande en cada
  sobrecarga (vale 3, pesa 3, brilla como tres — halo ×3); se derrama al
  morir y se deposita sumando 3. Snapshot: cristal lleva `kind`.
- Tests: líder (umbral, cancelación, evento), cristal mayor (valor/peso/
  depósito/derrame), fórmula de peso con flag ON/OFF.

### Fase 8 — M8 Premios y rango + M9 Esquiva + stats S10 en pantalla

- **M8 (`16` §M8):** el servidor acumula stats por héroe durante la
  partida (peso máx cargado a la vez, tiempo camuflado/sin detectar,
  bloques rotos, daño con trampas/barriles, guardias atraídos, muertes) y
  al terminar asigna **un título por jugador** (El Codicioso, El Fantasma,
  El Demoledor, El Artificiero, El Cebo, El Superviviente — categoría donde
  más destaca); evento `AwardsComputed`; la pantalla de fin muestra
  título + stats ampliadas (S10 del V6). **Rango local:** `profile.json`
  del cliente (partidas, victorias, cristales depositados) con nivel con
  nombre (Ratero → Carterista → Atracador → Cerebro); local y editable a
  mano; sin cuentas ni servidor de perfiles (`16` §8).
- **M9 (`16` §M9):** tecla Shift (configurable? no — tecla fija
  documentada): salto corto 2.5 casillas en 0.15 s, cooldown 4 s, **más
  corto con más peso** (× factor de velocidad), sin invulnerabilidad al
  inicio, **el Tanque no la tiene**; evento `DashUsed`; el servidor valida
  (cooldown/peso/clase) — el cliente predice display-only.
- Tests: títulos (una categoría gana cadauna; empates deterministas),
  perfil (persistencia, niveles), esquiva (cooldown, distancia con peso,
  Tanque excluido, validación servidor).

### Fase 9 — M6 Barriles explosivos + M7 Guardias con variedad

- **M6 (`16` §M6):** `ExplosiveBarrel` subclase de `Tile` (polimorfismo
  para el informe) con `onHit` propio: al romperse explota — 30 de daño en
  radio 1.5, rompe bloques vecinos (cadena con 0.2 s de retraso visible),
  ruido radio 10 (M1), daña a quien esté cerca **incluido quien disparó**;
  el generador (`14`) convierte 2-4 bloques en barriles (con su espejo)
  **sin cambiar reglas de validación** (cuentan como bloques para caminos);
  carácter nuevo `B` en la cuadrícula; evento `BarrelExploded`. **No está
  probado en el prototipo del generador**: test del generador con barriles
  (300 semillas por estilo, como el resto) + test de cadena + test de
  dañofriendly-fire.
- **M7 (`16` §M7):** **Sabueso** subclase de `Guard` con `VisionSensor`
  distinto (velocidad 5.0, no ve, detecta por ruido y brillo ×1.5, 40 HP,
  daño 15; aparece pasados los 3 min — escalado de guardias lo respeta).
  **Cámara** (opcional en el doc, **sí** por decisión del usuario): fija en
  un muro, cono 120° × 7 casillas que gira; al detectar, alerta a los 2
  guardias más cercanos; desde el inicio; el generador las coloca en muros
  (ir a la última por su dificultad de validación). Reusa el patrón State
  de `05`.
- Tests: barriles (generador, cadena, daño, ruido), sabueso (detección por
  ruido/brillo, no visión, HP/daño, timing), cámara (cono, rotación,
  alerta a 2 cercanos, colocación en muros).

### Fase 10 — UML, auditoría, DoD de video y cierre de F4

- **UML:** actualizar `docs/uml/` con todo lo público de F4 (`Features`,
  `MatchOptions`, `Mutator`, `MatchRules`, `ExplosiveBarrel`, guardias
  nuevos, `AudioMixer`/`SfxMap`/`Particles`/`ScreenShake`/`FogOfWar` con
  luces, `LanDiscovery`, eventos V6) — checklist `16` §9. Exportar SVG+PNG
  (recordar el config `maxTextSize` para `02`).
- **Auditoría:** `scripts/auditar.sh` EXIT=0 (mismas herramientas que F3).
- **DoD de F4 (plan `03`): «grabar el video de 2 minutos y que se vea como
  un juego».** Runbook `demo-f4-video`: escenario guionizado (menú →
  ajustes → lobby con mutador → partida con bots que ejercitan las
  mecánicas activas vía `--dev`/`MatchOptions` → efectos → pantalla de fin
  con premios) grabado con `ffmpeg -f x11grab` sobre Xvfb :95 (ventana
  768×448 o mayor), ~120 s. Verificación: `ffprobe` (duración 100-140 s,
  códec), muestreo de fotogramas (brillo medio > umbral — no negro), y
  checks de píxeles/OCR sobre fotogramas clave (menú, HUD con ícono de
  mutador, efectos, premios). El video queda en
  `docs/runbooks/demo-f4-video/` (local; no se sube a git si pesa —
  anotar dónde).
- **Reevaluar Supervivencia** (§3.2): si todo lo anterior está verde y con
  margen, plantear al usuario implementarla o dejarla diferida (decisión
  suya).
- **Informe:** `docs/runbooks/cierre-F4.md` (formato `cierre-F3.md`): qué
  quedó y cómo se verificó (cifras), bugs, qué debe hacer el usuario
  (playtest A/B `16` §3 para la compuerta arcade, arte final, LAN real),
  pendientes y SIN VERIFICAR. Fila en `AI-LOG.md`. **Push de la rama.**

## 7. Lectura obligatoria antes de escribir código (en orden)

1. `AGENTS.md` (reglas de arquitectura y estilo) y `docs/decisiones.md`.
2. `docs/plan/16-mecanicas-extra.md` (§2 interruptores, §4 mecánicas, §6
   eventos, §9 checklist) — el contrato de las mecánicas.
3. `docs/plan/07-juice-extras-y-personalidad.md` (Tier S/A/B y el 80/20).
4. `docs/plan/06-assets-y-audio.md` (§5 efectos visuales, §6 audio, §7
   integración de assets).
5. `docs/plan/13-modo-lan-y-online.md` §4.4 (descubrimiento UDP) y
   `docs/plan/15-salas-y-matchmaking.md` §3 (cierre inactiva) y §6 (estado
   del protocolo).
6. `docs/plan/02-arquitectura-y-uml.md` (dónde vive cada paquete nuevo:
   `rules` para Features/MatchRules/Mutator; cliente para display puro).
7. Código: `GameConfig`, `World` (qué lee de balance hoy), `Guard`+states,
   `Tile`/`DestructibleBlock` (para `ExplosiveBarrel`), `Crystal`/
   `Inventory`, `MatchEnd`/`PlayerResult`, `SfxSynth`/`WavWriter`,
   `FogOfWar`, `OnlineView`/`GameView` (dónde engancha), `RoomManager`
   (cierre inactiva), `MainView`/`RoomMenuView` (ajustes y LAN).
8. Checkpoints de F3 (`docs/runbooks/checkpoint-F3-fase-*.md`) y
   `cierre-F3.md` (qué se hizo y cómo se verificó).

## 8. Qué NO es F4 (si aparece, anotar y no hacer)

- **Arte final** (sprites, tiles, logo, fondos): equipo humano; placeholders
  + `AssetCatalog` listos (§3.3).
- **Balance y playtest:** números existentes de `GameConfig` y la compuerta
  arcade (qué flags quedan ON por defecto): equipo humano (§3.1, §3.5).
- **Supervivencia (RF-23):** diferida (§3.2), salvo OK explícito.
- **Cuentas, base de datos, chat, progreso en servidor, más de 3 clases,
  variedad de armas/loot** (`16` §8).
- **Merge a `main`, tag, VPS/producción:** decisión del usuario (señalar,
  no hacer).
- **Refactors grandes o mover clases de paquete** fuera del inyectado de
  `MatchRules` (preguntar primero).

## 9. Informe final de F4

Al terminar la fase 10: `docs/runbooks/cierre-F4.md` con el mismo formato
de `cierre-F3.md` (qué quedó funcionando y cómo se verificó con cifras
reales; bugs con su test de regresión; qué debe hacer el usuario —comandos
exactos, playtest A/B, arte; decisiones pendientes como preguntas con
recomendación; SIN VERIFICAR explícito; regla de recorte aplicada —
ninguna, por decisión del usuario).
