package ve.ucab.crystalheist.client;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.Texture;
import ve.ucab.crystalheist.guard.GuardStateType;
import java.util.HashMap;
import java.util.Map;

/**
 * Caja de jugos de la partida (F4 fase 2): dueña del estado temporal de
 * todos los efectos visuales Tier S + A8/A11 — {@link ScreenShake} (S2),
 * {@link Particles} (S3), {@link FloatingTexts} (A8), {@link DamageFlash}
 * (S1), {@link HpBarTrail} (S6), {@link Vignette} (A11) y los rebotes de
 * alerta ({@link AlertBounce}, S9).
 *
 * <p>La <b>lógica</b> vive en las clases puras (testeables sin libGDX);
 * esta fachada solo las orquesta: los ganchos semánticos
 * ({@link #onHeroDamaged}, {@link #onBlockDestroyed}…) las vistas los
 * llaman con los datos que ya tienen (eventos, snapshot, mundo) y los
 * métodos de dibujo pintan con el {@code SpriteBatch} de la vista. Todo es
 * <b>solo display</b>: la simulación no conoce ninguno de estos efectos —
 * el servidor manda (regla 1 de {@code AGENTS.md}).</p>
 *
 * <p>Coordenadas: los ganchos reciben posiciones en <b>casillas del modelo</b>
 * (Y hacia abajo); el dibujo las convierte a píxeles con el tamaño de casilla
 * y el volteo de Y que ya usa cada vista. El ruido de sacudidas y partículas
 * usa un {@code Random} con semilla inyectada (regla de oro 4).</p>
 */
public final class MatchEffects {

    /** Slots del pool de partículas (cota dura de memoria). */
    public static final int PARTICLE_CAPACITY = 256;

    /** Slots del pool de textos flotantes. */
    public static final int FLOATING_CAPACITY = 32;

    /** Trauma sumado al recibir daño (S2). */
    public static final float TRAUMA_ON_DAMAGE = 0.45f;

    /** Trauma sumado al explotar una trampa (S2): el golpe más fuerte. */
    public static final float TRAUMA_ON_TRAP = 0.8f;

    /** Trauma sumado al morir (S2): entre el daño y la trampa. */
    public static final float TRAUMA_ON_DEATH = 0.6f;

    /** Grosor de la viñeta de HP crítico (px de pantalla). */
    public static final float VIGNETTE_BORDER_PX = 44f;

    /** Grosor del borde pulsante de la cuenta final (px de pantalla). */
    public static final float COUNTDOWN_BORDER_PX = 12f;

    private final ScreenShake shake;
    private final Particles particles;
    private final FloatingTexts floating;
    private final DamageFlash flash = new DamageFlash();
    private final HpBarTrail hpTrail = new HpBarTrail();
    private final Map<Integer, GuardStateType> guardStates = new HashMap<>();
    private final Map<Integer, AlertBounce> guardBounces = new HashMap<>();

    /** Reloj del efecto (s) para los pulsos; avanza con {@link #update}. */
    private float elapsed;

    /**
     * @param seed semilla inyectada del ruido (sacudidas y partículas)
     */
    public MatchEffects(long seed) {
        // Dos semillas derivadas con splitmix64: sacudida y partículas no
        // comparten RNG ni quedan correlacionadas (semillas adyacentes de
        // java.util.Random dan salidas parecidas en los primeros consumos),
        // y ningún componente guarda un objeto mutable del exterior.
        this.shake = new ScreenShake(mix64(seed));
        this.particles = new Particles(PARTICLE_CAPACITY, mix64(seed + 1));
        this.floating = new FloatingTexts(FLOATING_CAPACITY);
    }

