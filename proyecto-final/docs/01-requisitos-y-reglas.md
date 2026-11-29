# 01 — Requisitos del PDF, ambigüedades y reglas de balance

## 1. Trazabilidad: cada frase del enunciado tiene un ID

Prioridad: **M** = obligatorio, **O** = opcional/valor agregado.

| ID | Requisito (resumen del PDF) | Prio | Cómo se demuestra |
|---|---|---|---|
| RF-01 | Arquitectura cliente-servidor en Java con 3 jugadores simultáneos por red | M | Demo con 3 clientes conectados |
| RF-02 | Laberinto en matriz: pasillos, muros fijos, bloques destructibles | M | Mapa **generado por semilla y validado** (ver `14`), con `vault01` como respaldo; bloques que se rompen |
| RF-03 | Vista superior (top-down) | M | Cámara en el cliente |
| RF-04 | Cada usuario elige clase (Tirador, Tanque, Saboteador) antes de iniciar | M | Pantalla de lobby |
| RF-05 | Todos se mueven en 4 direcciones y disparan proyectiles primarios | M | Test de movimiento + demo |
| RF-06 | Habilidad especial **polimórfica** con cooldown por clase | M | Test por clase + UML |
| RF-06a | Tirador: disparo rápido perforante que atraviesa varios bloques destructibles | M | Test: atraviesa N bloques y se detiene en muro fijo |
| RF-06b | Tanque: escudo temporal que absorbe daño y embestida que rompe bloques | M | Test: daño absorbido, bloque roto al contacto |
| RF-06c | Saboteador: coloca trampa o muro artificial que bloquea o altera rutas | M | Test: guardia recalcula ruta |
| RF-07 | Guardias IA en el servidor, patrullan con algoritmo de búsqueda de caminos | M | Test de A* + demo |
| RF-08 | Guardia detecta por campo de visión o por destellos de luz | M | Test de visión con radio y línea de vista |
| RF-09 | Guardia pasa de Patrullaje a Persecución con más velocidad y causa daño al colisionar | M | Diagrama de estados + test |
| RF-10 | El Núcleo de Energía genera cristales periódicamente | M | Test con reloj simulado |
| RF-11 | Recolectar cristales y llevarlos a la Zona de Escape individual | M | Demo |
| RF-12 | Más cristales = más masa = menos velocidad (proporcional) | M | Test numérico (fórmula en 4.3) |
| RF-13 | Más cristales = resplandor más intenso, visible a otros y radio de detección mayor | M | Test + demo visual |
| RF-14 | Si un jugador muere, su inventario se derrama y cualquiera puede recogerlo | M | Test |
| RF-15 | HP inicial fijo, barra sobre avatar y en la interfaz | M | Demo |
| RF-16 | Daño por disparos rivales, guardias y explosiones de trampas | M | Tests |
| RF-17 | Muerte: pierde cristales, respawn en 5 s en su Spawn Point | M | Test con reloj simulado |
| RF-18 | Destruir bloques revela bonus aleatorio recogible por colisión | M | Test con semilla fija |
| RF-19 | Poción de Salud, Propulsor, Supercargador, Camuflaje | M | Un test por bonus |
| RF-20 | Camuflaje: brillo a cero, invisible a guardias y oculto en la niebla de guerra | M | Test + demo |
| RF-21 | Servidor procesa estado global y evalúa condición de victoria | M | Test de integración |
| RF-22 | **Modo Extracción**: primero en depositar 10 cristales y conservarlos en la cuenta regresiva final | M | Demo de partida completa |
| RF-23 | **Modo Supervivencia**: 25 cristales entre los 3 antes de tiempo límite o antes de que la horda destruya el Núcleo | O | **Última prioridad**: solo si sobra tiempo real tras `14`, `15` y `16` (ver `03`) |
| RF-24 | Modo configurable al inicio de la sesión | M (Extracción) / O (Supervivencia) | Opción en lobby |
| RF-25 | UML como herramienta de modelado | M | Carpeta `docs/uml` |

## 2. Lo que se ve en la imagen del PDF (y lo usamos como guía de mapa)

- Mapa rectangular de unas **28–31 columnas × 17–19 filas**, con el Núcleo de Energía en el centro rodeado de muros.
- **Tres Zonas de Escape**: Z1 arriba (P1), Z2 a la izquierda (P2), Z3 a la derecha (P3).
- Guardias "G1" patrullando pasillos en el lado izquierdo, con flechas de ruta y zona de visión translúcida roja.
- Leyenda: muro indestructible, muro destructible, jugadores P1/P2/P3, poción, propulsor, supercargador y camuflaje.
- Nota: la imagen asigna una clase por jugador (P1 tirador, P2 tanque, P3 saboteador), pero **el texto dice que el usuario elige**. Hacemos caso al texto y permitimos repetir clase.

## 3. Ambigüedades y decisión propuesta

