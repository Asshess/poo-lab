package ve.ucab.crystalheist.client;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import ve.ucab.crystalheist.combat.Trap;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.CrystalPicked;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.event.HeroDied;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.ExplosiveBarrel;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.IndestructibleWall;
import ve.ucab.crystalheist.map.MapIntegrityException;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Projectile;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Vista de la ventana de F1 (modo solo, decisión 8): pantalla de selección
 * de clase (RF-04) y render de la partida en {@code vault01}.
 *
 * <p>La simulación la corre {@link LocalSession} (un hilo, 30 Hz); esta
 * clase solo traduce el teclado a {@link InputState}, avanza la sesión,
 * dibuja el mundo con una {@link CameraController} y convierte los eventos
 * de {@code drainEvents()} en sonido. Paleta: A · Cryo del moodboard
 * (docs/visual/17), pendiente de que el arte final lo sustituya.</p>
 *
 * <p>Convención de coordenadas: el modelo usa casillas con Y hacia abajo
 * (la fila 0 del mapa es la parte superior); la vista lo voltea para el
 * eje Y ascendente de OpenGL. La cámara sigue al héroe recortada al mapa.</p>
 */
public final class GameView implements ApplicationListener {

    private static final HeroClass[] CLASES = HeroClass.values();

    private final LauncherConfig config;
    private final CameraController camera = new CameraController();
    private Texture whiteSprite;
    /**
     * Renderizador de figuras para la flecha de borde a la Zona de Escape
     * (A3, F4 fase 3): triángulo con vértices calculados (sin ambigüedad de
     * rotación de {@link SpriteBatch}). Pase separado tras {@code batch.end()}.
     */
    private ShapeRenderer shape;
    /** Epoch (ns) del pulso seno del resplandor del Núcleo (A1, F4 fase 3). */
    private final long renderEpochNano = System.nanoTime();
    /** Motor de audio dueño de {@link MainView} (F4); {@code null} = sin audio. */
    private GameAudio audio;
    private SpriteBatch batch;
    private BitmapFont font;
    /** Fuente grande del número de la cuenta final dramática (S7, F4 fase 2). */
    private BitmapFont bigFont;
    /**
     * Caja de jugos de la partida (F4 fase 2): destello, sacudida,
     * partículas, números flotantes, barra con retraso, viñeta y rebotes.
     * Solo display; se crea en {@link #startMatch} con semilla de reloj.
     */
    private MatchEffects effects;

    private LocalSession session;
    private boolean selecting = true;
    private int classCursor = 0;
    private boolean confirmWasDown;
    /**
     * Ids de proyectiles ya detectados (F4 fase 2): el nacimiento de uno
     * suena el disparo y siembra el fogonazo. El {@code World} compacta la
     * lista cada tick (removeIf), así que el conteo no basta: se usa el id.
     */
    private final Set<Integer> seenProjectiles = new HashSet<>();
    /** Último segundo pintado de la cuenta final en solo (tic-tac, S7). */
    private int lastCountdownSeg = -1;

    /**
     * @param config arranque del cliente (el nombre aparece sobre el héroe)
     */
    public GameView(LauncherConfig config) {
        this.config = config;
    }

    /** Engancha el motor de audio dueño de {@link MainView} (F4). */
    public void setAudio(GameAudio audio) {
        this.audio = audio;
    }

    /**
     * Crea los recursos gráficos (SpriteBatch, fuentes, textura blanca y
     * ShapeRenderer): todo lo que toca {@code Gdx.*} necesita el contexto, que
     * solo existe desde aquí (lección del spike F0). Arranca la música de menú
     * mientras se elige clase.
     */
    @Override
    public void create() {
        // Todo lo que toque Gdx.* se crea aqui: el contexto (GL, audio, files)
        // solo existe desde create() (lecion del spike F0).
        this.batch = new SpriteBatch();
        this.font = new BitmapFont();
        // Número grande de la cuenta final dramática (S7, F4 fase 2).
        this.bigFont = new BitmapFont();
        this.bigFont.getData().setScale(2.6f);
        Pixmap pixmap = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixmap.setColor(Color.WHITE);
        pixmap.fill();
        this.whiteSprite = new Texture(pixmap);
        pixmap.dispose();
        this.shape = new ShapeRenderer();
        if (audio != null) {
            // Música de menú mientras se elige clase; la de partida arranca
            // en startMatch() (fanfarria incluida).
            audio.playMusic(GameAudio.MusicTrack.MENU);
        }
    }

    /** La ventana es fija (768×448) y no redimensionable: nada que ajustar. */
    @Override
    public void resize(int width, int height) {
        // ventana fija (768x448); el launcher no permite redimensionar
    }

    /**
     * Un frame: limpia el fondo y, si se está eligiendo clase, pinta esa
     * pantalla; si no, avanza la sesión local con la entrada leída, procesa
     * eventos, actualiza efectos y audio ambiental, y pinta el mundo.
     */
    @Override
    public void render() {
        float dt = Gdx.graphics.getDeltaTime();
        Gdx.gl.glClearColor(Palette.BG.r, Palette.BG.g, Palette.BG.b, 1f);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);

