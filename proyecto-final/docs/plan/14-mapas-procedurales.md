# 14 — Mapas generados al momento (procedurales, con reglas)

> Decisión del equipo (29/11): el valor agregado principal del proyecto es que **cada partida tenga un mapa distinto**, generado al empezar siguiendo reglas que garanticen que sea jugable y justo. Esto **sustituye a Supervivencia como prioridad** (Supervivencia pasa a ser la última opción; ver `03` y `07`).
> El PDF respalda la idea: pide un "entorno de laberinto **dinámico**". Mapa fijo (`vault01`) sigue existiendo como **mapa de respaldo** y para pruebas.

## 1. Qué problema resuelve y qué no

| Resuelve | No resuelve (a propósito) |
|---|---|
| Rejugabilidad: cada partida se siente nueva | Mapas "artísticos" a mano: el generador produce laberintos, no escenarios diseñados |
| Hace falta leer el mapa en cada partida (decisión táctica) | Distinto tamaño de mapa: se queda en 31 × 19 (todo el balance se calibró para eso) |
| Un mapa roto nunca llega al jugador (se valida antes de usarlo) | Mapas simétricos de 3 vías: el rectángulo solo permite simetría izquierda/derecha, y la justicia se **mide**, no se supone |

## 2. Resultados del prototipo (medidos, no estimados)

El archivo `mapgen_prototype.py` (en esta misma carpeta) implementa el algoritmo de abajo y se probó así:

| Prueba | Resultado |
|---|---|
| 360 mapas revisados con un verificador independiente (120 por estilo) | **0 violaciones** de reglas y **0 asimetrías** |
| 450 semillas más (150 por estilo) | **450 de 450** generadas, sin usar el mapa de respaldo |
| Intentos hasta lograr un mapa válido | LABERINTO ≈ 6, CRUCES ≈ 6, ABIERTO ≈ 11 de media; el peor caso fue 94 de un tope de 200 |
| Variedad (40 semillas del mismo estilo) | **40 mapas distintos**; entre dos mapas cualesquiera cambian en promedio 198 de 589 celdas |
| Tiempo en Python | 130 a 200 ms de media (el peor, 1.7 s). En Java se espera **mucho menos**, pero **midan el suyo** |

> Qué significa para ustedes: el enfoque funciona y es robusto. Lo que van a hacer en Java es **portar y ajustar**, no investigar.

### Mapa de ejemplo (estilo LABERINTO, semilla 7)

```
##############111##############
#+....+.+###+.....+###+.+....+#
#.+.+..........a..........+.+.#
#...+..+...+.......+...+..+...#
#.......#....+...+....#.......#
#..###.+#.+.#######.+.#+.###..#
#.+....+#.............#+....+.#
#.......#..###...###..#.......#
2....+.....#.......#.....+....3
2.b..###.......C.......###..c.3
2...#......#.......#......#...3
#...#......###...###......#...#
#..+####.+...........+.####+..#
#...#+.######.....######.+#...#
#+........G.........G........+#
#....####.####.+.####.####....#
#.++...........+...........++.#
############+.....+############
###############################
```

Leyenda: `#` muro, `+` bloque destructible, `.` piso, `1 2 3` zonas de escape, `a b c` spawns de P1/P2/P3, `C` Núcleo, `G` guardias iniciales.

## 3. Qué es fijo y qué se genera

| Fijo en todas las partidas (el "esqueleto") | Generado por semilla |
|---|---|
| Borde del mapa | Segmentos de **muros indestructibles** (forma del laberinto) |
| Las 3 Zonas de Escape (arriba, izquierda, derecha) | Una **barrera superior** opcional que equilibra el camino de P1 |
| El Núcleo con su anillo de 4 accesos | **Bloques destructibles** (dónde y cuántos) |
| Los 3 spawns y un radio libre alrededor de cada uno | Posición de los **guardias iniciales** |
| Un frente libre delante de cada zona (siempre 3 entradas) | **Estilo** del mapa (parámetros, ver 5) |

