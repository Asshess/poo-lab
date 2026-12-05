# 17 — Dirección creativa y game feel

Escrito con rol de desarrollador de videojuegos 2D senior. No es un plan de implementación: es el criterio con el que se toman las decisiones de diseño desde hoy. Si una mecánica nueva no pasa lo que dice este doc, se corta (regla de recorte, doc 03 §8).

## 1. Diagnóstico sin adornos

### Lo que ya tiene el concepto (no se toca, es el ADN)

1. **La tensión masa/brillo es un buen core loop**: "a más botín, más lento y más ruidoso" es el mismo triángulo risk/reward de Lethal Company (ruido del equipo) y Deep Rock Galactic (profundidad = botín = peligro). Es mejor que el de ~80 % de los proyectos de curso.
2. **Zonas asimétricas + cuenta regresiva robable** = drama real. Un rival que roba en tu zona durante los 10 s finales es la escena que se recuerda al contar la partida.
3. **Bloques destructibles con bonus** = el mapa cambia durante la partida (ADN de Bomberman): cada partida se juega distinto aunque la semilla sea la misma.
4. **Guardias con campo de visión y estados** = presión constante. Es la mecánica que separa un "fetch-and-carry" de un juego con tensión.

### Lo que puede dejarlo aburrido (riesgos reales, por orden de probabilidad)

| # | Riesgo | Por qué mata el juego | Mitigación (decisión) |
|---|---|---|---|
| 1 | **Movimiento a retícula 4-direccional** | El input se siente "clunky"; el juego de curso típico muere aquí | LEGACY = 4 dir (PDF). FUN = 8 dir (input solo; el servidor ya mueve en continuo por casillas/s, doc 01 §4.2). Costo: bajo. Impacto: el mayor de toda la lista |
| 2 | **IA de guardias mediocre** | Guardias que se atascan o son predecibles → el juego se vuelve "recolectar cristales sin miedo". Es el make-or-break | Doc 05 se ejecuta completo (A\* + visión + estados Patrullaje/Persecución/Búsqueda). Si en el playtest un guardia se atasca 2 veces, se arregla antes de seguir |
| 3 | **Chokefest en el Núcleo** | 1 único punto de cristales = todos los choques en el centro; el mapa se siente chato | Doc 14 ya exige múltiples rutas a cada Spawn/Zona; el generador se valida con las 8 reglas. Si el playtest lo confirma, FUN añade bonus secundarios en bordes (no cristales) |
| 4 | **Tempo perezoso** | 6 s/cristal puede sentirse lento si nadie pelea | Es `GameConfig`, no código: se ajusta en playtest (Fase 4) sin tocar una clase |
| 5 | **Imposible jugar en solitario** | El requisito de 3 jugadores nos deja sin forma de playtestear nosotros | **`BotPlayer`** (F3): reutiliza el A\* de los guardias + lógica simple (recolectar→ir a zona). Sirve para playtests y para que la demo en clase no dependa de 3 personas puntuales |

### Veredicto

**No está condenado.** El esqueleto del PDF es bueno; el 40 % de la diversión viene de ahí. El 60 % restante (feel de movimiento, calidad de la IA, juice, tempo) está bajo nuestro control y el PDF no lo fija. Si hacemos bien los 5 puntos de arriba, es un juego que se vuelve a querer jugar. Si no, es una demo que "funciona" y se gradúa bien, pero nadie más quiere. No estamos aquí para lo segundo.

## 2. Referencias (investigado 04/12)

