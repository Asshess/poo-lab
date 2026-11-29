# 11 — Equipo de tres: cómo repartirse el trabajo

El plan se escribió con 4 roles (A, B, C, D). Con tres personas, **A, B y C son personas** y **D no es una persona: es un hábito compartido** (tests, UML, documentación, entrega). Así nadie se queda solo con "el papeleo".

## 1. Propuesta base (intercambiable)

| Persona | Rol principal | Se queda además con (parte de D) | Núcleo del trabajo |
|---|---|---|---|
| **Persona 1 — Servidor y red** | **A** | CI, scripts de despliegue, VPS, empaquetado | `core` base, protocolo, `GameServer`, game loop, snapshots, despliegue |
| **Persona 2 — Gameplay e IA** | **B** | Tests del dominio, UML de clases, estados y secuencias | Héroes, habilidades, cristales, bonus, guardias, A\*, reglas de victoria |
| **Persona 3 — Cliente, arte y audio** | **C** | `CREDITS.md`, `AI-LOG.md`, capturas, video de respaldo | libGDX, HUD, cámara, assets, efectos, sonido, menú y lobby |

**Por qué esta forma:** separa tres áreas con poca superficie de choque (`server`/`core.net`, `core` de dominio y `client`), lo que reduce conflictos de Git.

## 2. Cómo decidir quién toma cada rol (15 minutos, esta semana)

Cada quien responde en orden y se asigna lo que más pesa:

| Pregunta | Si la respuesta es "yo" → |
|---|---|
| ¿Quién tiene el VPS y disfruta redes, hilos y despliegue? | Persona 1 |
| ¿Quién disfruta lógica, algoritmos, balance y probar reglas? | Persona 2 |
| ¿Quién tiene ojo visual, gusto por UI, audio y animaciones? | Persona 3 |
| ¿Quién menos quiere pelear con libGDX por primera vez? | **No** debería ser la Persona 3 |
| ¿Quién está más libre las primeras dos semanas? | Persona 3 (el cliente es el rol más cargado al inicio) |

Si hay empate: **se sortea y se rota la revisión de PRs** para que todos toquen todo.

## 3. Distribución de las tareas "D" del plan `03`

| Tarea del `03` | Responsable | Apoya |
|---|---|---|
| 0.2 CI | P1 | — |
| 0.6 UML v1 (casos de uso y clases) | P2 | P3 revisa |
| 0.7 Preguntas a la profesora | P2 | — |
| 0.8 Paleta, moodboard y `CREDITS.md` | P3 | P2 aporta ideas |
| 1.10 UML de clases al día | P2 | — |
| 2.8 Secuencia y despliegue | P1 | P2 revisa |
| 2.9 Prueba con latencia simulada | P1 | P3 |
| 3.10 Estados y secuencia 2 | P2 | — |
| F5: UML final | P2 | P1 y P3 revisan que coincida con el código |
| F5: README e informe | **Capitán de entrega** (ver 6) | Todos redactan su sección |
| F5: jars y prueba en PC limpia | P1 | P3 |
| F5: video y demo | P3 | Todos |

## 4. Carga estimada por fase

| Fase | Persona 1 | Persona 2 | Persona 3 |
|---|---|---|---|
| F0 (28/11 a 1/12) | Media | Media | **Alta** (spike libGDX, estilo) |
| F1 (2 a 5/12) | Media | **Alta** | **Alta** |
| F2 (6 a 9/12) | **Muy alta** | Media-baja | **Alta** |
| F3 (10 a 12/12) | Media | **Muy alta** | **Alta** |
| F4 (13 a 15/12) | Media | Media | **Muy alta** |
| F5 (16 a 18/12) | Alta | Alta | Alta |

### Rebalanceo para que nadie se queme

- **La Persona 3 es el cuello de botella.** Entre F1 y F4 tiene el cliente, el arte y el audio.
- **Persona 2 en F2** (que tiene poca carga): prepara el mapa en Tiled, el catálogo de sonidos con sfxr, las rutas de patrulla y el balance en `GameConfig`.
- **Persona 1 al terminar F2 (9/12)**: pasa a apoyar el cliente (lobby, pantalla de conexión, HUD de red, ping y predicción) hasta F4.
- Usar **placeholders** desde el día 1 para que el cliente no espere por el arte.
- Si la Persona 3 se atrasa más de un día, se activa la **regla de recorte** del `03`.

