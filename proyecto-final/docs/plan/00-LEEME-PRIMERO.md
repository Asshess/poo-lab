# CRYSTAL HEIST 2D — Plan maestro del equipo

> Léanlo completo una vez (15 min). Después cada quien trabaja con su rol y consulta los otros documentos cuando los necesite.
> Fecha de arranque: **sábado 28 de noviembre de 2026**. Fecha de entrega: **viernes 18 de diciembre de 2026** (21 días contando ambos extremos).

## 1. El proyecto reformulado en una frase

Un juego 2D top-down **cliente-servidor en Java** para **3 jugadores en red** con **guardias controlados por IA en el servidor**, donde cada jugador elige una clase (Tirador / Tanque / Saboteador), roba cristales del Núcleo de Energía y los lleva a su Zona de Escape, mientras el peso de los cristales lo vuelve más lento y más brillante (más visible). La nota sale de **POO bien aplicada + UML coherente con el código + producto funcionando**; lo demás (arte, audio, efectos) es lo que hace que se recuerde.

## 2. Qué significa "calidad de punta a punta" para este equipo

| Eje | Criterio concreto |
|---|---|
| Cumplimiento | Cada requisito del PDF tiene ID (ver `01`) y una prueba o demo que lo muestra. |
| POO | Abstracción, herencia, polimorfismo y encapsulamiento visibles y justificados (ver `02`). Patrones solo donde resuelven algo real. |
| UML | Los diagramas **salen del código real**, no se inventan al final. Se actualizan en cada fase. |
| Red | Servidor autoritativo: el cliente manda intenciones, el servidor decide (ver `04`). |
| Jugabilidad | Se entiende en 30 segundos, se siente bien al moverse y disparar, y una partida dura 5–8 minutos. |
| Presentación | Arte consistente, audio, efectos ("juice"), menú, lobby y pantalla final (ver `06`, `07`). |
| Ingeniería | Git con ramas y PR, tests JUnit, CI, README, tag de entrega (ver `08`). |

## 3. Decisiones tomadas (y por qué)

| Tema | Decisión | Razón |
|---|---|---|
| Lenguaje / build | Java + **Maven multimódulo** (`core`, `server`, `client`) | Es lo que ya usan en `teatro` y `lab-02`. Separa el dominio de la pantalla. |
| Gráficos | **libGDX confirmado por el equipo (28/11)**. El spike del 1/12 es una verificación técnica; Swing queda solo como plan B de emergencia | Ver `09`. El diseño se hace para que cambiar de motor cueste poco. |
| Mapas | **Generados al empezar la partida** (semilla + estilo + reglas), con mapa fijo de respaldo | Es el mayor valor agregado y el PDF pide un laberinto "dinámico". Ver `14`. |
| Salas | **Varias salas por servidor** con código de 4 letras y partida rápida | Que se puedan encontrar otros jugadores. Cada sala son 3 jugadores independientes. Ver `15`. |
| Mecánicas extra | **Solo entran si pasan la prueba arcade** y van detrás de interruptores | Divertido antes que complicado. Ver `16`. |
| Servidor | **Dos modos: Online (VPS propio) y LAN (anfitrión con servidor embebido)**, más modo local de respaldo | Evita el firewall del salón sin depender de un solo punto. Ver `10` y `13`. |
| Red | **TCP con `java.net` + protocolo propio**, servidor autoritativo, tick de 30 Hz | Sin librerías extra, fácil de explicar y de diagramar. Ver `04`. |
| Modo de juego | **Extracción primero**; Supervivencia pasa a **última prioridad** (después de mapas generados, salas y mecánicas extra) | El PDF lo marca obligatorio vs opcional. |
| Assets | **Mixto**: packs CC0/gratis + IA + edición propia | Ver `06`. Todo con licencia registrada en `CREDITS.md`. |
| Uso de IA | Permitido y **documentado** en `AI-LOG.md` | Su repo ya incluye "UML manual y con IA"; transparencia evita problemas. |

## 4. Supuestos míos (corríjanme si alguno es falso)

1. Son **3 personas** (confirmado). Los 4 roles de abajo son "sombreros" que se reparten entre los tres; ver `11`.
2. El profe **no restringe librerías** (supuesto del equipo; si surge la duda, confirmarlo).
3. Se **entrega y se prueba en clase**. La demo principal usa el **VPS**; la LAN del salón puede tener firewall, así que hay modo local de respaldo (ver `10`).
4. Se entrega **código + diagramas UML + informe/README**; el formato exacto lo define la profesora.
5. Java/Maven con las versiones de su `README` (JDK 26/27). Si libGDX da guerra con un JDK tan nuevo, se prueba JDK 21 LTS en el spike.

## 5. Roles (rotan en revisión de PRs)

| Rol | Responsable principal de | Documentos clave |
|---|---|---|
| **A — Arquitectura y red** | módulos Maven, `core`, protocolo, servidor, game loop | `02`, `04` |
| **B — Gameplay e IA** | héroes, habilidades, guardias, cristales, bonus, reglas | `01`, `05` |
| **C — Cliente, arte y audio** | libGDX, HUD, cámara, assets, efectos, sonido | `06`, `07`, `09` |
| **D — Calidad, UML y entrega** | diagramas, tests, CI, README/informe, demo, control de licencias | `03`, `08` |

