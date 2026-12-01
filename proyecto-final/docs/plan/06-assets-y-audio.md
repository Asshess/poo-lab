# 06 — Assets y audio sin presupuesto (arte, animación, efectos, sonido, música)

## 0. Idea madre

Con 3 semanas y cero presupuesto, el estilo visual **no se logra dibujando todo desde cero**. Se logra con **una paleta fija + un tamaño de sprite fijo + coherencia**. Un juego con arte simple y consistente se ve mejor que uno con arte "bonito" mezclado de 5 fuentes.

> Regla del equipo: **todo asset que entre al repo tiene una fila en `CREDITS.md`** (origen, autor, licencia, enlace, fecha). Sin fila, no entra.

---

## 1. Decisión de estilo (rol C, en F0)

| Decisión | Recomendación | Por qué |
|---|---|---|
| Estilo | **Pixel art 16×16 o 32×32** | Se genera, se limpia y se anima fácil; se ve "indie" |
| Casilla del mapa | 32 px lógicos (sprites 32×32; o 16×16 escalados ×2) | Coincide con `GameConfig` |
| Paleta | **Una sola de 16–32 colores** (pueden elegir en Lospec) | Unifica arte de cualquier fuente |
| Ambiente | **Estilo caricaturesco y colorido con contorno oscuro**, como la imagen del PDF de la profesora: bóveda de piedra con suelo de baldosas, cristales luminosos y guardias rojos | Es el look que la profesora ya espera. El brillo sigue luciendo si el mapa base es más apagado que los cristales |
| Colores por jugador | P1 azul, P2 verde, P3 morado (como el PDF) + guardias rojos | Lectura instantánea y accesible |
| Resolución de ventana | 1280×720 con viewport escalado | Estándar |

> **Referencia directa:** el PDF trae dos imágenes (portada isométrica y mapa top-down con leyenda). Úsenlas como **moodboard número 1**: personajes con casco y visor, muros de ladrillo con grietas para lo destructible, íconos redondeados para los bonus (cruz roja, rayo, puño, fantasma). **Inspírense en el estilo, pero no copien ni recorten esos sprites** en el juego: dibujen los propios (con packs o IA) respetando la paleta.

**Accesibilidad:** además del color, cada jugador lleva un símbolo (▲ ● ■) sobre su nombre. Útil para daltonismo y pruebas.

---

## 2. Fuentes de assets gratuitos (con licencia que se puede usar)

> Las licencias cambian. **Verifiquen la licencia en la página de cada asset el día que lo descarguen** y guárdenla en `CREDITS.md`.

| Fuente | Qué conseguir | Licencia típica |
|---|---|---|
| **Kenney.nl** | Packs 2D (dungeon, sci-fi, roguelike, UI, partículas, sonidos de interfaz y de sci-fi) | CC0 (dominio público) |
| **OpenGameArt.org** | Sprites, tiles, música, SFX | Varía por obra: CC0, CC-BY, CC-BY-SA, GPL… **leer cada una** |
| **itch.io (sección Assets, filtro gratis)** | Packs de pixel art de autores independientes | Varía; muchos indican "uso en proyectos comerciales y no comerciales" |
| **Freesound.org** | Efectos de sonido | CC0 / CC-BY / otras; filtrar por **CC0** |
| **Lospec** | Paletas de colores | Libres |
| **Google Fonts / fuentes libres** | Tipografías (pixel y legibles) | OFL en general |
| **Kevin MacLeod (Incompetech)** | Música | CC-BY (hay que atribuir) |

**Qué conviene buscar:** base de tiles de calabozo/instalación, personajes humanoides tipo "top-down", iconos de ítems, partículas (chispas, humo, explosión), UI (botones, barras).

---

## 3. Inspiración legítima vs. copiar

| Sí (inspiración) | No |
|---|---|
| Estudiar cómo *Bomberman* hace bloques destructibles y trampas | Extraer sprites de juegos comerciales |
| Estudiar el *screen shake* de *Nuclear Throne* y el "game feel" | Usar capturas de otros juegos como textura |
| Estudiar la visión y niebla de *Among Us* y juegos de sigilo | Imitar personajes con copyright |
| Estudiar la tensión de *Gauntlet* y *Hotline Miami* (top-down) | Música ripeada de otros juegos |

Para el reporte: construyan un **moodboard** (carpeta `docs/moodboard/`) con 8–12 referencias y una frase cada una sobre *qué aprendimos*, no qué copiamos.

---

## 4. Uso de IA para crear assets (flujo realista)

La IA sirve mucho para **explorar, rellenar y acelerar**, pero sola produce arte inconsistente. El método que funciona:

### 4.1 Qué pedirle a IA y qué no

| Bueno para IA | Mejor hecho a mano o con packs |
|---|---|
| Concept art y moodboard | Sprites de personajes con animación consistente |
| Fondos de menú, pantalla de título, logo | Tiles del mapa (usen un pack) |
| Iconos de bonus y habilidades | UI funcional (barras, botones) |
| Variantes de color o de textura | Colisiones y mapas |
| Arte promocional y capturas para el informe | |
| Voz del locutor (TTS), SFX de ambiente, música de fondo | |

