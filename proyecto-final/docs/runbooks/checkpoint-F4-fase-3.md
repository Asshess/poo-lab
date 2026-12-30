# Checkpoint F4 — Fase 3: Niebla con luces (A1), minimapa (A2) y flecha de zona (A3)

Fecha: 28/12/2026. Rama `feat/F3-reglas-completas` (decisión de fase 0:
seguir en esta rama; un push por fase). Fuente de verdad:
`docs/PROMPT-F4.md` §8 fase 3. Base: fase 2 (`bdb07e4`).

## Qué es esta fase

Tres piezas de presentación del cliente, todas **display puro** (la
simulación no las conoce; mismo patrón que `FogOfWar` de F3 fase 6):

- **A1 — niebla de guerra con luces**: la rampa base de `FogOfWar`
  (decisión 10) se conserva y ahora las **fuentes de luz abren agujeros**
  multiplicando la rampa por el punch de la luz más cercana.
- **A2 — minimapa**: cuadro de 150 px en la esquina inferior derecha con
  borde, punto del héroe local, rivales **solo con brillo** y sin camuflaje,
  Núcleo y cristales sueltos.
- **A3 — flecha de zona**: flecha en el borde de la pantalla hacia la Zona
  de Escape propia cuando el objetivo queda fuera de pantalla. Clase
  genérica que reutilizará la flecha al líder en M4 fase 7.

## Qué se construyó

### Clases puras (sin libGDX, testeables)

- **`FogOfWar`** (reescrita): conserva `alphaAt(distTiles)` (rampa base
  lineal `RADIUS_FULL=6` → `RADIUS_MAX=10`, `MAX_ALPHA=0.8`) y agrega
  `alphaAt(distHero, x, y, lights)` = base × `min(1, d/radio)` de la luz más
  cercana, `coreLightRadius(segundos)` = `3 ± 0.75` con seno (período 2 s),
  las constantes `CRYSTAL_LIGHT_RADIUS=2.5`, `CORE_LIGHT_BASE/AMP/PERIOD` y
  el record anidado `Light(x, y, radius)`. El **héroe local no abre
  agujero**: la rampa gira sobre él.
- **`Minimap`** (nueva): geometría pura Y-up anclada desde abajo —
  `WIDTH_PX=150`, `MARGIN_PX=10`, `DOT_PX=4`, `height(cols, rows)`
  proporcional, `left(screenW)`, `bottom()`, `px(col, cols)`,
  `py(row, rows, boxH)` y `showsRival(carried, camouflaged)` =
  `carried > 0 && !camouflaged`.
- **`EdgeArrow`** (nueva): `forTarget(srcX, srcY, tgtX, tgtY, screenW,
  screenH, margin)` → record `Placement(visible, x, y, angleDeg)`. Si el
  objetivo está en pantalla, `visible=false`. Si no: rayo origen→objetivo,
  clamp al rectángulo insetado por `margin`, ángulo `atan2` en Y-up. El
  triángulo lo dibujan las vistas con `ShapeRenderer` (la fuente default de
  libGDX no trae glifos de flecha).

### Cableado (las dos vistas, `GameView` y `OnlineView`)

- Luces construidas por fotograma: rivales **con brillo**
  (`carried > 0 && !camouflaged`, radio `GameConfig.glowRadius(carried)`),
  cristales sueltos (`CRYSTAL_LIGHT_RADIUS`) y Núcleo
  (`coreLightRadius` con reloj de presentación `renderEpochNano` +
  `System.nanoTime()` — display, no simulación).
- `dibujarNiebla(…, luces)` con la nueva sobrecarga; `dibujarMinimap` tras
  el HUD; `dibujarFlechaZona` en un pase separado **tras `batch.end()`** con
  `ShapeRenderer.triangle` (proyección compartida con el batch).
- Guards de null en `drawMatch` (la muestra puede ser null) para SpotBugs
  `NP_NULL_ON_SOME_PATH`.

## Resultados

### Build y tests (`mvn -q verify`, EXIT 0)

- **604 tests, 0 fallos, 0 errores**: core **279**, server **60**, client
  **265** (+18: `FogOfWarTest` 9, `MinimapTest` 5, `EdgeArrowTest` 7 — todos
  puros, sin libGDX).
- SpotBugs 0 bugs (el `NP_NULL_ON_SOME_PATH` de `sample` corregido en la
  propia fase).

### Recorrido vivo (`demo-f4-fase-3/run-fase3.sh`: EXIT 0, FAIL 0)

Escenario **modo SOLO** (decisión de fase): `vault01.txt` es determinista
(semilla 12345, mapa fijo) y sin guardias ni daño — la geometría de cámara,
Núcleo, zona y muros es calculable del código y la pantalla queda limpia
para el pixel scan. El online genera mapa por semilla (respaldo vault01) →
ruta impredecible para escaneos duros.

- **Check 2 (gradiente A1 — el que exige la spec):** caja central alrededor
  del héroe (luminancia 62.9) vs esquinas lejanas limpias (16.5), **ratio
  3.82 ≥ 2.2**. La rampa de niebla oscurece lo lejano.
