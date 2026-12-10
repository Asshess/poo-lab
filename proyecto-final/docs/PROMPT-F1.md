# PROMPT-F1 — Núcleo jugable offline (F1)

Prompt de ejecución para **Claude (asistente, rol permanente de Senior Desarrollador de Videojuegos: profesional, crítico y realista)**, que hace de equipo completo: arquitectura, código, tests, UML y QA. El cliente final es la profesora de POO (UCAB) y el equipo de tres integrantes (el usuario es revisor, tester GUI y decisor). El estándar de calidad es el de `AGENTS.md`: POO bien aplicada (pilares y patrones solo donde resuelven un problema real), UML coherente con el código y producto funcionando. Ejecutar fase por fase, con checkpoint y **parada obligatoria** al final de cada fase hasta recibir el OK del usuario. Este documento es la fuente de verdad del encargo.

## 1. Contexto

| | |
|---|---|
| Repositorio | `poo-lab` (raíz), proyecto en `proyecto-final/`; remote `git@github.com:Asshess/poo-lab` |
| Rama base | `feat/F0-fundaciones` (push a origin; `main` intacta en `45bd7f3`) |
| Rama de trabajo | **`feat/F1-nucleo-offline`** (se crea desde `feat/F0-fundaciones`) |
| Stack | Java 21 (temurin, `JAVA_HOME=/home/ashes/tools/temurin-21`), Maven 3.9.16, libGDX 1.14.2 (solo módulo `client`) |
| Módulos | `core` (dominio puro) ← `server` (spike F0, **no se toca en F1**); `core` ← `client` |
| Idiomas | Código y nombres en inglés; Javadoc, commits, docs y mensajes en español |
| Plan | `docs/plan/03` (tabla F1, líneas 50–67), `docs/plan/01` (RF y balance), `docs/plan/02` (arquitectura, patrones, eventos, `World` §8), `docs/plan/16` (Features), `docs/plan/06` (assets/audio), `docs/plan/07` (controles) |
| Decidido | `docs/decisiones.md` (manda sobre el plan si hay discrepancia) |

### Diagnóstico verificado (estado real, contrastado con el código el 10/12)

- **F0 completo:** `mvn -q clean verify` verde, **40 tests** (34 core + 6 relay). JARs shade: `server/target/server.jar` (28 KB), `client/target/client.jar` (14 MB con natives).
- **`core` ya tiene** (paquetes `ve.ucab.crystalheist.*`): `rules.GameConfig` (balance del enunciado + fórmulas puras `effectiveSpeed`/`glowRadius`/`detectRadius`; **aún no** tiene las stats de las 3 clases), `model.Vec2`/`model.Rect` (records inmutables en unidades de casilla), `model.Direction` (8 direcciones; diagonales solo FUN), `map.MapLoader`/`map.WorldMap`/`map.Tile`/`map.MapIntegrityException` + `maps/vault01.txt` (31×19, 48 bloques, 2 marcadores de guardia, BFS de integridad), `net.ProtocolException`.
- **`WorldMap` es inmutable** (Javadoc: en F2 el `World` trabajará sobre una copia mutable para bloques rotos y muros del Saboteador) → en F1 el `World` debe **copiar la retícula a `Tile[][]` mutable** al construirse.
- **`server`:** solo el spike F0 (`SpikeRelay`, `SpikeProtocol` con framing 4 bytes + UTF-8 y tope 64 KB, `SpikeClient`). En F1 **no se toca**; en F2 se reemplaza por el protocolo real (el framing pasa a `core.net`).
- **`client`:** `DesktopLauncher`, `LauncherConfig` (parsea `--host/--port/--name`), `SpikeGame` (ventana 768×448, WASD/flechas, beep 440 Hz). En F1 `SpikeGame` se **reemplaza** por las pantallas reales; el launcher y el parse de argumentos se conservan y extienden.
- **API libGDX 1.14.2 (fallos reales de F0, no volver a caer):** `newSound(FileHandle)` (no `newSound(String)` de archivo), `SpriteBatch` no tiene `getSprite()`, `ApplicationListener` exige `pause/resume/resize`, y todo gráfico se libera con `dispose()`.
- **Verificación headless probada en F0:** Xvfb `:95` + captura AWT `Robot` (`/tmp/opencode/Shot.java`) + scan de píxeles en Python puro sin PIL.
- **CI:** job `proyecto-final` (temurin 21) en `.github/workflows/ci.yml` de la raíz; corre al abrir PR. PR solo con aprobación del usuario y revisión humana.
- **Arte:** D1–D6 pendientes del chat de arte del usuario; no bloquean F1 (se usa paleta temporal, ver decisión 3 de la sección 2).

