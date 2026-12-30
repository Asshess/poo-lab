# AGENTS.md — Crystal Heist 2D

Instrucciones para asistentes de IA (y para humanos) que trabajen en este repositorio. Si algo de aquí contradice una petición puntual, **pregunta antes de seguir**.

## Qué es este proyecto

Juego 2D top-down **cliente-servidor en Java** para **3 jugadores en red** (Programación Orientada a Objetos, UCAB). En el Modo Extracción los 3 jugadores **compiten entre sí**: cada uno roba cristales del Núcleo de Energía y los deposita en su propia Zona de Escape; gana el primero en depositar 10 y conservarlos durante la cuenta regresiva final. Hay guardias controlados por IA en el servidor, bonus, clases (Tirador, Tanque, Saboteador), mapas generados por semilla y salas múltiples.

La nota depende de **POO bien aplicada, UML coherente con el código y producto funcionando**. Entrega y prueba en clase: **18 de diciembre de 2026**.

El detalle vive en `docs/plan/` (empieza por `00-LEEME-PRIMERO.md`). **No dupliques ese contenido aquí ni en el código: enlázalo.**

## Comandos

Requieren Java 21 (LTS) y Maven. Si `docs/decisiones.md` fija otra versión, manda esa.

```
mvn -q verify                      # compila todo y corre todos los tests (hacerlo antes de cada PR)
mvn -q -pl core test               # solo los tests del dominio (rápido, usar mientras se programa)
mvn -q clean package               # genera server/target/server.jar y client/target/client.jar
java -jar server/target/server.jar --port 5555
java -jar client/target/client.jar --host localhost --port 5555 --name Ana
```

Si un comando falla, **lee el error y arréglalo en la causa**. No desactives tests ni comentes código para que pase.

## Estructura y dependencias

```
core/     dominio puro + protocolo (SIN libGDX, SIN Swing)      paquete base: ve.ucab.crystalheist
server/   servidor headless: salas, game loop, snapshots        depende de core
client/   libGDX: render, audio, input, menús                   depende de core y server (solo EmbeddedServer)
docs/     plan, UML (.mmd), informe, decisiones, playtests
```

- Regla de dependencias: `client → core ← server`. **`client` y `server` nunca se importan entre sí.** Solo hablan por el protocolo de `core.net`. **Única excepción (F2 fase 5, `docs/decisiones.md`):** `client.EmbeddedServer` (botón "Alojar partida") envuelve `server.GameServer`; ningún otro archivo de `client` importa `server`.
- `core` **no importa** nada gráfico ni de audio. Si necesitas algo de libGDX, va en `client`.
- Paquetes de `core`: `model`, `map`, `hero`, `ability`, `guard`, `item`, `combat`, `rules`, `event`, `net`, `util`. Antes de crear un paquete nuevo, mira `docs/plan/02-arquitectura-y-uml.md`.

## Reglas de arquitectura (innegociables)

1. **El servidor manda.** El cliente envía *intenciones* (`MoveIntent`, `ShootIntent`, `AbilityIntent`, `QuickPlay`…) y el servidor decide. Daño, cooldowns, recolección, depósito, mapa y victoria **nunca** se deciden en el cliente.
2. **Un hilo por sala.** Solo el hilo de la `Room` toca su `World`. Los hilos de red solo meten comandos en una cola. No agregues `synchronized` dentro de una sala para tapar un problema de hilos: corrige el diseño.
3. **Cero números mágicos de balance.** Los valores viven en `GameConfig`; el `World` lee un `MatchRules` ya calculado (los mutadores lo modifican). Ver `docs/plan/01` y `16`.
4. **Determinismo.** Aleatoriedad con un `Random`/`Rng` **con semilla inyectada**; nunca `Math.random()`. No decidas nada iterando un `HashMap` o `HashSet`: usa `List`, `LinkedHashMap` o `TreeMap`. Baraja con `Collections.shuffle(lista, random)`. Temporizadores en **ticks** o con reloj inyectado, no con `System.currentTimeMillis()` regado.
5. **Una sola puerta de entrada para el daño:** `Hero.takeDamage(...)` (consulta escudo, invulnerabilidad, camuflaje).
6. **El mapa lo genera el servidor** y envía la cuadrícula completa en `MatchStart`. El cliente no genera mapas. Cada regla de validez es una clase `MapRule` con su test (`docs/plan/14`).
7. **Protocolo binario con prefijo de longitud** (`DataInputStream` / `DataOutputStream`). **Prohibido `ObjectOutputStream`.** Máximo 64 KB por mensaje. Si cambias un mensaje: actualiza `docs/plan/04` y `15`, el test de ida y vuelta de su codec y sube `protocolVersion`.
8. **Mecánicas extra detrás de interruptores** (`Features`). Con `Features.NONE` y mutador `NONE` el juego debe comportarse exactamente como pide el PDF (`docs/plan/16`).
9. **Sin Singleton.** Pasa las dependencias por constructor (facilita los tests).