- **Check 3 (luz del Núcleo A1):** **1024 px** cian puro en la celda del
  Núcleo — a 8 casillas la rampa base da alfa 0.4 (cian atenuado
  (42,134,153)); solo el agujero de luz lo deja despejado. Sin luces el
  conteo sería 0: el check discrimina cableado vs no cableado.
- **Check 4 (minimapa A2):** borde **912 px** blancos ≥ 500, punto propio
  **30** ≥ 8, punto GLOW del Núcleo **36** ≥ 10.
- **Check 5 (precondición A3):** la zona 1 se ve en el spawn (**3003 px**
  ZONE ≥ 1500) ⇒ la flecha **no** debe dibujarse (objetivo en pantalla;
  `EdgeArrowTest` cubre la lógica).
- **Check 6 (flecha A3):** tras la maniobra anclada a muros (S→A→S→D→S,
  snaps de colisión; sóla el tramo D) el héroe baja a fila ~9.7, la zona
  sale por el borde superior (**0 px** ZONE ≤ 50) y la banda del borde
  caza **161 px** blancos ≥ 40 (triángulo apuntando al norte).
- **Check 7 (cristales en minimapa, mejor esfuerzo):** **23 px** CRYSTAL en
  el interior del minimapa ≥ 4.

**Bugs del runbook cazados y corregidos en la fase** (la corrida 1 falló):
- La tolerancia ±18 del escáner `zone` casaba con el borde de muro con
  niebla tenue (`WALL_TOP` a alfa ~0.19 ≈ (47,66,90)) → 160 falsos positivos
  tras la maniobra. La zona se pinta **opaca y sin niebla** (d < 6): la
  tolerancia correcta es ±3 (nunca casa un borde atenuado).
- La banda de la flecha estaba calculada para una columna final concreta;
  el tramo D es el único por tiempo (columna 14-16 según dt) → banda
  ensanchada a x∈[300,470] donde no hay nada más blanco tras la maniobra.

### Regresión DoD de F3 (`demo-f3-dod` sobre los jars de la fase): FAIL=0

Sala con 3 jugadores (2 bots por socket real + cliente gráfico en Xvfb),
guards=2; **38 recogidas / 18 depósitos / 32 eventos `CRYSTAL_DEPOSITED`**;
2 bonus de 8 bloques rotos; IA de guardias viva (20 `GUARD_ALERTED`, 14
`GUARD_LOST_TARGET`, 58 daños); ganador=1 con título GLOW 91 px (OCR
«iGANO A!»), stats WHITE 381 px, OCR «revancha». Los avisos 7a/7b (guardias
y bonus bajo niebla) son los de siempre (niebla + CAMUFLAGE excluido).
Confirma que luces/minimapa/flecha no rompieron la partida completa.

### UML

`docs/uml/02-clases-dominio-f0.mmd` → **v10**: `FogOfWar` con la API de
luces + `FogOfWar_Light` (record anidado), nuevas `Minimap` y `EdgeArrow`
(+ `EdgeArrow_Placement`), métodos `dibujarMinimap`/`dibujarFlechaZona` en
`GameView`/`OnlineView` y relaciones de fase 3; re-exportado a SVG+PNG con
mmdc 12.2.0 (config `maxTextSize=1000000`, `--size 2800`).

## Veredicto

**Fase 3 cerrada.** A1 (niebla con luces, gradiente verificado con el pixel
scan que exige la spec + luz del Núcleo discriminante), A2 (minimapa con
borde, punto propio y punto del Núcleo en vivo) y A3 (flecha: precondición
en spawn + flecha en borde tras maniobra anclada) como display puro testeable
(21 tests nuevos) y cableado en los dos modos; regresión DoD FAIL=0; UML v10
coherente.

## SIN VERIFICAR

- **Rivales con brillo abriendo agujeros (A1) y «rivales sin brillo se
  ocultan»**: en solo no hay rivales; la lógica está en `FogOfWarTest` y el
  cableado de rivales se revisa en el recorrido online de fases previas.
- **Rivales en el minimapa (A2) y la regla `showsRival`**: sin rivales en
  solo; cubierta por `MinimapTest` (5 tests) y el cableado es idéntico en
  ambas vistas.
- **La flecha hacia el líder (M4)**: reutiliza `EdgeArrow` en fase 7
  (geometría cubierta; el objetivo cambia).
- **Pulso del Núcleo en vivo** (3±0.75 con período 2 s): el check 3 prueba
  el agujero de luz en un instante; la variación temporal está en
  `FogOfWarTest` (`coreLightRadius`).
- **Audibilidad de nada** (Xvfb sin sink de audio).
- Heredados de fases anteriores: LAN real entre dos laptops, fantasmas
  Tailscale, cobertura JaCoCo del cliente (~33 %), audibilidad real, loops
  ambiente, visuales de guardias/bonus bajo niebla, signos «!»/«?» en vivo,
  banner súbita en vivo, reset en revancha jugada, «guardia pierde al
  camuflado» en vivo, transitivas osv-scanner, trampas en solo (gap F5).

## Pendientes

- Fases 4-5 de F4 según `docs/PROMPT-F4.md` (M4 fase 7 reutiliza
  `EdgeArrow`; **fase 5 = único bump de protocolo V6** — VERSION sigue en 5,
  esta fase no lo tocó), modo Supervivencia RF-23 y arte final del equipo
  humano.