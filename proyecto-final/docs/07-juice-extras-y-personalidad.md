# 07 — Juice, extras y personalidad

"Juice" es todo lo que hace que una acción se **sienta** bien aunque la regla sea la misma: un disparo con retroceso, destello y sonido se siente 10 veces mejor que un proyectil que aparece sin más. Es lo que más se nota en una demo y lo que más barato sale.

## 1. Identidad del juego (30 minutos de reunión, vale oro)

| Elemento | Propuesta (cámbienla si quieren) |
|---|---|
| Lore | **Aurum Corp** guarda en una bóveda el *Núcleo Ámbar*. Tres ladrones ("Crew Cuarzo") entran a la vez y ninguno confía en los otros |
| Tono | Atracos de película, humor seco, tensión |
| Nombres | Tirador: **Vex**, Tanque: **Moloch**, Saboteador: **Pixel** (o los que elijan) |
| Frase del locutor | *"Aurum Corp le recuerda: robar es una actividad de riesgo."* |
| Logo | "CRYSTAL HEIST 2D" con cristal brillante en la "A" (arte con IA + retoque) |
| Mapas | `Bóveda Principal` (la del PDF) y, si hay tiempo, `Laboratorio` como segundo mapa |

## 2. Tier S — Imprescindibles de juice (rol C, F4; muchos se pueden adelantar)

Cada ítem: **qué**, **cómo** y **cuánto cuesta**.

| # | Efecto | Cómo hacerlo | Horas |
|---|---|---|---|
| S1 | **Destello de daño** | Sprite en blanco 80 ms + sonido + número flotante | 1 |
| S2 | **Screenshake** al recibir daño y al explotar trampa | Offset aleatorio decreciente en la cámara (trauma² como en el GDC de Squirrel Eiserloh) | 1 |
| S3 | **Partículas** de bloque roto, disparo e impacto | Particle Editor + `ParticleEffectPool` | 3 |
| S4 | **Brillo del jugador** proporcional a cristales | Sprite aditivo con escala `glowRadius` | 2 |
| S5 | **Cooldown visible** de la habilidad (círculo que se llena) | `ShapeRenderer` o sprite con recorte | 1 |
| S6 | **Barra de HP** con retraso (barra roja que baja después de la blanca) | Dos barras, la roja interpola | 1 |
| S7 | **Cuenta regresiva final** dramática | Borde rojo pulsante, tic-tac acelerado, texto grande | 2 |
| S8 | **Sonido de recoger cristal** con *pitch* creciente | Reproducir con `pitch = 1 + 0.07·n` | 0.5 |
| S9 | **Alerta de guardia**: "!" sobre la cabeza + sonido | Sprite flotante con rebote | 1 |
| S10 | **Pantalla final** con ganador y estadísticas (cristales, daño, bloques rotos, muertes) | Acumular en el servidor y enviar en `MatchEnd` | 3 |

## 3. Tier A — Lo que diferencia un buen trabajo de uno memorable

| # | Efecto | Descripción | Horas |
|---|---|---|---|
| A1 | **Niebla de guerra con luces** | Capa oscura (FrameBuffer) y "agujeros" de luz alrededor de cada jugador, de cristales y del Núcleo; los rivales sin brillo se ocultan | 6 |
| A2 | **Minimapa** | Cuadro pequeño con la posición propia y zonas; **los rivales solo aparecen si brillan** | 3 |
| A3 | **Indicador de dirección a la Zona de Escape** | Flecha en el borde de la pantalla | 2 |
| A4 | **Pausa/menú de ajustes local** | Volumen de música y SFX, pantalla completa, ver controles | 3 |
| A5 | **Lobby con tarjetas de clase** | Retrato, estadísticas y descripción de la habilidad | 3 |
| A6 | **Estela de movimiento** | Fantasmas semitransparentes cuando el Propulsor está activo | 1 |
| A7 | **Hit-stop** | Congelar 2–3 frames al golpe fuerte | 1 |
| A8 | **Número flotante de daño y de cristal +1** | Texto que sube y se desvanece | 1 |
| A9 | **Música dinámica** | Capa extra cuando hay guardias persiguiendo o cuenta final | 3 |
| A10 | **Locutor** (frases de TTS) | 8–10 frases clave | 2 |
| A11 | **Latido** cuando HP < 25 % + viñeta roja | Sonido en loop y overlay | 1 |
| A12 | **Reaparición con animación** | Efecto de teletransporte y 2 s de invulnerabilidad con parpadeo | 2 |

## 4. Tier B — Si sobra tiempo

