package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.CrystalDeposited;
import ve.ucab.crystalheist.event.SurgeFired;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Tests del cristal mayor (F4 M5, doc 16 §M5): nace con la sobrecarga
 * (vale y pesa <b>3</b> unidades), las fórmulas de {@code 01} §4.3 (velocidad,
 * brillo, detección) lo cuentan como tres, se deposita sumando 3 y se
 * derrama al morir conservando su valor. Con el flag {@code bigCrystal}
 * apagado no existe: el peso coincide con el número de cristales y el juego
 * es el exacto del PDF (regla dura de F4). Cada test lleva su caso que la
 * viola y el que la cumple.
 */
class WorldBigCrystalTest {

    /** Solo cristal mayor prendido: aísla M5 del resto de interruptores. */
    private static final Features SOLO_MAYOR =
            new Features(false, false, false, false, true, false, false, false, false);

    /** Sobrecarga prendida (sin marca de líder): para la ráfaga con mayor. */
    private static final Features SOBRECARGA =
            new Features(false, true, false, false, false, false, false, false, false);

    /** Sobrecarga + cristal mayor: la ráfaga suelta uno grande. */
    private static final Features SOBRECARGA_Y_MAYOR =
            new Features(false, true, false, false, true, false, false, false, false);

    /** 9x7 con spawns a/b/c y zonas de P1 (7,2), P2 (1,4) y P3 (7,4). */
    private static final String MAPA = """
            #########
            #.......#
            #.a....1#
            #.......#
            #2.....3#
            #....b.c#
            #########
            """;

    /** 11x7 con Núcleo en (5,3), SIN guardias (el test de la ráfaga). */
    private static final String MAPA_NUCLEO = """
            ###########
            #.........#
            #.........#
            #....C....#
            #.........#
            #a...b...c#
            ###########
            """;

    private static final float DT = 1f / 30f;

    private static World nuevoWorld(String mapa, Features features) throws Exception {
        return new World(MapLoader.load(new StringReader(mapa)), new Random(42),
                MatchRules.of(Mutator.NONE), features);
    }

    /**
     * Avanza el mundo con ticks de 1/30 s hasta cruzar {@code segundos} de
     * reloj (mismo criterio que {@code WorldSurgeTest}: los umbrales del
     * Núcleo se comparan con el tick que cruza, sin acumulación binaria).
     */
    private static void avanzarHasta(World world, float segundos) {
        int maxTicks = Math.round((segundos + 1f) * GameConfig.TICK_RATE);
        for (int i = 0; i < maxTicks && world.now() < segundos; i++) {
            world.tick(DT);
        }
        assertTrue(world.now() >= segundos - 1e-3f,
                "el reloj debe llegar a " + segundos + " s (quedó en " + world.now() + ")");
    }

    // ------------------------------------------------------------------
    // El modelo: kind normal = 1, mayor = 3
    // ------------------------------------------------------------------

    // Caso que viola: markMayor no cambia el kind (el cristal seguiría
    // valiendo 1 y la sobrecarga no arriesgaría nada).

    @Test
    void elCristalMayorValeTresYElNormalUno() {
        Crystal normal = new Crystal(1, new Vec2(1.5f, 1.5f));
        assertEquals(Crystal.KIND_NORMAL, normal.kind(), "el cristal nace normal");
        assertEquals(1, normal.kind(), "el kind normal es 1");
        Crystal mayor = new Crystal(2, new Vec2(2.5f, 2.5f));
        mayor.markMayor();
        assertEquals(Crystal.KIND_MAYOR, mayor.kind(), "markMayor debe dejalo en 3");
        assertEquals(3, mayor.kind(), "el cristal mayor vale 3 unidades");
        assertTrue(mayor.isMayor());
        assertTrue(!normal.isMayor());
    }

    // ------------------------------------------------------------------
    // Las fórmulas de 01 §4.3 cuentan el mayor como tres
    // ------------------------------------------------------------------

    // Caso que viola: brillo y detección contaran cristales (1) en vez de
    // unidades de peso (3): «brilla como tres» sería mentira.

