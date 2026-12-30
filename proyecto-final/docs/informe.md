# Informe — Crystal Heist 2D

**Materia:** Programación Orientada a Objetos (UCAB).
**Entrega:** prueba en clase (enero de 2027; la fecha la fija la profesora).
**Repositorio:** `main` (merge `--no-ff` de `feat/F3-reglas-completas`), tag de
entrega `proyecto-final/v1.0`.

---

## 1. Problema

Construir un juego 2D top-down **cliente-servidor en Java** para **3 jugadores
en red** que aplique los pilares de POO de la materia. El modo principal es el
**Modo Extracción**: los 3 jugadores **compiten entre sí** (no cooperan). Cada
uno roba cristales del **Núcleo de Energía** del centro del mapa y los
deposita en su propia **Zona de Escape**; gana el primero en depositar 10 y
conservarlos durante la cuenta regresiva final. El mapa está lleno de
**guardias con IA** (Patrulla → Persecución → Búsqueda) que detectan por visión
y brillo, y de **bonus** que se revelan al romper bloques. Hay 3 clases con
habilidad polimórfica (Tirador, Tanque, Saboteador), mapas generados por
semilla y salas múltiples.

Restricciones del enunciado que marcaron el diseño:

- **El servidor manda**: el cliente solo envía *intenciones* y el servidor
  decide daño, recolección, depósito, mapa y victoria (regla de oro 1).
- **Un hilo por sala**: solo el hilo de la `Room` toca su `World`; los hilos de
  red meten comandos en una cola (regla 2).
- **Determinismo**: aleatoriedad con `Random` de semilla inyectada; nunca
  `Math.random()`; iteración sobre estructuras con orden fijo (regla 4).
- **Sin Singleton**: dependencias inyectadas por constructor (facilita los
  tests).

## 2. Diseño

### 2.1 Arquitectura multimódulo

```
core/     dominio puro + protocolo        (SIN libGDX, SIN Swing)
server/   servidor headless: salas, loop, snapshots   depende de core
client/   libGDX: render, audio, input, menús          depende de core
```

Regla de dependencias `client → core ← server`: **`client` y `server` nunca se
importan entre sí**; solo hablan por el protocolo binario de `core.net`
(prefijo de longitud, `DataInputStream`/`DataOutputStream`, `ObjectOutputStream`
prohibido, máx. 64 KB por mensaje). `core` no importa nada gráfico ni de audio.

### 2.2 Paquetes de `core`

`model` (entidades), `map` (generación procedural + reglas), `hero` +
`ability` (clases y habilidades), `guard` (IA + A\* + visión), `item` (cristales
e inventario), `combat`, `rules` (balance y victoria), `event` (eventos de
dominio), `net` (protocolo), `util` (reloj inyectado).

### 2.3 Patrones (aplicados donde resuelven un problema real)

| Patrón | Dónde | Por qué |
|---|---|---|
| **State** | `Guard` con `GuardState`/`PatrolState`/`ChaseState`/`SearchState` | El guardia cambia de comportamiento sin `if`s sobre un enum |
| **Strategy** | `Features`/`Mutator`/`MatchRules` (balance), `SpecialAbility` (habilidad por clase) | Sustituir algoritmos sin tocar el `World`/`Hero` |
| **Factory** | `HeroFactory`, `BonusFactory`, `RuleBasedMapGenerator` | Centralizar la creación con dependencias inyectadas |
| **Observer** | `GameEvent`/`GameEventListener` (audio y efectos nacen de los eventos de dominio) | Desacoplar simulación de presentación |
| **Template Method** (hooks) | `Guard` → `Sabueso` sobrescribe `detectTarget`/`chaseSpeed`/`contactDamage` | Variar la detección sin duplicar la máquina de estados |

## 3. Decisiones de diseño

El registro vivo está en `docs/decisiones.md`: su sección **«Guía de decisiones»
resume cada decisión con su porqué y su solución** en lenguaje legible, y el
registro cronológico completo la detalla fila por fila. Las estructurales:

- **libGDX 1.14.2** en el cliente (el profe no restringe librerías); `core` y
  `server` quedan sin dependencias gráficas para poder testear el dominio puro.
- **Protocolo binario versionado** (`Protocol.VERSION = 9`): cada cambio de
  mensaje sube la versión y lleva su test de ida y vuelta. `MessageType` 26,
  `EventKind` 28, `ErrorCode` 10.
- **Servidor autoritativo con snapshots a 20 Hz** + predicción e interpolación
  en el cliente (`HeroPrediction`, `SnapshotBuffer` dibuja t−100 ms).
- **Mapas generados por semilla** con reglas de validez (`MapRule` × 8, cada una
  con su test; 300 semillas por estilo en CI).
- **Balance fuera del código de juego**: los números viven en `GameConfig`; el
  `World` lee un `MatchRules` ya calculado (los mutadores lo modifican).
- **Mecánicas extra detrás de interruptores** (`Features`): con `Features.NONE`
  el juego es idéntico al PDF.

## 4. UML

16 diagramas en `docs/uml/` (Mermaid + SVG + PNG), coherentes con el código
(regla del repo: un diagrama que no coincide cuenta como bug):

- `01` casos de uso (v2 final) · `02` clases del dominio (v18) ·
  `03` estados de la partida · `04` secuencia de un tick · `05` despliegue ·
  `06-08` secuencias lobby/partida, desconexión, latencia · `09` estados del
  guardia · `10` secuencia de partida · `11` secuencia de salas · `12` estados
  del héroe · `13` clases de red/protocolo · `14` secuencia de disparo ·
  `15` actividad de una partida de Extracción.

