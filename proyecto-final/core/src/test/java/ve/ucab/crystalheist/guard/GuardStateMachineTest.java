package ve.ucab.crystalheist.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.event.GuardLostTarget;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Transiciones de la máquina de estados de {@link Guard} (05 §2, patrón
 * State): patrulla → persecución al detectar; persecución → búsqueda a 1 s
 * sin verlo; búsqueda → patrulla a 3 s sin verlo; búsqueda → persecución si
 * vuelve a verlo. La invisibilidad se provoca alejando al héroe (fuera del
 * cono y del brillo) o camuflándolo.
 */
class GuardStateMachineTest {

    private static final float DT = 1f / 30f;

    /** Mapa abierto 13x8: el interior (cols 1..11, filas 1..6) es todo piso. */
    private static final String MAPA = """
            #############
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #############
            """;

    private World world;
    private Guard guard;
    private Hero hero;

    @BeforeEach
    void preparar() throws Exception {
        WorldMap map = MapLoader.load(new StringReader(MAPA));
        world = new World(map, new Random(42));
        Vec2 origin = new Vec2(1.5f, 1.5f);
        guard = new Guard(1, origin, origin,
                PatrolRoute.compute(map, origin, new Random(7)), map);
        hero = HeroFactory.create(2, "Ana", HeroClass.SHOOTER, new Vec2(4.5f, 1.5f));
        world.addHero(hero, 1);
    }

    private void tickN(int n) {
        for (int i = 0; i < n; i++) {
            guard.update(DT, world);
        }
    }

    private static boolean tieneEvento(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return eventos.stream().anyMatch(tipo::isInstance);
    }

    /** Patrulla → Persecución al detectar al héroe en el cono (emite GuardAlerted). */
    @Test
    void pasaDePatrullaAPersecucionAlDetectar() {
        assertEquals(GuardStateType.PATROL, guard.stateType(), "empieza patrullando");
        guard.update(DT, world); // detecta al héroe a 3.0 en el cono
        assertEquals(GuardStateType.CHASE, guard.stateType(), "al detectar pasa a persecución");
        assertTrue(tieneEvento(world.drainEvents(), GuardAlerted.class),
                "la detección emite GuardAlerted");
    }

    /** Persecución → Búsqueda tras 1 s sin ver al héroe (emite GuardLostTarget). */
    @Test
    void pasaDePersecucionABusquedaAlPerderDeVista() {
        guard.update(DT, world); // empieza a perseguir (héroe enfrente)
        assertEquals(GuardStateType.CHASE, guard.stateType());
        world.drainEvents();

        // El héroe se aleja: a 11+ casillas no está ni en el cono ni en el brillo.
        hero.setPosition(new Vec2(11.5f, 6.5f));
        tickN(40); // 1.33 s > 1 s sin verlo
        assertEquals(GuardStateType.SEARCH, guard.stateType(),
                "a 1 s sin verlo pasa a búsqueda (05 §2 manda sobre 01 §4.5)");
        assertTrue(tieneEvento(world.drainEvents(), GuardLostTarget.class),
                "la pérdida de vista emite GuardLostTarget");
    }

    /** Búsqueda → Patrulla tras 3 s sin ver al héroe. */
    @Test
    void pasaDeBusquedaAPatrullaTras3Segundos() {
        guard.update(DT, world); // persecución
        hero.setPosition(new Vec2(11.5f, 6.5f)); // fuera de la vista
        tickN(40); // 1 s+ -> búsqueda
        assertEquals(GuardStateType.SEARCH, guard.stateType());
        world.drainEvents();

        tickN(95); // 3.16 s > 3 s en búsqueda sin verlo
        assertEquals(GuardStateType.PATROL, guard.stateType(),
                "a 3 s en búsqueda sin verlo vuelve a patrulla");
    }

    /** Búsqueda → Persecución si el héroe vuelve a ser visible (glido por el brillo). */
    @Test
    void vuelveAPersecucionSiVuelveAVerlo() {
        guard.update(DT, world); // persecución
        hero.setPosition(new Vec2(11.5f, 6.5f)); // fuera de la vista
        tickN(40); // -> búsqueda
        assertEquals(GuardStateType.SEARCH, guard.stateType());
        world.drainEvents();

        // El héroe vuelve a 2.0 casillas del guardia: el brillo lo delata
        // sin necesidad de cono (el guardia podría estar mirando a otro lado).
        hero.setPosition(new Vec2(4.5f, 3.5f));
        guard.update(DT, world);
        assertEquals(GuardStateType.CHASE, guard.stateType(),
                "al volver a ser visible pasa de búsqueda a persecución");
        assertTrue(tieneEvento(world.drainEvents(), GuardAlerted.class),
                "la nueva detección emite GuardAlerted");
    }

    /** Con el héroe camuflado (RF-20) el guardia nunca sale de patrulla. */
    @Test
    void conElHeroeCamufladoSeQuedaEnPatrulla() {
        hero.setCamouflaged(true);
        hero.setPosition(new Vec2(3.5f, 1.5f)); // pegado al guardia, pero camuflado
        tickN(30);
        assertEquals(GuardStateType.PATROL, guard.stateType(),
                "un héroe camuflado no detona la persecución");
    }
}