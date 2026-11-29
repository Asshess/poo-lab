# 03 — Plan por fases (28 nov → 18 dic 2026)

## 0. Mapa del tiempo

| Fase | Fechas | Objetivo | Entregable verificable |
|---|---|---|---|
| **F0 — Fundaciones y decisión** | Sáb 28/11 → Mar 1/12 | Repo, Maven, UML v1, spike de libGDX y de red | Dos ventanas hablando por TCP + un sprite moviéndose |
| **F1 — Núcleo jugable offline** | Mié 2/12 → Sáb 5/12 | Mapa, héroes, movimiento, disparos, bloques, habilidades | Un jugador local rompe bloques y usa su habilidad |
| **F2 — Red cliente-servidor** | Dom 6/12 → Mié 9/12 | Lobby, 3 clientes, snapshots, interpolación | 3 clientes se mueven y disparan en el mismo mapa |
| **F3 — Reglas completas (feature freeze del obligatorio)** | Jue 10/12 → Sáb 12/12 | Guardias, cristales, peso/brillo, bonus, respawn, victoria Extracción | Una partida completa de principio a fin |
| **F4 — Juice, arte, audio y UX** | Dom 13/12 → Mar 15/12 | Assets finales, efectos, sonido, HUD, menú, pantalla final | Build "bonita" para grabar video |
| **F5 — Endurecer y entregar** | Mié 16/12 → Vie 18/12 | Bugs, tests, UML final, informe, demo, tag | Tag `proyecto-final/v1.0` |

> **Buffer real:** F3 termina el sábado 12 con 6 días hasta la entrega. Eso es adrede: si algo se atrasa, se come el tiempo de F4 (que es polish), no el de F5.

### Reglas de flujo

- Reunión de pie **15 min diarios** (por chat o voz): qué hice, qué haré, qué me bloquea.
- **Demo semanal interna** cada sábado: se juega lo que existe.
- Cada tarea = issue de GitHub con etiqueta de fase y responsable.
- Con 3 personas los roles se reparten según `11`; las letras A/B/C/D de las tablas indican el "sombrero".
- Si una fase se atrasa más de 1 día, se aplica la **regla de recorte** (sección 8).

---

## F0 — Fundaciones y decisión (28/11 → 1/12)

**Meta:** que nadie esté bloqueado el miércoles.

| # | Tarea | Rol | Aceptación |
|---|---|---|---|
| 0.1 | Crear `proyecto-final/` con el pom padre y módulos `core`, `server`, `client` | A | `mvn -q verify` pasa en limpio en la PC de cada integrante |
| 0.2 | Configurar CI para que corra `mvn verify` (copiar el flujo de los otros labs) | D | Badge verde |
| 0.3 | Escribir `GameConfig`, `Vec2`, `Rect`, `Direction`, `GameObject`, `Entity` | A | Tests unitarios de `Vec2` y `Rect` |
| 0.4 | **Spike libGDX** (ver `09`): ventana, sprite, entrada de teclado, audio, cámara | C | Corre en todas las PCs |
| 0.5 | **Spike de red**: servidor TCP que acepta 3 clientes y rebota mensajes | A | 3 consolas intercambian texto |
| 0.6 | Diagrama de casos de uso y clases v1 a partir de `02` | D + B | Archivos `.mmd` en `docs/uml/` |
| 0.7 | Preguntas a la profesora (puntos 1, 2 y 3 del `00`) | D | Respuestas anotadas |
| 0.8 | Elegir paleta, resolución y estilo visual (ver `06`) y crear `CREDITS.md` vacío | C | Moodboard en `docs/` |
| 0.9 | Primer boceto del mapa en Tiled (31×19) o en un `.txt` ASCII | B | Mapa simétrico revisado |
| 0.10 | **Prueba de puertos desde el salón** hacia el VPS y medición de ping (ver `10`, sección 2) | A | Tabla de puertos que pasan y puerto elegido |
| 0.11 | Unificar la versión de Java en el `pom.xml` padre (por ejemplo `release` 21) | A | `mvn verify` pasa en las 3 PCs |

