package ve.ucab.crystalheist.client;

import java.util.List;
import java.util.Random;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Sesión de juego del modo solo de F1 (decisión 8 de
 * {@code docs/PROMPT-F1.md}): corre el {@link World} a 30 Hz fijo con
 * acumulador sobre el delta del render (esqueleto de {@code docs/plan/04}
 * §3, adaptado al caso de un solo hilo).
 *
 * <p><b>Un proceso, un hilo:</b> la llama {@link #advance} desde el render
 * de libGDX; no hay hilos, ni {@code synchronized}, ni locks. El input llega
 * como {@link InputState} puro y los eventos salen por
 * {@link #drainEvents()}, de modo que esta clase se prueba con JUnit
 * sin GL.</p>
 *
 * <p>Las pulsaciones a arista (K y Esc) se detectan aquí comparando con el
 * fotograma anterior: la vista pasa "mantenido pulsado" y una pulsación no
 * dispara dos veces aunque el tick tarde. La pausa (Esc) congela el mundo y
 * la vista dibuja la pantalla de controles encima (doc 07).</p>
 *
 * <p>El héroe local nace en el spawn 1 del mapa con la clase elegida en la
 * pantalla de selección (decisión 11).</p>
 */
public final class LocalSession {

    /** Duración de un tick en segundos (30 Hz, {@link GameConfig#TICK_RATE}). */
    static final float TICK_SECONDS = 1f / GameConfig.TICK_RATE;

    /** Estado de la sesión. */
    public enum State {
        /** Partida en curso; el mundo avanza. */
        PLAYING,
        /** Pausa (Esc): el mundo no avanza hasta el próximo Esc. */
        PAUSED
    }

    /** Id del héroe local (siempre 1 en el modo solo de F1). */
    public static final int LOCAL_HERO_ID = 1;

    private final World world;
    private final Hero hero;
    private final WorldMap map;
    private State state = State.PLAYING;
    private float accumulator;
    private boolean abilityWasDown;
    private boolean pauseWasDown;

    /**
     * @param heroClass clase elegida en la pantalla de selección (RF-04)
     * @param playerName nombre que aparece sobre el héroe
     * @param map mapa de la partida (vault01 en F1)
     * @param seed semilla del mundo (determinismo, regla de oro 4)
     */
    public LocalSession(HeroClass heroClass, String playerName, WorldMap map, long seed) {
        this.map = map;
        this.world = new World(map, new Random(seed));
        Vec2 spawn = map.spawnCenter(1);
        this.hero = HeroFactory.create(LOCAL_HERO_ID, playerName, heroClass, spawn);
        // el modo solo juega el puesto 1: su spawn y su Zona de Escape (fase 2)
        this.world.addHero(hero, 1);
    }

    /**
     * Avanza la simulación con el input del fotograma: aplica las
     * intenciones y luego corre los ticks que caben en el acumulador
     * (paso fijo de 30 Hz, doc 04 §3).
     *
     * @param dtSeconds delta del render en segundos
     * @param input instantánea de input
     */
    public void advance(float dtSeconds, InputState input) {
        boolean pauseEdge = input.pause() && !pauseWasDown;
        pauseWasDown = input.pause();
        if (state == State.PAUSED) {
            if (pauseEdge) {
                state = State.PLAYING;
            }
            return;
        }
        if (pauseEdge) {
            state = State.PAUSED;
            return;
        }
        applyIntents(input);
        accumulator += dtSeconds;
        while (accumulator >= TICK_SECONDS) {
            world.tick(TICK_SECONDS);
            accumulator -= TICK_SECONDS;
        }
    }

    /** Traduce el {@link InputState} a intenciones del mundo. */
    private void applyIntents(InputState input) {
        world.setMoveIntent(LOCAL_HERO_ID, new Vec2(input.moveX(), input.moveY()));
        if (input.shooting()) {
            world.shoot(LOCAL_HERO_ID, hero.facing());
        }
        if (input.ability() && !abilityWasDown) {
            world.activateAbility(LOCAL_HERO_ID);
        }
        abilityWasDown = input.ability();
    }

    /** @return el mundo (lo dibuja la vista; no lo toca nadie más). */
    public World world() {
        return world;
    }

    /** @return el héroe local. */
    public Hero hero() {
        return hero;
    }

    /** @return el mapa (metadatos: Núcleo, spawns, zonas, guardias). */
    public WorldMap map() {
        return map;
    }

    /** @return true si la partida está en pausa. */
    public boolean isPaused() {
        return state == State.PAUSED;
    }

    /**
     * Devuelve y vacía los eventos emitidos desde el último drenado
     * (doc 02 §6): la vista los convierte en sonido y destello.
     */
    public List<GameEvent> drainEvents() {
        return world.drainEvents();
    }
}
