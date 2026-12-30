# 02 — Arquitectura, diseño orientado a objetos y UML

## 1. Vista general

```mermaid
flowchart LR
  subgraph Cliente1[Cliente P1]
    UI1[Input + Render + Audio]
  end
  subgraph Cliente2[Cliente P2]
    UI2[Input + Render + Audio]
  end
  subgraph Cliente3[Cliente P3]
    UI3[Input + Render + Audio]
  end
  subgraph Servidor
    NET[Capa de red TCP]
    LOOP[GameLoop 30 Hz]
    WORLD[World: mapa, entidades, reglas]
    AI[Guardias IA]
  end
  UI1 -- intenciones --> NET
  UI2 -- intenciones --> NET
  UI3 -- intenciones --> NET
  NET --> LOOP --> WORLD
  AI --> WORLD
  WORLD -- snapshots + eventos --> NET
  NET -- estado --> UI1
  NET -- estado --> UI2
  NET -- estado --> UI3
```

## 2. Módulos Maven

```
crystal-heist/                 (pom padre, packaging pom)
├── core/                      (SIN libGDX, SIN Swing: dominio puro + protocolo)
├── server/                    (depende de core; main del servidor, headless)
└── client/                    (depende de core; libGDX o Swing; main del cliente)
```

Regla de dependencias: `client → core ← server`. **`client` y `server` nunca se conocen entre sí.** Solo hablan por el protocolo definido en `core`.

> **Excepción (F2 fase 5, `docs/decisiones.md`):** `client` depende también de `server` **solo** para `EmbeddedServer` (el botón "Alojar partida" arranca el mismo `GameServer` del VPS dentro del proceso del cliente; `docs/PROMPT-F2.md` §5 y `13` §4.2). Ninguna otra clase de `client` importa clases de `server`.

### Paquetes dentro de `core` (base: `ve.ucab.crystalheist`)

```
core/
├── model/        GameObject, Entity, Vec2, Direction, Rect
├── map/          GameMap, Tile y subclases, MapLoader, PathFinder, MapGenerator, MapRule, MapStyle (ver 14)
├── hero/         Hero, Shooter, Tank, Saboteur, HeroFactory, HeroClass
├── ability/      SpecialAbility, PiercingShot, ShieldCharge, PlaceTrap
├── guard/        Guard, GuardState, PatrolState, ChaseState, SearchState, VisionSensor
├── item/         Crystal, Inventory<T>, Bonus, HealthPotion, SpeedBooster, Supercharger, Camouflage, BonusFactory
├── combat/       Projectile, Trap, Damageable, DamageEvent
├── rules/        VictoryCondition, ExtractionVictory, SurvivalVictory, GameConfig, MatchState, MatchOptions, Features, Mutator, MatchRules (ver 16)
├── event/        GameEvent, GameEventBus, GameEventListener
├── net/          Message (jerarquía), MessageCodec, Snapshot, ProtocolException
└── util/         Cooldown, Timer, Rng (semilla inyectable)
```

## 3. Diagrama de clases del dominio (versión inicial)

> Este diagrama es el punto de partida. Rol D lo regenera/actualiza al final de cada fase.

```mermaid
classDiagram
  class GameObject {
    <<abstract>>
    -int id
    -Vec2 position
    +getId() int
    +getPosition() Vec2
    +getBounds() Rect
  }
  class Entity {
    <<abstract>>
    #Vec2 velocity
    +update(float dt, World w)
  }
  class Character {
    <<abstract>>
    -int hp
    -int maxHp
    -float baseSpeed
    +takeDamage(DamageEvent e)
    +getSpeed() float
    +isAlive() boolean
  }
  class Hero {
    <<abstract>>
    -Inventory~Crystal~ crystals
    -SpecialAbility ability
    -HeroState state
    +move(Direction d)
    +shoot(Direction d)
    +useAbility(World w)
    +getGlowRadius() float
    +getDetectRadius() float
  }
  class Shooter
  class Tank
  class Saboteur
  class Guard {
    -GuardState state
    -VisionSensor sensor
    +changeState(GuardState s)
  }
  class Projectile {
    -int ownerId
    -int damage
    -int pierceLeft
  }
  class Trap {
    -int ownerId
    -float radius
    +explode(World w)
  }
  class Crystal
  class Bonus {
    <<abstract>>
    +apply(Hero h)
    +expire(Hero h)
    +getDuration() float
  }
  class HealthPotion
  class SpeedBooster
  class Supercharger
  class Camouflage

  GameObject <|-- Entity
  Entity <|-- Character
  Character <|-- Hero
  Character <|-- Guard
  Hero <|-- Shooter
  Hero <|-- Tank
  Hero <|-- Saboteur
  Entity <|-- Projectile
  GameObject <|-- Trap
  GameObject <|-- Crystal
  GameObject <|-- Bonus
  Bonus <|-- HealthPotion
  Bonus <|-- SpeedBooster
  Bonus <|-- Supercharger
  Bonus <|-- Camouflage
```