## Estilo de código

- **Nombres de clases, métodos y variables en inglés; comentarios, Javadoc, documentos y mensajes de commit en español.** Sé consistente.
- Campos `private`; getters solo si hacen falta; `record` para mensajes, eventos y objetos de datos; objetos inmutables cuando se pueda.
- Una clase, una responsabilidad. Métodos de menos de ~30 líneas.
- **Javadoc** en clases públicas y en la API pública de `core`.
- Excepciones propias del dominio (`ProtocolException`, `LobbyFullException`, `InvalidActionException`) en lugar de `RuntimeException` genéricas. No tragues excepciones en silencio.
- Nada de `System.out.println` en código de producción: usa `java.util.logging`.
- Cierra siempre sockets y recursos (`try-with-resources`). En libGDX, libera con `dispose()` texturas, sonidos y `SpriteBatch`.
- Respeta el `.editorconfig` del repositorio.
- **Aplica patrones solo donde resuelven un problema real** (Strategy, State, Factory, Observer ya definidos en `docs/plan/02`). No agregues capas ni abstracciones "por si acaso": esto es un proyecto de curso con fecha de entrega.

## Pruebas

- JUnit 5. Los tests del dominio viven en `core/src/test/java` y **no dependen de libGDX**.
- **Todo lo que se escribe lleva test** (regla del usuario, 21/12): dominio → unitarios en `core`; servidor → tests de integración con clientes falsos; cliente → lo que sea puro (sesión, input, cámara, síntesis de SFX) se testea sin libGDX y lo que exija GL se verifica en vivo (Xvfb + pixel scan) con los puntos del DoD listados uno por uno.
- Toda lógica nueva lleva su test: fórmulas, cooldowns, daño, A\*, visión, reglas de mapa, protocolo, salas y reglas de victoria.
- Un test de regla se escribe con **un caso que la viola y otro que la cumple**.
- Nada de `Thread.sleep` en tests del dominio: inyecta el reloj.
- Si arreglas un bug, **primero escribe el test que lo reproduce** y luego la corrección.
- Prueba la integración con sockets reales y clientes falsos sin gráficos; las pruebas de mapas corren 300 semillas por estilo.

## Git y pull requests

- `main` siempre compila y pasa los tests. **Nunca commitees directo a `main`.**
- Una rama por tarea: `feat/F2-snapshot-codec`, `fix/guard-corner-stuck`, `docs/uml-secuencia`.
- Commits: `tipo(área): qué cambió` — por ejemplo `feat(core): agregar HeroFactory`, `fix(server): evitar doble depósito`, `test(ai): cubrir PathFinder con muro artificial`, `docs(uml): estados del guardia`.
- PR pequeño (menos de ~400 líneas cuando se pueda) y revisado por **otra persona** del equipo. Squash merge.
- Si el PR cambia una clase pública, **actualiza el UML** en `docs/uml/`. Un diagrama que no coincide con el código cuenta como bug.
- No versiones `target/`, `build/`, `*.class` ni `*.jar`.

