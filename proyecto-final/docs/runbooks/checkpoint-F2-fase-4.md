# Checkpoint — F2 fase 4: mapas procedurales

Fecha: 24/12/2026. Rama `feat/F2-red-cliente-servidor` (base `feat/F2-red-cliente-servidor`
en `15aa24e`, checkpoint fase 3). DoD de la fase: `docs/PROMPT-F2.md` §5, fase 4.

## 1. Qué quedó funcionando y cómo lo verifiqué

**El servidor genera un mapa procedural distinto para cada partida, con semilla
sorteada en el lobby, validado contra las 8 reglas R1–R8 y enviado en
`MatchStart`.** El lobby muestra la semilla (en las 3 ventanas), el anfitrión
cambia de estilo en vivo con `M`, y las 3 ventanas dibujan exactamente el mapa
generado para esa semilla y estilo (distinto de `vault01`).

### Build y tests (medido, `mvn -q verify`)

- `mvn -q verify` → **EXIT 0**:
  - **core: 149 tests** (fase 3: 120; +29),
  - **server: 30 tests** (fase 3: 29; +1),
  - **client: 90 tests** (sin cambios),
  - **total: 269 tests, 0 fallos, 0 errores, 0 skipped**.
- **SpotBugs: 0 bugs** (sin exclusiones nuevas; se corrigieron 2 dead stores y un
  `DMI_RANDOM_USED_ONLY_ONCE` usando un `Random` derivado de la semilla en un
  helper `seeded(seed)`).
- **Cobertura jacoco** (medido al cierre): core 91,0 % líneas (80,7 % ramas),
  server 81,9 % (76,8 %), client 38,4 % (31,2 %).
- **Batería de 900 semillas** (300 × 3 estilos): **900/900 válidos, 0 respaldos**
  en 7,21 s (`RuleBasedMapGeneratorTest.trescientasSemillasPorEstiloTodasValidas`).
- **Tiempo medio de generación**: **7,38 ms por mapa** (90 muestras, test (g),
  límite 200 ms). El test lo imprime en `mvn verify`:
  `RuleBasedMapGenerator: 7.38 ms de media por mapa`.

### Archivos de la fase

- **Nuevos en `core/src/main/java/ve/ucab/crystalheist/map/`** (doc 02: el
  paquete `map` aloja generador, reglas y estilos; no se creó paquete nuevo):
  `MapStyle` (record de parámetros: `LABERINTO` 80/3/6/46/0,7 · `ABIERTO`
  48/2/4/56/0,5 · `CRUCES` 64/2/8/40/0,9, más `from(net.MapStyle)`),
  `Violation` (record), `MapRule` (interface Strategy: `id()`,
  `check(WorldMap)`), `MapValidator` (`standard()` con R1–R8, devuelve la lista
  de violaciones), las 8 reglas `ConnectivityRule` (R1), `EssentialRoutesRule`
  (R2), `FairnessRule` (`ida()` R3 / `entrega()` R4, una clase parametrizada),
  `NoChokepointRule` (R5), `DensityRule` (R6), `NoDeadEndRule` (R7),
  `GuardPlacementRule` (R8), `GeneratedMap` (record: mapa, seed, estilo,
  intentos, respaldo), `MapGenerator` (interface), `RuleBasedMapGenerator`
  (puerto de `mapgen_prototype.py` + segundo `fillDeadEnds` tras bloques),
  `FixedMapGenerator` (respaldo `vault01`), y auxiliares package-private
  `MapGraph` (BFS/path con arreglos), `ProtectedCells` (`forTemplate`/`forMap`),
  `MapTemplate` (esqueleto fijo 31×19: Núcleo (15,9), spawns, zonas, anillo).
- **Modificados en `core`**: `GameConfig` (+7 constantes de mapas:
  `MAP_GENERATION_ATTEMPTS=200`, `MAP_FAIRNESS_SPAWN_CORE=2`,
  `MAP_FAIRNESS_CORE_ZONE=3`, `MAP_FLOOR_MIN_RATIO=0.55`, `MAP_FLOOR_MAX_RATIO=0.85`,
  `MAP_GUARD_MIN_SPAWN_DISTANCE=9`, `MAP_GUARD_MIN_CORE_DISTANCE=6`),
  `net/RoomUpdate` (+`long seed` al final), `net/MessageCodec` (write/read
  `long`), `Protocol.VERSION = 2`, `core/src/main/resources/maps/vault01.txt`
  (muro en `(col 15, fila 5)` para cumplir R3/R4; sigue pasando las 8 reglas,
  48 crates y simetría).