```mermaid
classDiagram
  class SpecialAbility {
    <<abstract>>
    -Cooldown cooldown
    +canUse() boolean
    +activate(Hero h, World w)*
  }
  class PiercingShot
  class ShieldCharge
  class PlaceTrap
  SpecialAbility <|-- PiercingShot
  SpecialAbility <|-- ShieldCharge
  SpecialAbility <|-- PlaceTrap
  Shooter --> PiercingShot
  Tank --> ShieldCharge
  Saboteur --> PlaceTrap

  class GuardState {
    <<interface>>
    +enter(Guard g)
    +update(Guard g, World w, float dt)
    +exit(Guard g)
  }
  class PatrolState
  class ChaseState
  class SearchState
  GuardState <|.. PatrolState
  GuardState <|.. ChaseState
  GuardState <|.. SearchState

  class VictoryCondition {
    <<interface>>
    +evaluate(MatchState s) Outcome
  }
  class ExtractionVictory
  class SurvivalVictory
  VictoryCondition <|.. ExtractionVictory
  VictoryCondition <|.. SurvivalVictory
```

```mermaid
classDiagram
  class Tile {
    <<abstract>>
    +isWalkable() boolean
    +isDestructible() boolean
    +onHit(Projectile p) Tile
  }
  class FloorTile
  class IndestructibleWall
  class DestructibleBlock
  class ArtificialWall
  Tile <|-- FloorTile
  Tile <|-- IndestructibleWall
  Tile <|-- DestructibleBlock
  Tile <|-- ArtificialWall
  class GameMap {
    -Tile[][] grid
    +getTile(int c, int r) Tile
    +setTile(int c, int r, Tile t)
  }
  GameMap o-- Tile
```

## 4. Cómo se justifica cada pilar de POO (esto va al informe)

| Pilar | Dónde se ve | Argumento corto |
|---|---|---|
| **Abstracción** | `GameObject`, `Entity`, `Character`, `Tile`, `Bonus`, `SpecialAbility` | Modelan el concepto, no se instancian |
| **Herencia** | `Hero` → `Shooter/Tank/Saboteur`; `Tile` → 4 tipos | Comparten HP, movimiento, inventario |
| **Polimorfismo** | `hero.useAbility()`, `bonus.apply()`, `tile.onHit()`, `state.update()` | El `World` llama al método sin saber la subclase |
| **Encapsulamiento** | HP, cooldown e inventario solo cambian por métodos; el servidor nunca expone setters públicos | Evita estados inválidos (HP negativo, cooldown saltado) |
| **Composición** | `Hero` tiene `Inventory`, `SpecialAbility`, `Cooldown` | Preferida a herencia cuando algo es "una parte de" |
| **Interfaces** | `Damageable`, `Collidable`, `GuardState`, `VictoryCondition`, `GameEventListener` | Contratos pequeños y sustituibles |
| **Genéricos y colecciones** | `Inventory<T extends Collectible>`, `Map<Integer, Entity>`, `Deque` | Reusa lo visto en el Lab 3 |
| **Excepciones propias** | `ProtocolException`, `LobbyFullException`, `InvalidActionException` | Reusa lo visto en el Lab 3 |

## 5. Patrones de diseño (solo los que resuelven algo real)

| Patrón | Dónde | Problema que resuelve |
|---|---|---|
| **Strategy** | `SpecialAbility`, `VictoryCondition` | Cambiar comportamiento sin `if` por clase |
| **State** | `GuardState` | Patrulla / Persecución / Búsqueda sin switch gigante |
| **Factory** | `HeroFactory`, `BonusFactory` | Crear por `HeroClass` o por azar con semilla |
| **Observer** | `GameEventBus` | Sonido, partículas y HUD reaccionan a eventos sin acoplarse a la lógica |
| **Command (intenciones)** | `Message` del cliente (`MoveIntent`, `ShootIntent`, `AbilityIntent`) | El cliente envía qué quiere, el servidor decide |
| **Singleton** | **Evitarlo.** Pasar dependencias por constructor | Facilita tests |

## 6. Eventos de juego (puente entre lógica, red y efectos)

El servidor emite eventos; los manda a los clientes; el cliente los convierte en sonido y efectos. Ejemplos:

```
CrystalSpawned, CrystalPicked, CrystalDropped, CrystalDeposited
HeroDamaged, HeroDied, HeroRespawned
AbilityUsed(heroId, tipo), BlockDestroyed(col, fila)
BonusSpawned(bonusId, tipo), BonusPicked(heroId, tipo)               (F3 fase 4; por red BONUS_SPAWNED viaja sin payload y BONUS_PICKED lleva heroId)
WallPlaced(heroId, col, fila), WallRejected(heroId, col, fila)        (F3 fase 3; el cliente marca la casilla en su retícula local)
GuardAlerted(guardId, heroId), GuardLostTarget                        (F3 fase 3; el signo simple «!»/«?» sobre el guardia llegó en F3 fase 6 —S9— y la animada con rebote es F4)
TrapPlaced(heroId, col, fila), TrapExploded(col, fila)                (F3 fase 3)
CountdownStarted(leaderId), CountdownCancelled(stealerId)             (F3 fase 5; por red COUNTDOWN_STARTED/COUNTDOWN_CANCELLED, payload en heroId)
SuddenDeathStarted                                                    (F3 fase 6; por red SUDDEN_DEATH sin payload: la duración la conoce GameConfig en los dos extremos y el cliente pinta el banner con reloj local)
NoiseEmitted, SurgeWarning, SurgeFired, LeaderMarked, BarrelExploded   (opcionales, ver 16)
```

Beneficio doble: **el audio y los efectos nacen gratis desde estos eventos** (ver `07`) y el diagrama de secuencia queda limpio.

## 7. Diagramas UML requeridos para la entrega

| Diagrama | Qué muestra | Responsable | Fase |
|---|---|---|---|
| Casos de uso | Jugador (elegir clase, moverse, disparar, habilidad, recolectar, depositar), Servidor/Guardia como actor secundario | D | F0, final F5 |
| Clases del dominio | Lo de las secciones 3 | D con A y B | F0 y cada fase |
| Clases de red/protocolo | `Message` y subclases, `Snapshot` | A | F2 |
| Secuencia 1: disparar | Cliente → `ShootIntent` → Servidor → `Projectile` → `HeroDamaged` → Cliente | A | F2 |
| Secuencia 2: recolectar y depositar | `CrystalPicked` → peso → `CrystalDeposited` → victoria | B | F3 |
| Estados: Guardia | Patrulla ⇄ Persecución ⇄ Búsqueda | B | F3 |
| Estados: Héroe | Vivo → Muerto → Reaparición → Invulnerable → Vivo | B | F3 |
| Estados: Partida | Lobby → Cuenta inicial → En juego → Cuenta final → Fin | A | F2 |
| Despliegue | 1 servidor, 3 clientes, TCP | A | F2 |
| Actividad | Flujo de una partida de Extracción | D | F5 |

Guardarlos como **texto** (Mermaid o PlantUML) en `docs/uml/` y exportar PNG para el informe, igual que en `taller-uml`.

### 7. Diagrama de estados de partida (ya listo para copiar)

```mermaid
stateDiagram-v2
  [*] --> Lobby
  Lobby --> CuentaInicial: 3 jugadores listos
  CuentaInicial --> EnJuego: 3-2-1
  EnJuego --> CuentaFinal: alguien deposita 10
  CuentaFinal --> EnJuego: cuenta cancelada
  CuentaFinal --> Fin: llega a 0
  EnJuego --> Fin: tiempo agotado
  Fin --> Lobby: revancha
  Fin --> [*]
```

### Diagrama de estados del guardia

```mermaid
stateDiagram-v2
  [*] --> Patrulla
  Patrulla --> Persecucion: ve o detecta brillo de un héroe
  Persecucion --> Persecucion: sigue viendo al objetivo
  Persecucion --> Busqueda: pierde de vista 1 s
  Busqueda --> Persecucion: lo vuelve a detectar
  Busqueda --> Patrulla: pasan 3 s sin detectar
```

## 8. Estructura de la clase `World` (el corazón del servidor)

`World` es el agregado que contiene `GameMap`, la colección de héroes, guardias, proyectiles, trampas, cristales y bonus. Expone un único método `tick(float dt)` que ejecuta, **en este orden fijo** (evita bugs raros):

```
1. Aplicar intenciones recibidas (movimiento, disparo, habilidad)
2. Actualizar héroes (cooldowns, bonus activos, respawn)
3. Actualizar guardias (IA)
4. Mover proyectiles (colisión por barrido)
5. Resolver trampas
6. Resolver recolección y depósito
7. Generar cristales del Núcleo
8. Evaluar VictoryCondition
9. Emitir eventos y preparar Snapshot
```

## 9. Estructura de carpetas recomendada en `proyecto-final/`

```
proyecto-final/
├── README.md                  (qué es, cómo ejecutar, integrantes, estado)
├── CREDITS.md                 (todas las licencias de assets)
├── AI-LOG.md                  (registro de uso de IA)
├── pom.xml
├── core/  server/  client/
├── assets/                    (se versiona solo lo final y liviano)
│   ├── raw/                   (fuentes editables: .aseprite, .psd; NO obligatorio versionar)
│   └── game/                  (png, ogg, tmx, atlas finales)
└── docs/
    ├── plan/                  (estos archivos .md)
    ├── uml/                   (.mmd o .puml + PNG)
    ├── informe.md
    └── capturas/
```