## Antes de dar una tarea por terminada

- [ ] Compila y `mvn -q verify` pasa.
- [ ] Hay tests para lo nuevo.
- [ ] Respeta las reglas de arquitectura de arriba.
- [ ] Javadoc en lo público; sin `TODO` sin issue asociado.
- [ ] UML y documentación afectados actualizados.
- [ ] Si se usó IA para código o assets significativos, hay una fila en `AI-LOG.md` (fecha, herramienta, para qué, qué se usó o modificó, quién).

## Pregunta primero (no lo hagas por tu cuenta)

- Agregar una **dependencia** o un **módulo** nuevo.
- Cambiar el **protocolo de red** o el significado de un mensaje existente.
- Cambiar **números de balance** fuera de una sesión de playtest.
- Un **refactor grande** o mover clases entre paquetes.
- Interpretar un punto ambiguo del enunciado: están listados en `docs/plan/01` (ambigüedades). No inventes la regla.

## Nunca

- Commitear **secretos, claves, contraseñas ni la IP o el nombre de host real del VPS** (usa `client.properties.example`; `client.properties` está en `.gitignore`).
- Agregar assets (imágenes, sonidos, fuentes) **sin una fila en `CREDITS.md`** con origen, autor, licencia y enlace. No uses sprites, personajes ni música con derechos de autor, ni copies el arte del PDF del enunciado.
- Dejar que el cliente calcule algo que el servidor debe decidir.
- Tocar `docs/plan/` para cambiar una decisión sin avisar al equipo y anotarlo en `docs/decisiones.md`.
- Desactivar, borrar o "arreglar" un test para que el CI pase sin entender por qué falla.

## Cómo trabajar con el equipo (importante en esta materia)

- **Nadie fusiona código que no pueda explicar.** Cada integrante debe poder defender en clase cualquier clase del proyecto. Por eso:
  - Explica brevemente **por qué** elegiste un diseño y, cuando aplique, qué principio de POO o patrón usa (abstracción, herencia, polimorfismo, encapsulamiento, composición, Strategy, State…).
  - Prefiere código claro y simple a código ingenioso.
  - No hagas por la persona lo que ella debería aprender; propón y explica.
- Cuando algo no esté claro, **pregunta**. Cita el requisito por su ID (`RF-xx`, en `docs/plan/01`) y la fase (`F0`…`F5`, en `docs/plan/03`).
- Respeta el alcance de la fase actual y la **regla de recorte** (`docs/plan/03`, sección 8): primero lo obligatorio, después lo bonito.
- Una mecánica extra solo se queda si pasa la **prueba arcade** (`docs/plan/16`).

## Mapa de documentos

| Necesitas… | Lee |
|---|---|
| Visión, decisiones, roles | `docs/plan/00-LEEME-PRIMERO.md` |
| Requisitos con ID, reglas y números de balance | `01-requisitos-y-reglas.md` |
| Paquetes, clases, UML, patrones | `02-arquitectura-y-uml.md` |
| Calendario, tareas por fase, riesgos | `03-plan-por-fases.md` |
| Protocolo, hilos, snapshots | `04-red-y-servidor.md` |
| Guardias, A\*, visión | `05-ia-guardias.md` |
| Assets, licencias, audio | `06-assets-y-audio.md` |
| Efectos y UX | `07-juice-extras-y-personalidad.md` |
| Tests, Git, entrega | `08-calidad-git-y-entrega.md` |
| libGDX y plan B | `09-libgdx-vs-java2d.md` |
| VPS y despliegue | `10-vps-y-despliegue.md` |
| Reparto del equipo | `11-equipo-de-tres.md` |
| Poms y arranque | `12-arranque-f0.md` |
| Modos LAN y Online | `13-modo-lan-y-online.md` |
| Generación de mapas | `14-mapas-procedurales.md` (+ `mapgen_prototype.py`) |
| Salas y matchmaking | `15-salas-y-matchmaking.md` |
| Mecánicas extra y playtest | `16-mecanicas-extra.md` |
