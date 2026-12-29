package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.SurgeFired;
import ve.ucab.crystalheist.event.SurgeWarning;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.GuardStateType;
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
 * Tests de la sobrecarga del Núcleo (F4 M2, doc 16 §M2): primera a los 60 s
 * de reloj de mundo (reloj inyectado, regla de oro 4), aviso 5 s antes,
 * intervalo de 75 s, máximo 4 por partida, ráfaga de 4 cristales alrededor
 * (que <b>no cuentan</b> para el tope de sueltos —interpretación de la tabla
 * del doc 16, anotada en {@code docs/decisiones.md}—) y todos los guardias a
 * Búsqueda hacia el centro. Cada test lleva su caso que la viola y el que la
 * cumple.
 */
class WorldSurgeTest {

    /** Solo sobrecarga prendida: aísla M2 del resto de interruptores. */
    private static final Features SOLO_SOBRECARGA =
            new Features(false, true, false, false, false, false, false, false, false);

    /** 13x9 con Núcleo en (6,4), guardia en (1,1) y spawns a/b/c. */
    private static final String MAPA_NUCLEO = """
            #############
            #G..........#
            #...........#
            #...........#
            #.....C.....#
            #...........#
            #...........#
            #a....b....c#
            #############
            """;

    /** 11x7 con Núcleo en (5,3), SIN guardias (el test del tope). */
    private static final String MAPA_SIN_GUARDIAS = """
            ###########
            #.........#
            #.........#
            #....C....#
            #.........#
            #a...b...c#
            ###########
            """;

    private static final float DT = 1f / 30f;

    private static World world(String mapa, Features features, MatchRules rules)
            throws Exception {
        return new World(MapLoader.load(new StringReader(mapa)), new Random(7),
                rules, features);
    }

    private static long contar(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return eventos.stream().filter(tipo::isInstance).count();
    }

    private static List<Crystal> sueltos(World world, boolean soloSurge) {
        return world.crystals().stream()
                .filter(c -> c.isLoose() && c.isSurge() == soloSurge).toList();
    }

    /**
     * Avanza el mundo con ticks de 1/30 s hasta cruzar {@code segundos} de
     * reloj (el tick que cruza ya corre con {@code now ≥ segundos}: los
     * umbrales del Núcleo se comparan así, sin depender de la acumulación
     * binaria de {@code 1/30}).
     */
    private static void avanzarHasta(World world, float segundos) {
        int maxTicks = Math.round((segundos + 1f) * GameConfig.TICK_RATE);
        for (int i = 0; i < maxTicks && world.now() < segundos; i++) {
            world.tick(DT);
        }
        assertTrue(world.now() >= segundos - 1e-3f,
                "el reloj debe llegar a " + segundos + " s (quedó en " + world.now() + ")");
    }