- **Servidor**: `Room` inyecta `MapGenerator` y un `Random` de semillas
  (`nextSeed()` = `nextLong() & Long.MAX_VALUE`), nueva semilla en
  `afterMatch()`, `startMatch()` genera con `(seed, MapStyle.from(mapStyle))`,
  `new World(map, new Random(seed))` y loguea `WARNING` si el generador usó
  respaldo; `MatchSession.FIXED_SEED` eliminado; `RoomManager` y `GameServer`
  propagan la inyección (constructores antiguos delegados con
  `RuleBasedMapGenerator.standard()` y `new Random(0L)` para determinismo en
  tests; `GameServer` nuevo `(config, clock, mapGenerator, random)` comparte un
  `Random` para códigos de sala y semillas).
- **Cliente**: `OnlineView` pinta `Semilla: N` en el lobby (y=h−90) y en el
  countdown.
- **Tests nuevos en `core/src/test/.../map/`** (20 archivos en total en `map/`;
  de la fase: `RuleTestMaps` + 7×`*RuleTest` + `FixedMapGeneratorTest` +
  `RuleBasedMapGeneratorTest`): cada regla con un mapa que la viola y otro que
  la cumple; `RuleBasedMapGeneratorTest` con (b) determinismo, (c) 300 semillas
  × 3 estilos, (d) simetría 30×3, (e) celdas protegidas 30×3 + complemento con
  la plantilla, (f) `FixedMapGenerator`, (g) tiempo < 200 ms, respaldo con una
  regla siempre-falla, y marcadores (`Núcleo`/spawns/zonas/guardias).
- **Tests modificados**: `MessageCodecRoundTripTest` (codec de `RoomUpdate` con
  `seed` + (h) `MatchStart` de ida y vuelta conserva la cuadrícula byte a byte,
  que además compara el grid con `RuleBasedMapGenerator`), `ServerIntegrationTest`
  (`servidorConMapaFijo` con `FixedMapGenerator` + `Random(2026L)` para la
  partida completa; semilla contrastada con `RoomUpdate.seed()` y
  `nextMatchSeed()`; nuevo test `elServidorGeneraElMapaProceduralAnunciadoEnElLobby`
  que compara el grid recibido con el generado y con `vault01`), `NetSessionTest`
  (seed en los `RoomUpdate` falsos).
- **Documentación**: `docs/plan/04` §4 (VERSION=2, campo `seed` en
  `RoomUpdate`), `15` §6 (nota de F2 con `seed`), `12` §7 (ASCII de `vault01`
  con el muro `(15,5)`), `14` (paso 6b: segundo `fillDeadEnds`; `GameMap` →
  `WorldMap` en §8), `docs/decisiones.md` (5 filas de la fase),
  `docs/uml/02-clases-dominio-f0.mmd` → **v7** (+ `.svg`, `.png`,
  `docs/uml/README.md`), `AI-LOG.md` (fila 24/12 fase 4).
- **Herramientas de verificación** en `docs/runbooks/demo-f2-fase-4/`:
  `stack.sh`, `xd.py`, `GenMap.java` (imprime la cuadrícula generada para una
  semilla/estilo), `verify_map.py` (pixel scan de las 3 ventanas contra la
  cuadrícula esperada), `run-livecheck.sh` (corre las 3 corridas), y capturas
  con la galería en `docs/runbooks/demo-f2-fase-4/capturas/galeria.html`.

### DoD línea por línea (PROMPT-F2 §5, fase 4)

Tests:

