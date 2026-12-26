package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Recorrido en vivo sobre el mapa real {@code vault01}: no un mapa sintético
 * de test, sino el mismo mapa que jugará el equipo. Cada test simula ticks
 * reales con las tres clases del enunciado y comprueba el invariante de
 * colisión en cada tick (el AABB del héroe nunca pisa un tile no pisable).
 */
class WorldVault01Test {

    private static final float DT = 1f / 30f;

    /**
     * Invariante de colisión tras cada tick: el AABB del héroe no pisa ningún
     * tile no pisable y la posición queda dentro de los muros del mapa
     * (el bug del spawn en esquina se manifestaba como posiciones fuera de
     * la retícula, p. ej. -59.3).
     */
    private void comprobarInvariante(World world, Hero hero, int tick) {
        Vec2 p = hero.position();
        assertFalse(world.collides(hero.bounds()),
                "tick " + tick + ": el AABB del héroe " + hero.name()
                        + " pisa un tile no pisable en (" + p.x() + "," + p.y() + ")");
        assertTrue(p.x() >= 0f && p.x() <= world.map().width(),
                "tick " + tick + ": el héroe " + hero.name() + " se salió del mapa en X: " + p.x());
        assertTrue(p.y() >= 0f && p.y() <= world.map().height(),
                "tick " + tick + ": el héroe " + hero.name() + " se salió del mapa en Y: " + p.y());
    }

    /**
     * Los tres héroes spawnean en el centro de su celda sobre el mapa real y
     * su AABB queda íntegramente en piso (regresión del bug del spawn en
     * esquina de la retícula).
     */
    @Test
    void losSpawnsDeVault01SonValidos() throws Exception {
        WorldMap map = MapLoader.loadVault01();
        World world = new World(map, new Random(42));
        HeroClass[] clases = {HeroClass.SHOOTER, HeroClass.TANK, HeroClass.SABOTEUR};
        String[] nombres = {"Ana", "Beto", "Cara"};
        for (int p = 1; p <= 3; p++) {
            Hero hero = HeroFactory.create(p, nombres[p - 1], clases[p - 1],
                    map.spawnCenter(p));
            world.addHero(hero, p);
            Vec2 pos = hero.position();
            assertTrue(pos.x() >= 0.5f && pos.x() <= map.width() - 0.5f,
                    "el spawn de P" + p + " debe estar dentro del mapa: " + pos);
            assertFalse(world.collides(hero.bounds()),
                    "el AABB del héroe " + nombres[p - 1] + " no puede pisar muro al spawnear: " + pos);
        }
    }

    /**
     * Simulación de 20 s con las tres clases sobre vault01: cada héroe avanza
     * hacia el centro del mapa y el invariante de colisión se comprueba en
     * cada uno de los 600 ticks (los héroes chocan con muros y bloques reales
     * y se pegan a su cara sin atravesarlos ni salirse del mapa).
     */
    @Test
    void veinteSegundosConLasTresClasesSobreVault01() throws Exception {
        World world = new World(MapLoader.loadVault01(), new Random(7));
        HeroClass[] clases = {HeroClass.SHOOTER, HeroClass.TANK, HeroClass.SABOTEUR};
        String[] nombres = {"Ana", "Beto", "Cara"};
        Vec2[] haciaElCentro = {
            new Vec2(0, 1), // P1 (arriba): sur
            new Vec2(1, 0), // P2 (izquierda): este
            new Vec2(-1, 0) // P3 (derecha): oeste
        };
        for (int p = 1; p <= 3; p++) {
            Hero hero = HeroFactory.create(p, nombres[p - 1], clases[p - 1],
                    world.map().spawnCenter(p));
            world.addHero(hero, p);
            world.setMoveIntent(p, haciaElCentro[p - 1]);
        }
        Vec2[] iniciales = new Vec2[3];
        for (int p = 1; p <= 3; p++) {
            iniciales[p - 1] = world.hero(p).position();
        }
        for (int tick = 1; tick <= 600; tick++) {
            world.tick(DT);
            for (int p = 1; p <= 3; p++) {
                comprobarInvariante(world, world.hero(p), tick);
            }
        }
        for (int p = 1; p <= 3; p++) {
            Hero hero = world.hero(p);
            assertNotEquals(iniciales[p - 1], hero.position(),
                    "el héroe " + hero.name() + " no se movió de su spawn en 20 s");
        }
        assertEquals(600, world.tickCount(), "el reloj de ticks debe contar cada tick");
        // En F3 el Núcleo de Energía genera cristales (RF-10): sin combate ni
        // habilidades, los únicos eventos posibles son de cristales.
        for (ve.ucab.crystalheist.event.GameEvent evento : world.drainEvents()) {
            assertTrue(evento instanceof ve.ucab.crystalheist.event.CrystalSpawned
                            || evento instanceof ve.ucab.crystalheist.event.CrystalPicked,
                    "sin combate ni habilidades solo pueden haber eventos de cristales, apareció: "
                            + evento.getClass().getSimpleName());
        }
    }

    /**
     * Determinismo sobre el mapa real: dos mundos con la misma semilla y el
     * mismo patrón de intenciones reproducen posiciones idénticas tick a tick.
     */
    @Test
    void conLaMismaSemillaVault01ReproduceLaSimulacion() throws Exception {
        Vec2[] patron = {
            new Vec2(1, 0), new Vec2(0, 1), new Vec2(-1, 1), new Vec2(0, -1), Vec2.ZERO
        };
        Vec2 spawn = MapLoader.loadVault01().spawnCenter(1);
        Vec2[] finales = new Vec2[2];
        for (int m = 0; m < 2; m++) {
            World world = new World(MapLoader.loadVault01(), new Random(2026));
            Hero hero = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, spawn);
            world.addHero(hero, 1);
            for (int i = 0; i < 300; i++) {
                world.setMoveIntent(1, patron[i % 5]);
                world.tick(DT);
                if (i % 30 == 29) {
                    comprobarInvariante(world, hero, i);
                }
            }
            finales[m] = world.hero(1).position();
        }
        assertNotEquals(spawn, finales[0], "el héroe debió moverse desde el spawn");
        assertEquals(finales[0], finales[1],
                "con la misma semilla vault01 reproduce la simulación idéntica");
    }
}
