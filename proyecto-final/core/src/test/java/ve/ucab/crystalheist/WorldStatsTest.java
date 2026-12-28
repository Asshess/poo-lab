package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de las stats ampliadas S10 (F4 fase 5, contrato V6): muertes,
 * bloques rotos y daño infligido a rivales, que {@link World} acredita en el
 * héroe para que el {@code MatchEnd} las muestre. Cada test lleva su caso
 * que la viola (el contador se queda en cero) y el que la cumple.
 */
class WorldStatsTest {

    /** Mapa abierto 9x7 con un crate ('+') en la casilla (7,3). */
    private static final String MAPA = """
            #########
            #.......#
            #.......#
            #......+#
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
        world = new World(MapLoader.load(new StringReader(MAPA)), new Random(42));
        atacante = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        victima = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, new Vec2(3.5f, 1.5f));
        world.addHero(atacante, 1);
        world.addHero(victima, 2);
        world.drainEvents();
    }

    @Test
    void laMuerteSeCuentaEnElContadorDeMuertes() {
        // Caso que viola: sin el addDeath de World.die, deathCount queda en 0.
        victima.takeDamage(999, atacante.id());
        world.tick(DT); // updateHeroesLife procesa la muerte
        assertTrue(victima.isDead(), "la víctima debe morir con 999 de daño");
        assertEquals(1, victima.deathCount(), "la muerte debe contarse en deathCount");
    }

    @Test
    void elBloqueSeAcreditaAlQueLoRompe() {
        // Caso que viola: sin el breakerId, blocksBroken queda en 0.
        assertTrue(world.destroyBlockAt(7, 3, atacante.id()), "(7,3) tenía un bloque");
        assertEquals(1, atacante.blocksBrokenCount(), "el rompedor acreditado debe sumar un bloque");
        assertEquals(0, victima.blocksBrokenCount(), "quien no rompió no suma");
    }

    @Test
    void elBloqueSinAutorIdentificadoNoAcreditaANadie() {
        // Id desconocido (0 = entorno o prueba): el bloque se rompe igual
        // pero ningún héroe suma — el mundo no inventa autores.
        assertTrue(world.destroyBlockAt(7, 3, 0), "(7,3) tenía un bloque");
        assertEquals(0, atacante.blocksBrokenCount(), "el id 0 no acredita a nadie");
        assertEquals(0, victima.blocksBrokenCount(), "el id 0 no acredita a nadie");
    }

    @Test
    void laEmbestidaDelTanqueAcreditaSusBloques() {
        Hero tanque = HeroFactory.create(3, "Carla", HeroClass.TANK, new Vec2(6.5f, 4.5f));
        world.addHero(tanque, 3);
        // Rectángulo de barrido que cubre columnas 6..8, filas 2..4: solo
        // (7,3) tiene bloque destructible.
        world.breakDestructibleBlocksIn(new Rect(6.5f, 2.5f, 2f, 2f), tanque.id());
        assertEquals(1, tanque.blocksBrokenCount(),
                "la embestida debe acreditar el bloque al Tanque");
    }

    @Test
    void elDanioCreditadoSumaAlAtacante() {
        world.creditDamage(atacante.id(), 25);
        assertEquals(25, atacante.damageDealtCount(), "el daño acreditado debe sumar al atacante");
        // Un atacante inexistente no revienta el mundo ni acredita a nadie.
        world.creditDamage(99, 5);
        assertEquals(25, atacante.damageDealtCount(), "el id inexistente no cambia nada");
    }

    @Test
    void elProyectilAcreditaElDanioAlDueno() {
        // Ana dispara al este y el proyectil alcanza a Beto (misma fila,
        // pasillo libre): el golpe se acredita a Ana. El daño del Tirador es
        // el de GameConfig (10); Beto empieza con 90 HP y sobrevive.
        assertTrue(world.shoot(atacante.id(), new Vec2(1, 0)), "Ana debe poder disparar");
        int ticks = 0;
        while (atacante.damageDealtCount() == 0 && ticks < 60) {
            world.tick(DT);
            ticks++;
        }
        assertTrue(atacante.damageDealtCount() > 0, "el proyectil debe acreditar daño a Ana");
        assertEquals(GameConfig.SHOOTER_PRIMARY_DAMAGE, atacante.damageDealtCount(),
                "un solo golpe: el daño del proyectil, sin duplicar");
        assertTrue(victima.isAlive(), "Beto (90 HP) sobrevive a un proyectil");
    }

    @Test
    void laTrampaAcreditaElDanioADueno() {
        // El Saboteador Dana coloca la trampa en SU casilla; Beto ya está
        // parado encima (rival): el tick siguiente explota y el daño se
        // acredita al dueño. El daño de trampa es TRAP_DAMAGE (35).
        Hero saboteador = HeroFactory.create(4, "Dana", HeroClass.SABOTEUR,
                new Vec2(3.5f, 1.5f));
        world.addHero(saboteador, 3); // tercer puesto de jugador (1..3)
        assertTrue(world.tryPlaceTrap(saboteador), "la trampa debe colocarse");
        world.tick(DT); // Beto pisa la casilla → explota
        assertTrue(victima.isAlive(), "Beto (90 HP) sobrevive a 35 de trampa");
        assertEquals(GameConfig.TRAP_DAMAGE, saboteador.damageDealtCount(),
                "el golpe de la trampa se acredita a su dueño");
    }
}