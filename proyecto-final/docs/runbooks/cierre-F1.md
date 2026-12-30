# Cierre de F1 — Núcleo jugable offline

Fecha: 21/12/2026. Rama `feat/F1-nucleo-offline`. Este documento cierra la F1
completa (fases 1–4). Las fases 1 y 2 se cerraron en `checkpoint-fase-3.md`
(que agrupa la verificación en vivo de la fase 3); aquí va la **fase 4**
(UML v4 + auditoría exhaustiva + DoD final) y el resumen único de la F1.

---

## 1. Qué quedó funcionando y cómo se verificó

**Una persona puede jugar sola** en `vault01` y romper bloques con las 3
clases. El cliente libGDX (`GameView`) pinta el mundo; la simulación la corre
`LocalSession` (game loop fijo de 30 Hz con acumulador, **sin libGDX** →
testeable) sobre el `World` de `core`, que es el único que decide
(AGENTS.md regla 1).

### Build y tests (medido)

- `mvn -q clean verify` → **BUILD SUCCESS**.
- **111 tests, 0 fallos**: core 75 · server 6 · client 30.
- Jars empaquetados: `client/target/client.jar` (14 MB), `server/target/server.jar` (61 KB).

### Verificación en vivo (fase 3, Xvfb `:95` + `import` + pixel scan)

Cada punto del DoD de la fase 3 se midió con píxeles, no solo tests
(detalle en `checkpoint-fase-3.md` + galería `capturas-fase-3/galeria.html`,
13 capturas):

| DoD | Evidencia medida |
|---|---|
| Ventana muestra vault01 | muros, damado, cajas, zona «1» |
| WASD mueve héroe | blob cian 20×20, PNG y 48→68 (150 ms `S`) |
| J proyectil visible | blanco 6×6 en vuelo, ausente en el control |
| Bloques desaparecen | diff pre→post **1024 px** marrón→piso |
| K con cooldown visible | perforante 6×6 + barra que se rellena (275 px) |
| Esc pausa | overlay «PAUSA» + controles legibles |
| 3 clases color/habilidad | escudo Tanque **GLOW 732 px**; muro Sab **violeta 32 px** |

### DoD final F1 (smoke test del jar empaquetado)

Se corrió `java -jar client/target/client.jar --name Ana` sobre Xvfb `:95`
y se capturó la **pantalla de selección de clase** (raíz 1024×768, ventana
«Crystal Heist» 768×448). Pixel scan de la captura
`capturas-fase-3/smoke-seleccion.png` (muestreo cada 2 px):

| Clase | Color | Píxeles detectados |
|---|---|---|
| Tirador | cian `#46e0ff` | 1379 |
| Tanque | naranja `#ff9a3d` | 620 |
| Saboteador | violeta `#b07cff` | 590 |

+ 161 px de texto blanco (títulos/controles). El jar empaquetado —no solo el
build de Maven— arranca y pinta las 3 clases con su color.

---

## 2. Fase 4 — UML v4

`docs/uml/` actualizado para que **coincida con el código** (regla: un diagrama
que no coincide cuenta como bug):

- **`02-clases-dominio-f0.mmd` (v4)**: añade la capa cliente del modo solo
  (`LocalSession` + enum `State`, `GameView`, `InputState`, `CameraController`)
  y las utilidades de audio (`SfxSynth`, `WavWriter`, `SfxGenerator`), con la
  visibilidad real de cada método (`applyIntents` privado, `renderWorld`
  privado, etc.). Verificado contra el código: `World`, `WorldMap`, `Hero`,
  `LocalSession`, `GameView`, `CameraController` y las clases de SFX.
- **`04-secuencia-tick.mmd` (nuevo)**: secuencia de un fotograma del modo
  solo — input → `LocalSession.advance` → `World.tick` (con el orden real
  `hero.update` / `projectile.update`) → `drainEvents` → render. Un solo hilo.

PNGs regenerados con `mmdc` (Chromium de la caché de Puppeteer; el fichero `-p`
se asigna **plano** sobre `LaunchOptions` y en este sandbox hace falta
`--no-sandbox` — ver `docs/uml/README.md`).

---

## 3. Fase 4 — Auditoría exhaustiva

Método de la skill `auditoria-exhaustiva`, adaptado a Java/Maven (el proyecto
no tiene plugin de análisis en el pom; añadirlo es una decisión de equipo).
Todo lo medido, nada de «está bien probado».