    @Test
    void brilloYDeteccionCuentanElMayorComoTres() throws Exception {
        World world = nuevoWorld(MAPA, SOLO_MAYOR);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                world.map().spawnCenter(1));
        world.addHero(ana, 1);
        Crystal mayor = world.spawnCrystal(ana.position());
        mayor.markMayor();
        world.tick(DT);
        assertEquals(1, ana.crystalCount(), "el héroe lleva UN cristal…");
        assertEquals(3, ana.weightUnits(), "…pero de 3 unidades de peso");
        assertEquals(GameConfig.glowRadius(3), ana.glowRadius(), 1e-4f,
                "el brillo debe ser el de 3 cristales (glowRadius de 01 §4.3)");
        assertEquals(GameConfig.detectRadius(3), ana.detectRadius(), 1e-4f,
                "la detección debe ser la de 3 cristales");
    }

    // Caso que viola: el mayor pesa distinto de tres normales (el playtest
    // mediría speeds diferentes con el mismo botín «valioso»).

    @Test
    void elMayorPesaIgualQueTresCristalesNormales() throws Exception {
        World world = nuevoWorld(MAPA, SOLO_MAYOR);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                world.map().spawnCenter(1));
        Hero beto = HeroFactory.create(2, "Beto", HeroClass.SHOOTER,
                world.map().spawnCenter(2));
        world.addHero(ana, 1);
        world.addHero(beto, 2);
        Crystal mayor = world.spawnCrystal(ana.position());
        mayor.markMayor(); // Ana: 1 cristal de 3 unidades
        for (int i = 0; i < 3; i++) {
            world.spawnCrystal(beto.position()); // Beto: 3 cristales de 1
        }
        world.tick(DT);
        assertEquals(3, ana.weightUnits());
        assertEquals(3, beto.weightUnits());
        // Mismo peso → misma velocidad (fórmula determinista de 01 §4.3).
        world.setMoveIntent(1, new Vec2(1, 0));
        world.setMoveIntent(2, new Vec2(1, 0));
        for (int i = 0; i < 20; i++) {
            world.tick(DT);
        }
        float distanciaAna = ana.position().x() - world.map().spawnCenter(1).x();
        float distanciaBeto = beto.position().x() - world.map().spawnCenter(2).x();
        assertEquals(distanciaBeto, distanciaAna, 1e-3f,
                "con el mismo peso (3 unidades) la velocidad debe ser idéntica");
    }

    // Caso que viola: con el flag apagado el peso se separa del conteo y el
    // juego deja de ser el del PDF.

    @Test
    void conElFlagApagadoElPesoEsElConteoYElJuegoEsElDelPdf() throws Exception {
        World world = nuevoWorld(MAPA, Features.NONE);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                world.map().spawnCenter(1));
        world.addHero(ana, 1);
        for (int i = 0; i < 3; i++) {
            world.spawnCrystal(ana.position());
        }
        world.tick(DT);
        assertEquals(3, ana.crystalCount());
        assertEquals(ana.crystalCount(), ana.weightUnits(),
                "con bigCrystal apagado el peso debe coincidir con el conteo");
        assertEquals(GameConfig.glowRadius(ana.crystalCount()), ana.glowRadius(), 1e-4f,
                "las fórmulas deben quedar exactas al PDF");
        assertEquals(GameConfig.detectRadius(ana.crystalCount()), ana.detectRadius(), 1e-4f);
    }

    // ------------------------------------------------------------------
    // Depósito y derrame: el valor viaja con el cristal
    // ------------------------------------------------------------------

    // Caso que viola: depositar un mayor contara 1 (regalaría 2 unidades de
    // puntaje) o el evento mentiría sobre lo depositado.

    @Test
    void depositarElMayorSumaTresAlPuntaje() throws Exception {
        World world = nuevoWorld(MAPA, SOLO_MAYOR);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                world.map().spawnCenter(1));
        world.addHero(ana, 1);
        Crystal mayor = world.spawnCrystal(ana.position());
        mayor.markMayor();
        world.tick(DT); // lo recoge
        ana.setPosition(new Vec2(7.5f, 2.5f)); // centro de su zona (7, 2)
        world.drainEvents();
        world.tick(DT); // deposita
        assertEquals(3, ana.depositedCount(),
                "el cristal mayor debe depositar como 3 unidades (RF-11 + M5)");
        assertEquals(0, ana.crystalCount(), "el inventario debe vaciarse");
        assertTrue(world.drainEvents().stream().anyMatch(e -> e instanceof CrystalDeposited
                        depositado && depositado.heroId() == 1 && depositado.count() == 3),
                "CrystalDeposited debe llevar las 3 unidades depositadas");
    }

    // Caso que viola: el derrame pierde el valor (el cristal renacería
    // normal y la muerte regalaría 2 unidades al que lo recoja).

    @Test
    void elDerrameConservaElValorDelMayor() throws Exception {
        World world = nuevoWorld(MAPA, SOLO_MAYOR);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                world.map().spawnCenter(1));
        Hero beto = HeroFactory.create(2, "Beto", HeroClass.TANK,
                world.map().spawnCenter(2));
        world.addHero(ana, 1);
        world.addHero(beto, 2);
        Crystal mayor = world.spawnCrystal(ana.position());
        mayor.markMayor();
        world.tick(DT); // Ana lo recoge
        beto.setPosition(ana.position()); // Beto encima del sitio de la muerte
        ana.takeDamage(9999);
        world.tick(DT); // Ana muere, derrama y Beto recoge en el mismo tick
        assertEquals(0, ana.crystalCount(), "Ana debe haber derramado todo al morir");
        assertEquals(3, beto.weightUnits(),
                "Beto debe recoger el cristal mayor intacto (3 unidades de peso)");
        assertTrue(beto.crystalCount() == 1 && beto.weightUnits() == 3,
                "debe llevar UN cristal que pesa 3 (no tres cristales)");
    }

    // ------------------------------------------------------------------
    // La sobrecarga suelta UN cristal mayor (con el flag prendido)
    // ------------------------------------------------------------------

    // Caso que viola: la ráfaga no lleva mayor (la decisión «me arriesgo o
    // no» del doc 16 §M5 no existiría) o lleva más de uno.

    @Test
    void laSobrecargaSueltaUnCristalMayor() throws Exception {
        World world = nuevoWorld(MAPA_NUCLEO, SOBRECARGA_Y_MAYOR);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 5.5f)); // lejos del Núcleo: no interfiere
        world.addHero(ana, 1);
        world.drainEvents();
        avanzarHasta(world, GameConfig.SURGE_FIRST_SECONDS + 0.5f);
        assertTrue(world.drainEvents().stream().anyMatch(SurgeFired.class::isInstance),
                "la sobrecarga debe haber disparado a los 60 s");
        List<Crystal> rafaga = world.crystals().stream().filter(Crystal::isSurge).toList();
        assertEquals(GameConfig.SURGE_BURST_CRYSTALS, rafaga.size(),
                "la ráfaga debe soltar sus 4 cristales");
        assertEquals(1, rafaga.stream().filter(Crystal::isMayor).count(),
                "exactamente UN cristal de la ráfaga debe ser el mayor");
    }

    // Caso que viola: con el flag apagado la ráfaga lleva mayor (el juego
    // dejaría de ser el del PDF).

    @Test
    void conElFlagApagadoLaRafagaNoLlevaMayor() throws Exception {
        World world = nuevoWorld(MAPA_NUCLEO, SOBRECARGA);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(1.5f, 5.5f));
        world.addHero(ana, 1);
        avanzarHasta(world, GameConfig.SURGE_FIRST_SECONDS + 0.5f);
        assertEquals(0, world.crystals().stream().filter(Crystal::isMayor).count(),
                "con bigCrystal apagado ningún cristal puede ser mayor");
        assertEquals(GameConfig.SURGE_BURST_CRYSTALS,
                world.crystals().stream().filter(Crystal::isSurge).count(),
                "la ráfaga normal debe salir igual (4 cristales)");
    }
}