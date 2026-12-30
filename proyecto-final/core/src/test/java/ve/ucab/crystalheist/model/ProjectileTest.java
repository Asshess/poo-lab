package ve.ucab.crystalheist.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.IndestructibleWall;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de {@link Projectile} (fase 2, tareas 1.5 y 1.6): colisión por
 * barrido, rotura de bloques con evento y daño a héroes.
 */
class ProjectileTest {

    private static final float DT = 1f / 30f;

    private static World worldCon(String mapa) {
        WorldMap map;
        try {
            map = MapLoader.load(new StringReader(mapa));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return new World(map, new Random(42));
    }

    /** DoD (a): a velocidad máxima el proyectil no cruza un muro de 1 casilla. */
    @Test
    void proyectilRapidNoCruzaUnMuroDeUnaCasilla() {
        World world = worldCon("""
                ############
                #a.....#..1#
                ############
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f));
        world.addHero(shooter, 1);

        // 0.5 s a 20 casillas/s = 10 casillas de vuelo: el muro (col 7)
        // quedaría varias veces por detrás del rango, pero el barrido lo
        // atrapa en el cruce de la frontera.
        Projectile p = world.spawnProjectile(shooter, new Vec2(1f, 0f),
                GameConfig.SHOOTER_PRIMARY_DAMAGE, 0);
        p.update(0.5f, world);

        assertFalse(p.isAlive(), "el proyectil debió morir contra el muro");
        assertTrue(p.position().x() <= 7.0f + 1e-3f,
                "el proyectil cruzó el muro de la col 7: " + p.position());
        // La retícula no se dañó: el muro sigue en su sitio.
        assertInstanceOf(IndestructibleWall.class, world.tileAt(7, 1));
    }

    /**
     * DoD (b): un bloque con N impactos se convierte en piso y emite
     * {@link BlockDestroyed}; sin llegar al HP, sobrevive.
     */
    @Test
    void bloqueSeRompeConNSuficientesImpactosYEmiteEvento() {
        World world = worldCon("""
                #############
                #a....+...C1#
                #############
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f));
        world.addHero(shooter, 1);
        // El '+' del mapa tiene CRATE_HP (3); para probar N impactos
        // colocamos un bloque de 25 de HP en la misma celda.
        world.placeTile(6, 1, new DestructibleBlock(25));

        // Impacto 1: el bloque pasa de 25 a 15 de HP y sigue en pie.
        world.shoot(1, new Vec2(1f, 0f));
        world.tick(0.5f);
        DestructibleBlock bloque1 =
                assertInstanceOf(DestructibleBlock.class, world.tileAt(6, 1));
        assertEquals(15, bloque1.hp());
        assertTrue(world.drainEvents().stream().noneMatch(e -> e instanceof BlockDestroyed));

        // Impacto 2: 15 → 5, todavía no alcanza (caso que no rompe).
        world.shoot(1, new Vec2(1f, 0f));
        world.tick(0.5f);
        DestructibleBlock bloque2 =
                assertInstanceOf(DestructibleBlock.class, world.tileAt(6, 1));
        assertEquals(5, bloque2.hp());
        assertTrue(world.drainEvents().stream().noneMatch(e -> e instanceof BlockDestroyed));

        // Impacto 3: se rompe, la celda pasa a piso y hay BlockDestroyed.
        world.shoot(1, new Vec2(1f, 0f));
        world.tick(0.5f);
        assertInstanceOf(FloorTile.class, world.tileAt(6, 1));
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(eventos.stream().anyMatch(e -> e instanceof BlockDestroyed bd
                && bd.col() == 6 && bd.row() == 1),
                "faltaba BlockDestroyed(6,1): " + eventos);
    }

