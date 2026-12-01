# 05 — Guardias de seguridad (IA del servidor)

Los guardias son lo que hace que el juego se sienta vivo y tenso. Todo corre **en el servidor** dentro de `World.tick`. El cliente solo los dibuja.

## 1. Anatomía de un guardia

```
Guard (extiende Character)
├── GuardState state          ← Patrulla | Persecución | Búsqueda  (patrón State)
├── VisionSensor sensor       ← ¿a quién veo?
├── List<Vec2> currentPath    ← ruta A* en casillas
├── Vec2 lastKnownTargetPos
└── PatrolRoute route         ← waypoints del mapa
```

## 2. Máquina de estados

| Estado | Velocidad | Qué hace | Transiciones |
|---|---|---|---|
| **Patrulla** | 2.5 casillas/s | Recorre waypoints con A\* entre ellos | Detecta héroe → Persecución |
| **Persecución** | 4.0 casillas/s | Calcula A\* hacia el héroe (con *throttling*) y colisiona para dañar | Pierde de vista 1 s → Búsqueda |
| **Búsqueda** | 3.0 casillas/s | Va a la última posición conocida y gira mirando | Detecta de nuevo → Persecución · 3 s sin ver → Patrulla |

Cumple el PDF: *"cambia de Patrullaje a Persecución, incrementando su velocidad para colisionar con él y causarle daño"*. El estado de Búsqueda es **nuestro toque extra**: evita que el guardia "olvide" al jugador al instante, que se siente falso.

## 3. Detección: visión + destellos (dos fuentes)

Un héroe es detectado si cumple **cualquiera** de estas condiciones y **no** tiene Camuflaje:

1. **Campo de visión:** está dentro del cono (90°, 5 casillas) y hay **línea de vista** libre (algoritmo de Bresenham sobre la grilla; los muros bloquean).
2. **Destello/brillo:** `distancia ≤ detectRadius` del héroe, que crece con los cristales (`4.0 + 0.5·n`). Aquí **no hace falta cono**, pero sí una distancia máxima y que no haya más de 2 muros entre ambos (para que el brillo no atraviese todo el mapa).

Con varios candidatos, el guardia elige **el héroe más cercano**, y desempata por más cristales (es más jugoso).

```java
boolean canDetect(Guard g, Hero h, GameMap map) {
    if (h.isCamouflaged() || !h.isAlive() || h.isInvulnerable()) return false;
    float d = g.position().distanceTo(h.position());
    boolean inCone = d <= g.visionRange() && g.facing().angleTo(h.position()) <= 45f
                     && map.hasLineOfSight(g.position(), h.position());
    boolean glows  = d <= h.getDetectRadius() && map.wallsBetween(g.position(), h.position()) <= 2;
    return inCone || glows;
}
```

## 4. Búsqueda de caminos: A\*

- Grilla de 31×19, 4 vecinos (o 8 con movimiento diagonal si evitan esquinas).
- Heurística: **Manhattan** (con 4 vecinos) o Octile (con 8).
- Casillas no transitables: muros indestructibles, bloques destructibles, muros artificiales.
- Opcional: **costo extra** en casillas cercanas a trampas conocidas.
- Estructuras: `PriorityQueue<Node>` + `HashMap<Cell, Node>`; reutilizar los objetos para no generar basura.

### Rendimiento (importante para 30 Hz)
- **No recalcular A\* cada tick.** Recalcular cada **0.4 s** o cuando el objetivo cambia de casilla.
- Cachear la ruta y seguirla casilla por casilla.
- Con 4 guardias y 31×19 casillas A\* cuesta microsegundos; el problema es solo no abusar.

### Test mínimos de `PathFinder`
```
- Camino recto sin obstáculos tiene longitud esperada
- Rodea un muro
- Devuelve vacío si no hay camino
- No pasa por bloques destructibles
- Cambia de ruta si se agrega un muro artificial
```

## 5. Interacción con el Saboteador (muy divertido)

El PDF dice que el muro/trampa puede "alterar la ruta de los guardias". Para que eso se **sienta**:

- Al colocar un muro artificial, el servidor marca las rutas de los guardias como **invalidadas**; en el siguiente chequeo recalculan.
- Si la ruta se vuelve imposible, el guardia **se queda en Búsqueda** y rodea; opcionalmente puede **romper** el muro artificial en 3 s (toque extra de equilibrio).
- Las trampas **sí dañan guardias** (35 de daño) pero estos tienen HP alto (por ejemplo 80) y **reaparecen** a los 8 s en su punto de patrulla: no se eliminan del juego.

## 6. Errores clásicos de IA y cómo evitarlos (los "fixes")

| Bug típico | Causa | Solución |
|---|---|---|
| El guardia tiembla en esquinas | Se mueve hacia el centro de la casilla con colisión por separado | Moverse hacia el **centro de la siguiente casilla** y avanzar al siguiente waypoint al llegar a ±0.1 |
| Se queda pegado a un muro | A\* dice por dónde pero la colisión lo bloquea | Colisión del guardia con hitbox un poco más chica que la casilla |
| Persigue a un jugador invisible | Camuflaje se activó pero no se limpió el objetivo | Verificar `canDetect` **cada tick** y cambiar a Búsqueda |
| Todos los guardias persiguen al mismo | Sin coordinación | Un guardia en Persecución "alerta" a los vecinos a menos de 8 casillas **hacia la última posición** (no al jugador) |
| Guardia mata a alguien de un golpe | Daño en cada tick de contacto | **Cooldown de golpe de 1 s** por guardia y 0.5 s de invulnerabilidad mínima del héroe tras recibir daño de guardia |
| Guardia atraviesa el escudo del Tanque | El escudo solo mira proyectiles | `Hero.takeDamage` es el **único punto** de entrada de daño y consulta el escudo |
| Spawn camping | Guardia respawnea junto a un jugador | Puntos de reaparición lejos de zonas y de spawns |
| Partida eterna sin presión | Pocos guardias | Escalado: +1 guardia cada 90 s hasta 4 |

## 7. Extras con personalidad para guardias (Tier A/B de `07`)

- **Signo "!" sobre la cabeza** al detectar, y "?" en Búsqueda (guiño a los juegos de sigilo clásicos).
- **Sonido de alerta** distinto para cada transición.
- **Cono de visión dibujado** como luz roja translúcida (la imagen del PDF ya lo muestra).
- **Linterna** que se mueve de lado a lado mientras patrulla.
- Voz de radio opcional: *"Intruso en el sector tres"* (ver TTS local en `06`).
- En Supervivencia (opcional): la horda se dirige al Núcleo con A\* y lo ataca; los jugadores deben **defenderlo**.

## 8. Qué entrega el rol B en esta área

- [ ] `PathFinder` con tests.
- [ ] `VisionSensor` con tests de cono, línea de vista y brillo.
- [ ] `GuardState` y tres estados con diagrama UML de estados.
- [ ] Rutas de patrulla en el mapa (waypoints en el archivo del mapa).
- [ ] Parámetros en `GameConfig`.
- [ ] Demo reproducible con semilla fija.
