package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.event.CrystalSpawned;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests del {@link EnergyCore} (RF-10, fase 1 de F3): el Núcleo genera un
 * cristal cada {@link GameConfig#CRYSTAL_SPAWN_SECONDS} segundos de reloj de
 * mundo, respeta el tope de {@link GameConfig#MAX_LOOSE_CRYSTALS} sueltos y
 * es determinista con la semilla inyectada. Cada test de regla lleva su caso
 * que la viola y el que la cumple.
 */
class EnergyCoreTest {

    /** Mapa 7x6 con Núcleo en la casilla (3,2) y spawn de P1 en (1,3). */
    private static final String MAPA_CON_NUCLEO = """
            #######
            #.....#
            #..C..#
            #a....#
            #.....#
            #######
            """;

    private static final float DT = 1f / 30f;

    private World world;

    @BeforeEach
    void prepararMundo() throws Exception {
        world = new World(MapLoader.load(new StringReader(MAPA_CON_NUCLEO)), new Random(42));
    }

    /** Acumula {@code segundos} de reloj de mundo ticks a {@code TICK_RATE}. */
    private static void avanzarSegundos(World mundo, float segundos) {
        int ticks = Math.round(segundos * GameConfig.TICK_RATE);
        for (int i = 0; i < ticks; i++) {
            mundo.tick(DT);
        }
    }

    // RF-10: el cristal aparece al vencer el periodo, no antes (caso que la
    // viola: aparecer antes de los 6 s) y sí al vencerlos.

    @Test
    void elPrimerCristalSaleALosSeisSegundos() throws Exception {
        avanzarSegundos(world, GameConfig.CRYSTAL_SPAWN_SECONDS - 0.1f);
        assertEquals(0, world.crystals().size(),
                "a los 5.9 s el Núcleo todavía no debe haber generado nada");
        avanzarSegundos(world, 0.2f);
        assertEquals(1, world.crystals().size(),
                "a los 6.1 s debe existir el primer cristal");
    }

    @Test
    void generaUnCristalPorPeriodo() throws Exception {
        avanzarSegundos(world, 13.0f);
        assertEquals(2, world.crystals().size(),
                "a los 13 s debe haber dos cristales (6 s y 12 s), no uno ni tres");
    }

    @Test
    void emiteEventoPorCadaCristal() throws Exception {
        avanzarSegundos(world, GameConfig.CRYSTAL_SPAWN_SECONDS + 0.1f);
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(eventos.stream().anyMatch(e -> e instanceof CrystalSpawned),
                "el nacimiento de un cristal debe emitir CrystalSpawned");
    }

    // RF-10: tope de cristales sueltos (caso que la viola: un noveno cristal
    // suelto con el tope lleno).

    @Test
    void respetaElTopeDeCristalesSueltos() throws Exception {
        avanzarSegundos(world, 66.0f);
        assertEquals(GameConfig.MAX_LOOSE_CRYSTALS, world.looseCrystalCount(),
                "con el mapa lleno de cristales sueltos no debe aparecer un noveno");
        avanzarSegundos(world, 12.0f);
        assertEquals(GameConfig.MAX_LOOSE_CRYSTALS, world.crystals().size(),
                "seguir esperando no debe acumular cristales por encima del tope");
    }

    @Test
    void alRecogerUnCristalElNucleoRepon() throws Exception {
        // 55 s: los 8 cristales ya salieron (6..48 s) y el temporizador
        // quedó "listo" con el tope lleno.
        avanzarSegundos(world, 55.0f);
        assertEquals(GameConfig.MAX_LOOSE_CRYSTALS, world.looseCrystalCount());
        // Un héroe sobre un cristal lo recoge: queda un hueco y el Núcleo
        // suelta el pendiente en el siguiente tick.
        Hero hero = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                world.crystals().get(0).position());
        world.addHero(hero, 1);
        world.tick(DT);
        assertTrue(hero.crystalCount() >= 1,
                "el héroe debe recoger al menos el cristal que pisa (del racimo disperso puede recoger varios)");
        // El pendiente sale en el MISMO tick: updateCrystals (paso 6) va antes
        // que energyCore.tick (paso 7) en el orden fijo de 02 §8, así que al
        // abrirse hueco el Núcleo lo suelta de inmediato: 8 + 1 repuesto.
        assertEquals(9, world.crystals().size(),
                "con hueco bajo el tope el Núcleo suelta el cristal pendiente en el mismo tick");
        int antes = world.crystals().size();
        world.tick(DT);
        assertEquals(antes, world.crystals().size(),
                "sin vencer el periodo no debe aparecer otro cristal");
    }

    // Regla de oro 4: determinismo con semilla inyectada (caso que la viola:
    // posiciones distintas con la misma semilla).

    @Test
    void conLaMismaSemillaSaleLaMismaSecuencia() throws Exception {
        World otro = new World(
                MapLoader.load(new StringReader(MAPA_CON_NUCLEO)), new Random(42));
        avanzarSegundos(world, 20.0f);
        avanzarSegundos(otro, 20.0f);
        List<Crystal> mios = world.crystals();
        List<Crystal> suyos = otro.crystals();
        assertEquals(3, mios.size(), "a los 20 s deben existir 3 cristales (6, 12 y 18 s)");
        assertEquals(mios.size(), suyos.size(), "misma semilla: misma cantidad de cristales");
        for (int i = 0; i < mios.size(); i++) {
            assertEquals(mios.get(i).id(), suyos.get(i).id());
            assertEquals(mios.get(i).position().x(), suyos.get(i).position().x(), 1e-6f);
            assertEquals(mios.get(i).position().y(), suyos.get(i).position().y(), 1e-6f);
        }
    }

    // La dispersión ocurre dentro de la casilla del Núcleo (para que los
    // cristales apilados se distingan sin salirse del piso).

    @Test
    void losCristalesNacenDentroDeLaCasillaDelNucleo() throws Exception {
        Vec2 core = world.map().core();
        avanzarSegundos(world, GameConfig.CRYSTAL_SPAWN_SECONDS * GameConfig.MAX_LOOSE_CRYSTALS);
        for (Crystal crystal : world.crystals()) {
            assertTrue(crystal.position().x() >= core.x()
                            && crystal.position().x() <= core.x() + 1f,
                    "el cristal " + crystal.id() + " debe nacer dentro de la casilla del Núcleo en X");
            assertTrue(crystal.position().y() >= core.y()
                            && crystal.position().y() <= core.y() + 1f,
                    "el cristal " + crystal.id() + " debe nacer dentro de la casilla del Núcleo en Y");
        }
    }

    // Un mapa sin casilla de Núcleo no genera cristales (los mapas de test
    // abiertos de WorldTest no tienen 'C').

    @Test
    void unMapaSinNucleoNoGeneraCristales() throws Exception {
        World sinNucleo = new World(MapLoader.load(new StringReader("""
                #####
                #...#
                #...#
                #####
                """)), new Random(7));
        avanzarSegundos(sinNucleo, 30.0f);
        assertEquals(0, sinNucleo.crystals().size(),
                "sin casilla de Núcleo el mundo no debe generar cristales");
    }
}