## 2. Decisiones cerradas (no re-litigar)

1. **Arquitectura (✅ 10/12, confirma el 🟡 de decisiones.md):** `World` vive en `core` (dominio puro, sin libGDX ni `java.net`); `GameLoop`, `Room` y red viven en `server` (F2); `LocalSession` vive en `client`. Motivo: el modo solo de F1 instancia `World` en el proceso del cliente con el **mismo código** que el servidor simulará en F2 — no hay dos simulaciones que mantener sincronizadas.
2. **Orden de fases (✅ 10/12):** la entrega pasó a **enero** → se respeta el orden del plan (F0→F1→F2→F3→F4→F5) **sin recortes**: F2 conserva VPS (2.10) y `EmbeddedServer`/LAN (2.12–2.14) donde el plan los pone. El ritmo lo fijan los checkpoints, no las fechas.
3. **Paleta de F1 (✅ 10/12):** temporal = la oscura del moodboard (`docs/visual/17-moodboard-visual.html`, dirección "oscuro + glow de cristal"). En F4 se repinta con los hex que decida el chat de arte: cambio de constantes, no de arquitectura.
4. **Controles (plan `07`):** `WASD`/flechas mover, `J` disparar, `K` habilidad, `Esc` pausa. Se muestran en la pantalla de pausa.
5. **Mapa de F1:** `vault01` (F0). Los 2 marcadores de guardia se pintan como decoración gris (IA de guardias es F3). "Mapa vacío" del DoD = sin entidades: sin cristales, sin bonus, sin guardias activos, sin puntuación.
6. **Saboteador en F1 (RF-06c + ambigüedad 5 de `01`):** la habilidad es el **muro artificial** (no la trampa): coloca un muro en la casilla adyacente en la dirección de avance, con tope de 3 muros activos y cooldown de 10 s. El servidor (o `LocalSession`) valida por **BFS** que sigan conectados, sin romper nada, cada Spawn→Núcleo y Núcleo→Zona propia de los 3 jugadores; si no, rechaza la colocación (evento `WallRejected`). En F3 (tarea 3.9) la validación se refina con A*; la trampa queda como mecánica extra de F4 si pasa la prueba arcade.
7. **Audio de F1:** SFX de Kenney CC0 (disparo, golpe, bloque roto, habilidad) según la decisión de assets del 04/12 (F1 = placeholder, F4 = producción); cada asset lleva fila en `CREDITS.md`. Si un asset no encaja, se sintetiza PCM con el mismo método del beep de F0 (fade, 16-bit mono 44100).
8. **Un solo proceso (F1 no tiene red):** `LocalSession` (en `client`) corre `World` a 30 Hz fijo con acumulador sobre el delta del render (el esqueleto de `docs/plan/04` §3, con reloj inyectable para tests). No hay hilos: todo ocurre en el hilo de render de libGDX → **sin `synchronized`**.
9. **Alcance de F1 (lo que NO entra):** cristales, Núcleo que genera, zonas con puntuación, muerte/respawn, guardias con IA, bonus, modo Supervivencia, protocolo, salas, VPS. Todo eso es F2/F3/F4. Lo que entra: movimiento + colisión + disparos + bloques + habilidades + render + sonido + selección de clase.
10. **Ventana y cámara:** 768×448 fija (decisión F0). El mapa es 31×19×32 px = 992×608 lógicos → la cámara sigue al héroe local y se recorta a los bordes del mapa.
11. **Selección de clase en F1 (RF-04):** no hay lobby (es F2) → una **pantalla de selección simple antes de la partida** (3 clases, se elige con teclas o ratón) que instancia el héroe con `HeroFactory`. El lobby con 3 jugadores es F2 (tarea 2.6).