| Punto | Evidencia | Estado |
|---|---|---|
| (a) 8 reglas × 2 casos (viola / cumple) | 7 archivos `*RuleTest` (2–3 tests cada uno, `FairnessRule` cubre R3 y R4) + `MapValidator.standard()` con R1–R8 | ✅ |
| (b) misma semilla + estilo → mismo mapa | `RuleBasedMapGeneratorTest.mismaSemillaYEstiloDanElMismoMapa` | ✅ |
| (c) 300 semillas × 3 estilos (900 mapas) válidos o con fallback contado | `trescientasSemillasPorEstiloTodasValidas`: 900/900, `fallback=false` en todos, 7,21 s | ✅ |
| (d) simetría izquierda/derecha ignorando marcadores de spawn y zona | `losMapasGeneradosSonSimetricosIzquierdaDerecha` (30 semillas × 3 estilos) | ✅ |
| (e) ningún bloque/muro en celda protegida | `ningunBloqueNiMuroCaeEnCeldaProtegida` (30 × 3) + `lasCeldasProtegidasDelMapaCoincidenConLaPlantilla` (complemento contra la plantilla, no contra `vault01` cuya plantilla difiere en el spawn de P1) | ✅ |
| (f) `FixedMapGenerator` pasa todas las reglas | `FixedMapGeneratorTest` (3 tests) | ✅ |
| (g) tiempo medio < 200 ms | 7,38 ms de media por mapa (90 muestras); `tiempoMedioDeGeneracionMenorADoscientosMs` | ✅ |
| (h) `MatchStart` ida y vuelta conserva la cuadrícula byte a byte | `MessageCodecRoundTripTest.matchStartDeMapaGeneradoConservaLaCuadriculaByteAByte` | ✅ |

En vivo (Xvfb `:95`, 2400×520, ventanas 768×448 en x=0/768/1536 y=36; 1
servidor + 3 clientes Ana/Luis/Sofi; `bash docs/runbooks/demo-f2-fase-4/run-livecheck.sh`):

| Estilo | Semilla (OCR lobby = log servidor) | Intentos / respaldo | Pixel scan (3 ventanas) | Distinto de `vault01` |
|---|---|---|---|---|
| LABERINTO | 8873123899901512278 | 9 / no | 930/934 = **99,57 %** (A 318/318, L 306/308, S 306/308) | 183/589 casillas |
| ABIERTO | 4670426735293724686 | 27 / no | 932/934 = **99,79 %** (A 318/318, L 306/308, S 308/308) | 188/589 casillas |
| CRUCES | 3190951677461504241 | 12 / no | 932/934 = **99,79 %** (A 318/318, L 307/308, S 307/308) | 170/589 casillas |

- **Semilla en el lobby**: OCR en las 3 ventanas muestra
  `Mapa: LABERINTO · Modo: EXTRACCION · Semilla: 8873123899901512278` (y los
  otros dos estilos), idéntica en A, L y S, y el log del servidor imprime
  `sala SBJM: partida empezó con 3 jugadores (semilla 8873…, estilo LABERINTO)`.
  Las 3 ventanas dibujan la cuadrícula que `GenMap <seed> <ESTILO>` reproduce
  desde `RuleBasedMapGenerator.standard().generate(seed, estilo)`.
- **Cambio de estilo en vivo**: el anfitrión pulsa `M` (0/1/2 veces) y las 3
  ventanas pasan LABERINTO → ABIERTO → CRUCES con el `RoomUpdate` del servidor.
- **Mismo mapa en las 3 ventanas**: la coincidencia es 99,6–99,8 % porque el
  HUD tapa 2 casillas de la fila 3 en las cámaras de P2/P3 y el héroe tapa la
  suya (4 casillas no clasificadas por ventana); todas las discrepancias
  reportadas son celdas tapadas por el HUD, no errores de mapa.
- **Las 3 corridas terminaron con `fallback=false`** (9, 12 y 27 intentos,
  muy lejos de los 200 del límite).

## 2. Bugs encontrados y desviaciones (arreglados en la fase)

