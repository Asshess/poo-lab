package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Tests del crédito de bajas (F3 fase 5, RF-21): las stats del
 * {@code MatchEnd} necesitan saber quién mató a quién. El {@link World}
 * acredita la baja al último atacante identificado ({@code lastAttackerId})
 * cuando un héroe muere. Casos: daño directo atribuido, proyectil dueño,
 * guardia (sin atacante identificado) no acredita a ningún jugador, y el
 * suicidio no se acredita.
 */
class WorldKillCreditTest {

    /** Mapa abierto 9x7 con bordes de muro: el interior (cols 1..7, filas 1..5) es piso. */
    private static final String MAPA_ABIERTO = """
            #########
            #.......#
            #.......#
            #.......#
            #.......#
            #.......#
            #########
            """;

    private static final float DT = 1f / 30f;

    private World world;
    private Hero atacante;
    private Hero victima;

    @BeforeEach
    void prepararMundo() throws Exception {
        world = new World(MapLoader.load(new StringReader(MAPA_ABIERTO)), new Random(42));
        // Misma fila (1), con pasillo libre entre ambos: el proyectil viaja en línea recta.
        atacante = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        victima = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, new Vec2(3.5f, 1.5f));
        world.addHero(atacante, 1);
        world.addHero(victima, 2);
        world.drainEvents();
    }

    @Test
    void elDanioAtribuidoAcreditaLaBajaAlAtacante() {
        // Daño letal atribuido explícitamente al atacante (como haría un
        // proyectil o una trampa): al morir la víctima, el atacante suma baja.
        victima.takeDamage(999, atacante.id());
        world.tick(DT); // updateHeroesLife procesa la muerte y acredita
        assertTrue(victima.isDead(), "la víctima debe morir con 999 de daño atribuido");
        assertEquals(1, atacante.killCount(), "el atacante acreditado debe sumar una baja");
        assertEquals(-1, victima.lastAttackerId(), "el rastro del atacante se limpia al morir");
    }

    @Test
    void elProyectilAcreditaLaBajaADueno() {
        // Beto se deja a 10 HP con daño sin atribuir; un disparo de Ana
        // (Tirador, 10 de daño) lo mata: la baja se la acredita el proyectil
        // por ser del dueño (ownerId), no por el daño previo.
        victima.takeDamage(80); // 90 - 80 = 10 HP, sin atacante identificado
        assertEquals(-1, victima.lastAttackerId(), "el daño sin atribuir no deja rastro");
        assertTrue(world.shoot(atacante.id(), new Vec2(1, 0)), "Ana debe poder disparar al este");
        int ticks = 0;
        while (!victima.isDead() && ticks < 60) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(victima.isDead(), "el disparo debe matar a Beto (10 HP - 10 de daño)");
        assertEquals(1, atacante.killCount(),
                "la baja del proyectil se acredita a su dueño (Ana)");
    }

    @Test
    void elDanioDeGuardiaNoAcreditaBajaAUnJugador() {
        // El daño de guardia entra por takeDamage(damage) (sin atacante
        // identificado): si la víctima muere, nadie de los jugadores se lleva
        // la baja (los guardias no son jugadores).
        victima.takeDamage(999); // daño de guardia: sin attackerId
        world.tick(DT);
        assertTrue(victima.isDead());
        assertEquals(0, atacante.killCount(),
                "la muerte por daño de guardia no acredita baja a ningún jugador");
    }

    @Test
    void elSuicidioNoAcreditaBaja() {
        // Un daño atribuido a sí mismo (caso borde) no debe sumar baja propia.
        victima.takeDamage(999, victima.id());
        world.tick(DT);
        assertTrue(victima.isDead());
        assertEquals(0, victima.killCount(), "el suicidio no acredita baja");
        assertEquals(0, atacante.killCount(), "el suicidio no acredita baja a nadie más");
    }

    @Test
    void laBajaNoSeAcreditaSiElAtacanteSeFue() {
        // Ana hiere a Beto y se retira de la partida (dormido que cumplió su
        // plazo): cuando Beto muere, la baja no se puede acreditar (el
        // atacante ya no está) y no debe fallar.
        victima.takeDamage(50, atacante.id());
        world.removeHero(atacante.id());
        victima.takeDamage(999, atacante.id());
        assertFalse(world.victory().isFinished(), "retirar al atacante no termina la partida");
        world.tick(DT);
        assertTrue(victima.isDead());
        // Sin atacante en el mundo: la baja se descarta sin excepción.
        assertEquals(0, countHeroes(),
                "ningún héroe vivo queda: la víctima murió y el atacante se retiró");
    }

    private int countHeroes() {
        int n = 0;
        for (Hero h : world.heroes()) {
            if (h.isAlive()) {
                n++;
            }
        }
        return n;
    }
}