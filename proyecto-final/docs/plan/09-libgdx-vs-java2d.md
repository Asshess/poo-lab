# 09 — ¿libGDX, Java2D/Swing o JavaFX? Respuesta honesta + spike + plan B

## 1. La pregunta: "¿qué tan complejo es libGDX y si se aprende fácil nos da un plus?"

**Respuesta corta:** libGDX es de dificultad **media-baja** para quien ya sabe Java. No es un motor con editor (como Unity); es una **librería** donde tú escribes tu propio juego. Eso la hace muy compatible con POO. Se aprende lo básico en **1–2 días** y se vuelve cómodo en **3–4**. Sí puede dar un plus, **pero solo si no pone en riesgo lo obligatorio**.

### Por qué el riesgo es bajo en este proyecto
El corazón de la nota está en `core` y `server` (POO, red, IA, reglas, UML). **Esas partes no usan libGDX.** El motor gráfico solo vive en el cliente. Si libGDX falla, se cambia solo `client/view` y el resto sobrevive.

## 2. Comparación práctica

| Criterio | **Java2D / Swing** | **JavaFX** | **libGDX** |
|---|---|---|---|
| Ya lo vieron en clase | Sí (Swing en Lab 1) | No | No |
| Dibujar sprites y mapa | Sí, con `Graphics2D` | Sí, con `Canvas` | Sí, con `SpriteBatch` (más rápido y cómodo) |
| Game loop | Lo programan ustedes (`Timer`/hilo) | `AnimationTimer` | Incluido (`render()` cada frame) |
| Rendimiento con muchos sprites y partículas | Aceptable, a veces tosco | Bueno | **Muy bueno** (GPU/OpenGL) |
| Cámara, zoom, viewport | A mano | A mano | **Incluido** (`OrthographicCamera`, `Viewport`) |
| Audio | `javax.sound` (limitado, solo WAV cómodo) | `MediaPlayer` / `AudioClip` | **Incluido** (`Sound`, `Music`, OGG, volumen y *pitch*) |
| Partículas, atlas, fuentes bitmap | A mano | A mano | **Herramientas incluidas** |
| Efectos aditivos (brillo), luces | Posible pero engorroso | Posible | **Natural** (blend modes, shaders, FrameBuffer) |
| UI (menús, lobby) | Swing es muy fácil | Muy fácil (FXML/CSS) | `Scene2D` (curva media) |
| Configuración del proyecto | Trivial | Módulos y dependencias | Dependencias + *natives* |
| Riesgo con JDK muy nuevo | Mínimo | Bajo | **Medio**: probar en el spike |
| Se ve profesional | Medio | Medio-alto | **Alto** |
| Curva de aprendizaje | Ninguna | Baja | **Media-baja** |

### Mi veredicto
- Si **el spike del 28/11–1/12 sale bien** y la profesora no lo prohíbe → **libGDX**. El juice (brillo, luces, partículas, audio con pitch) cuesta menos horas que en Java2D.
- Si el spike falla, o hay duda con la profesora → **Java2D/Swing sin remordimientos**. Con arquitectura limpia, buena paleta y audio se ve muy bien, y ya conocen la base.
- JavaFX queda de comodín: **no lo recomiendo** porque suma una tecnología nueva sin la ventaja de rendimiento y herramientas de libGDX.

## 3. Qué hay que aprender de libGDX (solo lo necesario)

| Concepto | Para qué sirve | Tiempo |
|---|---|---|
| `ApplicationListener` / `Game` / `Screen` | Ciclo de vida: `create`, `render`, `resize`, `dispose` | 1 h |
| `SpriteBatch` y `Texture` / `TextureRegion` | Dibujar sprites | 1 h |
| `TextureAtlas` + `TexturePacker` | Muchos sprites en una textura | 1 h |
| `OrthographicCamera` + `Viewport` | Cámara 2D y escalado de ventana | 1 h |
| Input (`Gdx.input`) | Teclado | 30 min |
| `Sound` y `Music` | Audio | 30 min |
| `AssetManager` | Carga ordenada | 1 h |
| `Scene2D` (`Stage`, `Table`, `Skin`) | Menús y lobby | 3 h |
| `ParticleEffect` | Partículas | 1 h |
| `dispose()` | Liberar recursos (no hay *garbage collector* para GPU) | 15 min |

**Recurso:** la wiki y la guía "A simple game" en libgdx.com. Con eso y la ayuda de la IA para dudas de API alcanza.

**Trampa común:** olvidar `dispose()` y las coordenadas: en libGDX el origen (0,0) está **abajo a la izquierda**, no arriba como en Swing. Definan en `GameConfig` una conversión única mundo → pantalla.

## 4. Arquitectura del cliente que permite cambiar de motor

```
client/
├── net/        NetworkClient, MessageCodec (usa core.net)           ← SIN gráficos
├── state/      ClientWorldView, SnapshotBuffer, Interpolator        ← SIN gráficos
├── input/      InputState (qué teclas hay presionadas, abstracto)   ← SIN gráficos
├── audio/      interface AudioPlayer { play(SoundId), music(...) }  ← interfaz
├── render/     interface GameRenderer { render(ClientWorldView) }   ← interfaz
├── gdx/        GdxRenderer, GdxAudioPlayer, GdxInputAdapter,
│               screens (Menu, Lobby, Game, End)                     ← SOLO libGDX
└── swing/      SwingRenderer, SwingAudioPlayer  (plan B, vacío al inicio)
```