| # | Extra | Horas |
|---|---|---|
| B1 | Emotes rápidos (teclas 1–4: 😈 😱 🎯 ¡Cuidado!) con globos sobre el personaje | 3 |
| B2 | Segundo mapa y selector de mapa en el lobby | 6 |
| B3 | "Replay de los últimos 5 s" al morir (cámara recorre los snapshots guardados) | 6 |
| B4 | Logros simples: "Primer cristal", "Rompe 20 bloques", "Sobrevive a 3 guardias" | 3 |
| B5 | Modo "Sin brillo" (dificultad): cristales no se ven en el minimapa | 1 |
| B6 | Tutorial en pantalla durante los primeros 20 s | 2 |
| B7 | Efecto de lluvia/niebla de fondo o parpadeo de luces del laboratorio | 2 |
| B8 | Easter egg: código tipo Konami cambia sprites a versión "Gato" | 2 |

## 5. Tier C — Soñar (no planificar)

- Chat de texto entre jugadores.
- Tabla de puntuaciones persistente en archivo.
- Editor de mapas dentro del juego.
- Bots que reemplazan jugadores ausentes.
- Compatibilidad con gamepad.

## 6. UX que se suele olvidar (y que sí lo nota la profesora)

- **Pantalla de controles** visible en el lobby (`WASD` mover, `J` disparar, `K` habilidad, `Esc` pausa).
- **Mensajes claros de error**: "Servidor no encontrado", "Lobby lleno", "Se perdió la conexión".
- **Introducir IP y puerto** desde una pantalla, sin tener que editar archivos.
- **Cierre limpio**: cerrar la ventana avisa al servidor (`Leave`).
- **Indicador de ping** discreto en una esquina.
- **FPS estables**: reutilizar objetos (pools) de proyectiles y partículas.
- **Nombres sobre los avatares** y barras de vida pequeñas.

## 7. "Fixes" de calidad que separan un juego amateur de uno sólido

| Tema | Qué revisar |
|---|---|
| Movimiento diagonal | Normalizar el vector; que no sea √2 veces más rápido |
| Esquinas | Resolver colisión por eje; "esquina amable" que desliza al jugador si falla por pocos píxeles |
| Balas rápidas | Colisión por **barrido**, no solo por posición final (evita atravesar muros) |
| Spawn | Zona segura de 2 s; invulnerabilidad con indicador visual |
| Cristales apilados | Al derramar, **repartirlos en casillas libres cercanas** (no uno encima de otro) |
| Doble depósito / doble recogida | Los IDs únicos y la validación en servidor evitan duplicar cristales |
| Texto del HUD | Legible: contraste, tamaño mínimo, fuente pixel clara |
| Hilos | Nada de excepciones silenciosas; log de errores con timestamp |
| Reloj | Temporizadores en **ticks**, no en `System.currentTimeMillis()` repartido |
| Aleatoriedad | `Rng` con semilla para poder **reproducir bugs** |
| Recursos | `dispose()` de texturas, sonidos y `SpriteBatch` al salir |

## 8. Cómo priorizar el juice con inteligencia

Regla 80/20: haz **S1–S10** y **A1, A2, A8, A11**. Eso solo ya transforma la demo. Todo lo demás es bonus.

Plantilla de revisión de "feel" (hacerla en el playtest del 14/12):

```
Para cada acción pregunten: ¿hay respuesta visual? ¿sonora? ¿de cámara?
 [ ] Disparar        [ ] Recibir daño     [ ] Romper bloque
 [ ] Recoger cristal [ ] Depositar        [ ] Usar habilidad
 [ ] Morir/Reaparecer[ ] Alerta de guardia [ ] Cuenta regresiva
Si alguna tiene 0 de 3, falta juice ahí.
```

## 9. Modo Supervivencia (opcional, última prioridad)

> Actualización (29/11): el equipo decidió que el mayor valor agregado son los **mapas generados** (`14`), las **salas múltiples** (`15`) y las **mecánicas con compuerta arcade** (`16`). Supervivencia solo se toca si sobra tiempo real después de eso.

Si se activa (ver `03`):

- Implementar `SurvivalVictory` (Strategy ya existe).
- Mecánica nueva: Núcleo con HP (500). Guardias nuevos aparecen en oleadas cada 45 s y van al Núcleo.
- Jugadores comparten un contador de **25 cristales**; se depositan en una "bóveda común".
- Sin daño entre jugadores.
- Pantalla de victoria/derrota cooperativa.
- UML: agregar `SurvivalVictory`, `Wave` y el estado "Defendiendo".
- **Aceptación:** una partida cooperativa se puede ganar y perder; el lobby permite elegir el modo.