    /**
     * DoD (b), parte del bloque: el bloque del mapa (HP = CRATE_HP) se rompe
     * con un solo disparo primario del Tirador (10 ≥ 3).
     */
    @Test
    void unDisparoPrimarioRompeElBloqueDelMapa() {
        World world = worldCon("""
                #############
                #a...+....C1#
                #############
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f));
        world.addHero(shooter, 1);

        world.shoot(1, new Vec2(1f, 0f));
        world.tick(0.5f);

        assertInstanceOf(FloorTile.class, world.tileAt(5, 1));
        assertTrue(world.drainEvents().stream().anyMatch(e -> e instanceof BlockDestroyed bd
                && bd.col() == 5 && bd.row() == 1));
    }

    /**
     * RF-06a: el disparo perforante atraviesa hasta 3 bloques y se detiene
     * en el cuarto; en el camino emite un BlockDestroyed por bloque.
     */
    @Test
    void disparoPerforanteAtraviesaTresBloquesYSeDetieneEnElCuarto() {
        World world = worldCon("""
                #################
                #a..+..+..+..+C1#
                #################
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f));
        world.addHero(shooter, 1);
        // El cuarto bloque aguanta el golpe (40 > PIERCE_DAMAGE): el
        // proyectil debe detenerse en su cara y dejarlo en pie.
        world.placeTile(13, 1, new DestructibleBlock(40));

        assertTrue(world.activateAbility(1));
        Projectile p = world.projectiles().get(0);
        // 1 s a 20 casillas/s = 20 casillas: alcanzan el cuarto bloque (col 13).
        world.tick(1f);