| Área | Resultado | Evidencia |
|---|---|---|
| `Math.random()` (determinismo) | **Limpio** | 0 en `main` (solo una mención en Javadoc de `SfxSynth`) |
| Iteración sobre `HashMap`/`HashSet` | **Limpio** | `World.connected` usa `HashSet` solo para **pertenencia** en BFS (el orden lo da el `ArrayDeque` + arreglos de dirección fijos); `SpikeClient` usa `LinkedHashSet` (spike F0, no producción) |
| `System.out`/`err` en producción | **Limpio** | Solo `dev/SfxGenerator.main` (herramienta build-time) |
| `dispose()` faltantes (libGDX) | **Limpio** | `GameView.dispose` libera `SpriteBatch`, `BitmapFont`, `Texture` y los 4 `Sound`; el `Pixmap` local también se dispone en `create` |
| Números mágicos fuera de `GameConfig` | **Limpio** | En `core` solo constantes geométricas (`s/2f` centrado, `1e-8f` epsilon, `±1`); el balance (daño, velocidad, HP, cadencia, cooldown) vive en `GameConfig`; `LocalSession.TICK_SECONDS = 1f/GameConfig.TICK_RATE` |
| Código muerto (público sin llamada) | **Limpio** | Cada método público de `core` tiene ≥1 llamada (script sobre los 3 módulos); en `client`, `handleEvents`, `renderWorld` y `camera.follow` están cableados en `render()` |
| Eventos emitidos sin oyente | **Limpio** | Los 4 eventos (`HeroDamaged`, `BlockDestroyed`, `AbilityUsed`, `WallRejected`) los consume `GameView.handleEvents` (sonido) |
| `ObjectOutputStream` (prohibido) | **Limpio** | 0 en `main` (solo Javadoc del spike) |
| `TODO`/`FIXME` sin issue | **Limpio** | 0 en `main` fuera de `spike/` y `dev/` |
| Build + tests | **Verde** | 111 tests, 0 fallos (ver §1) |

### Hallazgos menores (no bloquean; se dejan documentados)

1. **`dev/SfxGenerator` usa `System.out`** — aceptable: es un `main` de
   build-time que genera los `.wav` de `resources/sfx`, no código de la app.
2. **Sin cobertura medida (jacoco)** — se reportan 111 tests pero no el %.
   Añadir el plugin `jacoco-maven-plugin` es una decisión de equipo
   (nueva dependencia de build). **SIN MEDIR** hasta que se decida.
3. **Sin plugin de SAST en el pom** (SpotBugs/PMD/Checkstyle) — no hay
   binario local; se audita con el checklist de arriba + build. Si el equipo
   quiere SAST en CI, se propone `spotbugs-maven-plugin` (ver §5).

### Riesgos residuales

- El modo solo usa semilla fija `12345L`; otros mapas se testean
  (`MapLoaderTest`, 13 tests) pero solo `vault01` se renderiza en vivo.
- La verificación en vivo cubre `vault01`; el pixel scan de la fase 3 no
  recorre los 3 mapas del corpus (se hace en F3 con los guardias).

---

## 4. Lo que debe hacer el usuario

Jugar (modo solo, 1 jugador):

```
cd proyecto-final
mvn -q clean package
java -jar client/target/client.jar --name Ana
```

- Elige clase con `A`/`D` (o flechas) y confirma con `J`/`Enter`.
- Juega: `WASD` mover · `J` disparar · `K` habilidad · `Esc` pausa.

Probar el build completo:

```
mvn -q clean verify        # 111 tests
```

Regenerar el UML (si cambia una clase pública):

```
mmdc -i docs/uml/02-clases-dominio-f0.mmd -o docs/uml/02-clases-dominio-f0.png -p /tmp/opencode/mmdc-config.json
mmdc -i docs/uml/04-secuencia-tick.mmd -o docs/uml/04-secuencia-tick.png -p /tmp/opencode/mmdc-config.json
```

---

## 5. Decisiones pendientes

1. **¿Añadir `jacoco-maven-plugin` y `spotbugs-maven-plugin` al pom?**
   Doy mi recomendación: **sí a jacoco** (cobertura medida es parte del
   estándar de `AGENTS.md` y de la auditoría) y **sí a SpotBugs** (es el SAST
   estándar de Java y encaja con `auditoria-exhaustiva`). Ambos son plugins de
   build (no runtime), no cambian el artefacto. **Pendiente tu OK** porque es
   una dependencia nueva.
2. **Arte final (texturas/sonido reales)** — lo decides en tu chat de Claude
   Web; no bloquea (paleta A·Cryo temporal + SFX sintetizados).
3. **Fase 2 del protocolo (F2)** — al dar OK a la F1, redacto
   `docs/PROMPT-F2.md` y arranco F2 (protocolo binario, servidor headless con
   salas + game loop, cliente red).