Esto mantiene el PDF intacto (Núcleo al centro, zonas en los extremos) y deja el azar solo donde aporta variedad.

## 4. El algoritmo, paso a paso

```
Entrada: semilla (long) y estilo (parámetros)

1.  Crear la cuadrícula base: borde, zonas, anillo del Núcleo.
2.  Marcar las celdas PROTEGIDAS (núcleo, radio de cada spawn, frente de cada zona).
3.  (Con probabilidad del estilo) colocar la BARRERA SUPERIOR:
      una fila horizontal centrada, entre las filas 3 y 5, de largo aleatorio.
4.  Repetir hasta llegar al objetivo de muros del estilo (máx. 600 intentos):
      elegir un segmento horizontal o vertical, de largo aleatorio, en la MITAD IZQUIERDA;
      colocarlo con su ESPEJO en la derecha;
      si en algún momento una celda desconectaría el mapa → deshacer todo el segmento.
5.  Rellenar los CALLEJONES SIN SALIDA (celdas con un solo vecino libre) hasta que no queden.
6.  Elegir celdas candidatas en la mitad izquierda, mezclarlas y colocar BLOQUES con su espejo
      (con la misma comprobación de que no desconecten el mapa) hasta el objetivo del estilo.
6b. Volver a rellenar CALLEJONES SIN SALIDA (el prototipo no lo hacía tras los bloques y
      los bloques dejaban callejones que violaban R7; medición del 24/12: 300/300 por estilo).
6c. (Con el flag M6 prendido, doc 16 §M6) convertir 2-4 BLOQUES en BARRILES EXPLOSIVOS:
      se barajan los candidatos y cada conversión se lleva con su ESPEJO (regla
      par-o-nada: nunca se rompe la simetría); el barril cuenta como bloque para
      caminos y conectividad — ninguna regla de validación cambia—. El relleno de
      callejones posterior NO mura barriles (bug cazado por el test de 2-4 barriles:
      fillDeadEnds los contaba piso y los convertía en muro en silencio).
7.  VALIDAR con todas las reglas (sección 6). Si falla → volver al paso 1 con otra semilla derivada.
8.  Elegir los guardias: celdas de la mitad inferior lejos de los spawns y del Núcleo, con su espejo.
8b. (Con el flag M7 prendido, doc 16 §M7) colocar 1-2 CÁMARAS de seguridad en muros
      interiores que miren al menos un piso ortogonal: par espejo o casilla sola de
      la columna central (simetría). La casilla 'K' queda muro fijo en el grid y la
      cámara nace en WorldMap.cameraSpawns() — el cliente la pinta desde el snapshot.
9.  Si tras 200 intentos no hay mapa válido → usar el mapa de respaldo.
```

Dos detalles que hacen que funcione:

- **Prueba local de conexión (paso 4 y 6):** antes de cerrar una celda se comprueba, en su vecindad 3 × 3, que sus vecinos libres siguen conectados entre sí. Es muy rápida y evita casi todos los mapas rotos. La **validación completa del paso 7** es la red de seguridad.
- **Simetría izquierda/derecha:** solo se genera la mitad izquierda y se refleja. Eso hace que P2 y P3 sean idénticos en distancias. P1 (arriba) no puede ser idéntico, y por eso existe la barrera superior y la regla de justicia de la sección 6.

## 5. Estilos (solo son datos)

Un estilo es un conjunto de números; agregar uno nuevo es agregar una fila.

| Estilo | Muros objetivo | Largo de segmento | Bloques | Prob. de barrera | Cómo se siente |
|---|---|---|---|---|---|
| **LABERINTO** | 80 | 3 a 6 | 46 | 0.7 | Pasillos largos y giros; emboscadas |
| **ABIERTO** | 48 | 2 a 4 | 56 | 0.5 | Plazas y mucho cruce de disparos |
| **CRUCES** | 64 | 2 a 8 | 40 | 0.9 | Corredores largos y cruces; guardias predecibles pero rutas largas |