**Verificación técnica (martes 1/12, 8 pm):** el equipo ya eligió libGDX. Si el spike **no corre en las 3 PCs** o consumió más de 2 días de trabajo de C, se reevalúa y se activa el plan B (Swing/Java2D) como emergencia. La arquitectura ya lo soporta (ver `09`).

**DoD de F0:** repo compila, CI verde, decisión de motor tomada y escrita en `docs/decisiones.md`.

---

## F1 — Núcleo jugable offline (2/12 → 5/12)

Todo corre **en un solo proceso** con un `LocalSession` que une cliente y `World`. Esto permite probar jugabilidad antes de pelear con la red.

| # | Tarea | Rol | Aceptación |
|---|---|---|---|
| 1.1 | `Tile` y subclases, `GameMap`, `MapLoader` (desde `.txt` o `.tmx`) | B | Test: carga el mapa y respeta tipos |
| 1.2 | Colisión AABB con resolución **por eje** (primero X, luego Y) | A | Test: no se atora en esquinas |
| 1.3 | `Hero`, `Shooter`, `Tank`, `Saboteur`, `HeroFactory` | B | Test por clase |
| 1.4 | Movimiento en 4 direcciones con velocidad normalizada | B | Test: diagonal no es más rápida |
| 1.5 | `Projectile` con **colisión por barrido** (swept) | A | Test: no atraviesa muros a alta velocidad |
| 1.6 | `DestructibleBlock.onHit`, destrucción y evento `BlockDestroyed` | B | Test |
| 1.7 | `SpecialAbility` + 3 estrategias con `Cooldown` | B | Test por habilidad |
| 1.8 | Cliente: render del mapa, héroe, proyectiles, cámara, barra de vida | C | Se ve y se controla con teclado |
| 1.9 | Tema de sonido provisional (SFX con sfxr; ver `06`) | C | Disparo y golpe suenan |
| 1.10 | Actualizar UML (clases) | D | Coincide con el código |

**DoD de F1:** una persona puede jugar sola en un mapa vacío y rompe bloques con las 3 clases.

---

## F2 — Red cliente-servidor (6/12 → 9/12)

| # | Tarea | Rol | Aceptación |
|---|---|---|---|
| 2.1 | Jerarquía `Message` + `MessageCodec` binario (`DataOutputStream`) | A | Test: ida y vuelta de cada mensaje |
| 2.2 | `GameServer`: aceptar conexiones, hilo lector por cliente, cola de intenciones | A | 3 clientes conectados |
| 2.3 | `GameLoop` a 30 Hz con reloj fijo y `World.tick(dt)` | A | Test de determinismo con semilla |
| 2.4 | `Snapshot` a 20 Hz + eventos | A | El cliente refleja el estado |
| 2.5 | Cliente de red + **interpolación** de entidades remotas (ver `04`) | C | Movimiento fluido de rivales |
| 2.6 | Lobby: nombre, clase, "listo", elegir modo | C + A | Partida inicia con 3 listos |
| 2.7 | Manejo de desconexión y errores (`ProtocolException`) | A | Matar un cliente no tumba el servidor |
| 2.8 | Diagramas de secuencia y despliegue | D | Revisados por A |
| 2.9 | Prueba con **latencia simulada** (200 ms) | D | Juego sigue jugable |
| 2.10 | **Primer despliegue en el VPS** y prueba de 3 clientes por internet (ver `10`) | A | 3 clientes juegan contra el VPS |
| 2.11 | `TCP_NODELAY`, timeouts, versión de protocolo y clave del servidor (ver `10`, sección 5) | A | Tests de rechazo por versión y clave |
| 2.12 | `GameServer` reutilizable (`start`, `stop`, `ServerConfig`) y `EmbeddedServer` con botón "Alojar partida" (ver `13`) | A + C | Una laptop aloja y otra se une por IP |
| 2.13 | Menú de modos Online / LAN con errores claros y roles de lobby (anfitrión) | C + A | Los mensajes de error se ven bien y solo el anfitrión configura |
| 2.16 | `MapRule` y las 8 reglas de validez y justicia, una prueba por regla (ver `14`) | B | 8 tests en verde |
| 2.17 | `RuleBasedMapGenerator` y `MapStyle` portando `mapgen_prototype.py` | B | 300 semillas por estilo válidas en el CI |
| 2.18 | `FixedMapGenerator` (`vault01`) como respaldo | B | Test de respaldo |
| 2.19 | `MatchStart` con cuadrícula, semilla y estilo; el servidor genera el mapa | A | Los 3 clientes dibujan el mismo mapa |
| 2.20 | `Room`, `RoomState` y `RoomManager` con `maxRooms = 1` (ver `15`) | A | Una partida completa pasa por `Room` |