## 3. Reglas duras (violación = bug, no preferencia)

**Arquitectura**

1. `World` vive en `core` (dominio puro: sin libGDX, sin `java.net`, sin Swing). `LocalSession` vive en `client` y es lo único que une `World` con libGDX. El módulo `server` **no se toca** en F1.
2. **Un proceso, un hilo:** `LocalSession` corre `World.tick(dt)` con reloj fijo de 30 Hz y acumulador sobre el delta del render (esqueleto del doc 04 §3, con reloj inyectable para tests). Sin hilos, sin `synchronized`, sin locks.
3. **Cero números mágicos de balance:** todo valor vive en `GameConfig`. Valor nuevo necesario (velocidad del héroe, daño del proyectil, duración de cooldown) → constante nueva con Javadoc + test que la use.
4. **Determinismo:** `Random` con semilla inyectada por constructor; prohibido `Math.random()`. Ninguna decisión iterando `HashMap`/`HashSet` (usar `List`, `TreeMap`); barajar con `Collections.shuffle(lista, random)`. Sin `System.currentTimeMillis()` en lógica: ticks o reloj inyectado.
5. **Una sola puerta de entrada para el daño:** `Hero.takeDamage(...)` (en F1: HP y evento de muerte; escudo e invulnerabilidad entran en F3).
6. **Sin Singleton:** dependencias por constructor.
7. `record` para eventos y objetos de valor; campos `private`; Javadoc en clases públicas y API pública de `core`; eventos de juego por el mecanismo del doc 02 §6 (el `World` emite, el cliente/`LocalSession` escucha).

**Estilo**

- Nombres en inglés; Javadoc, comentarios, commits y mensajes en español.
- Sin `System.out.println` en producción (si hace falta log: `java.util.logging`).
- Métodos < ~30 líneas; una clase, una responsabilidad. Excepciones de dominio (no `RuntimeException` genérica) donde el dominio lo justifique.
- Respetar `.editorconfig`. No pasar formateador sobre archivos que ya existen: diffs pequeños.

**Tests**

- JUnit 5 en `core/src/test/java`; los tests del dominio **no importan libGDX**.
- Un test de regla = **un caso que la viola y uno que la cumple**.
- Nada de `Thread.sleep` en tests del dominio (reloj inyectado).
- Bug corregido → **primero el test que lo reproduce (rojo), luego la corrección (verde)**; el mensaje de fallo nombra el caso concreto.

**Assets y sonido**

- Paleta temporal: la oscura de `docs/visual/17-moodboard-visual.html` (oscuro + glow de cristal). Formas simples (rectángulos/círculos) con color por clase. F4 = re-pintar constantes, no arquitectura.
- SFX placeholder (doc 06 §6.1 y línea 247): **los 3 sonidos clave** — disparo, golpe, bloque roto — con Kenney (CC0) o síntesis/sfxr/ChipTone (el método del beep de F0 sirve: PCM 16-bit mono 44100 con fade). Cada asset → fila en `CREDITS.md` (origen, autor, licencia, enlace). Si el asset se genera con IA o herramienta, fila también en `AI-LOG.md`.

**Git**

- Rama `feat/F1-nucleo-offline` creada desde `feat/F0-fundaciones`. **Nunca commit directo a `main`**; push solo de la rama; PR solo con aprobación del usuario (revisión humana; CI `proyecto-final`).
- Commits: `tipo(área): qué cambió`, uno por problema. `git diff --cached --stat` antes de cada commit; `git show --stat HEAD` después.
- No versionar `target/`, `*.class`, `*.jar`, secretos ni `client.properties`.

## 4. Lectura obligatoria antes de empezar

