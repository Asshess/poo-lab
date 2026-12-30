package ve.ucab.crystalheist.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Daño por contacto del guardia en Persecución (RF-09, 05 §6): 20 de daño,
 * cooldown de golpe de 1 s por guardia y 0.5 s de invulnerabilidad mínima
 * para el héroe (evita el «mata de un toque» por acumulación de ticks). El
 * daño entra por la puerta única {@code takeDamage}. Sin Persecución no hay
 * daño de contacto.
 */
class GuardTest {

    private static final float DT = 1f / 30f;

    /** Mapa abierto 13x8 con una casilla de guardia en (6,3). */
    private static final String MAPA = """
            #############
            #...........#
            #...........#
            #.....G.....#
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
        world.spawnInitialGuards();
        guard = world.guards().get(0); // nace en (6.5,3.5)
        hero = HeroFactory.create(2, "Ana", HeroClass.SHOOTER, new Vec2(6.5f, 3.5f));
        world.addHero(hero, 1);
    }

    private static boolean tieneEvento(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return eventos.stream().anyMatch(tipo::isInstance);
    }

    /** El contacto en Persecución causa 20 de daño, evento e invulnerabilidad. */
    @Test
    void elContactoEnPersecucionDanaAlHeroe() {
        world.tick(DT); // el guardia detecta al héroe a distancia 0 -> Persecución
        assertEquals(GuardStateType.CHASE, guard.stateType());
        world.drainEvents();

        world.tick(DT); // golpe de contacto
        assertEquals(GameConfig.SHOOTER_MAX_HP - GameConfig.GUARD_CONTACT_DAMAGE, hero.hp(),
                "el contacto en persecución causa " + GameConfig.GUARD_CONTACT_DAMAGE);
        assertTrue(hero.isInvulnerable(),
                "tras un golpe de guardia el héroe queda 0.5 s invulnerable (05 §6)");
        assertTrue(tieneEvento(world.drainEvents(), HeroDamaged.class),
                "el golpe emite HeroDamaged");
    }

    /** El cooldown de golpe (1 s) evita un segundo daño inmediato. */
    @Test
    void elCooldownDeGolpeEvitaDanosSeguidos() {
        world.tick(DT); // Persecución
        world.tick(DT); // golpe 1
        assertEquals(GameConfig.SHOOTER_MAX_HP - GameConfig.GUARD_CONTACT_DAMAGE, hero.hp());

        // ~0.67 s (20 ticks): el cooldown del guardia (1 s) sigue vigente,
        // no hay segundo golpe.
        for (int i = 0; i < 20; i++) {
            world.tick(DT);
        }
        assertEquals(GameConfig.SHOOTER_MAX_HP - GameConfig.GUARD_CONTACT_DAMAGE, hero.hp(),
                "no hay segundo golpe antes de vencer el cooldown de 1 s");

        // Hasta ~1.23 s en total: vence el cooldown -> exactamente un golpe 2.
        for (int i = 0; i < 15; i++) {
            world.tick(DT);
        }
        assertEquals(GameConfig.SHOOTER_MAX_HP - 2 * GameConfig.GUARD_CONTACT_DAMAGE, hero.hp(),
                "el segundo golpe cae al vencer el cooldown de 1 s (y solo uno)");
    }

    /** Un héroe invulnerable (RF-17) no recibe daño de contacto. */
    @Test
    void laInvulnerabilidadDelHeroeEvitaElContacto() {
        hero.setInvulnerable(5f); // invulnerable todo el testeo
        world.tick(DT); // el guardia NO puede detectar al invulnerable -> sigue en Patrulla
        assertEquals(GuardStateType.PATROL, guard.stateType(),
                "un héroe invulnerable no es detectado (05 §3)");
        for (int i = 0; i < 10; i++) {
            world.tick(DT);
        }
        assertEquals(GameConfig.SHOOTER_MAX_HP, hero.hp(),
                "un héroe invulnerable no recibe daño de contacto");
        assertFalse(tieneEvento(world.drainEvents(), HeroDamaged.class));
    }

    /** Sin Persecución no hay daño de contacto: el camuflaje (RF-20) lo evita. */
    @Test
    void elContactoSinPersecucionNoDana() {
        hero.setCamouflaged(true);
        hero.setPosition(new Vec2(6.5f, 3.5f)); // encima del guardia, pero camuflado
        for (int i = 0; i < 10; i++) {
            world.tick(DT);
        }
        assertEquals(GuardStateType.PATROL, guard.stateType(),
                "el camuflaje impide la detección y la persecución");
        assertEquals(GameConfig.SHOOTER_MAX_HP, hero.hp(),
                "un guardia en Patrulla no daña por contacto (RF-09: solo en Persecución)");
    }
}