**DoD de F2:** tres clientes se mueven, disparan y se hacen daño, en LAN real o con localhost.

---

## F3 — Reglas completas (10/12 → 12/12) — *feature freeze del obligatorio*

| # | Tarea | Rol | Aceptación |
|---|---|---|---|
| 3.1 | `EnergyCore`, generación periódica de cristales, `Inventory<Crystal>` | B | Test con reloj simulado |
| 3.2 | Peso → velocidad; brillo → `glowRadius` y `detectRadius` | B | Test numérico de la fórmula |
| 3.3 | Zonas de Escape, depósito y puntaje individual | B | Test |
| 3.4 | Muerte: derrame de cristales, respawn de 5 s, invulnerabilidad de 2 s | B | Test |
| 3.5 | `PathFinder` A\*, `Guard`, `VisionSensor`, 3 estados (ver `05`) | B | Tests + demo |
| 3.6 | `Bonus` x4, `BonusFactory`, drop al romper bloques | B | Test por bonus |
| 3.7 | `ExtractionVictory` con cuenta regresiva final y robo en la zona | A + B | Test de la secuencia completa |
| 3.8 | Cliente: HUD (HP, cristales, cooldown, cuenta regresiva), brillo, niebla de guerra | C | Se ve en pantalla |
| 3.9 | Verificación de conectividad al poner muro artificial | A | Test: rechaza cerrar la ruta |
| 3.10 | Diagramas de estados y secuencia 2 | D | Hecho |
| 3.11 | Waypoints de patrulla calculados desde el mapa generado (ver `14`) | B | Guardias patrullan en 100 semillas sin atascarse |
| 3.12 | `Hello` con versión, nombre y clave; códigos de error (ver `15`) | A | Tests de rechazo en verde |
| 3.13 | Códigos de sala, `CreateRoom`, `JoinRoom` y `maxRooms` mayor que 1 | A | 2 partidas simultáneas sin mezclarse |
| 3.14 | `QuickPlay` y `ListRooms` | A | Pruebas en verde |
| 3.15 | Pantallas: menú de salas, lobby con código grande, lista de públicas | C | Se puede jugar sin tocar archivos |

> Las tareas 3.13 a 3.15 empiezan **solo si** una partida completa en una sola sala ya funciona de punta a punta.

**DoD de F3 (¡el más importante!):** una partida completa de Extracción con 3 jugadores, guardias, bonus y pantalla de ganador. **Si esto está, el proyecto ya aprueba.** Todo lo demás sube la nota y la calidad.

---

## F4 — Juice, arte, audio y UX (13/12 → 15/12)

Ver `06` y `07` para el detalle. Prioridad en este orden:

1. **Arte final** de héroes, guardias, tiles, cristales y bonus (reemplazar placeholders).
2. **Audio:** SFX de todos los eventos del `02`, música de menú y de partida.
3. **Efectos:** partículas, screenshake, destellos, números de daño, estela, luz del núcleo.
4. **UX:** menú principal, lobby bonito, pantalla final con estadísticas, ajustes de volumen, pausa local y **descubrimiento automático de partidas LAN** (ver `13`).
5. **Balance:** dos sesiones de playtest de 30 min y ajuste de `GameConfig`.
6. **Mecánicas extra con compuerta arcade** (ver `16`): mutadores, ruido, sobrecarga, líder marcado y cierre de partida; el resto solo si pasan la prueba de playtest.
7. **Stretch final (última prioridad):** Modo Supervivencia.

**Trigger para Supervivencia (después de `14`, `15` y `16`):** F3 terminó el sábado 12 **y** hay 0 bugs críticos abiertos **y** el rol B tiene capacidad. Si no, no se toca; es opcional y un Extracción pulido vale más.