### 4.2 Pipeline para sprites con IA (paso a paso)

```
1. Fijar la paleta (Lospec) y el tamaño (por ejemplo 32x32).
2. Escribir una "hoja de personaje" en texto: forma, colores, accesorios, vista top-down 3/4.
3. Generar 4–8 conceptos con el generador de imágenes que tengan disponible y elegir 1.
4. Usar ese concepto como IMAGEN DE REFERENCIA en cada generación siguiente
   (misma cámara, mismo fondo liso, misma iluminación).
5. Reducir a tamaño final con interpolación "vecino más cercano" (nearest neighbor).
6. Cuantizar a la paleta del juego (Aseprite/LibreSprite/GIMP/script de Python con Pillow).
7. Limpiar a mano: bordes, píxeles sueltos, contorno oscuro de 1 px.
8. Guardar como hoja de sprites y empaquetar en atlas (libGDX TexturePacker).
```

Script mínimo para cuantizar a una paleta propia (Python + Pillow), para que lo corran en 1 minuto:

```python
from PIL import Image

def to_palette(path_in, path_out, palette_hex, size=(32, 32)):
    img = Image.open(path_in).convert("RGBA").resize(size, Image.NEAREST)
    pal = [tuple(int(h[i:i+2], 16) for i in (0, 2, 4)) for h in palette_hex]
    px = img.load()
    for y in range(size[1]):
        for x in range(size[0]):
            r, g, b, a = px[x, y]
            if a < 128:
                px[x, y] = (0, 0, 0, 0)
                continue
            best = min(pal, key=lambda c: (c[0]-r)**2 + (c[1]-g)**2 + (c[2]-b)**2)
            px[x, y] = (*best, 255)
    img.save(path_out)

# to_palette("hero_raw.png", "hero_p1.png", ["1a1c2c", "5d275d", "b13e53", "ef7d57", "ffcd75"])
```

### 4.3 Consejos de prompts para consistencia

```
Plantilla:
"Pixel art sprite, top-down 3/4 view, [descripción del personaje], limited palette,
 1px dark outline, flat background, centered, consistent lighting from top-left,
 game asset, 32x32 style, no text, no watermark"

Variantes por clase:
- Tirador: ágil, chaqueta azul, rifle de energía, visor.
- Tanque: corpulento, armadura verde, escudo generador.
- Saboteador: encapuchado morado, mochila de gadgets.
- Guardia: uniforme rojo, casco con visor, linterna.
```

### 4.4 Animación (de menos a más costosa)

| Nivel | Técnica | Costo | Efecto |
|---|---|---|---|
| 0 | **Animación por código**: balanceo, "squash & stretch", rotación hacia el disparo, rebote al caminar | Mínimo | Alto: da vida sin dibujar frames |
| 1 | **2 frames por dirección** (paso izquierda/derecha) | Bajo | Suficiente para top-down |
| 2 | **4 frames de caminar × 4 direcciones** | Medio | Nivel profesional-indie |
| 3 | Frames de disparo, daño y muerte | Medio-alto | Pulido final |
| IA para frames | Pedir variaciones de la **misma pose** con la referencia y corregir a mano; revisar siempre consistencia | Variable | Útil, pero requiere limpieza |

**Truco de oro:** espejen horizontalmente en código (`flipX`) para ahorrar la mitad de los frames laterales.

### 4.5 Herramientas gratuitas

| Herramienta | Uso |
|---|---|
| **LibreSprite / Pixelorama / Piskel** | Editor de sprites y animación (alternativas gratuitas a Aseprite) |
| **GIMP / Krita** | Edición general |
| **Tiled** | Editor de mapas (`.tmx`; libGDX lo soporta) |
| **libGDX TexturePacker** | Empaquetar sprites en atlas |
| **libGDX Particle Editor** | Crear efectos de partículas visualmente (viene con gdx-tools) |
| **Hiero** | Generar fuentes de bits (bitmap fonts) para libGDX |
| **Pillow (Python)** | Scripts de lote para cuantizar, recortar, escalar |

---

## 5. Efectos visuales baratos que se ven caros

| Efecto | Cómo | Dificultad |
|---|---|---|
| **Brillo de cristales** | Sprite circular con degradado, dibujado con **mezcla aditiva** (`GL_ONE`), escala según `glowRadius` | Baja |
| **Oscuridad + luces** | Capa negra con alfa y luces aditivas (ver `07`) | Media |
| **Partículas** | Chispas al disparar, polvo al romper bloques, humo en trampas | Baja con Particle Editor |
| **Destello de impacto** | Parpadeo blanco del sprite 80 ms | Muy baja |
| **Estela del disparo perforante** | Línea con alfa decreciente | Baja |
| **Resplandor del Núcleo** | Pulso con función seno | Muy baja |
| **Onda expansiva de trampa** | Círculo que crece y desaparece | Baja |