Esto es **polimorfismo con interfaces** (`GameRenderer`, `AudioPlayer`): un punto más para el informe de POO.

## 5. Spike (rol C, 28/11 → 1/12): lista de verificación

Objetivo: demostrar en **todas las PCs del equipo** que el cliente puede mostrar una ventana, mover un sprite, reproducir un sonido y leer teclado.

### Paso 1: dependencias en `client/pom.xml`

```xml
<properties>
  <gdx.version>1.14.2</gdx.version>
</properties>

<dependencies>
  <dependency>
    <groupId>com.badlogicgames.gdx</groupId>
    <artifactId>gdx</artifactId>
    <version>${gdx.version}</version>
  </dependency>
  <dependency>
    <groupId>com.badlogicgames.gdx</groupId>
    <artifactId>gdx-backend-lwjgl3</artifactId>
    <version>${gdx.version}</version>
  </dependency>
  <dependency>
    <groupId>com.badlogicgames.gdx</groupId>
    <artifactId>gdx-platform</artifactId>
    <version>${gdx.version}</version>
    <classifier>natives-desktop</classifier>
  </dependency>
</dependencies>
```

> Mi búsqueda mostró libGDX 1.14.1 y 1.14.2 como las versiones más recientes anunciadas en libgdx.com. Verifiquen la última en Maven Central el día del spike y ajusten `gdx.version`.

### Paso 2: lanzador

```java
public class DesktopLauncher {
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration cfg = new Lwjgl3ApplicationConfiguration();
        cfg.setTitle("Crystal Heist 2D");
        cfg.setWindowedMode(1280, 720);
        cfg.useVsync(true);
        cfg.setForegroundFPS(60);
        new Lwjgl3Application(new SpikeGame(), cfg);
    }
}
```

### Paso 3: juego mínimo de prueba

```java
public class SpikeGame extends ApplicationAdapter {
    private SpriteBatch batch;
    private Texture tex;
    private Sound shoot;
    private float x = 100, y = 100;

    @Override public void create() {
        batch = new SpriteBatch();
        tex = new Texture(Gdx.files.internal("sprites/test.png"));
        shoot = Gdx.audio.newSound(Gdx.files.internal("sfx/shoot.ogg"));
    }

    @Override public void render() {
        float dt = Gdx.graphics.getDeltaTime();
        if (Gdx.input.isKeyPressed(Input.Keys.D)) x += 200 * dt;
        if (Gdx.input.isKeyPressed(Input.Keys.A)) x -= 200 * dt;
        if (Gdx.input.isKeyPressed(Input.Keys.W)) y += 200 * dt;
        if (Gdx.input.isKeyPressed(Input.Keys.S)) y -= 200 * dt;
        if (Gdx.input.isKeyJustPressed(Input.Keys.J)) shoot.play(1f);

        ScreenUtils.clear(0.05f, 0.05f, 0.1f, 1f);
        batch.begin();
        batch.draw(tex, x, y);
        batch.end();
    }

    @Override public void dispose() {
        batch.dispose(); tex.dispose(); shoot.dispose();
    }
}
```

### Paso 4: prueba de aceptación del spike

```
[ ] La ventana abre en TODAS las PCs del equipo (Windows/Linux/Mac, lo que tengan)
[ ] El sprite se mueve a 60 FPS sin tirones
[ ] Suena el OGG
[ ] Se genera un jar ejecutable con las natives incluidas y corre en otra PC
[ ] Se puede cambiar el tamaño de la ventana sin romper el dibujo (Viewport)
[ ] Tiempo invertido por C: menos de 2 días
```

### Paso 5: si algo falla en JDK muy reciente

```
1. Probar con la opción:   --enable-native-access=ALL-UNNAMED
2. Probar con un JDK LTS (por ejemplo 21) solo para el cliente
3. Revisar el issue tracker de libGDX con el mensaje de error
4. Si en 3 horas no se resuelve → plan B (Swing/Java2D)
```

### Paso 6: unificar la versión de Java

Para `proyecto-final` conviene un LTS (por ejemplo Java 21) en todos los módulos, también por el VPS (ver `10`, sección 4.1):

```xml
<properties>
  <maven.compiler.release>21</maven.compiler.release>
</properties>
```

## 6. Plan B: Java2D/Swing

Si se decide Swing, el cliente usa:

- `JFrame` + `Canvas` con `BufferStrategy` (doble búfer) y un **game loop con paso fijo** en un hilo propio.
- `Graphics2D` con `AlphaComposite` para el brillo (se pierde algo de elegancia pero se puede).
- `javax.sound.sampled.Clip` para SFX **en formato WAV** (OGG no viene de serie; convertir con Audacity).
- Para música larga, `Clip` con loop o la librería ligera **JLayer/MP3** (revisar licencia) o simplemente WAV comprimido de buena calidad.
- Cámara a mano: offset y escala al dibujar.
- Interpolar y dibujar siempre con `double` y **redondear al final**.

El resto del plan (red, IA, reglas, assets, UML) **no cambia**.

## 7. Decisión (rellenar el 1/12)

| Pregunta | Respuesta |
|---|---|
| ¿El spike corre en todas las PCs? | |
| ¿Tiempo gastado? | |
| ¿La profesora permite librerías externas? | Supuesto del equipo: sí |
| **Motor elegido** | **libGDX** (decidido el 28/11; Swing queda solo como plan B de emergencia) |
| Fecha y quién decidió | |

Copiar esto a `docs/decisiones.md`.