**DoD de F4:** grabar el video de 2 minutos y que se vea como un juego.

---

## F5 — Endurecer y entregar (16/12 → 18/12)

| Día | Qué | Quién |
|---|---|---|
| **Mié 16** | Caza de bugs (sesión de 3 horas con las 3–4 PCs), tests faltantes, rendimiento, manejo de errores | Todos |
| **Mié 16 noche** | UML final regenerado desde el código real | D |
| **Jue 17 (mediodía)** | **CODE FREEZE.** Solo bugfixes críticos. Informe, README, `CREDITS.md`, `AI-LOG.md` terminados | D |
| **Jue 17 tarde** | Ensayo de la demo completa (guion en `08`) en las PCs reales | Todos |
| **Jue 17 noche** | Tag `proyecto-final/v1.0`, empaquetado (jars), prueba desde cero en una PC limpia | A + D |
| **Vie 18** | Entrega. Mañana libre de cambios. Buffer para imprevistos | Todos |

**DoD de F5:** alguien que no escribió el código clona el repo y juega siguiendo solo el README.

---

## 8. Regla de recorte (qué se sacrifica y en qué orden)

Si hay atraso, se recorta **desde abajo**, nunca el núcleo:

1. Modo Supervivencia (ya es opcional), luego las mecánicas 6 a 9 de `16` y la lista de salas públicas de `15`
2. Extras de la Tier C de `07`
3. Música original/compleja (usar una pista libre)
4. Animaciones por frames (usar animación por código)
5. Niebla de guerra "bonita" (dejar oscurecimiento simple)
6. **Nunca se recortan:** servidor autoritativo, Modo Extracción, 3 clases con habilidad, guardias con A\*, cristales con peso y brillo, bonus, respawn, UML coherente.

## 9. Registro de riesgos

| Riesgo | Prob. | Impacto | Mitigación |
|---|---|---|---|
| libGDX no corre bien en JDK nuevo o en Maven | Media | Alto | Spike en F0 con puerta de decisión; plan B Swing |
| Desincronización de red / lag | Media | Alto | Servidor autoritativo + interpolación + prueba de latencia |
| Alcance demasiado grande | Alta | Alto | Regla de recorte y feature freeze del obligatorio el 12/12 |
| El generador produce mapas rotos o injustos | Media | Medio | 8 reglas de validación, 300 semillas por estilo en el CI y mapa de respaldo (ver `14`) |
| Salas múltiples multiplican hilos y pruebas | Media | Medio | Un hilo por sala, `maxRooms = 4` y compuerta: primero una sala estable (ver `15`) |
| Una mecánica extra arruina lo arcade | Media | Medio | Interruptores por mecánica y playtest A/B el 14/12 (ver `16`) |
| Conflictos de Git | Media | Medio | Ramas cortas, PR pequeños, `core` con dueño claro por módulo |
| Assets con licencia dudosa | Media | Medio | Registrar todo en `CREDITS.md` desde el primer día |
| Estilo de arte inconsistente (IA) | Alta | Medio | Paleta fija, pipeline de limpieza (ver `06`) |
| Demo falla por red del salón | Media | Alto | Probar en el lugar; video de respaldo; modo 3 ventanas en una PC |
| Firewall del salón bloquea el puerto del juego | Alta | Alto | Prueba temprana de puertos (0.10), puerto 80/443 si hace falta, hotspot, modo local (ver `10`) |
| VPS o internet caídos durante la evaluación | Media | Alto | Modo local, servidor embebido ("Alojar partida") y video de respaldo |
| Integrante se enferma o desaparece | Baja | Alto | Nadie es dueño único; PRs con revisión cruzada; documentación viva |
| Bugs en exámenes de otras materias | Alta | Medio | Tareas pequeñas, calendario realista, no dejarlo todo al final |

## 10. Plantilla de issue (copiar en `.github/ISSUE_TEMPLATE`)

```
## Qué
Descripción en una frase.

## Por qué
Requisito RF-xx o problema que resuelve.

## Aceptación
- [ ] Condición 1
- [ ] Test que lo demuestra
- [ ] UML actualizado si cambia una clase

## Fase / Rol
F2 / A
```