En el lobby se elige el estilo o **"Aleatorio"** (por defecto). Más adelante cada estilo puede tener su propia **paleta de color** (cambiar el tinte del mismo tileset es barato, ver `06`), así el cambio también se ve.

## 5.1 Qué parámetro mueve qué (para ajustar jugando)

| Quieres… | Toca… |
|---|---|
| Más pasillos cerrados | `walls` y largo máximo de segmento |
| Más tiroteos abiertos | bajar `walls`, subir `blocks` |
| Más justicia entre P1 y P2/P3 | bajar `T_SPAWN_CORE` y `T_CORE_ZONE` (más estrictas; más intentos por mapa) |
| Partidas más rápidas | menos `walls` (caminos más cortos) |
| Menos "mapas rechazados" | subir tolerancias de justicia (pero medir el efecto en juego) |

## 6. Reglas de validación (cada una es una clase con su test)

Se modelan como una lista de objetos `MapRule`: el validador las recorre todas y devuelve las que fallan. Así cada regla se prueba sola y agregar una nueva no toca las demás.

| # | Regla | Qué verifica | Por qué existe |
|---|---|---|---|
| R1 | **Conectividad total** | Todas las casillas libres forman un solo grupo (los bloques cuentan como pared) | Que ningún guardia, jugador o bonus quede aislado |
| R2 | **Rutas esenciales** | Existe camino spawn → Núcleo y Núcleo → zona propia, **sin romper nada** | Los bloques son táctica, nunca un candado |
| R3 | **Justicia de ida** | Máx − mín de la distancia spawn → Núcleo entre los 3 jugadores ≤ **2** | Nadie llega al centro mucho antes |
| R4 | **Justicia de entrega** | Máx − mín de la distancia Núcleo → zona propia ≤ **3** | Nadie entrega mucho más fácil |
| R5 | **Sin cuello de botella único** | Quitar cualquier casilla de la ruta más corta (spawn → Núcleo y Núcleo → zona) sigue dejando camino | Un solo muro artificial del Saboteador no puede dejar a alguien encerrado |
| R6 | **Densidad** | Entre 55 % y 85 % del mapa es piso | Ni claustrofóbico ni un campo vacío |
| R7 | **Sin callejones** | Ninguna casilla libre con un solo vecino libre fuera de lo protegido | Evita rincones donde se atascan guardias y jugadores |
| R8 | **Guardias bien ubicados** | Cada guardia a ≥ 9 pasos de todos los spawns y ≥ 6 del Núcleo | Sin muerte instantánea al reaparecer |

> **Tolerancias medidas:** en los tres ejemplos del prototipo, P1 queda a 2 pasos de diferencia respecto a P2/P3, **a veces a favor y a veces en contra** (spawn → Núcleo: 15 contra 17 en LABERINTO semilla 7, 17 contra 15 en ABIERTO semilla 3 y 19 contra 17 en CRUCES semilla 5). Está dentro de la regla, pero **no es cero**. Si en el playtest un jugador gana de más, bajen `T_SPAWN_CORE` y `T_CORE_ZONE` (más estricto: salen más mapas rechazados y suben los intentos) y rehagan la prueba de 300 semillas.

## 7. Cómo viaja el mapa por la red (decisión importante)

| Opción | Pro | Contra |
|---|---|---|
| Enviar solo la **semilla** y que cada cliente genere | Mensaje diminuto | Riesgo de **desincronización** si el generador difiere entre PCs (otro JDK, un `HashMap` iterado en distinto orden, un redondeo) |
| **Enviar el mapa ya generado** (recomendada) | Cero desincronización; el cliente ni necesita el generador | Mensaje de ~600 bytes (irrelevante) |

**Decisión:** el **servidor genera** el mapa (es autoritativo) y envía en `MatchStart` la cuadrícula completa (31 × 19 = 589 bytes, uno por casilla) **y** la semilla y el estilo (para mostrarlos y repetir la partida).

