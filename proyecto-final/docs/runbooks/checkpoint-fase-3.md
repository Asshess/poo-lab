# Checkpoint — F1 · fase 3 (cliente render, modo solo)

Cierre: 21/12/2026. Rama `feat/F1-nucleo-offline`, HEAD `7646dd5` (pushed a `origin`).

## 1. Qué quedó funcionando y cómo lo verifiqué

El cliente libGDX (`GameView`) pinta el núcleo offline sobre `vault01` y el
jugador juega en modo solo (sin red). El cliente **solo envía intenciones** a
`LocalSession`, que corre el game loop a 30 Hz con un reloj inyectable (testeable
sin libGDX); las reglas las decide `World` en `core`.

- **Build verde:** `mvn -q verify` → BUILD SUCCESS, **111 tests** (core 75,
  server 6, client 30), 0 fallos.
- **Verificación en vivo (Xvfb `:95` + pixel scan)**, no solo tests. Se lanzó el
  cliente real (`DesktopLauncher --name Ana`, ventana 768×448) y un driver
  (`/tmp/opencode/Drive.java`) movió las teclas con AWT Robot y capturó la
  ventana con ImageMagick `import`. Cada punto del DoD se confirmó con análisis
  de píxeles (bounding boxes por color y diffs entre frames):

  | Punto del DoD | Evidencia medida |
  |---|---|
  | Ventana muestra `vault01` | muros, damado, cajas, zona «1» visibles en `sel`/`spawn` |
  | WASD mueve el héroe | blob cian 20×20: PNG y 48→68 (150 ms de `S`, 4.5 t/s); se movió a la col 11 |
  | J dispara proyectil visible | blanco 6×6 en (383,194) en `fire_lane`, ausente en el control `spawn` |
  | Bloques desaparecen al recibirlo | diff `pre`→`post`: **1024 px** (1 casilla 32×32) marrón (122,92,62) → piso (28,41,64) |
  | K activa habilidad con cooldown visible | proyectil perforante 6×6 + barra de cooldown que se rellena (diff `ability`→`cooldown` 275 px en el HUD) |
  | Esc pausa con controles | overlay «PAUSA» + líneas de controles (render ASCII legible) |
  | 3 clases seleccionables con color/habilidad | `sel`: 3 tarjetas; escudo Tanque GLOW 732 px (28×32) cubre al héroe; muro Saboteador violeta 32 px nuevo tras K |

  Capturas y análisis: galería en `docs/runbooks/capturas-fase-3/galeria.html`.

## 2. Bugs encontrados

- **Causa raíz del «crate no se rompe» (antes de este cierre):** la mira inicial
  del héroe es `(1,0)` (derecha) y solo cambia al moverse; el driver disparaba
  por una lane equivocada. No era un bug de código: se corrigió la secuencia del
  driver (lane col 15 libre para el proyectil, col 11 para romper la caja). La
  ruptura quedó demostrada con el diff de 1024 px.
- No hubo que reescribir tests: los fallos de libGDX de F0 (`Color(int)`,
  `SpriteBatch.draw(float×4)`, instancias GL en el constructor) ya estaban
  resueltos en `GameView`.

## 3. Sin verificar

- **Fase 3 no incluye** (por alcance de `docs/PROMPT-F1.md` §5): cristales,
  Núcleo generador, zonas con puntuación, muerte/respawn, guardias, bonus, red y
  salas. Semilla fija del modo solo: `12345L`.
- La verificación en vivo usa una ventana 768×448 con `vault01`; otros mapas no
  se renderizan en vivo en esta fase (sí se testean en `MapLoaderTest`, 13 tests).

## 4. Lo que debe hacer el usuario

- Revisar la galería: `docs/runbooks/capturas-fase-3/galeria.html` (rutas
  relativas, abrir en el navegador).
- Opcional, ver la app en su propia X:
  `mvn -q clean package` y luego
  `java -jar client/target/client.jar --name Ana`.

## 5. Decisiones pendientes

- Ninguna bloqueante para pasar a **F1 fase 4** (UML + auditoría exhaustiva).
- Recordatorio: el arte final (texturas/audio reales) lo decide el usuario en su
  chat de Claude Web; no bloquea.

## 6. Trucos del entorno descubiertos (para fases futuras)

- `pkill -f DesktopLauncher` mata la propia shell (el comando contiene el
  string). Matar por PID.
- `Robot.createScreenCapture` cuelga en Xvfb → capturar con `import -window <id>`.
- `Robot.mousePress` falla (sin rueda); `keyPress`/`keyRelease` sí, y el foco
  llega a LWJGL sin WM.
- El héroe en la fila 1 queda en el **top** de la pantalla (PNG y≈40–57), no en
  el centro: los filtros de pixel por `y>=60` lo pierden.
- libGDX 1.14.2: `Color.valueOf("#hex")` (no `Color(int)`), siempre
  `draw(whiteSprite,x,y,w,h)`, y SpriteBatch/BitmapFont/Pixmap/Texture/Sound solo
  desde `create()`.