---

## 6. Audio

### 6.1 Efectos de sonido (SFX): hacerlos ustedes en minutos

| Herramienta | Notas |
|---|---|
| **jsfxr (web)** / **sfxr / ChipTone / Bfxr** | Generan sonidos retro con un clic: disparos, explosiones, recoger ítems, salto. Perfecto para este estilo |
| **Kenney (audio packs)** | Sci-fi, interfaz, impactos (CC0) |
| **Freesound (CC0)** | Ambiente y sonidos especiales |
| **Audacity** | Recortar, normalizar, fundidos, convertir a OGG |

Formato recomendado: **OGG** para música, **WAV u OGG** para SFX cortos; normalizar a −3 dB para evitar sonidos desparejos.

### 6.2 Catálogo de sonidos a producir (el audio sale de los eventos del `02`)

```
Interfaz:   hover, click, listo, cuenta 3-2-1, inicio de partida, victoria, derrota
Héroes:     paso (opcional), disparo, daño recibido, muerte, respawn, escudo ON/OFF, embestida,
            disparo perforante, colocar trampa, explosión de trampa
Cristales:  aparecer, recoger (pitch sube con cada cristal), derramar, depositar, cuenta final (tic-tac)
Bonus:      poción, propulsor, supercargador, camuflaje (activar/terminar)
Guardias:   alerta "!", persecución (loop suave), pérdida de objetivo, golpe
Mapa:       bloque roto, núcleo (zumbido ambiente), alarma de última cuenta
```

### 6.3 Música

| Opción | Pros | Contras |
|---|---|---|
| Pistas libres (Kevin MacLeod, OpenGameArt, packs de itch) | Rápido y legal con atribución | Pocas coinciden con su estilo |
| **Generador de música con IA** | Pista a medida (tema "techno sigilo", loop) | **Revisar los términos de uso del servicio** para proyectos y créditos; conservar prompt y fecha en `AI-LOG.md` |
| Componer con **LMMS / BeepBox / Bosca Ceoil** | 100 % propio, gratis | Requiere tiempo o talento |

**Mínimo viable:** 1 pista de menú, 1 de partida (loop de 1–2 min), 1 "sting" de victoria y 1 de cuenta final (más intensa). Mezclar en código: bajar la música de partida a 40 % y subir cuando empieza la cuenta final.

### 6.4 Voz del locutor (toque de personalidad)

- TTS local de código abierto (por ejemplo **Piper**) o un servicio con plan gratuito (revisar términos).
- Frases cortas: *"Intruso detectado"*, *"Cristal asegurado"*, *"El núcleo se está sobrecargando"*, *"Diez segundos para la extracción"*.
- Procesar con un filtro de radio (paso de banda + ligera distorsión en Audacity) para que suene a sistema de seguridad.

---

## 7. Integración técnica de assets (rol C)

```
assets/game/
├── sprites/   (heroes.atlas, guards.atlas, tiles.atlas, items.atlas, fx.atlas)
├── maps/      (arena01.tmx o arena01.txt)
├── fx/        (*.p: archivos de partículas del Particle Editor)
├── audio/
│   ├── sfx/   (*.ogg)
│   └── music/ (*.ogg)
├── fonts/     (*.fnt + *.png)
└── ui/
```

Reglas técnicas:

1. **Un atlas por categoría** (menos cambios de textura = más FPS).
2. Nombres en `snake_case`: `hero_tank_walk_down_01`.
3. Un `AssetCatalog` (clase) con todas las rutas como constantes: **nada de rutas en el código de gameplay**.
4. **Placeholders primero:** cuadrados de colores el día 1; cada reemplazo se hace sin tocar la lógica.
5. Carga con `AssetManager` (libGDX) con pantalla de carga si tarda.

---

## 8. Transparencia con IA (obligatorio)

Crear `AI-LOG.md` en la raíz con una tabla:

| Fecha | Herramienta | Para qué | Prompt resumido | Qué se usó / se modificó | Responsable |
|---|---|---|---|---|---|

Y en el informe una sección **"Uso de IA"**: qué se hizo con IA (arte, audio, código de apoyo, documentación), qué se revisó, y qué decisiones fueron del equipo. Esto protege al equipo en la defensa oral y es buena práctica profesional.

---

## 9. Plan de producción de assets por semana

| Semana | Objetivo | Entregable |
|---|---|---|
| 28/11–5/12 | **Placeholders** + paleta + moodboard + tiles base del pack elegido + 3 SFX clave (disparo, golpe, recoger) | El juego se entiende visualmente |
| 6/12–12/12 | Sprites de 3 héroes y guardia (2–4 frames), iconos de bonus y cristales, SFX completos del catálogo | Todo funcional con arte provisional decente |
| 13/12–15/12 | **Arte final**, partículas, música, voz, fondos de menú, logo | Juego con identidad |
| 16/12–17/12 | Revisión de licencias y `CREDITS.md`, optimización de atlas | Entrega limpia |