    /**
     * Mezcla splitmix64: dispersa semillas cercanas en estados no
     * correlacionados (la semilla se consume una sola vez al construir).
     */
    private static long mix64(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    // ------------------------------------------------------------------
    // Avance temporal (un llamado por fotograma, con el dt de la vista)
    // ------------------------------------------------------------------

    /**
     * Envece todos los efectos: sacudida, partículas, textos, destello,
     * barra con retraso y rebotes de guardia.
     *
     * @param dt segundos desde el último fotograma
     */
    public void update(float dt) {
        float step = Math.max(0f, dt);
        elapsed += step;
        shake.update(step);
        particles.update(step);
        floating.update(step);
        flash.update(step);
        hpTrail.update(step);
        for (AlertBounce bounce : guardBounces.values()) {
            bounce.update(step);
        }
    }

    /** Limpia todos los efectos (partida nueva / revancha). */
    public void reset() {
        shake.reset();
        particles.reset();
        floating.reset();
        flash.reset();
        hpTrail.reset();
        guardStates.clear();
        guardBounces.clear();
        elapsed = 0f;
    }

    // ------------------------------------------------------------------
    // Ganchos semánticos (los vistas los llaman con eventos/snapshot/mundo)
    // ------------------------------------------------------------------

    /**
     * Daño a un héroe (S1 + S2 + A8): destello blanco y sacudida si es el
     * héroe local; número flotante {@code -N} y chispas de impacto en la
     * posición de la víctima (sea cual sea).
     *
     * @param x columna de la víctima (casillas)
     * @param y fila de la víctima (casillas)
     * @param damage daño aplicado (el número flotante lo muestra)
     * @param local si la víctima es el héroe local (destello + sacudida)
     */
    public void onHeroDamaged(float x, float y, int damage, boolean local) {
        floating.spawn("-" + damage, x, y - 0.5f, FloatingTexts.KIND_DAMAGE);
        particles.burstImpact(x, y);
        if (local) {
            flash.trigger();
            shake.addTrauma(TRAUMA_ON_DAMAGE);
        }
    }

    /** Muerte de un héroe (S2): sacudida fuerte si es el local; chispas siempre. */
    public void onHeroDied(float x, float y, boolean local) {
        particles.burstImpact(x, y);
        if (local) {
            shake.addTrauma(TRAUMA_ON_DEATH);
        }
    }

    /** Bloque roto (S3): escombros con gravedad en el centro de la casilla. */
    public void onBlockDestroyed(int col, int row) {
        particles.burstBlock(col + 0.5f, row + 0.5f);
    }

    /** Trampa explotada (S2 + S3): la sacudida más fuerte + estallido ámbar. */
    public void onTrapExploded(int col, int row) {
        shake.addTrauma(TRAUMA_ON_TRAP);
        particles.burstExplosion(col + 0.5f, row + 0.5f);
    }

    /** Recogida de cristal del héroe local (A8): «cristal +1» sobre su cabeza. */
    public void onCrystalPicked(float x, float y) {
        floating.spawn("cristal +1", x, y - 0.8f, FloatingTexts.KIND_CRYSTAL);
    }

    /** Disparo detectado (S3): fogonazo en la dirección del proyectil. */
    public void onShot(float x, float y, float dirX, float dirY) {
        particles.burstShot(x, y, dirX, dirY);
    }

    /**
     * Salto corto (F4 M9, doc 16 §M9): nube de polvo en la posición del
     * héroe. Solo display — lo dispara el evento {@code DASH_USED} del
     * servidor (la posición real la manda el snapshot).
     *
     * @param x columna del héroe (casillas)
     * @param y fila del héroe (casillas)
     */
    public void onDash(float x, float y) {
        particles.burstDash(x, y);
    }

    /**
     * Estado de un guardia (S9): en la transición a Persecución o Búsqueda
     * dispara el rebote de su signo. Los estados repetidos no lo reinician.
     *
     * @param guardId id del guardia en el snapshot/mundo
     * @param state estado actual ({@code null} = desconocido: se ignora)
     */
    public void onGuardState(int guardId, GuardStateType state) {
        if (state == null) {
            return;
        }
        GuardStateType prev = guardStates.put(guardId, state);
        if (prev == state) {
            return;
        }
        if (state == GuardStateType.CHASE || state == GuardStateType.SEARCH) {
            guardBounces.computeIfAbsent(guardId, id -> new AlertBounce()).trigger();
        }
    }

    /**
     * Fija el objetivo de la barra de vida con retraso (S6); la vista la
     * llama cada fotograma con {@code hp / maxHp}.
     *
     * @param fraction fracción de vida en {@code [0, 1]}
     */
    public void setHpTarget(float fraction) {
        hpTrail.setTarget(fraction);
    }

    /** @return fracción de la copia roja de la barra de vida (S6). */
    public float hpTrailFraction() {
        return hpTrail.fraction();
    }

    /** @return desplazamiento X de la sacudida (px; se suma a la cámara). */
    public float shakeOffsetX() {
        return shake.offsetX();
    }

    /** @return desplazamiento Y de la sacudida (px; se suma a la cámara). */
    public float shakeOffsetY() {
        return shake.offsetY();
    }

    /** @return opacidad del destello blanco actual (S1; 0 = inactivo). */
    public float flashAlpha() {
        return flash.alpha();
    }

    // ------------------------------------------------------------------
    // Dibujo (pegamento libGDX; la lógica ya está resuelta)
    // ------------------------------------------------------------------

    /**
     * Partículas y textos flotantes (S3 + A8), en espacio de mundo: se
     * dibujan tras la niebla para que se lean. Los colores por tipo son los
     * de la paleta (placeholder hasta el arte final).
     *
     * @param batch lote de la vista
     * @param whiteSprite textura blanca 1×1 de la vista
     * @param font fuente de la vista
     * @param tile tamaño de casilla en px
     * @param camX desplazamiento X de la cámara (px, ya con sacudida)
     * @param camY desplazamiento Y de la cámara (px, ya con sacudida)
     * @param worldH alto del mapa en px (para voltear Y)
     */
    public void drawWorld(SpriteBatch batch, Texture whiteSprite, BitmapFont font,
            float tile, float camX, float camY, float worldH) {
        for (int i = 0; i < particles.size(); i++) {
            if (!particles.alive(i)) {
                continue;
            }
            float s = particles.sizeTiles(i) * tile;
            float sx = particles.px(i) * tile - camX - s / 2f;
            float sy = worldH - particles.py(i) * tile - camY - s / 2f;
            Color c = particleColor(particles.kind(i));
            batch.setColor(c.r, c.g, c.b, particles.alpha(i));
            batch.draw(whiteSprite, sx, sy, s, s);
        }
        for (int i = 0; i < floating.size(); i++) {
            if (!floating.alive(i)) {
                continue;
            }
            Color c = floating.kind(i) == FloatingTexts.KIND_CRYSTAL
                    ? GameView.Palette.CRYSTAL : GameView.Palette.WHITE;
            String text = floating.text(i);
            float sx = floating.x(i) * tile - camX - text.length() * 4f;
            float sy = worldH - floating.y(i) * tile - camY;
            font.setColor(c.r, c.g, c.b, floating.alpha(i));
            font.draw(batch, text, sx, sy);
        }
    }

    /**
     * Destello blanco sobre el héroe (S1): rectángulo blanco con la opacidad
     * actual encima del sprite.
     *
     * @param centerX centro X del héroe en px de pantalla
     * @param centerY centro Y del héroe en px de pantalla
     * @param size lado del héroe en px
     */
    public void drawFlash(SpriteBatch batch, Texture whiteSprite,
            float centerX, float centerY, float size) {
        float a = flash.alpha();
        if (a <= 0.01f) {
            return;
        }
        batch.setColor(GameView.Palette.WHITE.r, GameView.Palette.WHITE.g,
                GameView.Palette.WHITE.b, a);
        batch.draw(whiteSprite, centerX - size / 2f, centerY - size / 2f, size, size);
    }

    /**
     * Viñeta roja de vida crítica (A11): cuatro bordes pulsantes. Solo se
     * dibuja por debajo del umbral ({@link Vignette#HP_THRESHOLD}); el pulso
     * imita un latido cardíaco.
     *
     * @param hpFraction fracción de vida actual ({@code hp / maxHp})
     * @param screenW ancho de ventana en px
     * @param screenH alto de ventana en px
     */
    public void drawVignette(SpriteBatch batch, Texture whiteSprite,
            float hpFraction, float screenW, float screenH) {
        float base = Vignette.alphaAt(hpFraction);
        if (base <= 0.01f) {
            return;
        }
        float pulse = Vignette.pulseAlpha(elapsed, Vignette.PULSE_PERIOD_SECONDS);
        float a = base * (0.55f + 0.45f * pulse);
        drawBorders(batch, whiteSprite, GameView.Palette.GUARD, a, VIGNETTE_BORDER_PX,
                screenW, screenH);
    }

    /**
     * Borde rojo pulsante de la cuenta final (S7): late más rápido que la
     * viñeta para marcar la urgencia.
     *
     * @param screenW ancho de ventana en px
     * @param screenH alto de ventana en px
     */
    public void drawCountdownBorder(SpriteBatch batch, Texture whiteSprite,
            float screenW, float screenH) {
        float pulse = Vignette.pulseAlpha(elapsed, Vignette.BORDER_PULSE_PERIOD_SECONDS);
        float a = 0.3f + 0.4f * pulse;
        drawBorders(batch, whiteSprite, GameView.Palette.GUARD, a, COUNTDOWN_BORDER_PX,
                screenW, screenH);
    }

    // ------------------------------------------------------------------
    // Internos
    // ------------------------------------------------------------------

    private static void drawBorders(SpriteBatch batch, Texture whiteSprite, Color color,
            float alpha, float thickness, float screenW, float screenH) {
        batch.setColor(color.r, color.g, color.b, alpha);
        batch.draw(whiteSprite, 0f, screenH - thickness, screenW, thickness);
        batch.draw(whiteSprite, 0f, 0f, screenW, thickness);
        batch.draw(whiteSprite, 0f, 0f, thickness, screenH);
        batch.draw(whiteSprite, screenW - thickness, 0f, thickness, screenH);
    }

    private static Color particleColor(int kind) {
        return switch (kind) {
            case Particles.KIND_BLOCK -> GameView.Palette.CRATE;
            case Particles.KIND_SHOT -> GameView.Palette.WHITE;
            case Particles.KIND_IMPACT -> GameView.Palette.GLOW;
            case Particles.KIND_DASH -> GameView.Palette.BONUS_CAMOUFLAGE;
            default -> GameView.Palette.TRAP;
        };
    }

    /**
     * Rebote del guardia, o {@code null} si no hay ninguno (no lo crea:
     * solo {@link #onGuardState} lo siembra). Acceso de paquete: los tests
     * inspeccionan el rebote sin dibujar.
     */
    AlertBounce bounceOf(int guardId) {
        return guardBounces.get(guardId);
    }

    // Accesos de paquete para los tests (mismo paquete): inspeccionan el
    // estado interno sin dibujar.
    ScreenShake shake() {
        return shake;
    }

    Particles particles() {
        return particles;
    }

    FloatingTexts floatingTexts() {
        return floating;
    }

    DamageFlash flash() {
        return flash;
    }

    HpBarTrail hpTrail() {
        return hpTrail;
    }
}