## 5. Pilares de POO (justificación sobre el código real)

| Pilar | Dónde se ve | Argumento |
|---|---|---|
| **Abstracción** | `GameObject`, `Entity`, `Character`, `Tile`, `Bonus`, `SpecialAbility` | Modelan el concepto y no se instancian: `Tile` es una `interface` con 5 implementaciones (`FloorTile`, `IndestructibleWall`, `DestructibleBlock`, `ArtificialWall`, `ExplosiveBarrel`) |
| **Herencia** | `Character` → `Hero` (abstract) → `Shooter`/`Tank`/`Saboteur`; `Guard` → `Sabueso` | Comparten HP, movimiento e inventario; `Sabueso` reutiliza la máquina de estados del `Guard` y solo cambia *cómo* detecta |
| **Polimorfismo** | `hero.useAbility()`, `bonus.apply()`, `tile.onHit()`, `guardState.update()`, `Character.takeDamage()` | El `World` llama al método sin saber la subclase concreta (daño → escudo → invulnerabilidad → camuflaje en una sola puerta) |
| **Encapsulamiento** | HP, cooldown e inventario solo cambian por métodos; el servidor nunca expone setters públicos; campos `private` + getters de solo lectura | Evita estados inválidos (HP negativo, cooldown saltado); `Inventory<T>` es la única vía al botín |
| **Composición** | `Hero` tiene `Inventory`, `SpecialAbility`, `Cooldown`; `World` compone `EnergyCore`, `ExtractionVictory`, `RoomManager` | «una parte de» en vez de herencia: una habilidad se cambia por composición, no por subclase |
| **Interfaces** | `Tile`, `Bonus`, `SpecialAbility`, `GuardState`, `GameEvent`, `Message` (sealed), `MapRule`, `MapGenerator`, `Clock` | Contratos pequeños y sustituibles; `Clock` inyectable hace determinista el juego en tests |
| **Genéricos y colecciones** | `Inventory<T>`, `Map<Integer, Entity>`, `LinkedHashMap`/`TreeMap` para iteración con orden fijo | Reusa lo visto en el Lab 3; el orden fijo es requisito de determinismo |
| **Excepciones propias** | `ProtocolException`, `MapIntegrityException`, `LobbyFullException`, `InvalidActionException` | Errores del dominio en vez de `RuntimeException` genéricas; no se tragan en silencio |

## 6. Pruebas

- **792 tests JUnit 5** (core 400, server 76, client 316), **0 fallos**. Los
  tests del dominio **no dependen de libGDX** y no usan `Thread.sleep` (reloj
  inyectado).
- Cada regla se prueba con **un caso que la viola y otro que la cumple**
  (patrón AGENTS.md). Cada bug corregido deja su prueba vista en rojo revirtiendo
  el arreglo.
- **Cobertura JaCoCo** (medida): core ~94 %, server ~86 %, client ~37 % (el
  render libGDX no es testeable unitariamente y se cubre con recorrido vivo).
- **Integración con sockets reales** (`ServerIntegrationTest`,
  `MultiRoomIntegrationTest`, `EmbeddedServerTest`) y clientes falsos sin
  gráficos; mapas con **300 semillas por estilo**.
- **Recorridos vivos** (`docs/runbooks/`): una corrida real por fase con
  servidor + bots + cliente libGDX en Xvfb, verificada por píxeles y OCR, más la
  regresión DoD de F3 (`FAIL=0` en cada fase) y el video del DoD de F4.

## 7. Uso de IA

Todo el desarrollo asistido por IA quedó registrado en `AI-LOG.md` (fecha,
herramienta, para qué, qué se usó o modificó, quién). La IA escribió código y
documentación bajo revisión humana; los assets son 100 % propios (audio
sintetizado por `SfxSynth`/`MusicSynth`, gráficos placeholder) y cada uno tiene
su fila en `CREDITS.md`.

## 8. Limitaciones

- **Arte placeholder**: los sprites son rectángulos de color; el arte final lo
  sustituye el equipo humano vía `AssetCatalog` (doc `06` §7) sin tocar la lógica.
- **Compuerta arcade pendiente**: los flags `bigCrystal`, `barrels`,
  `guardVariety` y `dash` quedan **apagados** en `Features.DEFAULT` hasta el
  playtest A/B del equipo (doc `16` §3). Con `Features.NONE` el juego es el PDF
  exacto.
- **LAN real entre dos laptops** y **fantasmas Tailscale** en el VPS: sin
  verificar en esta rama (requieren hardware/red del equipo).
- **Cobertura del cliente (~37 %)**: medida y real; la capa de render libGDX se
  cubre con recorrido vivo, no unitariamente.
- **Modo Supervivencia (RF-23)**: diferido por decisión del equipo (el PDF no lo
  pide; `GameMode.SUPERVIVENCIA` existe como enum no jugable).

## 9. Trabajo futuro

- Sustituir el arte placeholder por el atlas final (`AssetCatalog`).
- Playtest A/B para fijar los `Features.DEFAULT` de las mecánicas 6-9 y ajustar
  `GameConfig` solo en esas sesiones.
- Modo Supervivencia (oleadas de guardias) si el equipo lo quiere.
- Empaquetado con natives de libGDX dentro del jar y prueba desde cero en una PC
  limpia (checklist `08` §8).

## 10. Retrospectiva

(Pendiente de cerrar con el equipo el día de la entrega: qué salió bien, qué
cambiaríamos, qué aprendimos de red, de POO y de trabajar con IA — doc `08` §9.)