```java
public record MatchStart(long seed, MapStyle style, byte[] tiles, int cols, int rows, /* … */) { }
```

- La **semilla se muestra** en el lobby y en la pantalla final ("Mapa 48213 · LABERINTO"): sirve para depurar, para compartir un mapa que gustó y para repetirlo ("revancha en el mismo mapa").
- `core` puede reconstruir el `GameMap` desde ese arreglo de bytes; el cliente no depende del generador.

## 8. Diseño orientado a objetos (para el UML)

```mermaid
classDiagram
  class MapGenerator {
    <<interface>>
    +generate(long seed, MapStyle style) GeneratedMap
  }
  class RuleBasedMapGenerator {
    -MapValidator validator
    -int maxAttempts
    +generate(long seed, MapStyle style) GeneratedMap
  }
  class MapStyle {
    <<record>>
    +String name
    +int targetWalls
    +int minSegment
    +int maxSegment
    +int targetBlocks
    +double barrierChance
  }
  class MapValidator {
    -List~MapRule~ rules
    +validate(WorldMap m) List~Violation~
  }
  class MapRule {
    <<interface>>
    +check(WorldMap m) Optional~Violation~
  }
  class GeneratedMap {
    <<record>>
    +WorldMap map
    +long seed
    +MapStyle style
    +int attempts
    +boolean fallback
  }
  MapGenerator <|.. RuleBasedMapGenerator
  RuleBasedMapGenerator --> MapStyle
  RuleBasedMapGenerator --> MapValidator
  MapValidator o-- MapRule
  MapRule <|.. ConnectivityRule
  MapRule <|.. EssentialRoutesRule
  MapRule <|.. FairnessRule
  MapRule <|.. NoChokepointRule
  MapRule <|.. DensityRule
  MapRule <|.. NoDeadEndRule
  MapRule <|.. GuardPlacementRule
  RuleBasedMapGenerator ..> GeneratedMap
```

Patrones y pilares que se ven aquí (útiles para el informe):

- **Strategy:** `MapRule` (cada regla intercambiable) y `MapStyle` (parámetros).
- **Interfaz:** `MapGenerator`, con una implementación de respaldo `FixedMapGenerator` que devuelve `vault01`.
- **Composición:** el generador **tiene** un validador, que **tiene** reglas.
- **Inmutabilidad:** `MapStyle` y `GeneratedMap` son `record`.
- **Semilla inyectable:** se pasa un `Rng` / `java.util.Random(seed)` (nunca `Math.random()`), igual que en `08`.

### Cuidado con el determinismo en Java

Para que la misma semilla dé siempre el mismo mapa en el servidor (y se pueda reproducir un bug):

- Usar **un solo** `java.util.Random(seed)` por intento.
- Iterar colecciones en **orden estable** (`List`, `LinkedHashSet`, `TreeSet`), nunca recorrer un `HashSet` o `HashMap` para decidir algo.
- Barajar con `Collections.shuffle(list, random)` pasando **el mismo** generador.

## 9. Pruebas obligatorias

```
Reglas (una prueba por regla, con un mapa construido a mano que la VIOLA y otro que la cumple):
  R1 conectividad, R2 rutas, R3 y R4 justicia, R5 cuello de botella, R6 densidad,
  R7 callejones, R8 guardias

Generador:
  - La misma semilla y estilo dan el MISMO mapa (dos veces)
  - 300 semillas por estilo: todas generan un mapa válido (o caen en respaldo y se cuenta)
  - El mapa es simétrico izquierda/derecha (ignorando marcadores de spawn y zona)
  - Ningún bloque ni muro cae en una celda protegida
  - El mapa de respaldo (FixedMapGenerator) también pasa todas las reglas
  - Tiempo de generación menor a 200 ms de media (anotar el real)

Red:
  - MatchStart de ida y vuelta conserva byte a byte la cuadrícula
```