| Juego | De qué nos servimos |
|---|---|
| Lethal Company | El loop loot→riesgo→extracción; el botín que te delata (aquí: brillo); tensión por audio; muerte como evento social. Referencias: [wiki de mecánicas](https://lethal-company.fandom.com/wiki/Mechanics), [análisis MDA co-op horror extraction (REPO/Lethal Company)](https://www.researchgate.net/publication/413776548) |
| Deep Rock Galactic | Extracción cooperativa con roles de clase con identidad sonora y visual |
| Bomberman | Rétícula + bloques destructibles que esconden power-ups + trampas: el PDF ya lo hereda; [análisis de grid design](https://thegamehoard.com/2021/04/24/bomberman-ultra-ps3/) |
| Spelunky | Mapas procedurales por run y semilla compartible; riesgo crece con el botín |
| Among Us | Lobby/salas, emotes, ver a los muertos: el plano social del juego |
| Enter the Gungeon / Hades | Juice: hit-flash, screen shake, partículas, feedback en cada input |
| Risk of Rain | Escalación de peligro con el tiempo (aquí: +1 guardia cada 90 s, ya en doc 01 §4.5) |

## 3. Capa FUN (detrás de `Features.FUN`, cada ítem pasa la prueba arcade del doc 16)

LEGACY (interruptores apagados) = PDF exacto, RF-01..22. Nada de esto se ve ni se activa en LEGACY.

| Mecánica | Costo | Diversión esperada | Prioridad |
|---|---|---|---|
| Movimiento 8 direcciones (input solo) | Bajo | **Alta** | 1 |
| Juice: hit-flash, screen shake, partículas, SFX de pickup con tono subiendo por cristal | Bajo-medio | **Alta** | 1 |
| Tensión sonora: latido cuando un guardia te persigue; zumbido proporcional al brillo | Bajo | Media-alta | 1 |
| `BotPlayer` (playtests + demo) | Medio | Alta (testabilidad) | 2 |
| Drama del robo: evento a pantalla completa + SFX cuando un rival roba en tu zona durante la cuenta regresiva | Bajo | Media | 2 |
| Kill feed + mensaje de muerte con causa ("lo eliminó un guardia", "robo durante la cuenta") | Bajo | Media | 2 |
| 4 emotes (no cuestan nada, plano social) | Bajo | Media | 3 |
| Horda en los 2 min finales (solo FUN: más guardias + más bonus sueltos) | Bajo | Media (clímax) | 3 |
| Bonus secundarios en bordes (solo si el playtest confirma chokefest) | Medio | Media | 3 (contingente) |

## 4. Pixel art (decidido por el usuario 04/12)

**Opinión senior: sí, es la decisión correcta para este juego.** Razones:
1. Es un juego de retícula: el pixel vende la retícula. Un arte vectorial suave sobre celdas de 32 px se ve peleado consigo mismo.
2. Velocidad de producción con fecha de entrega: sprites pixel se hacen y se corrigen rápido; el vector exige coherencia de línea que no tenemos tiempo de perseguir.
3. Coherencia: 3 personas (o un asistente) mezclando estilos vectoriales se nota; una paleta fija de 16 colores disimula todo.
4. El brillo (la mecánica estrella) se hace con blending aditivo y en pixel art se ve de película; en vector se ve como un filtro.

**Dónde el pixel art muerde** (disciplina obligatoria):
- Paleta fija **16 colores** (más una capa de glow). Un color fuera de paleta = bug visual.
- Sprites base **16×16**, escalado **entero** (2×/3×), nunca 1.5×.
- Arte IA **siempre** pasa por el pipeline PIL: posterizado a la paleta + alineado a la celda. Sin excepciones.
- Cada asset lleva fila en `CREDITS.md` (origen, autor/herramienta, semilla o prompt, modificaciones, licencia).

**Fuentes:** Kenney CC0 (tiles, UI, base de SFX) · arte IA para siluetas de héroes/guardia/cristal (pipeline PIL) · SFX con sfxr · música Kenney CC0.
**Moodboard:** Lethal Company (oscuridad + glow), Bomberman (legibilidad de retícula), Enter the Gungeon (juice).

**Fases:** F0 = paleta + moodboard + estructura de `CREDITS.md` · F1 = placeholders (cuadrados de color con etiqueta, suficiente) · F4 = producción del arte final (donde va el tiempo real, doc 06).

## 5. Lo que NO haremos (scope, "no" del senior)

- Sin física fuera de la retícula (la retícula es la identidad).
- Sin armas ni habilidades fuera del PDF (las 3 clases, punto).
- Sin cooperativo además de Supervivencia (RF-23, opcional).
- Sin VPS hasta el final (doc 10) y sin matchmaking online fuera del doc 13.
- Sin clase 4, sin skins, sin modo vs. bot permanente (el bot es utilería, no contenido).

## 6. Decisiones (resueltas 04/12 con el usuario)

1. **Paleta**: oscuro + glow de colores de cristal. ✅ — el matiz exacto (color de cristal, estilo de brillo, tiles, siluetas) se decide visualmente en `docs/visual/17-moodboard-visual.html`.
2. **8 direcciones en FUN**: ✅ (LEGACY sigue 4-dir por el PDF).
3. **`BotPlayer`**: ✅ utilería de playtest y de la demo.
4. **Horda en los 2 min finales (FUN)**: ✅.
5. **Modo por defecto**: **FUN**. LEGACY se mantiene solo como showcase de contraste con la versión final (narrativa de defensa: "esto pedía el PDF; esto es lo que construimos encima").