| # | Duda | Decisión propuesta | Quién confirma |
|---|---|---|---|
| 1 | "Mantenga la posesión durante la cuenta regresiva final" | Al llegar a 10 cristales depositados empieza una **cuenta regresiva de 10 s** visible para todos. Los cristales depositados quedan en la "bóveda" de la zona. Un rival que entre a esa zona **roba 1 cristal cada 2 s**. Si el total baja de 10, la cuenta se cancela. Si llega a 0, gana. | Profesora (lunes 30/11) |
| 2 | ¿Se pueden repetir clases? | Sí | Equipo |
| 3 | ¿Quién gana si el tiempo global se acaba en Extracción? | Límite de partida **8 min**; gana quien tenga más cristales depositados; empate = muerte súbita de 30 s | Equipo |
| 4 | "Explosiones de trampas": ¿qué dispara la trampa? | La trampa se activa cuando un rival o guardia entra en su casilla; explota con radio 1.5 casillas, **35 de daño**, no daña a su dueño | Equipo |
| 5 | Muro artificial que bloquea todo el camino | El servidor **verifica con A\*** que el mapa siga conectado entre cada Spawn y su Zona; si no, rechaza la colocación | Equipo |
| 6 | ¿Qué pasa si un jugador se desconecta? | Su héroe se vuelve "dormido" (invulnerable e inmóvil 30 s) y luego se elimina; el servidor sigue | Equipo |
| 7 | Daño amigo (entre jugadores) | Sí hay daño entre jugadores (es competitivo); en Supervivencia no | Equipo |

## 4. Tabla de balance inicial (todo en `GameConfig`)

Son valores de partida para **probar y ajustar jugando**. Se ajustan en la Fase 4 con sesiones de playtest.

### 4.1 Mundo y tiempo

| Parámetro | Valor |
|---|---|
| Tamaño de casilla | 32 px lógicos |
| Mapa | 31 × 19 casillas |
| Tick del servidor | 30 Hz (dt = 33.3 ms) |
| Envío de snapshots | 20 Hz |
| Duración máxima de partida | 8 min |
| Cuenta regresiva final | 10 s |

### 4.2 Héroes

| Parámetro | Tirador | Tanque | Saboteador |
|---|---|---|---|
| HP máximo | 90 | 140 | 100 |
| Velocidad base (casillas/s) | 4.5 | 3.4 | 4.0 |
| Daño disparo primario | 10 | 8 | 10 |
| Cadencia (disparos/s) | 3 | 2 | 2.5 |
| Cooldown habilidad | 6 s | 9 s | 10 s |
| Duración / alcance habilidad | disparo perforante: atraviesa hasta 3 bloques, 30 daño | escudo 2.5 s absorbe hasta 60; embestida 0.6 s a ×2.2 de velocidad | hasta 3 trampas activas |

### 4.3 Cristales, masa y brillo (fórmulas)

Sea `n` = cristales en inventario (si se activa el cristal mayor de `16`, `n` pasa a ser **unidades de peso**).

```
velocidad      = velocidadBase / (1 + 0.15 * n)      // con n = 10 va al 40 %
glowRadius     = 1.5 + 0.35 * n   (en casillas)      // brillo visible a otros
detectRadius   = 4.0 + 0.50 * n   (en casillas)      // radio de detección de guardias
propulsor      = reduce el coeficiente 0.15 a 0.075 y suma +25 % de velocidad durante 6 s
camuflaje      = glowRadius = 0 y detectRadius = 0 durante 5 s
```

### 4.4 Cristales y bonus

| Parámetro | Valor |
|---|---|
| Aparece 1 cristal en el Núcleo cada | 6 s |
| Máximo de cristales sueltos en el mapa | 8 |
| Probabilidad de que un bloque roto suelte bonus | 25 % |
| Poción de Salud | +30 HP |
| Propulsor | 6 s |
| Supercargador | cooldown a cero 5 s |
| Camuflaje | 5 s |

### 4.5 Guardias y daño

| Parámetro | Valor |
|---|---|
| Número de guardias | 2 en inicio (+1 cada 90 s hasta 4) |
| Velocidad patrulla / persecución | 2.5 / 4.0 casillas/s |
| Campo de visión | cono de 90°, 5 casillas (más el aporte del brillo) |
| Daño por contacto | 20, con 1 s de espera entre golpes |
| Pierde al jugador tras | 3 s sin verlo, entra en "Búsqueda" y vuelve a patrullar |
| Invulnerabilidad al reaparecer | 2 s |

## 5. Criterios de aceptación globales (Definition of Done del producto)

1. Tres clientes se conectan, eligen clase, el servidor inicia y la partida termina con ganador y estadísticas.
2. Ninguna acción crítica (daño, cooldown, recolección, depósito, victoria) se decide en el cliente.
3. Una partida completa de 8 min no tiene excepciones sin manejar ni caída de FPS por debajo de 50 en una laptop normal.
4. Cada requisito M tiene una prueba automática o un guion de demo escrito.
5. Los UML finales coinciden con el código (revisión cruzada de rol D).