> La prueba de **"300 semillas por estilo"** es la más valiosa: es la que detecta, a los 10 segundos, que un cambio en el generador rompió algo. Debe correr en el CI.

## 10. Interacción con el resto del juego

| Sistema | Qué debe respetar del mapa generado |
|---|---|
| **Guardias (`05`)** | Las rutas de patrulla (waypoints) **se calculan con el mapa**: elegir 4 puntos alcanzables y ordenarlos; no hay waypoints a mano |
| **Saboteador (`01`, amb. 5)** | Reutiliza R2/R5 en tiempo de ejecución: rechazar un muro artificial que desconecte spawn → zona |
| **Niebla de guerra / luces (`07`)** | Sin cambios, funcionan con cualquier cuadrícula |
| **Bonus** | Se revelan al romper bloques: sin cambios |
| **Minimapa** | Se dibuja desde la cuadrícula recibida |
| **Balance** | En las muestras, spawn → Núcleo midió entre 15 y 19 casillas (unos 4 a 5 s a 4 casillas/s) y cambia con el estilo; calibrar con LABERINTO y revisar los otros |

## 11. Calendario y reparto (equipo de 3)

La Persona 2 tiene poca carga en F2 (ver `11`), así que **ahí** entra el generador.

| # | Tarea | Sugerido | Fase | Hecho cuando |
|---|---|---|---|---|
| 1.1 | `GameMap` y `MapLoader` de `vault01` (sin cambios) | P2 | F1 | Test de carga |
| 2.16 | `MapRule` y las 8 reglas, con su test cada una | P2 | F2 | 8 tests en verde |
| 2.17 | `RuleBasedMapGenerator` + `MapStyle` portando `mapgen_prototype.py` | P2 | F2 | 300 semillas por estilo válidas en el CI |
| 2.18 | `FixedMapGenerator` (respaldo) y la lógica "si falla, usar respaldo" | P2 | F2 | Test de respaldo |
| 2.19 | `MatchStart` con cuadrícula, semilla y estilo; el servidor genera | P1 | F2 | Los 3 clientes dibujan el mismo mapa |
| 3.11 | Waypoints de patrulla calculados desde el mapa | P2 | F3 | Los guardias patrullan en 100 semillas sin atascarse |
| 4.y | Selector de estilo en el lobby + semilla visible + "revancha en el mismo mapa" | P3 | F4 | Se ve y funciona |
| 4.z | Paleta de color por estilo | P3 | F4 | Cada estilo se reconoce a simple vista |

**Compuerta de calidad (antes del 12/12):** jugar **10 partidas seguidas con mapas distintos** y anotar cuántos se sintieron "malos" (injustos, aburridos, trabados). Si más de 2, ajustar tolerancias y estilos antes de seguir con efectos.

## 12. Ideas para después (solo si sobra tiempo)

- **Evento "Apagón":** un mutador (ver `16`) que oscurece el mapa y exige rutas aprendidas.
- **Elegir la semilla** a mano en el lobby (copiar y pegar) para repetir un mapa favorito.
- **Variantes de tamaño** (por ejemplo 25 × 15 para partidas rápidas): solo si se recalibra el balance.
- **Habitaciones especiales** (una sala cerrada con 2 bloques que esconden un cristal mayor).

## 13. Checklist

- [ ] `mapgen_prototype.py` corrido por todos y entendido (5 minutos: `--seed` y `--bench`)
- [ ] 8 reglas con test que las viola y test que las cumple
- [ ] Generador en `core` sin dependencias de libGDX
- [ ] El servidor genera y envía la cuadrícula; el cliente no genera
- [ ] Semilla y estilo visibles en lobby y fin de partida
- [ ] Mapa de respaldo probado y contado cuando se usa
- [ ] 300 semillas por estilo en el CI
- [ ] 10 partidas seguidas jugadas y evaluadas
- [ ] UML de `MapGenerator`, `MapRule`, `MapStyle` actualizado
