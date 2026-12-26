package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.CrystalPicked;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de cristales en el {@link World} (RF-11..13, fase 1 de F3): recogida
 * por colisión, el cristal carried sigue a su portador, el peso reduce la
 * velocidad (fórmula de {@code 01} §4.3) y brillo/detección crecen con el
 * botín. Cada test de regla lleva su caso que la viola y el que la cumple.
 */
class WorldCrystalTest {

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
    private Hero hero;

    @BeforeEach
    void prepararMundo() throws Exception {
        world = new World(MapLoader.load(new StringReader(MAPA_ABIERTO)), new Random(42));
        hero = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        world.addHero(hero, 1);
    }

    // RF-11: un cristal suelto que el héroe pisa se recoge (caso que la viola:
    // el cristal queda sin recoger pese a estar bajo el héroe).

    @Test
    void unCristalSueltoBajoElHeroeSeRecoge() throws Exception {
        world.spawnCrystal(hero.position());
        world.tick(DT);
        assertEquals(1, hero.crystalCount(), "el héroe debe recoger el cristal que pisa");
        assertTrue(world.crystals().get(0).carrierId() == hero.id(),
                "el cristal debe quedar marcado como llevado por el héroe");
    }

    @Test
    void alRecogerEmiteEventoCrystalPicked() throws Exception {
        world.spawnCrystal(hero.position());
        world.drainEvents();
        world.tick(DT);
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(eventos.stream().anyMatch(e -> e instanceof CrystalPicked picked
                        && picked.heroId() == 1),
                "la recogida debe emitir CrystalPicked con el id del héroe");
    }

    // Un cristal suelto que el héroe NO pisa no se recoge (caso que la viola:
    // recogida a distancia).

    @Test
    void unCristalLejanoNoSeRecoge() throws Exception {
        world.spawnCrystal(new Vec2(6.5f, 4.5f));
        world.tick(DT);
        assertEquals(0, hero.crystalCount(),
                "un cristal a varias casillas de distancia no debe recogerse");
        assertTrue(world.crystals().get(0).isLoose(), "el cristal debe quedar suelto");
    }

    // RF-12: el botín pesa — con 10 cristales la velocidad cae al 40 %
    // (fórmula 01 §4.3). Caso que la viola: medir la misma distancia con y
    // sin botín y que no haya diferencia.

    @Test
    void diezCristalesReducenLaVelocidadAlCuarentaPorCiento() throws Exception {
        for (int i = 0; i < 10; i++) {
            world.spawnCrystal(hero.position());
        }
        world.tick(DT);
        assertEquals(10, hero.crystalCount(), "el héroe debe recoger los 10 cristales que pisa");

        Vec2 origenLigero = new Vec2(1.5f, 1.5f);
        Hero ligero = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, origenLigero);
        world.addHero(ligero, 2);
        world.setMoveIntent(1, new Vec2(1, 0));
        world.setMoveIntent(2, new Vec2(1, 0));
        for (int i = 0; i < 20; i++) {
            world.tick(DT);
        }
        float distanciaPesado = hero.position().distanceTo(new Vec2(1.5f, 1.5f));
        float distanciaLigero = ligero.position().distanceTo(origenLigero);
        assertTrue(distanciaPesado < distanciaLigero,
                "con 10 cristales el héroe debe recorrer menos distancia");
        assertEquals(distanciaLigero * 0.4f, distanciaPesado, 0.05f,
                "la velocidad con 10 cristales debe ser el 40 % de la base (01 §4.3)");
    }

    // El cristal carried sigue a su portador (el snapshot lo manda con la
    // posición del héroe). Caso que la viola: quedarse clavado en el sitio.

    @Test
    void elCristalLlevadoSigueAlPortador() throws Exception {
        world.spawnCrystal(hero.position());
        world.tick(DT);
        world.setMoveIntent(1, new Vec2(1, 0));
        for (int i = 0; i < 30; i++) {
            world.tick(DT);
        }
        Crystal crystal = world.crystals().get(0);
        assertEquals(hero.position().x(), crystal.position().x(), 1e-4f,
                "el cristal llevado debe seguir al héroe en X");
        assertEquals(hero.position().y(), crystal.position().y(), 1e-4f,
                "el cristal llevado debe seguir al héroe en Y");
    }

    // Si el portador deja la partida, el cristal queda suelto en el sitio
    // (no se pierde del mundo ni sigue a un fantasma).

    @Test
    void siElPortadorSeVaElCristalQuedaSuelto() throws Exception {
        world.spawnCrystal(hero.position());
        world.tick(DT);
        assertEquals(1, hero.crystalCount());
        world.removeHero(1);
        world.tick(DT);
        assertTrue(world.crystals().get(0).isLoose(),
                "sin portador el cristal debe quedar suelto en el mapa");
    }

    // RF-13: brillo y detección crecen con el botín (delegación del héroe a
    // las fórmulas de GameConfig). Caso que la viola: glow fijo con cristales.

    @Test
    void elBrilloYLaDeteccionCrecenConElBotin() throws Exception {
        assertEquals(GameConfig.GLOW_BASE, hero.glowRadius(), 1e-4f);
        assertEquals(GameConfig.DETECT_BASE, hero.detectRadius(), 1e-4f);
        for (int i = 0; i < 10; i++) {
            world.spawnCrystal(hero.position());
        }
        world.tick(DT);
        assertEquals(GameConfig.glowRadius(10), hero.glowRadius(), 1e-4f,
                "con 10 cristales el radio de brillo debe ser 1.5 + 0.35*10");
        assertEquals(GameConfig.detectRadius(10), hero.detectRadius(), 1e-4f,
                "con 10 cristales el radio de detección debe ser 4.0 + 0.5*10");
        assertTrue(hero.glowRadius() > GameConfig.GLOW_BASE,
                "el brillo debe crecer con el botín");
    }
}