| Bug / desviación | Síntoma | Causa | Fix y regresión |
|---|---|---|---|
| `vault01` violaba R3/R4 | La plantilla fija no pasaba la justicia: P1 quedaba a menos pasos del Núcleo que P2/P3 | El spawn de P1 está en la fila 1 (no en la 2 como asumía la plantilla) y la ruta de P1 era más corta | Muro en `(col 15, fila 5)` de `vault01.txt` (búsqueda exhaustiva simétrica): pasa R1–R8, densidad, simetría y los 14 tests previos de `MapLoaderTest`/`TileTest`; reflejado en `docs/plan/12` §7 y `docs/decisiones.md` |
| R7 fallaba tras colocar bloques | El prototipo dejaba callejones sin salida tras los bloques (24/25 candidatos violaban R7) | El `fillDeadEnds` del prototipo corría antes de colocar bloques y los bloques creaban callejones nuevos | Segundo `fillDeadEnds` tras los bloques en `RuleBasedMapGenerator` (desviación documentada en `14` paso 6b y `decisiones.md`); 900/900 sin respaldo, 30 000 candidatos sin asimetría |
| Celdas protegidas vs test (e) | `ProtectedCells.forMap(vault01)` difiere de `forTemplate()` (spawn P1 en la fila 1) | La plantilla asume P1 en la fila 2 | El test de complemento usa un mapa generado (`CRUCES`, semilla 11), no `vault01`; `forMap`/`forTemplate` coinciden en los generados (`lasCeldasProtegidasDelMapaCoincidenConLaPlantilla`) |
| SpotBugs `DMI_RANDOM_USED_ONLY_ONCE` | `new Random(seed)` usado una vez en el generador | SpotBugs marca el uso único | Helper `RuleBasedMapGenerator.seeded(seed)` que centraliza la derivación del `Random`; 2 dead stores limpiados; SpotBugs 0 |

**Sobre el protocolo**: añadir `seed` a `RoomUpdate` y subir `Protocol.VERSION`
a 2 es un cambio de mensaje que AGENTS.md manda preguntar; PROMPT-F2 §5 fase 4
lo pide explícitamente («la semilla se muestra en el lobby») y se hizo con el
OK del checkpoint de fase 3 para ejecutar la fase 4. Queda anotado en
`docs/decisiones.md`, `04` §4 y `15` §6 por si el usuario prefiere otra forma.

## 3. SIN VERIFICAR

- **Respaldo en vivo**: no se provocó un fallo real de generación en Xvfb; el
  respaldo está probado con una regla siempre-falla en
  `RuleBasedMapGeneratorTest.siSeAgotanLosIntentosUsaElRespaldo` y en
  `ServerIntegrationTest.servidorConMapaFijo` (donde el log `WARNING` aparece
  como se espera). En las 3 corridas en vivo `fallback=false`.
- **Generación en partidas consecutivas (nueva semilla tras terminar una
  partida)**: `afterMatch()` y `nextMatchSeed()` tienen test de servidor
  (la partida de integración comprueba que la semilla cambia y se anuncia en el
  `RoomUpdate`), pero en la verificación en vivo solo se jugó una partida por
  estilo (no hay condición de victoria en F2).
- **Pantalla final con semilla**: la pantalla final es de F3/F5 («cuando
  exista», dice el PROMPT-F2); hoy la semilla se ve en lobby y countdown.
- **Uso de memoria / tiempo en la máquina del compañero**: el tiempo de 7,38 ms
  y los 300 semillas se midieron en esta máquina (Ryzen, Java 21); el CI corre
  la misma batería.
- **UML actualizado en `.mmd`/`.svg`/`.png`**; no se pasó un validador de UML
  aparte de `mmdc`.

## 4. Lo que debe hacer el usuario

Revisar y dar el OK para pasar a la **fase 5** (endurecimiento, LAN embebida y
VPS; PROMPT-F2 §5). Para probar en tu máquina:

```
mvn -q verify                                                   # 269 tests
mvn -q package -DskipTests
java -jar server/target/server.jar --port 5555                  # sala + código
# en 3 terminales (o en 3 ventanas):
java -jar client/target/client.jar --mode online --name Ana
java -jar client/target/client.jar --mode online --name Luis
java -jar client/target/client.jar --mode online --name Sofi
```

En el lobby el anfitrión cambia el estilo con `M` y el modo con `N`; la semilla
se ve debajo de `Mapa: … Modo: …`. Para repetir el recorrido automatizado en
Xvfb: `bash docs/runbooks/demo-f2-fase-4/run-livecheck.sh` y abrir
`docs/runbooks/demo-f2-fase-4/capturas/galeria.html`.

## 5. Decisiones pendientes

Ninguna bloqueante. Recordatorio de la fase 3 (sigue abierta, no bloquea):
reconciliación por secuencia vs tolerancia — recomendación A (dejarlo por
tolerancia en F2 y añadir la secuencia al `Snapshot` cuando se toque el
protocolo por otro motivo). Pregunta nueva de esta fase: no hay.