1. `AGENTS.md` (completo).
2. `docs/plan/03-plan-por-fases.md` — tabla F1 (líneas 50–67) y §8 regla de recorte.
3. `docs/plan/01-requisitos-y-reglas.md` — RF-02…RF-06 y §4 (balance y fórmulas).
4. `docs/plan/02-arquitectura-y-uml.md` — §1 (módulos), §3 (diagrama de clases), §5 (patrones), §6 (eventos), §8 (estructura de `World`).
5. `docs/plan/06-assets-y-audio.md` §6 (SFX) y `docs/plan/07-juice-extras-y-personalidad.md` (controles: `WASD`/`J`/`K`/`Esc`).
6. `docs/decisiones.md` (manda sobre el plan si hay discrepancia).
7. Código existente de `core`: `GameConfig`, `Vec2`, `Rect`, `Direction`, `Tile`, `WorldMap`, `MapLoader`, `maps/vault01.txt`, `ProtocolException`.
8. `CREDITS.md`, `AI-LOG.md`.

Si algo del enunciado queda ambiguo: citar el RF (p. ej. RF-05) o el número de ambigüedad de `01` §3 y **preguntar antes de inventar la regla**.

## 5. Fases, checkpoints y paradas obligatorias

Ejecutar fase por fase. Al terminar **cada** fase: checkpoint con la skill `cerrar-checkpoint` — `mvn -q clean verify` verde, recorrido en vivo (si hay cambio visible), informe en orden (qué quedó funcionando + cómo se verificó con cifras reales; bugs encontrados; qué debe hacer el usuario; decisiones pendientes), guardar estado en memoria y **PARADA OBLIGATORIA hasta el OK del usuario**. No empezar la fase siguiente sin el OK.

### Fase 1 — Movimiento y colisión (tareas 1.2, 1.3, 1.4)

- `World` en `core`: constructor que recibe `WorldMap` (copia la retícula a `Tile[][]` **mutable**), héroes, reloj de ticks y `Random` con semilla; `tick(dt)` aplica movimiento y colisión.
- Colisión AABB con **resolución por eje** (X y luego Y): deslizar junto a un muro sin atarse en la esquina.
- Movimiento en 4 direcciones con **velocidad normalizada** (la diagonal no es más rápida) y stats por clase en `GameConfig`.
- `Hero` (base) → `Shooter`, `Tank`, `Saboteur` + `HeroFactory` (patrón Factory: la clase se elige por nombre/enum, no por `if` encadenado).
- Nota: la tarea 1.1 ya está entregada en F0 (`Tile`, `WorldMap`, `MapLoader`, `vault01` + BFS de integridad) → **no rehacerla**; validarla solo si algún test nuevo la pise.
- **DoD fase 1:** tests verdes: (a) héroe contra un muro no lo atraviesa y desliza a lo largo del muro (esquina sin atarse); (b) diagonal == velocidad por eje (misma distancia en N ticks); (c) `HeroFactory` produce las 3 clases con stats distintos de `GameConfig`; (d) `World.tick` con semilla fija reproduce la trayectoria exacta dos veces.

### Fase 2 — Combate y habilidades (tareas 1.5, 1.6, 1.7)

- `Projectile` con **colisión por barrido** (swept): a velocidad máxima no atraviesa un muro de 1 casilla; daña a `Hero` (vía `takeDamage`) y a bloques.
- Bloques destructibles: `CRATE` recibe daño, se rompe → la celda pasa a `FLOOR` en la retícula mutable del `World` + evento `BlockDestroyed` (doc 02 §6).
- `SpecialAbility` (Strategy) + **tres implementaciones** (una por clase) + `Cooldown` con reloj de ticks inyectado. Saboteur = **muro artificial** (decisión 6): BFS que verifica Spawn→Núcleo y Núcleo→Zona propia de los 3 jugadores antes de aceptar; rechazo → evento `WallRejected`.
- **DoD fase 2:** tests verdes: (a) proyectil rápido no cruza un muro de 1 tile; (b) un `CRATE` con N impactos se convierte en `FLOOR` y emite `BlockDestroyed` (caso que rompe + caso que no alcanza el daño); (c) cada clase usa su habilidad tras cooldown y no antes (caso viola + caso cumple); (d) el muro del Saboteador se rechaza cuando desconecta un Spawn→Núcleo (caso viola) y se acepta cuando no (caso cumple).