        // Los tres primeros bloques (CRATE_HP 3 < 30) se rompieron y el
        // disparo los atravesó gastando sus 3 perforaciones.
        assertInstanceOf(FloorTile.class, world.tileAt(4, 1));
        assertInstanceOf(FloorTile.class, world.tileAt(7, 1));
        assertInstanceOf(FloorTile.class, world.tileAt(10, 1));
        // El cuarto sobrevive con 40 - PIERCE_DAMAGE de HP.
        DestructibleBlock cuarto =
                assertInstanceOf(DestructibleBlock.class, world.tileAt(13, 1));
        assertEquals(40 - GameConfig.PIERCE_DAMAGE, cuarto.hp());
        List<GameEvent> eventos = world.drainEvents();
        long rotos = eventos.stream().filter(e -> e instanceof BlockDestroyed)
                .count();
        assertEquals(3, rotos, "deben romperse 3 bloques: " + eventos);
        assertFalse(p.isAlive());
        // Se detuvo en la cara del cuarto bloque.
        assertTrue(p.position().x() <= 13.0f + 1e-3f,
                "el proyectil cruzó el cuarto bloque: " + p.position());
    }

    /** RF-05/1.5: el proyectil daña al héroe enemigo vía takeDamage. */
    @Test
    void proyectilDañaAlHeroEnemigo() {
        World world = worldCon("""
                ################
                #a.......b...C1#
                ################
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f));
        Hero tank = HeroFactory.create(2, "Beto", HeroClass.TANK,
                new Vec2(9.5f, 1.5f));
        world.addHero(shooter, 1);
        world.addHero(tank, 2);

        int hpAntes = tank.hp();
        world.shoot(1, new Vec2(1f, 0f));
        world.tick(0.5f);

        assertEquals(hpAntes - GameConfig.SHOOTER_PRIMARY_DAMAGE, tank.hp());
        assertTrue(world.drainEvents().stream().anyMatch(e -> e instanceof HeroDamaged hd
                && hd.heroId() == 2
                && hd.damage() == GameConfig.SHOOTER_PRIMARY_DAMAGE));
    }

    /** El proyectil no se pega a su dueño. */
    @Test
    void proyectilNoGolpeaAPropioDueño() {
        World world = worldCon("""
                ############
                #a........1#
                ############
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f));
        world.addHero(shooter, 1);
        int hpAntes = shooter.hp();

        world.shoot(1, new Vec2(1f, 0f));
        world.tick(0.5f);

        assertEquals(hpAntes, shooter.hp());
    }

    /**
     * Regresión (en vivo, F2 fase 3): un proyectil que viaja hacia el oeste
     * y cruza una frontera en coordenada entera quedaba en un bucle infinito
     * ({@code nextBoundary} devolvía 0, {@code remaining} no avanzaba y el
     * hilo de la sala se colgaba al 100% de CPU). Debe llegar a la cara del
     * muro y morir.
     */
    @Test
    void proyectilHaciaElOesteCruzaUnaFronteraEnteraYMuereEnElMuro() {
        World world = worldCon("""
                #############
                #a..........#
                #############
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f));
        world.addHero(shooter, 1);

        Projectile p = new Projectile(99, new Vec2(8f, 1.5f), new Vec2(-1f, 0f),
                1, GameConfig.SHOOTER_PRIMARY_DAMAGE, 0);
        p.update(0.5f, world);

        assertFalse(p.isAlive(), "el proyectil debió morir contra el muro de la col 0");
        assertEquals(1.0f, p.position().x(), 1e-3f,
                "debe detenerse en la cara derecha del muro, no dentro ni al otro lado");
    }

    /**
     * Regresión (en vivo, F2 fase 3): mismo caso hacia el norte (dirección
     * negativa en Y, p. ej. disparar hacia arriba en pantalla), que fue el
     * que colgó la sala en la verificación del DoD.
     */
    @Test
    void proyectilHaciaElNorteCruzaUnaFronteraEnteraYMuereEnElMuro() {
        World world = worldCon("""
                #######
                #.....#
                #.....#
                #.....#
                #a....#
                #######
                """);
        Hero shooter = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 4.5f));
        world.addHero(shooter, 1);

        Projectile p = new Projectile(99, new Vec2(2.5f, 4f), new Vec2(0f, -1f),
                1, GameConfig.SHOOTER_PRIMARY_DAMAGE, 0);
        p.update(0.5f, world);

        assertFalse(p.isAlive(), "el proyectil debió morir contra el muro de la fila 0");
        assertEquals(1.0f, p.position().y(), 1e-3f,
                "debe detenerse en la cara inferior del muro, no dentro ni al otro lado");
    }

    /**
     * Regresión (en vivo, F3 fase 5, runbook demo-f3-fase-5 corrida 1): al
     * disparar hacia el oeste desde la columna del borde, el proyectil sale
     * de la retícula (col=-1). Los mapas generados no tienen borde completo
     * de muro, así que `isWalkable` da el exterior por muro (false) pero
     * `hitTile` llamaba después a `tileAt` fuera de rango →
     * `ArrayIndexOutOfBoundsException` que congelaba el hilo de la sala en
     * cada tick (33k SEVERE y la partida quedó congelada con los snapshots
     * obsoletos). El proyectil debe perderse al salir del mapa.
     */
    @Test
    void unDisparoDesdeLaColumnaBordeSePierdeAlSalirDelMapa() {
        World world = worldCon("""
                ##########
                .........#
                ##########
                """);
        Projectile p = new Projectile(99, new Vec2(0.5f, 1.5f), new Vec2(-1f, 0f),
                1, GameConfig.SHOOTER_PRIMARY_DAMAGE, 0);
        p.update(0.5f, world);
        assertFalse(p.isAlive(),
                "el proyectil debe perderse al salir de la retícula (col=-1)");
    }

    /** Cadencia: dos disparos seguidos en el mismo tick, el segundo se rechaza. */
    @Test
    void laCadenciaLimitaLosDisparosPorSegundo() {
        World world = worldCon("""
                ############
                #a........1#
                ############
                """);
        world.addHero(HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 1.5f)), 1);

        assertTrue(world.shoot(1, new Vec2(1f, 0f)));
        assertFalse(world.shoot(1, new Vec2(1f, 0f)),
                "el segundo disparo antes de la cadencia debe rechazarse");
        assertEquals(1, world.projectiles().size());

        world.tick(DT); // 1/30 s < 1/3 s (cadencia del Tirador)
        assertFalse(world.shoot(1, new Vec2(1f, 0f)));
        world.tick(29f * DT); // en total 30/30 s
        assertTrue(world.shoot(1, new Vec2(1f, 0f)));
    }
}
