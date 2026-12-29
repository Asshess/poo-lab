package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.guard.Camera;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.guard.Sabueso;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Tests de la variedad de guardias (F4 M7, doc 16 §M7): los <b>sabuesos</b>
 * entran por el escalado pasados los {@value
 * GameConfig#SABUESO_AFTER_SECONDS} s de reloj de mundo (mismo intervalo y
 * tope de siempre) solo con el interruptor {@code guardVariety} prendido, y
 * las <b>cámaras</b> —fijas en su muro, cono de 120° y {@value
 * GameConfig#CAMERA_RANGE} casillas que gira a {@value
 * GameConfig#CAMERA_ROTATE_SPEED_DEGREES}°/s— alertan a los 2 guardias vivos
 * más cercanos con {@value GameConfig#CAMERA_ALERT_COOLDOWN_SECONDS} s de
 * espera entre detecciones.
 *
 * <p>Cada test lleva su caso que la viola y el que la cumple. El escalado se
 * verifica con ticks reales (reloj inyectado del propio {@link World}, regla
 * de oro 4) y las cámaras con {@code update} directo, para aislar la
 * detección del movimiento.</p>
 */
class WorldGuardVarietyTest {

    /** guardVariety prendido, todo lo demás apagado (aisla M7). */
    private static final Features SOLO_VARIEDAD =
            new Features(false, false, false, false, false, false, true, false, false);

    /** guardVariety apagado: el escalado debe dar guardias comunes siempre. */
    private static final Features SIN_VARIEDAD =
            new Features(false, false, false, false, false, false, false, false, false);

    private static final float DT = 1f / 30f;

    /** 13x10 abierto con un guardia en (6,4): hay sitio para escalar. */
    private static final String MAPA_ESCALA = """
            #############
            #...........#
            #...........#
            #...........#
            #.....G.....#
            #...........#
            #...........#
            #...........#
            #...........#
            #############
            """;

    /**
     * 17x12 con cámara en (7,3) (cono a 0° = este) y tres guardias —(1,1),
     * (1,10) y (15,10)— a más de 5.5 casillas del héroe candado en
     * (11.5,3.5): ninguno lo autodedecta (ni cono, ni brillo) y el más
     * cercano a él es (15.5,10.5), a 8.06.
     */
    private static final String MAPA_CAMARA = """
            #################
            #G..............#
            #...............#
            #......K........#
            #...............#
            #...............#
            #...............#
            #...............#
            #...............#
            #...............#
            #G.............G#
            #################
            """;

    /**
     * Variante del anterior para el héroe al OESTE: los guardias quedan en
     * las esquinas este/sur, a más de 7 del héroe en (3.5,3.5) —ninguno lo
     * autodedecta— y la cámara (7.5,3.5) mira al este, a la espalda del
     * héroe.
     */
    private static final String MAPA_CAMARA_OESTE = """
            #################
            #..............G#
            #...............#
            #......K........#
            #...............#
            #...............#
            #...............#
            #...............#
            #...............#
            #...............#
            #G.............G#
            #################
            """;

    /** Mismo que {@link #MAPA_CAMARA} pero con muro en (9,3): chocha la vista. */
    private static final String MAPA_CAMARA_CON_MURO = """
            #################
            #G..............#
            #...............#
            #......K.#......#
            #...............#
            #...............#
            #...............#
            #...............#
            #...............#
            #...............#
            #G.............G#
            #################
            """;

    @Test
    void pasadosLos3MinEntranSabuesos() {
        // Caso que cumple: con guardVariety prendido, el escalado (cada 90 s)
        // suelta un sabueso pasados los 3 min de reloj de mundo.
        World world = worldDe(MAPA_ESCALA, SOLO_VARIEDAD);
        world.spawnInitialGuards();
        assertEquals(1, world.guards().size());
        tickSegundos(world, 280); // 8401 ticks: cubre los 90/180/270 s

        List<Guard> guardias = world.guards();
        assertTrue(guardias.stream().anyMatch(g -> g instanceof Sabueso),
                "pasados " + GameConfig.SABUESO_AFTER_SECONDS + " s debe entrar un sabueso");
        assertFalse(guardias.get(1) instanceof Sabueso,
                "el primer refuerzo (a los 90 s) todavía es un guardia común");
        assertTrue(guardias.size() <= GameConfig.GUARD_MAX_COUNT,
                "el tope de guardias se respeta");
    }

    @Test
    void conFlagApagadoElEscaladoNoSueltaSabuesos() {
        // Caso que viola: si el flag se ignorara, aquí también entraría un
        // sabueso — el juego exacto del PDF solo tiene guardias comunes.
        World world = worldDe(MAPA_ESCALA, SIN_VARIEDAD);
        world.spawnInitialGuards();
        tickSegundos(world, 280);

        assertEquals(GameConfig.GUARD_MAX_COUNT, world.guards().size(),
                "el escalado sigue llenando hasta el tope");
        assertTrue(world.guards().stream().noneMatch(g -> g instanceof Sabueso),
                "con el flag apagado no entra ningún sabueso");
    }

    @Test
    void spawnCamerasCreaUnaPorCasillaKYSoloUnaVez() {
        World world = worldDe("""
                #################
                #...............#
                #...K.......K...#
                #...............#
                #...............#
                #...............#
                #...............#
                #...............#
                #...............#
                #...............#
                #...............#
                #################
                """, SOLO_VARIEDAD);
        // Caso que viola: sin spawnCameras, la partida no tiene cámaras.
        assertTrue(world.cameras().isEmpty(), "nadie las ha spawneado todavía");

        world.spawnCameras();
        List<Camera> cameras = world.cameras();
        assertEquals(2, cameras.size(), "una cámara por casilla 'K'");
        assertEquals(new Vec2(4.5f, 2.5f), cameras.get(0).position(),
                "la cámara va al centro de su casilla de muro");
        assertEquals(new Vec2(12.5f, 2.5f), cameras.get(1).position());

        // Idempotente, como spawnInitialGuards: llamarla dos veces no duplica.
        world.spawnCameras();
        assertEquals(2, world.cameras().size(), "spawnCameras es idempotente");
    }

    @Test
    void elConoDeLaCamaraGiraConstante() {
        World world = worldDe(MAPA_CAMARA, SOLO_VARIEDAD);
        world.spawnCameras();
        Camera camara = world.cameras().get(0);
        assertEquals(0f, camara.angleDegrees(), 0.001f, "arranca mirando al este");

        camara.update(0.5f, world); // media segundo a 60°/s
        assertEquals(30f, camara.angleDegrees(), 0.001f,
                "el cono gira a " + GameConfig.CAMERA_ROTATE_SPEED_DEGREES + "°/s");

        camara.update(0.5f, world);
        assertEquals(60f, camara.angleDegrees(), 0.001f);
    }

    @Test
    void laCamaraAlertaALos2GuardiasMásCercanos() {
        World world = worldDe(MAPA_CAMARA, SOLO_VARIEDAD);
        world.spawnInitialGuards(); // (1.5,1.5), (1.5,10.5) y (15.5,10.5)
        world.spawnCameras();
        Camera camara = world.cameras().get(0); // (7.5,3.5), cono a 0° (este)
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(11.5f, 3.5f));
        world.addHero(heroe, 1);
        world.drainEvents();

        // Caso que cumple: el héroe está a 4 al este —dentro del cono (a
        // 0°), del alcance 7 y con línea de vista libre—: la cámara lo
        // detecta y alerta a los 2 guardias vivos más cercanos a ÉL:
        // (15.5,10.5) a 8.06 y (1.5,1.5) a 10.20; (1.5,10.5) a 12.21 se queda.
        camara.update(DT, world);

        List<Guard> guardias = world.guards();
        assertEquals(3, guardias.size());
        assertEquals(2, guardias.stream()
                .filter(g -> g.stateType() == GuardStateType.SEARCH).count(),
                "la cámara alerta a los 2 guardias más cercanos");
        assertEquals(1, guardias.stream()
                .filter(g -> g.stateType() == GuardStateType.PATROL).count(),
                "el guardia más lejano se queda en Patrulla");
        List<GameEvent> eventos = world.drainEvents();
        assertEquals(2, contar(eventos, GuardAlerted.class),
                "un GuardAlerted por guardia alertado (signo «?» del cliente)");
        assertEquals(2, heroe.guardsAttractedCount(),
                "M8: cada alerta acredita al héroe («El Cebo»)");
    }

    @Test
    void laCamaraNoAlertaAUnHéroeFueraDelCono() {
        World world = worldDe(MAPA_CAMARA_OESTE, SOLO_VARIEDAD);
        world.spawnInitialGuards();
        world.spawnCameras();
        Camera camara = world.cameras().get(0); // (7.5,3.5), cono a 0° (este)
        // Caso que viola: si el cono no existiera, el héroe al OESTE (misma
        // distancia, a 4 casillas) también sería detectado.
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(3.5f, 3.5f));
        world.addHero(heroe, 1);
        world.drainEvents();

        camara.update(DT, world);

        assertTrue(world.guards().stream()
                        .allMatch(g -> g.stateType() == GuardStateType.PATROL),
                "ningún guardia alertado: el héroe está a la espalda del cono");
        assertTrue(world.drainEvents().stream().noneMatch(GuardAlerted.class::isInstance),
                "sin detección no hay GuardAlerted");
    }

    @Test
    void laCamaraNoVeAtravesDeMuros() {
        World world = worldDe(MAPA_CAMARA_CON_MURO, SOLO_VARIEDAD);
        world.spawnInitialGuards();
        world.spawnCameras();
        Camera camara = world.cameras().get(0); // (7.5,3.5), cono a 0° (este)
        // Caso que viola: sin línea de vista, el héroe al este —dentro del
        // cono y del alcance, pero detrás del muro de (9,3)— no lo sería.
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(11.5f, 3.5f));
        world.addHero(heroe, 1);
        world.drainEvents();

        camara.update(DT, world);

        assertTrue(world.guards().stream()
                        .allMatch(g -> g.stateType() == GuardStateType.PATROL),
                "el muro bloquea la vista de la cámara");
    }

    @Test
    void laCamaraEsperaEntreDetecciones() {
        // Mapa con la cámara en (8,3) y el héroe al SUR (a 4 casillas): el
        // cono barre los 360° a 60°/s y pasa por el héroe varias veces —
        // sin espera, re-alertaría cada tick.
        World world = worldDe("""
                #################
                #G..............#
                #...............#
                #.......K.......#
                #...............#
                #...............#
                #...............#
                #...............#
                #...............#
                #...............#
                #..............G#
                #################
                """, SOLO_VARIEDAD);
        world.spawnInitialGuards(); // (1.5,1.5) y (15.5,10.5)
        world.spawnCameras();
        Camera camara = world.cameras().get(0); // (8.5,3.5), cono a 0° (este)
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(8.5f, 7.5f));
        world.addHero(heroe, 1);
        world.drainEvents();

        // El cono alcanza al héroe del sur (90°) cuando gira a 30°: a los 16
        // ticks (0.53 s) ya lo detectó y alertó a los 2 guardias.
        for (int i = 0; i < 16; i++) {
            camara.update(DT, world);
        }
        assertEquals(2, contar(world.drainEvents(), GuardAlerted.class),
                "primera detección: ambos guardias alertados");

        // Caso que viola (sin espera): el cono sigue girando y vuelve a
        // apuntar al héroe — pero la espera de 5 s debe bloquear el aviso.
        for (int i = 0; i < 120; i++) {
            camara.update(DT, world); // t ≈ 4.53 s, todavía en espera
        }
        assertEquals(0, contar(world.drainEvents(), GuardAlerted.class),
                "dentro de la espera no se re-alerta");

        // Vencida la espera (t ≈ 6.87 s) el cono volvió a barrer el sur
        // (entró a 30° a los 6.5 s): detecta de nuevo.
        for (int i = 0; i < 70; i++) {
            camara.update(DT, world);
        }
        assertEquals(2, contar(world.drainEvents(), GuardAlerted.class),
                "vencida la espera, el cono detecta de nuevo");
    }

    private static World worldDe(String mapa, Features features) {
        try {
            return new World(MapLoader.load(new StringReader(mapa)), new Random(42),
                    MatchRules.of(Mutator.NONE), features);
        } catch (Exception e) {
            throw new AssertionError("mapa de prueba inválido", e);
        }
    }

    private static void tickSegundos(World world, float segundos) {
        int ticks = (int) Math.ceil(segundos / DT) + 1;
        for (int i = 0; i < ticks; i++) {
            world.tick(DT);
        }
    }

    private static int contar(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return (int) eventos.stream().filter(tipo::isInstance).count();
    }
}