    @Test
    void elAvisoSuenaCincoSegundosAntes() throws Exception {
        // Caso que viola: sin el aviso, la ráfaga sería traicionera (el doc
        // 16 §M2: «durante el aviso, elegir ir o no ir es la decisión»).
        World w = world(MAPA_NUCLEO, SOLO_SOBRECARGA, MatchRules.of(Mutator.NONE));
        w.spawnInitialGuards();
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(11.5f, 7.5f)); // lejos: no interfiere
        w.addHero(heroe, 1);
        w.drainEvents();
        avanzarHasta(w, GameConfig.SURGE_FIRST_SECONDS - GameConfig.SURGE_WARNING_SECONDS);
        List<GameEvent> eventos = w.drainEvents();
        assertEquals(1, contar(eventos, SurgeWarning.class),
                "a los 55 s debe sonar el aviso (60 − 5)");
        SurgeWarning aviso = (SurgeWarning) eventos.stream()
                .filter(SurgeWarning.class::isInstance).findFirst().orElseThrow();
        assertEquals((int) GameConfig.SURGE_WARNING_SECONDS, aviso.seconds());
        assertEquals(0, contar(eventos, SurgeFired.class),
                "la ráfaga aún no debe haber salido");
        // Un tick más: el aviso no se repite (una vez por sobrecarga).
        w.tick(DT);
        assertEquals(0, contar(w.drainEvents(), SurgeWarning.class),
                "el aviso no se repite");
    }

    @Test
    void laSobrecargaDisparaALosSesentaSegundos() throws Exception {
        // Caso que viola: con el reloj mal arrancado, la ráfaga saldría antes
        // o después de los 60 s esperados.
        World w = world(MAPA_NUCLEO, SOLO_SOBRECARGA, MatchRules.of(Mutator.NONE));
        w.spawnInitialGuards();
        Guard g = w.guards().get(0);
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(11.5f, 7.5f));
        w.addHero(heroe, 1);
        w.drainEvents();
        avanzarHasta(w, GameConfig.SURGE_FIRST_SECONDS);
        List<GameEvent> eventos = w.drainEvents();
        assertEquals(1, contar(eventos, SurgeFired.class),
                "a los 60 s debe dispararse la sobrecarga");
        assertEquals(GameConfig.SURGE_BURST_CRYSTALS, sueltos(w, true).size(),
                "la ráfaga son 4 cristales de sobrecarga");
        assertEquals(GuardStateType.SEARCH, g.stateType(),
                "todos los guardias pasan a Búsqueda hacia el Núcleo");
    }

    @Test
    void nuncaSuperaCuatroSobrecargasPorPartida() throws Exception {
        // Caso que viola: sin el tope, la ráfaga seguiría cada 75 s hasta el
        // final de la partida (5ª a los 360 s, 6ª a los 435 s…).
        World w = world(MAPA_NUCLEO, SOLO_SOBRECARGA, MatchRules.of(Mutator.NONE));
        w.spawnInitialGuards();
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(11.5f, 7.5f));
        w.addHero(heroe, 1);
        w.drainEvents();
        // La 4ª sobrecarga es a los 60 + 75×3 = 285 s; la 5ª (prohibida)
        // sería a los 360 s. Se corre hasta 366 para dar margen.
        avanzarHasta(w, 366f);
        List<GameEvent> eventos = w.drainEvents();
        assertEquals(GameConfig.SURGE_MAX_PER_MATCH, contar(eventos, SurgeFired.class),
                "exactamente 4 sobrecargas en 366 s");
        assertEquals(GameConfig.SURGE_MAX_PER_MATCH, contar(eventos, SurgeWarning.class),
                "y exactamente 4 avisos");
        assertEquals(GameConfig.SURGE_MAX_PER_MATCH * GameConfig.SURGE_BURST_CRYSTALS,
                sueltos(w, true).size(), "4 ráfagas × 4 cristales = 16 de sobrecarga");
    }

    @Test
    void laRafagaIgnoraElTopePeroNoLoOcupa() throws Exception {
        // Caso que viola (doble): (a) si la ráfaga respetara el tope, con el
        // mapa lleno no saldrían los 4 cristales; (b) si los cristales de
        // sobrecarga contaran para el tope, el generador normal quedaría
        // tapado para siempre tras la ráfaga.
        // Reglas a medida: cristal normal cada 4 s y tope de 2 sueltos (así
        // el mapa se llena rápido y la ráfaga es el único evento grande).
        MatchRules apretado = new MatchRules(1f, 1f, 1f, 4f, 2, 480, 5f, 1f, 1f);
        World w = world(MAPA_SIN_GUARDIAS, SOLO_SOBRECARGA, apretado);
        w.drainEvents();
        // t≈4 y t≈8: dos normales (tope lleno). Se da margen sobre los 8 s
        // exactos porque 1/30 no es exacto en binario: el tick que cruza
        // puede caer un peldaño por debajo del umbral.
        avanzarHasta(w, 9f);
        assertEquals(2, w.looseCrystalCountExcludingSurge());
        assertEquals(0, sueltos(w, true).size());
        avanzarHasta(w, GameConfig.SURGE_FIRST_SECONDS); // t=60: ráfaga
        // (a) La ráfaga sale aunque el tope estuviera lleno.
        assertEquals(GameConfig.SURGE_BURST_CRYSTALS, sueltos(w, true).size(),
                "la ráfaga ignora el tope: salen los 4 iguales");
        // (b) Pero no ocupan plaza: el contador del tope sigue en 2.
        assertEquals(2, w.looseCrystalCountExcludingSurge(),
                "los cristales de sobrecarga no cuentan para el tope");
        assertEquals(6, w.looseCrystalCount(), "2 normales + 4 de sobrecarga");
        // Y el generador normal no queda tapado: se recogen los 2 normales
        // (héroes encima) y en ese mismo tick vuelve a salir uno, con 4 de
        // sobrecarga en el mapa (≥ tope de 2 si se contara).
        List<Crystal> normales = sueltos(w, false);
        Hero recogedor1 = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                normales.get(0).position());
        Hero recogedor2 = HeroFactory.create(2, "Beto", HeroClass.SHOOTER,
                normales.get(1).position());
        w.addHero(recogedor1, 1);
        w.addHero(recogedor2, 2);
        w.tick(DT); // updateCrystals los recoge y el Núcleo vuelve a spawnear
        assertEquals(1, w.looseCrystalCountExcludingSurge(),
                "con hueco de nuevo, el generador normal sigue trabajando");
        assertEquals(5, w.looseCrystalCount(),
                "1 normal nuevo + 4 de sobrecarga (que no cuentan para el tope)");
    }

    @Test
    void conElInterruptorApagadoNoHaySobrecarga() throws Exception {
        // Caso que viola: si el gate de Features faltara, habrían avisos,
        // ráfagas y guardias alertados con el flag apagado (el PDF no tiene
        // sobrecarga: debe ser exacto).
        World w = world(MAPA_NUCLEO, Features.NONE, MatchRules.of(Mutator.NONE));
        w.spawnInitialGuards();
        Guard g = w.guards().get(0);
        w.drainEvents();
        avanzarHasta(w, 70f); // más que sobran para las 60 s
        List<GameEvent> eventos = w.drainEvents();
        assertEquals(0, contar(eventos, SurgeWarning.class), "sin aviso");
        assertEquals(0, contar(eventos, SurgeFired.class), "sin ráfaga");
        assertTrue(sueltos(w, true).isEmpty(), "sin cristales de sobrecarga");
        // Sin héroes que detectar, el guardia solo puede patrullar.
        assertEquals(GuardStateType.PATROL, g.stateType());
    }
}