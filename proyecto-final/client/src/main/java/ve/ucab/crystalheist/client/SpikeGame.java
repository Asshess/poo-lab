package ve.ucab.crystalheist.client;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/**
 * Contenido de la ventana del spike F0 (issue 4): verifica que la pila
 * libGDX haga render, lea el teclado y reproduzca sonido en esta máquina.
 *
 * <ul>
 *   <li>WASD / flechas: mueve un cuadrado</li>
 *   <li>espacio: reproduce un beep</li>
 *   <li>Escape: cierra la ventana</li>
 * </ul>
 */
public final class SpikeGame implements ApplicationListener {

    private static final Color FOND = new Color(0.08f, 0.10f, 0.14f, 1f);
    private static final Color CUADRADO = new Color(0.27f, 0.88f, 1f, 1f);
    private static final Color TEXTO = new Color(0.91f, 0.96f, 1f, 1f);

    private static final float SQUARE_SIZE = 16f;
    private static final float MOVE_SPEED = 240f; // px/segundo, solo para el spike
    private static final float BEEP_COOLDOWN_SECONDS = 0.25f;

    private final LauncherConfig config;
    private SpriteBatch batch;
    private BitmapFont font;
    private Texture whiteSprite;
    private Sound beep;
    private float squareX;
    private float squareY;
    private float timeSinceBeat = 1f;

    public SpikeGame(LauncherConfig config) {
        this.config = config;
    }

    @Override
    public void create() {
        batch = new SpriteBatch();
        font = new BitmapFont();
        beep = Gdx.audio.newSound(Gdx.files.internal("sfx/beep.wav"));
        // Textura blanca 1×1: con batch.setColor(...) se convierte en
        // cualquier rectángulo de color plano (sin assets externos).
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        whiteSprite = new Texture(pixmap);
        pixmap.dispose();
        squareX = (DesktopLauncher.WINDOW_WIDTH - SQUARE_SIZE) / 2f;
        squareY = (DesktopLauncher.WINDOW_HEIGHT - SQUARE_SIZE) / 2f;
        Gdx.app.log(SpikeGame.class.getName(),
                "spike listo: render + input + audio (config: " + config + ")");
    }

    @Override
    public void render() {
        float dt = Gdx.graphics.getDeltaTime();
        moverCuadrado(dt);

        timeSinceBeat += dt;
        if (Gdx.input.isKeyJustPressed(Input.Keys.SPACE) && timeSinceBeat > BEEP_COOLDOWN_SECONDS) {
            beep.play(1f);
            timeSinceBeat = 0f;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            Gdx.app.exit();
        }

        Gdx.gl.glClearColor(FOND.r, FOND.g, FOND.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        batch.begin();
        batch.setColor(CUADRADO);
        batch.draw(whiteSprite, squareX, squareY, SQUARE_SIZE, SQUARE_SIZE);
        batch.setColor(TEXTO);
        font.draw(batch, "Crystal Heist — spike F0", 16, DesktopLauncher.WINDOW_HEIGHT - 16);
        font.draw(batch, "WASD/flechas: mover  ·  espacio: beep  ·  escape: salir", 16, 24);
        font.draw(batch, "host " + config.host() + ":" + config.port() + "  ·  " + config.name(),
                16, 40);
        batch.end();
    }

    private void moverCuadrado(float dt) {
        float dx = 0;
        float dy = 0;
        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) {
            dx -= 1;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) {
            dx += 1;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) {
            dy += 1;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) {
            dy -= 1;
        }
        if (dx == 0 && dy == 0) {
            return;
        }
        // Normalizar la diagonal para que no sea más rápida (misma idea que Vec2).
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        squareX += dx / len * MOVE_SPEED * dt;
        squareY += dy / len * MOVE_SPEED * dt;
        squareX = clamp(squareX, 0, DesktopLauncher.WINDOW_WIDTH - SQUARE_SIZE);
        squareY = clamp(squareY, 0, DesktopLauncher.WINDOW_HEIGHT - SQUARE_SIZE);
    }

    private float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    @Override
    public void pause() {
        // El spike no guarda estado: nada que hacer.
    }

    @Override
    public void resume() {
        // Nada que hacer.
    }

    @Override
    public void resize(int width, int height) {
        // La ventana no es redimensionable (D5): nada que hacer.
    }

    @Override
    public void dispose() {
        batch.dispose();
        font.dispose();
        whiteSprite.dispose();
        beep.dispose();
    }
}