        if (selecting) {
            renderSelection();
            return;
        }
        session.advance(dt, readInput());
        handleEvents();
        updateEffects(dt);
        updateAmbientAudio();
        renderWorld();
    }

    /** Sin acción: la ventana de escritorio no gestiona el ciclo de pausa. */
    @Override
    public void pause() {
    }

    /** Sin acción: la ventana de escritorio no gestiona el ciclo de reanudación. */
    @Override
    public void resume() {
    }

    /**
     * Libera los recursos gráficos creados en {@link #create()}. El audio es
     * dueño de {@code MainView}: se libera allí, no aquí.
     */
    @Override
    public void dispose() {
        batch.dispose();
        font.dispose();
        bigFont.dispose();
        whiteSprite.dispose();
        shape.dispose();
        // el audio (audio) es dueño MainView: se libera allí, no aquí
    }

    // ---------------------------------------------------------------------
    // Pantalla de selección de clase (RF-04)
    // ---------------------------------------------------------------------

    private void renderSelection() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.A) || Gdx.input.isKeyJustPressed(Input.Keys.LEFT)) {
            classCursor = (classCursor + CLASES.length - 1) % CLASES.length;
        }
        if (Gdx.input.isKeyJustPressed(Input.Keys.D) || Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)) {
            classCursor = (classCursor + 1) % CLASES.length;
        }
        boolean confirm = Gdx.input.isKeyPressed(Input.Keys.J) || Gdx.input.isKeyPressed(Input.Keys.ENTER);
        if (confirm && !confirmWasDown) {
            startMatch(CLASES[classCursor]);
        }
        confirmWasDown = confirm;
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            Gdx.app.exit();
        }

        float cardW = 220f;
        float cardH = 290f;
        float gap = 24f;
        float totalW = CLASES.length * cardW + (CLASES.length - 1) * gap;
        float firstX = (Gdx.graphics.getWidth() - totalW) / 2f;

        batch.begin();
        font.setColor(Palette.WHITE);
        font.draw(batch, "CRYSTAL HEIST", 0, 430);
        font.setColor(Palette.GLOW);
        font.draw(batch, "Elige tu clase", 0, 404);
        for (int i = 0; i < CLASES.length; i++) {
            HeroClass clase = CLASES[i];
            float x = firstX + i * (cardW + gap);
            float y = 60f;
            boolean cursor = (i == classCursor);
            batch.setColor(cursor ? claseColor(clase) : Palette.WALL);
            batch.draw(whiteSprite, x - 3, y - 3, cardW + 6, cardH + 6);
            batch.setColor(Palette.BG);
            batch.draw(whiteSprite, x, y, cardW, cardH);
            batch.setColor(claseColor(clase));
            batch.draw(whiteSprite, x, y + cardH - 10, cardW, 10f);
            font.setColor(Palette.WHITE);
            font.draw(batch, nombreClase(clase), x + 12, y + cardH - 34);
            font.setColor(claseColor(clase));
            font.draw(batch, abilityNombre(clase), x + 12, y + cardH - 54);
            font.setColor(Palette.WHITE);
            font.draw(batch, "HP " + clase.maxHp(), x + 12, y + cardH - 84);
            font.draw(batch, "Velocidad " + String.format("%.1f", clase.baseSpeed()), x + 12, y + cardH - 100);
            font.draw(batch, "Danio " + clase.primaryDamage(), x + 12, y + cardH - 116);
            font.draw(batch, "Cadencia " + clase.fireRate() + "/s", x + 12, y + cardH - 132);
            font.draw(batch, "Habilidad: " + clase.abilityCooldownSeconds() + " s", x + 12, y + cardH - 158);
        }
        font.setColor(Palette.GLOW);
        font.draw(batch, "A / D: elegir   J o ENTER: confirmar   ESC: salir", 0, 28);
        batch.end();
    }

    private void startMatch(HeroClass clase) {
        // vault01 está verificado (F0); si no carga, es un error de empaquetado
        WorldMap map;
        try {
            map = MapLoader.load(Gdx.files.internal("maps/vault01.txt").reader());
        } catch (MapIntegrityException e) {
            throw new IllegalStateException("no se pudo cargar vault01.txt", e);
        }
        long seed = 12345L; // semilla fija de F1 (determinismo, regla de oro 4)
        session = new LocalSession(clase, config.name(), map, seed);
        // Caja de jugos nueva (F4 fase 2): semilla de reloj (el ruido de
        // sacudidas y partículas no necesita ser determinista entre partidas,
        // sí ser inyectado — regla de oro 4).
        effects = new MatchEffects(System.nanoTime());
        seenProjectiles.clear();
        lastCountdownSeg = -1;
        selecting = false;
        if (audio != null) {
            audio.playMusic(GameAudio.MusicTrack.MATCH);
            audio.playUi(SfxMap.UiCue.MATCH_START);
        }
    }

    // ---------------------------------------------------------------------
    // Partida
    // ---------------------------------------------------------------------

    private InputState readInput() {
        float moveX = 0f;
        float moveY = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.A) || Gdx.input.isKeyPressed(Input.Keys.LEFT)) {
            moveX -= 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.D) || Gdx.input.isKeyPressed(Input.Keys.RIGHT)) {
            moveX += 1f;
        }
        if (Gdx.input.isKeyPressed(Input.Keys.W) || Gdx.input.isKeyPressed(Input.Keys.UP)) {
            moveY -= 1f; // arriba en pantalla = fila menor (el eje Y del modelo va hacia abajo)
        }
        if (Gdx.input.isKeyPressed(Input.Keys.S) || Gdx.input.isKeyPressed(Input.Keys.DOWN)) {
            moveY += 1f;
        }
        return new InputState(moveX, moveY,
                Gdx.input.isKeyPressed(Input.Keys.J),
                Gdx.input.isKeyPressed(Input.Keys.K),
                Gdx.input.isKeyPressed(Input.Keys.ESCAPE));
    }

    /** Convierte los eventos del mundo en sonido y efectos visuales (F4). */
    private void handleEvents() {
        // carried se lee tras el tick: la recogida ya sumó (pitch S8 refleja
        // el inventario nuevo)
        int carried = session.hero().crystalCount();
        for (GameEvent event : session.drainEvents()) {
            if (audio != null) {
                audio.playDomain(event, carried);
            }
            if (effects != null) {
                efectoDeEvento(event);
            }
        }
        // El disparo no emite evento: se detecta por el nacimiento de un
        // proyectil id nuevo (la cadencia puede rechazar un J sostenido y la
        // lista se compacta cada tick): sonido + fogonazo (S3).
        for (Projectile p : session.world().projectiles()) {
            if (p.isAlive() && seenProjectiles.add(p.id())) {
                if (audio != null) {
                    audio.playNamed("shoot");
                }
                if (effects != null) {
                    Vec2 dir = p.velocity().normalized();
                    effects.onShot(p.position().x(), p.position().y(), dir.x(), dir.y());
                }
            }
        }
    }

    /**
     * Mapea los eventos de dominio a efectos visuales (F4 fase 2; solo
     * display: el daño, la muerte y la recogida los decidió el {@code World}).
     * En modo solo hay un héroe ({@link LocalSession#LOCAL_HERO_ID}), así
     * que todo evento de héroe es local.
     *
     * @param event evento del mundo ya sonado por {@link SfxMap}
     */
    private void efectoDeEvento(GameEvent event) {
        Hero hero = session.hero();
        float hx = hero.position().x();
        float hy = hero.position().y();
        boolean local = hero.id() == LocalSession.LOCAL_HERO_ID;
        switch (event) {
            case HeroDamaged d -> effects.onHeroDamaged(hx, hy, d.damage(), local);
            case HeroDied d -> effects.onHeroDied(hx, hy, local);
            case BlockDestroyed b -> effects.onBlockDestroyed(b.col(), b.row());
            case TrapExploded t -> effects.onTrapExploded(t.col(), t.row());
            case CrystalPicked c -> {
                if (c.heroId() == LocalSession.LOCAL_HERO_ID) {
                    effects.onCrystalPicked(hx, hy);
                }
            }
            default -> { /* el resto los cubre el sonido de SfxMap */ }
        }
    }

    /**
     * Envece la caja de jugos y la alimenta (F4 fase 2): objetivo de la
     * barra con retraso (S6), tic-tac de la cuenta final (S7) y latido de
     * vida crítica (A11). Solo display. El rebote de guardia (S9) no se
     * alimenta aquí: el modo solo no spawna guardias (decisión de F3 fase
     * 3 — mapa de práctica); lo lleva {@link OnlineView}.
     *
     * @param dt segundos desde el último fotograma
     */
    private void updateEffects(float dt) {
        if (effects == null) {
            return;
        }
        effects.update(dt);
        Hero hero = session.hero();
        float frac = hero.maxHp() > 0 ? hero.hp() / (float) hero.maxHp() : 0f;
        effects.setHpTarget(hero.isDead() ? 0f : frac);
        // Tic-tac de la cuenta final (S7): una vez por segundo pintado, igual
        // que el banner de OnlineView. En solo el líder siempre es el héroe.
        var victory = session.world().victory();
        if (victory.isCountdownActive() && victory.countdownSecondsLeft() > 0f) {
            int seg = (int) Math.ceil(victory.countdownSecondsLeft());
            if (seg != lastCountdownSeg) {
                lastCountdownSeg = seg;
                if (audio != null) {
                    audio.playUi(SfxMap.UiCue.TICK);
                }
            }
        } else {
            lastCountdownSeg = -1;
        }
        if (audio != null) {
            audio.updateHeartbeat(!hero.isDead() && frac < Vignette.HP_THRESHOLD);
        }
    }

    /**
     * Sonidos ambiente por proximidad (F4): zumbido del Núcleo y persecución
     * de guardias cercana. Solo display: el servidor no los conoce (los
     * radio viven en {@link GameAudio}, como las de {@link FogOfWar}).
     */
    private void updateAmbientAudio() {
        if (audio == null) {
            return;
        }
        Hero hero = session.hero();
        Vec2 core = session.map().core();
        boolean nearCore = Math.hypot(hero.position().x() - core.x(),
                hero.position().y() - core.y()) < GameAudio.CORE_HUM_RADIUS_TILES;
        boolean chaseNear = false;
        for (Guard g : session.world().guards()) {
            if (g.stateType() == GuardStateType.CHASE
                    && Math.hypot(g.position().x() - hero.position().x(),
                            g.position().y() - hero.position().y())
                            < GameAudio.CHASE_LOOP_RADIUS_TILES) {
                chaseNear = true;
                break;
            }
        }
        audio.updateAmbient(nearCore, chaseNear);
    }

    private void renderWorld() {
        Hero hero = session.hero();
        var map = session.map();
        int tile = GameConfig.TILE_SIZE;
        float worldW = map.width() * tile;
        float worldH = map.height() * tile;
        float heroScreenX = hero.position().x() * tile;
        float heroScreenY = worldH - hero.position().y() * tile;
        camera.follow(heroScreenX, heroScreenY, worldW, worldH,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        // Sacudida de cámara (S2, F4 fase 2): offset decreciente por trauma²;
        // solo display, la simulación no lo conoce.
        float camX = camera.x() + effects.shakeOffsetX();
        float camY = camera.y() + effects.shakeOffsetY();
        int coreCol = (int) map.core().x();
        int coreRow = (int) map.core().y();
        List<Vec2> guardSpawns = map.guardSpawns();

        batch.begin();
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                Tile tileObj = session.world().tileAt(col, row);
                float sx = col * tile - camX;
                float sy = worldH - (row + 1) * tile - camY;
                if (sx < -tile || sx > Gdx.graphics.getWidth()
                        || sy < -tile || sy > Gdx.graphics.getHeight()) {
                    continue;
                }
                Color color;
                if (tileObj instanceof IndestructibleWall) {
                    color = Palette.WALL;
                } else if (tileObj instanceof DestructibleBlock) {
                    color = Palette.CRATE;
                } else if (tileObj instanceof ExplosiveBarrel) {
                    // barril explosivo (F4 M6): rojo óxido + banda oscura
                    color = Palette.BARREL;
                } else if (tileObj instanceof ArtificialWall) {
                    color = claseColor(HeroClass.SABOTEUR);
                } else {
                    // piso: damero + marcas del Núcleo, guardias y zonas
                    color = ((col + row) & 1) == 0 ? Palette.FLOOR_A : Palette.FLOOR_B;
                    if (col == coreCol && row == coreRow) {
                        color = Palette.CRYSTAL;
                    } else if (esSpawnDeGuardia(guardSpawns, col, row)) {
                        color = Palette.GUARD;
                    }
                }
                batch.setColor(color);
                batch.draw(whiteSprite, sx, sy, tile, tile);
                // borde superior de los muros (un tono mas claro)
                if (tileObj instanceof IndestructibleWall || tileObj instanceof ArtificialWall) {
                    batch.setColor(Palette.WALL_TOP);
                    batch.draw(whiteSprite, sx, sy + tile - 5, tile, 5);
                }
                // banda del barril (F4 M6): placeholder del arte final
                if (tileObj instanceof ExplosiveBarrel) {
                    batch.setColor(Palette.BLACK);
                    batch.draw(whiteSprite, sx, sy + tile / 2f - 1.5f, tile, 3f);
                }
            }
        }
        // zonas de escape: tinte sobre el piso (F1: sin puntuacion, solo marca)
        for (int player = 1; player <= 3; player++) {
            for (Vec2 cell : map.zoneCells(player)) {
                float sx = cell.x() * tile - camX;
                float sy = worldH - (cell.y() + 1) * tile - camY;
                batch.setColor(Palette.ZONE);
                batch.draw(whiteSprite, sx, sy, tile, tile);
            }
        }
        // proyectiles
        batch.setColor(Palette.WHITE);
        for (Projectile p : session.world().projectiles()) {
            if (!p.isAlive()) {
                continue;
            }
            float px = p.position().x() * tile - camX - 3f;
            float py = worldH - p.position().y() * tile - camY - 3f;
            batch.draw(whiteSprite, px, py, 6f, 6f);
        }
        // cristales (F3 fase 1): sueltos en el mapa; los que lleva el héroe
        // local lo siguen (el servidor los reubica) y flotan sobre su cabeza
        float crystalSize = tile * 0.3f;
        for (Crystal crystal : session.world().crystals()) {
            boolean carried = crystal.carrierId() >= 0;
            float cx = crystal.position().x() * tile - camX;
            float cy = worldH - crystal.position().y() * tile - camY;
            float size = carried ? crystalSize * 0.7f : crystalSize;
            float lift = carried ? tile * 0.45f : 0f;
            // borde oscuro: la casilla del Núcleo ya se pinta CRYSTAL y el
            // cristal necesita destacar sobre ella (arte final: F4)
            batch.setColor(Palette.BLACK);
            batch.draw(whiteSprite, cx - size / 2f - 2f, cy - size / 2f + lift - 2f,
                    size + 4f, size + 4f);
            batch.setColor(Palette.CRYSTAL.r, Palette.CRYSTAL.g, Palette.CRYSTAL.b,
                    carried ? 0.75f : 1f);
            batch.draw(whiteSprite, cx - size / 2f, cy - size / 2f + lift, size, size);
        }
        // bonus sueltos (F3 fase 4, RF-18): un color por tipo (arte final:
        // F4 / equipo). Están quietos donde cayó el bloque, como las trampas.
        float bonusSize = tile * 0.34f;
        for (Bonus bonus : session.world().bonuses()) {
            float bx = bonus.position().x() * tile - camX;
            float by = worldH - bonus.position().y() * tile - camY;
            batch.setColor(Palette.BLACK);
            batch.draw(whiteSprite, bx - bonusSize / 2f - 2f, by - bonusSize / 2f - 2f,
                    bonusSize + 4f, bonusSize + 4f);
            batch.setColor(bonusColor(bonus.typeCode()));
            batch.draw(whiteSprite, bx - bonusSize / 2f, by - bonusSize / 2f,
                    bonusSize, bonusSize);
        }
        // trampas activas (F3 fase 3, RF-14): en el modo solo no había
        // referencia de red que leer, se dibujan del mundo (F4 fase 5: el
        // modo solo las veía aparecer y explotar sin marca).
        float trapSize = tile * 0.34f;
        for (Trap trap : session.world().traps()) {
            float tx = (trap.col() + 0.5f) * tile - camX;
            float ty = worldH - (trap.row() + 0.5f) * tile - camY;
            batch.setColor(Palette.BLACK);
            batch.draw(whiteSprite, tx - trapSize / 2f - 2f, ty - trapSize / 2f - 2f,
                    trapSize + 4f, trapSize + 4f);
            batch.setColor(Palette.TRAP);
            batch.draw(whiteSprite, tx - trapSize / 2f, ty - trapSize / 2f,
                    trapSize, trapSize);
        }
        // halo de brillo del botín (RF-13): crece con los cristales cargados.
        // Con camuflaje (RF-20) no hay halo: el héroe queda oculto.
        int carriedCount = hero.crystalCount();
        if (carriedCount > 0 && !hero.isCamouflaged()) {
            float glow = hero.glowRadius() * tile;
            batch.setColor(Palette.GLOW.r, Palette.GLOW.g, Palette.GLOW.b, 0.35f);
            batch.draw(whiteSprite, heroScreenX - camX - glow / 2f,
                    heroScreenY - camY - glow / 2f, glow, glow);
        }
        // héroe local: cuadrado de 0.6 celda con el color de su clase
        // (translúcido mientras espera el respawn, RF-17, y con camuflaje,
        // RF-20: la «niebla» es el oscurecimiento simple — decisión 10)
        float heroSize = tile * 0.6f;
        Color colorClase = claseColor(hero.heroClass());
        float alpha = hero.isDead() ? 0.4f : (hero.isCamouflaged() ? 0.35f : 1f);
        batch.setColor(colorClase.r, colorClase.g, colorClase.b, alpha);
        batch.draw(whiteSprite, heroScreenX - camX - heroSize / 2f, heroScreenY - camY - heroSize / 2f,
                heroSize, heroSize);
        // escudo del Tanque: borde alrededor del héroe
        if (hero.shield() != null && hero.shield().isActive()) {
            batch.setColor(Palette.GLOW);
            batch.draw(whiteSprite, heroScreenX - camX - heroSize / 2f - 4f,
                    heroScreenY - camY - heroSize / 2f - 4f, heroSize + 8f, heroSize + 8f);
        }
        // destello blanco de daño (S1, F4 fase 2): encima del héroe, 80 ms
        effects.drawFlash(batch, whiteSprite, heroScreenX - camX, heroScreenY - camY,
                heroSize);
        font.setColor(Palette.WHITE);
        font.draw(batch, hero.name(), heroScreenX - camX - 10, heroScreenY - camY + heroSize / 2f + 12);
        // indicadores de efectos (F3 fase 6, diferidos de la fase 4): en el
        // modo solo el héroe local ya expone los efectos como booleanos
        dibujarEfectos(heroScreenX - camX, heroScreenY - camY, heroSize,
                HeroEffects.of(hero.isCamouflaged(), hero.isBoosterActive(),
                        hero.isSupercharged()));
        // Niebla de guerra con luces (A1, F4 fase 3): la rampa base por
        // distancia al héroe (decisión 10) + agujeros de luz del Núcleo
        // (resplandor con seno) y de los cristales sueltos. En solo no hay
        // rivales: el héroe es el centro de la niebla (no abre agujero).
        // Solo display; el servidor no lo conoce.
        List<FogOfWar.Light> luces = new ArrayList<>();
        float elapsedSeg = (System.nanoTime() - renderEpochNano) / 1_000_000_000f;
        luces.add(new FogOfWar.Light(coreCol + 0.5f, coreRow + 0.5f,
                FogOfWar.coreLightRadius(elapsedSeg)));
        for (Crystal crystal : session.world().crystals()) {
            if (crystal.carrierId() >= 0) {
                continue; // los que lleva un héroe no son fuente propia
            }
            luces.add(new FogOfWar.Light(crystal.position().x(), crystal.position().y(),
                    FogOfWar.CRYSTAL_LIGHT_RADIUS));
        }
        dibujarNiebla(hero.position().x(), hero.position().y(), tile,
                map.width(), map.height(), worldH, camX, camY, luces);
        // partículas y números flotantes (S3 + A8, F4 fase 2): tras la niebla
        // para que se lean; espacio de mundo (siguen a la cámara con sacudida)
        effects.drawWorld(batch, whiteSprite, font, tile, camX, camY, worldH);
        // viñeta roja de vida crítica (A11, F4 fase 2): espacio de pantalla,
        // no se oscurece con la niebla; muerta, no hay latido que marcar
        if (!hero.isDead()) {
            effects.drawVignette(batch, whiteSprite, hero.hp() / (float) hero.maxHp(),
                    Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        }

        // HUD (espacio de pantalla, sin cámara)
        float hudY = Gdx.graphics.getHeight() - 16;
        font.setColor(claseColor(hero.heroClass()));
        font.draw(batch, hero.name() + " (" + nombreClase(hero.heroClass()) + ")", 8, hudY);
        int hp = hero.hp();
        int maxHp = hero.maxHp();
        float barW = 160f;
        batch.setColor(Palette.BLACK);
        batch.draw(whiteSprite, 8, hudY - 12, barW, 8);
        // copia roja con retraso (S6, F4 fase 2): se queda atrás cuando baja
        // la vida y la alcanza después; debajo de la barra principal
        batch.setColor(Palette.GUARD);
        batch.draw(whiteSprite, 8, hudY - 12, barW * effects.hpTrailFraction(), 8);
        batch.setColor(hp > maxHp / 3f ? Palette.FLOOR_A : Palette.GUARD);
        batch.draw(whiteSprite, 8, hudY - 12, barW * hp / (float) maxHp, 8);
        var cd = hero.abilityCooldown();
        float remaining = cd.remainingAt(session.world().now());
        batch.setColor(Palette.BLACK);
        batch.draw(whiteSprite, 8, hudY - 26, barW, 8);
        batch.setColor(remaining <= 0f ? claseColor(hero.heroClass()) : Palette.WALL_TOP);
        float filled = cd.durationSeconds() > 0f
                ? (1f - remaining / cd.durationSeconds()) : 1f;
        batch.draw(whiteSprite, 8, hudY - 26, barW * filled, 8);
        font.setColor(Palette.WHITE);
        font.draw(batch, remaining <= 0f ? "K listo" : String.format("K %.1f s", remaining),
                8 + barW + 8, hudY - 26);
        font.setColor(Palette.CRYSTAL);
        font.draw(batch, "Cristales: " + hero.crystalCount(), 8, hudY - 40);
        // WHITE y no ZONE: el teal de la zona (#2c4a5e) sobre el fondo oscuro
        // del HUD era casi ilegible (descubierto en el recorrido vivo de la
        // fase 2 con OnlineView). Un puntaje debe leerse en ambos modos.
        font.setColor(Palette.WHITE);
        font.draw(batch, "Depositados: " + hero.depositedCount(), 8, hudY - 54);
        if (hero.isDead()) {
            // cuenta de respawn (RF-17): en solo no hay guardias todavía
            // (fase 3), pero el mundo ya puede matar al héroe
            int seconds = (int) Math.ceil(hero.respawnSecondsLeft());
            font.setColor(Palette.GUARD);
            font.draw(batch, "Respawn en " + seconds + " s", 8, hudY - 68);
        }
        // minimapa (A2, F4 fase 3): espacio de pantalla, bajo los banners
        dibujarMinimap(hero, map);

        // Cuenta final dramática (S7, F4 fase 2): borde rojo pulsante +
        // número grande + tic-tac (en updateEffects). En solo el líder de la
        // cuenta siempre es el héroe local (un solo jugador); la cuenta y la
        // súbita las lleva ExtractionVictory (el servidor manda en online).
        var victory = session.world().victory();
        int w = Gdx.graphics.getWidth();
        int h = Gdx.graphics.getHeight();
        if (victory.isCountdownActive() && victory.countdownSecondsLeft() > 0f) {
            effects.drawCountdownBorder(batch, whiteSprite, w, h);
            dibujarCuentaGrande((int) Math.ceil(victory.countdownSecondsLeft()),
                    "¡" + hero.name() + " debe conservar!", w, h);
        } else if (victory.isInSuddenDeath() && victory.suddenDeathSecondsLeft() > 0f) {
            effects.drawCountdownBorder(batch, whiteSprite, w, h);
            dibujarCuentaGrande((int) Math.ceil(victory.suddenDeathSecondsLeft()),
                    "¡MUERTE SÚBITA!", w, h);
        }

        if (session.isPaused()) {
            renderPauseOverlay();
        }
        batch.end();
        // flecha de borde a la Zona de Escape (A3, F4 fase 3): pase
        // ShapeRenderer separado (tras batch.end() para no mezclar shaders);
        // en pausa no se dibuja.
        dibujarFlechaZona(hero, map, tile, worldH, camX, camY);
    }

    /**
     * Número grande y etiqueta de la cuenta final (S7, F4 fase 2): el número
     * con {@code bigFont} (2.6×) centrado y la etiqueta debajo. Solo display:
     * el restante lo lleva {@code ExtractionVictory} (o el reloj local del
     * banner en {@link OnlineView}).
     *
     * @param segundos segundos restantes (entero hacia arriba)
     * @param etiqueta texto de contexto («¡NOMBRE debe conservar!»)
     * @param w ancho de ventana en px
     * @param h alto de ventana en px
     */
    private void dibujarCuentaGrande(int segundos, String etiqueta, float w, float h) {
        String numero = String.valueOf(segundos);
        bigFont.setColor(Palette.GUARD);
        bigFont.draw(batch, numero, w / 2f - numero.length() * 11f, h / 2f + 16f);
        font.setColor(Palette.GUARD);
        font.draw(batch, etiqueta, w / 2f - etiqueta.length() * 4f, h / 2f - 8f);
    }

    /**
     * Niebla de guerra con luces (F3 fase 6, decisión 10 de {@code
     * PROMPT-F3.md}; luces A1 de F4 fase 3): oscurecimiento por casilla
     * según la distancia al héroe local ({@link FogOfWar#alphaAt(float)}),
     * al que restan los agujeros de luz de {@code lights} (Núcleo y
     * cristales sueltos). Igual que en {@link OnlineView}. Solo display: el
     * servidor no lo conoce.
     *
     * @param heroX  columna del héroe local (unidades de casilla)
     * @param heroY  fila del héroe local (unidades de casilla)
     * @param tile   tamaño de casilla en píxeles
     * @param cols   columnas del mapa
     * @param rows   filas del mapa
     * @param worldH alto del mapa en píxeles (para voltear Y)
     * @param camX   desplazamiento X de la cámara en píxeles
     * @param camY   desplazamiento Y de la cámara en píxeles
     * @param lights fuentes de luz del fotograma (agujeros en la niebla)
     */
    private void dibujarNiebla(float heroX, float heroY, int tile, int cols, int rows,
            float worldH, float camX, float camY, List<FogOfWar.Light> lights) {
        int screenW = Gdx.graphics.getWidth();
        int screenH = Gdx.graphics.getHeight();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                float dx = col + 0.5f - heroX;
                float dy = row + 0.5f - heroY;
                float alpha = FogOfWar.alphaAt((float) Math.sqrt(dx * dx + dy * dy),
                        col + 0.5f, row + 0.5f, lights);
                if (alpha <= 0.01f) {
                    continue; // dentro del radio completo: se ve todo
                }
                float sx = col * tile - camX;
                float sy = worldH - (row + 1) * tile - camY;
                if (sx < -tile || sx > screenW || sy < -tile || sy > screenH) {
                    continue;
                }
                batch.setColor(Palette.BLACK.r, Palette.BLACK.g, Palette.BLACK.b, alpha);
                batch.draw(whiteSprite, sx, sy, tile, tile);
            }
        }
    }

    /**
     * Minimapa (A2, F4 fase 3): cuadro pequeño en la esquina inferior derecha
     * con las tres zonas de escape, el Núcleo, los cristales sueltos y el
     * héroe local (en solo no hay rivales). Espacio de pantalla (batch, bajo
     * los banners); solo display a partir del mundo local.
     *
     * @param hero héroe local
     * @param map  mapa de la partida
     */
    private void dibujarMinimap(Hero hero, WorldMap map) {
        int cols = map.width();
        int rows = map.height();
        int screenW = Gdx.graphics.getWidth();
        float boxW = Minimap.WIDTH_PX;
        float boxH = Minimap.height(cols, rows);
        float bx = Minimap.left(screenW);
        float by = Minimap.bottom();
        // fondo translúcido + borde blanco
        batch.setColor(Palette.BLACK.r, Palette.BLACK.g, Palette.BLACK.b, 0.55f);
        batch.draw(whiteSprite, bx, by, boxW, boxH);
        batch.setColor(Palette.WHITE);
        batch.draw(whiteSprite, bx, by, boxW, 2f);
        batch.draw(whiteSprite, bx, by + boxH - 2f, boxW, 2f);
        batch.draw(whiteSprite, bx, by, 2f, boxH);
        batch.draw(whiteSprite, bx + boxW - 2f, by, 2f, boxH);
        float dot = Minimap.DOT_PX;
        // zonas de escape (las tres): cada celda en ZONE
        for (int player = 1; player <= 3; player++) {
            for (Vec2 cell : map.zoneCells(player)) {
                batch.setColor(Palette.ZONE);
                batch.draw(whiteSprite,
                        bx + Minimap.px(cell.x() + 0.5f, cols) - dot / 2f,
                        by + Minimap.py(cell.y() + 0.5f, rows, boxH) - dot / 2f, dot, dot);
            }
        }
        // Núcleo: resplandor GLOW, un punto más grande que los cristales
        batch.setColor(Palette.GLOW);
        float coreDot = dot * 1.5f;
        batch.draw(whiteSprite,
                bx + Minimap.px(map.core().x() + 0.5f, cols) - coreDot / 2f,
                by + Minimap.py(map.core().y() + 0.5f, rows, boxH) - coreDot / 2f,
                coreDot, coreDot);
        // cristales sueltos (los que lleva el héroe van con él, no se pintan)
        batch.setColor(Palette.CRYSTAL);
        for (Crystal crystal : session.world().crystals()) {
            if (crystal.carrierId() >= 0) {
                continue;
            }
            batch.draw(whiteSprite,
                    bx + Minimap.px(crystal.position().x(), cols) - dot / 2f,
                    by + Minimap.py(crystal.position().y(), rows, boxH) - dot / 2f, dot, dot);
        }
        // yo (siempre): punto blanco un poco más grande
        batch.setColor(Palette.WHITE);
        float selfDot = dot * 1.3f;
        batch.draw(whiteSprite,
                bx + Minimap.px(hero.position().x(), cols) - selfDot / 2f,
                by + Minimap.py(hero.position().y(), rows, boxH) - selfDot / 2f, selfDot, selfDot);
    }

    /**
     * Flecha de borde a la Zona de Escape del héroe local (A3, F4 fase 3):
     * cuando la zona queda fuera de pantalla, un triángulo en el borde señala
     * la dirección ({@link EdgeArrow}); la lógica la comparte M4 (fase 7).
     * Pase {@link ShapeRenderer} separado (tras {@code batch.end()} para no
     * mezclar shaders en el mismo fotograma); en pausa no se dibuja.
     *
     * @param hero   héroe local
     * @param map    mapa de la partida
     * @param tile   tamaño de casilla en píxeles
     * @param worldH alto del mapa en píxeles (para voltear Y)
     * @param camX   desplazamiento X de la cámara en píxeles
     * @param camY   desplazamiento Y de la cámara en píxeles
     */
    private void dibujarFlechaZona(Hero hero, WorldMap map, int tile,
            float worldH, float camX, float camY) {
        if (session.isPaused()) {
            return;
        }
        Integer player = session.world().playerIndexOf(hero.id());
        List<Vec2> zona = map.zoneCells(player == null ? 1 : player);
        if (zona == null || zona.isEmpty()) {
            return;
        }
        // centro de la zona propia (promedio de sus celdas, en casillas)
        float sumX = 0f;
        float sumY = 0f;
        for (Vec2 cell : zona) {
            sumX += cell.x() + 0.5f;
            sumY += cell.y() + 0.5f;
        }
        float zoneWorldX = sumX / zona.size();
        float zoneWorldY = sumY / zona.size();
        // mundo → pantalla (la misma transformación que las entidades)
        float zoneScreenX = zoneWorldX * tile - camX;
        float zoneScreenY = worldH - zoneWorldY * tile - camY;
        float heroScreenX = hero.position().x() * tile - camX;
        float heroScreenY = worldH - hero.position().y() * tile - camY;
        EdgeArrow.Placement p = EdgeArrow.forTarget(heroScreenX, heroScreenY,
                zoneScreenX, zoneScreenY,
                Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), 28f);
        if (!p.visible()) {
            return;
        }
        // triángulo (punta + dos alas) apuntando a p.angleDeg() en Y-up
        double rad = Math.toRadians(p.angleDeg());
        double dirX = Math.cos(rad);
        double dirY = Math.sin(rad);
        double perX = -dirY;
        double perY = dirX;
        float size = 12f;
        float tipX = p.x() + (float) dirX * size;
        float tipY = p.y() + (float) dirY * size;
        float baseX = p.x() - (float) dirX * size * 0.6f;
        float baseY = p.y() - (float) dirY * size * 0.6f;
        float wing = size * 0.7f;
        shape.setProjectionMatrix(batch.getProjectionMatrix());
        shape.begin(ShapeRenderer.ShapeType.Filled);
        Color arrowColor = Palette.WHITE;
        shape.setColor(arrowColor.r, arrowColor.g, arrowColor.b, 0.9f);
        shape.triangle(tipX, tipY,
                baseX + (float) perX * wing, baseY + (float) perY * wing,
                baseX - (float) perX * wing, baseY - (float) perY * wing);
        shape.end();
    }

    /**
     * Puntos de los efectos de bonus activos (F3 fase 6, diferidos de la
     * fase 4): sobre la cabeza del héroe, encima del nombre; mismo orden y
     * colores que en {@link OnlineView}.
     *
     * @param hx       centro X del héroe en píxeles de pantalla
     * @param hy       centro Y del héroe en píxeles de pantalla
     * @param heroSize lado del héroe en píxeles (para separar del nombre)
     * @param efectos  índices activos de {@link HeroEffects}
     */
    private void dibujarEfectos(float hx, float hy, float heroSize, int[] efectos) {
        for (int i = 0; i < efectos.length; i++) {
            Color c = switch (efectos[i]) {
                case HeroEffects.BOOSTER -> Palette.BONUS_BOOSTER;
                case HeroEffects.SUPERCHARGER -> Palette.BONUS_SUPERCHARGER;
                default -> Palette.BONUS_CAMOUFLAGE;
            };
            batch.setColor(c);
            batch.draw(whiteSprite, hx - 9f + i * 8f, hy + heroSize / 2f + 26f, 6f, 6f);
        }
    }

    private void renderPauseOverlay() {
        batch.setColor(0f, 0f, 0f, 0.7f);
        batch.draw(whiteSprite, 0f, 0f, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        int w = Gdx.graphics.getWidth();
        font.setColor(Palette.WHITE);
        font.draw(batch, "PAUSA", w / 2f - 22, Gdx.graphics.getHeight() - 300);
        font.setColor(Palette.GLOW);
        String[] lineas = {
            "WASD / flechas  mover",
            "J  disparar",
            "K  habilidad",
            "Esc  reanudar",
        };
        int y = Gdx.graphics.getHeight() - 330;
        for (String linea : lineas) {
            font.draw(batch, linea, w / 2f - 60, y);
            y -= 18;
        }
        font.setColor(Palette.WHITE);
        font.draw(batch, "Pulsa ESC para reanudar", w / 2f - 70, y - 8);
    }

    private static boolean esSpawnDeGuardia(List<Vec2> guardSpawns, int col, int row) {
        for (Vec2 g : guardSpawns) {
            if (g.x() == col && g.y() == row) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------------
    // Texto de las clases
    // ---------------------------------------------------------------------

    private static String nombreClase(HeroClass clase) {
        return switch (clase) {
            case SHOOTER -> "Tirador";
            case TANK -> "Tanque";
            case SABOTEUR -> "Saboteador";
        };
    }

    private static String abilityNombre(HeroClass clase) {
        return switch (clase) {
            case SHOOTER -> "Disparo perforante";
            case TANK -> "Escudo y embestida";
            case SABOTEUR -> "Muro artificial";
        };
    }

    /** Color de la clase (lo reutiliza {@link OnlineView} para el muro artificial). */
    public static Color claseColor(HeroClass clase) {
        return switch (clase) {
            case SHOOTER -> Palette.SHOOTER;
            case TANK -> Palette.TANK;
            case SABOTEUR -> Palette.SABOTEUR;
        };
    }

    /**
     * Color del bonus según su código de tipo ({@code 0..3}, ver {@link
     * ve.ucab.crystalheist.item.Bonus}). Lo usan {@link GameView} (modo
     * solo) y {@link OnlineView} (modo online): un solo criterio de dibujo
     * para los cuatro subtipos.
     */
    public static Color bonusColor(int typeCode) {
        return switch (typeCode) {
            case Bonus.CODE_HEALTH -> Palette.BONUS_HEALTH;
            case Bonus.CODE_BOOSTER -> Palette.BONUS_BOOSTER;
            case Bonus.CODE_SUPERCHARGER -> Palette.BONUS_SUPERCHARGER;
            case Bonus.CODE_CAMOUFLAGE -> Palette.BONUS_CAMOUFLAGE;
            default -> Palette.WHITE;
        };
    }

    /**
     * Paleta A · Cryo del moodboard (docs/visual/17-moodboard-visual.html):
     * temporal para F1; el arte final la sustituirá.
     */
    static final class Palette {

        private Palette() {
        }

        static final Color BG = Color.valueOf("#0a0e14");
        static final Color FLOOR_A = Color.valueOf("#223047");
        static final Color FLOOR_B = Color.valueOf("#1c2940");
        static final Color WALL = Color.valueOf("#2c3e57");
        static final Color WALL_TOP = Color.valueOf("#3d5474");
        static final Color CRATE = Color.valueOf("#7a5c3e");
        /**
         * Barril explosivo (F4 M6, doc 16 §M6): rojo óxido, distinto del
         * CRATE marrón y del TANK naranja. Placeholder hasta el arte final.
         */
        static final Color BARREL = Color.valueOf("#c2452d");
        static final Color CRYSTAL = Color.valueOf("#46e0ff");
        static final Color GLOW = Color.valueOf("#a8f3ff");
        static final Color GUARD = Color.valueOf("#ff4d5e");
        /**
         * Sabueso (F4 M7, doc 16 §M7): violeta — «el que huele»—, distinto
         * del GUARD rojo. Placeholder hasta el arte final.
         */
        static final Color SABUESO = Color.valueOf("#c44dff");
        /** Trampa del Saboteador (F3 fase 3): ámbar, distingue de GUARD y CRYSTAL. */
        static final Color TRAP = Color.valueOf("#ffc93d");
        // Bonus (F3 fase 4, RF-18/19): un color por tipo. Placeholders del
        // equipo de IA hasta el arte final (CREDITS.md / fase F4).
        /** Poción de Salud: verde. */
        static final Color BONUS_HEALTH = Color.valueOf("#52e07c");
        /** Propulsor: amarillo (distinto del ámbar de TRAP por el canal azul). */
        static final Color BONUS_BOOSTER = Color.valueOf("#f5e663");
        /** Supercargador: magenta. */
        static final Color BONUS_SUPERCHARGER = Color.valueOf("#ff7ad9");
        /** Camuflaje: gris pálido «sigilo», claro sobre el piso oscuro. */
        static final Color BONUS_CAMOUFLAGE = Color.valueOf("#9fb8cc");
        static final Color WHITE = Color.valueOf("#e8f4ff");
        static final Color BLACK = Color.valueOf("#05070a");
        static final Color ZONE = Color.valueOf("#2c4a5e");
        static final Color SHOOTER = Color.valueOf("#46e0ff");
        static final Color TANK = Color.valueOf("#ff9a3d");
        static final Color SABOTEUR = Color.valueOf("#b07cff");
    }
}