> **Equipo de tres:** los roles A, B y C se asignan a una persona cada uno y D (tests, UML, documentación, entrega) se reparte. Propuesta y plantilla en `11-equipo-de-tres.md`.

Regla: nadie es dueño exclusivo de una carpeta. El rol decide **quién responde por el resultado**, no quién escribe todo.

## 6. Índice de documentos

| Archivo | Para qué sirve |
|---|---|
| `00-LEEME-PRIMERO.md` | Este documento: visión, decisiones, roles. |
| `01-requisitos-y-reglas.md` | Requisitos del PDF con ID, ambigüedades y tabla de balance. |
| `02-arquitectura-y-uml.md` | Paquetes, clases, patrones y diagramas Mermaid. |
| `03-plan-por-fases.md` | Calendario día por día, entregables, Definition of Done, riesgos. |
| `04-red-y-servidor.md` | Protocolo, tick, snapshots, hilos, desconexiones. |
| `05-ia-guardias.md` | FSM, visión, A*, anti-bugs de IA. |
| `06-assets-y-audio.md` | De dónde sacar arte y sonido sin presupuesto, flujo con IA, licencias. |
| `07-juice-extras-y-personalidad.md` | Efectos, UX, lore y extras priorizados. |
| `08-calidad-git-y-entrega.md` | Tests, flujo Git, checklist de entrega, guion de demo. |
| `09-libgdx-vs-java2d.md` | Respuesta a "¿qué tan difícil es libGDX?" + spike y plan B. |
| `10-vps-y-despliegue.md` | Servidor en VPS, prueba de puertos del salón, systemd, ufw, contingencias. |
| `11-equipo-de-tres.md` | Reparto de roles para tres personas, carga por fase y reglas de trabajo. |
| `13-modo-lan-y-online.md` | Dos modos de conexión: Online (VPS) y LAN (anfitrión), descubrimiento UDP, firewall y pruebas. |
| `14-mapas-procedurales.md` | Mapas generados por semilla con reglas de validez y justicia; prototipo probado en 810 mapas. |
| `15-salas-y-matchmaking.md` | Salas múltiples estilo Among Us: código de 4 letras, partida rápida, lista de públicas, hilos y límites. |
| `16-mecanicas-extra.md` | Ruido, sobrecarga, mutadores, líder marcado y más, con la compuerta "se siente arcade" y playtest A/B. |
| `mapgen_prototype.py` | Especificación ejecutable del generador (Python). Se corre con `--seed` o `--bench`. |
| `12-arranque-f0.md` | Poms listos, `GameConfig`, mapa inicial 31×19 verificado y primeros 12 issues. |
| `AGENTS.md` + `CLAUDE.md` | **No van en `docs/plan/`: copiarlos a la RAÍZ de `proyecto-final/`.** Reglas del proyecto para las IAs del equipo (Claude Code, Copilot, Cursor, Codex, Gemini…). `CLAUDE.md` solo importa a `AGENTS.md`. |

## 7. Reglas de oro del equipo

1. **El servidor manda.** Si un cliente puede hacer trampa con un cambio en su pantalla, está mal diseñado.
2. **El dominio no conoce la pantalla.** `core` y `server` no importan nada de libGDX ni de Swing.
3. **Primero jugable, después bonito.** Cada fase termina con algo que se puede ejecutar.
4. **Cada PR pequeño** (menos de ~400 líneas), con otra persona revisando.
5. **Todo número de balance vive en una sola clase de configuración** (`GameConfig`), nunca regado en el código.
6. **Un diagrama que no coincide con el código cuenta como bug.**
7. **Code freeze el jueves 17 de diciembre al mediodía:** después de esa hora solo entran correcciones de bugs críticos.

## 8. Preguntas abiertas (resolver esta semana)

1. ~~¿La profesora permite librerías externas como libGDX?~~ Se supone que sí (resuelto por el equipo).
2. Victoria en Modo Extracción: ¿cómo interpreta "mantenga la posesión durante la cuenta regresiva final"? Propuesta en `01`, sección 3. **Pendiente de revisar.**
3. ~~Formato de entrega~~ Se entrega y se prueba en clase. Queda por saber si hay informe escrito o defensa oral adicional.
4. ~~Equipo~~ Son tres. **Falta repartir los roles** (guía en `11`, sección 2).
5. ~~Dónde se demuestra~~ Salón con LAN y VPS propio como servidor. **Falta la prueba de puertos desde el salón** (`10`, sección 2).

## 9. Cómo usar estos archivos

Copien la carpeta completa en `proyecto-final/docs/plan/` (o donde prefieran bajo `src`) y **conviértanla en su fuente de verdad**: cada tarea del `03` se vuelve un issue de GitHub con la etiqueta de su fase (`F0`…`F5`).