## 5. Responsable y respaldo por módulo (para que nadie sea insustituible)

| Módulo / área | Responsable | Respaldo |
|---|---|---|
| `core.model`, `core.net`, `server`, VPS | P1 | P3 |
| `core.hero`, `ability`, `item`, `rules` | P2 | P1 |
| `core.guard`, `map` (A\*, visión) | P2 | P1 |
| `client` (libGDX, UI) | P3 | P1 |
| Assets, audio, `CREDITS.md`, `AI-LOG.md` | P3 | P2 |
| UML y tests de dominio | P2 | P3 |
| CI, jars, despliegue | P1 | P2 |

## 6. Reglas de trabajo para tres

1. **Revisión de PRs en ronda:** P1 revisa a P2, P2 revisa a P3, P3 revisa a P1. El revisor entiende el código, no solo lo aprueba.
2. **Capitán de entrega rotativo** (se encarga del README, de las pruebas del fin de semana y del estado del tablero):
   - Semana 1 (28/11 a 5/12): P2
   - Semana 2 (6/12 a 12/12): P3
   - Semana 3 (13/12 a 18/12): P1
3. **Reunión diaria de 10 minutos** (qué hice, qué haré, qué me bloquea) y **demo interna el sábado**.
4. **Sábado de playtest**: los tres juegan juntos y anotan "qué se sintió mal".
5. **Nadie fusiona código que no puede explicar.** Pueden usar IA para código, tests y revisión, pero cada integrante debe poder explicar en la defensa **cualquier clase** del proyecto. Esto importa más que cualquier otra regla porque es una materia de POO.
6. **Los diagramas UML los edita quien cambia la clase**, no un "encargado de UML" que llegue tarde.
7. **Decisiones técnicas** quedan por escrito en `docs/decisiones.md` (una línea: qué, quién, cuándo).

## 7. Cómo usar la IA como "cuarto integrante" sin perder el control

| Úsenla para | No la usen para |
|---|---|
| Esqueletos de clases y tests unitarios que luego revisan | Pegar código que no entienden |
| Explicar errores de libGDX, Maven o red | Decidir la arquitectura sin discutirla |
| Generar variantes de assets (ver `06`) | Entregar arte sin registrarlo en `AI-LOG.md` |
| Revisar un PR antes de pedir revisión humana | Reemplazar la revisión cruzada entre ustedes |
| Redactar borradores de README e informe | Escribir la justificación de POO sin que la entiendan |

Un buen hábito: antes de abrir un PR, preguntarle a la IA "¿qué principios de POO aplica este cambio y qué falla?" y copiar la respuesta útil a la descripción del PR.

## 8. Plantilla para rellenar (copiar a `docs/decisiones.md`)

| Persona (nombre) | Rol principal | Respaldo de | Capitán semana |
|---|---|---|---|
| | A (servidor y red) | | S3 |
| | B (gameplay e IA) | | S1 |
| | C (cliente, arte, audio) | | S2 |

## 9. Tareas nuevas de `14`, `15` y `16` (cómo se reparten)

| Área | Responsable | Respaldo | Cuándo |
|---|---|---|---|
| Generador de mapas, reglas y waypoints (`14`) | Persona 2 | Persona 1 | F2 (aprovecha su holgura) y F3 |
| `Room`, `RoomManager`, `Hello`, códigos y partida rápida (`15`) | Persona 1 | Persona 3 | `Room` en F2; varias salas en F3 |
| Pantallas de salas, lobby con código y lista (`15`) | Persona 3 | Persona 1 | F3 y F4 |
| Mutadores, líder marcado y cierre de partida (`16`) | Persona 1 | Persona 2 | F4, solo tras terminar F3 |
| Ruido y sobrecarga (`16`) | Persona 2 | Persona 1 | F4, solo tras terminar F3 |
| Feedback visual y sonoro de cada mecánica (`16`) | Persona 3 | Persona 2 | F4, con placeholders primero |

**Ojo con la carga:** la Persona 2 ya no tiene holgura en F2 (genera mapas) y la Persona 1 queda muy cargada en F2 y F3 (red, `Room`, salas). Si alguien se atrasa más de un día, se aplica la regla de recorte de `03`.