### Fase 3 — Cliente: `LocalSession`, render y sonido (tareas 1.8, 1.9)

- `LocalSession` (en `client`): pantalla de **selección de clase** (decisión 11) → instancia `World` (vault01) + héroe local; corre `World.tick` a 30 Hz con acumulador dentro del render; captura input `WASD`/`J`/`K`/`Esc`; `Esc` = pausa con pantalla de controles (doc 07).
- Render (paleta del moodboard, formas simples): mapa por tiles, héroe (forma + color de clase + nombre), proyectiles, barra de vida del héroe, HUD con cooldown de la habilidad, cámara que sigue al héroe y se recorta al mapa.
- SFX (decisión 7): disparo, golpe, bloque roto, habilidad.
- **DoD fase 3 (verificación en vivo, no solo tests):** con Xvfb + captura + pixel scan: la ventana muestra el mapa de vault01; el héroe se mueve con WASD (píxeles del héroe cambian de posición); `J` dispara (aparecen píxeles de proyectil que se desplazan); los bloques desaparecen cuando los recibe (la celda pasa a color de piso); `K` activa la habilidad (efecto visible + cooldown visible); `Esc` pausa (el mundo deja de avanzar, aparece la pantalla de controles). Las 3 clases son seleccionables y cada una muestra su color/habilidad.
- **SIN VERIFICAR se dice explícitamente** en el informe si un punto del DoD no se pudo comprobar.

### Fase 4 — UML, auditoría exhaustiva y DoD final (tarea 1.10)

- Actualizar `docs/uml/` (diagrama de clases: jerarquía `Hero`, `SpecialAbility`/estrategias, `World`, `LocalSession`; secuencia: input → `LocalSession` → `World.tick` → eventos → render) para que **coincida con el código**; regenerar PNGs con el pipeline de F0 (mermaid-cli + chromium de `/tmp/opencode`).
- **Auditoría exhaustiva** (skill `auditoria-exhaustiva`): análisis estático, búsqueda de `Math.random`, iteraciones de `HashMap`/`HashSet`, `System.out`, `dispose()` faltantes, números mágicos fuera de `GameConfig`, código que se lee bien y no hace nada (métodos públicos sin llamada, eventos emitidos sin oyente), coherencia UML↔código.
- **DoD final F1 (del plan 03, línea 67):** "una persona puede jugar sola en un mapa vacío y rompe bloques con las 3 clases" → el usuario corre `java -jar client/target/client.jar --name Ana`, elige clase, juega; el asistente lo respalda con las capturas y los pixel scans de la fase 3.
- Informe de cierre de F1 (formato de la sección 6) y **PARADA OBLIGATORIA** hasta el OK para pasar a F2.

## 6. Qué NO es F1 (si aparece, recortar)

Cristales, Núcleo que genera, zonas con puntuación, muerte/respawn, guardias con IA, bonus, modo Supervivencia, protocolo binario, salas, VPS, descubrimiento UDP, menús Online/LAN, `EmbeddedServer`. Si una tarea empieza a tirar hacia F2/F3, parar, recortar y anotar en el informe. (Regla de recorte `03` §8: primero lo obligatorio, después lo bonito.)

## 7. Informe final de F1

Al terminar (después del OK de la fase 4), informe único con:

1. Qué quedó funcionando y **cómo se verificó** (cifras reales: nº tests, capturas con pixel scans, determinismo verificado).
2. Bugs encontrados y corregidos (con su test de regresión).
3. Qué debe hacer el usuario (comandos exactos para jugar y para probar).
4. Decisiones pendientes, como preguntas concretas con recomendación.
5. Lo que quedó **SIN VERIFICAR**, dicho explícitamente.
