package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.rules.AwardsComputer.Award;
import ve.ucab.crystalheist.rules.AwardsComputer.Stats;

/**
 * Tests de los premios de cierre (F4 M8, doc 16 §M8): {@link AwardsComputer}
 * es puro y determinista — un título por jugador, en la categoría donde más
 * destaca, con empates rotos por id de héroe y categorías empatadas sin
 * título. Cada regla lleva su caso que la viola y el que la cumple.
 */
class AwardsComputerTest {

    /** Stats base: todo a cero salvo lo que cada test enciende. */
    private static Stats stats(int heroId, int maxWeight, float camo,
            int guards, int blocks, int trapDamage, int deaths) {
        return new Stats(heroId, maxWeight, camo, guards, blocks, trapDamage, deaths);
    }

    // ------------------------------------------------------------------
    // El algoritmo: liderazgo estricto por categoría + un título por
    // jugador (el de mayor margen).
    // ------------------------------------------------------------------

    /** Caso que cumple: Ana carga más peso → «El Codicioso» es suyo. */
    @Test
    void elQueMasCargaGanaElCodicioso() {
        List<Stats> stats = List.of(
                stats(1, 5, 0f, 0, 0, 0, 0), // Ana: 5 unidades
                stats(2, 3, 0f, 0, 0, 0, 0)); // Beto: 3
        List<Award> premios = AwardsComputer.compute(stats);
        assertEquals(1, premios.size(), "solo destaca una categoría con margen");
        assertEquals(1, premios.get(0).heroId(), "gana Ana");
        assertEquals(AwardTitle.CODICIOSO, premios.get(0).title());
    }

    /** Caso que la viola: un empate no destaca → nadie se lleva el título. */
    @Test
    void unEmpateEnUnaCategoriaNoDaTitulo() {
        List<Stats> stats = List.of(
                stats(1, 4, 0f, 0, 0, 0, 0),
                stats(2, 4, 0f, 0, 0, 0, 0)); // mismo peso: nadie destaca
        assertTrue(AwardsComputer.compute(stats).isEmpty(),
                "el empate no es liderazgo estricto: categoría sin título");
    }

    /** Caso que la viola: un jugador no puede acaparar dos títulos. */
    @Test
    void unJugadorSoloGanaElTituloDondeMasDestaca() {
        List<Stats> stats = List.of(
                stats(1, 9, 0f, 0, 2, 0, 0), // Ana: margen 6 en peso, 1 en bloques
                stats(2, 3, 0f, 0, 1, 0, 0));
        List<Award> premios = AwardsComputer.compute(stats);
        assertEquals(1, premios.size(), "Ana solo se lleva un título");
        assertEquals(AwardTitle.CODICIOSO, premios.get(0).title(),
                "gana la categoría de mayor margen (peso 9-3=6 > bloques 2-1=1)");
    }

    /** Caso que la viola: con menos de dos jugadores no hay contra quién
     *  destacar → lista vacía (aunque las stats «destaquen» en abstracto). */
    @Test
    void conMenosDeDosJugadoresNoHayPremios() {
        assertTrue(AwardsComputer.compute(List.of()).isEmpty(), "nadie: sin premios");
        assertTrue(AwardsComputer.compute(List.of(stats(1, 9, 0f, 0, 0, 0, 0)))
                .isEmpty(), "un solo jugador: sin contra quién destacar");
        assertTrue(AwardsComputer.compute(null).isEmpty(), "null tolerado: sin premios");
    }

    // ------------------------------------------------------------------
    // Cada categoría: su caso que cumple y su caso que viola.
    // ------------------------------------------------------------------

    /** «El Fantasma»: manda el tiempo de camuflaje (más es mejor). */
    @Test
    void elFantasmaGanaConMasCamuflaje() {
        List<Stats> conCamo = List.of(
                stats(1, 0, 8f, 0, 0, 0, 0), // Ana: 8 s camuflada
                stats(2, 0, 2f, 0, 0, 0, 0));
        assertEquals(AwardTitle.FANTASMA,
                AwardsComputer.compute(conCamo).get(0).title());
        // Caso que la viola: camuflaje empatado y guardias empatados → nada.
        List<Stats> empatados = List.of(
                stats(1, 0, 5f, 1, 0, 0, 0),
                stats(2, 0, 5f, 1, 0, 0, 0));
        assertTrue(AwardsComputer.compute(empatados).isEmpty(),
                "camuflaje y guardias empatados: el Fantasma no destaca");
    }

    /** «El Fantasma» desempata por menos guardias atraídos (doc 16 §M8:
     *  «más tiempo con Camuflaje o sin ser detectado»). A camuflaje
     *  igualado, el de MENOS guardias es el Fantasma y el de MÁS se lleva
     *  «El Cebo» (mismo margen, categorías distintas). */
    @Test
    void elFantasmaDesempataPorMenosGuardiasAtraidos() {
        List<Stats> stats = List.of(
                stats(1, 0, 5f, 4, 0, 0, 0), // Ana: 5 s camo, 4 guardias
                stats(2, 0, 5f, 1, 0, 0, 0)); // Beto: 5 s camo, 1 guardia
        List<Award> premios = AwardsComputer.compute(stats);
        assertEquals(2, premios.size(), "cada uno se lleva su categoría");
        assertEquals(AwardTitle.FANTASMA, tituloDe(premios, 2),
                "a camuflaje igualado, El Fantasma es el de MENOS guardias");
        assertEquals(AwardTitle.CEBO, tituloDe(premios, 1),
                "y El Cebo es el de MÁS guardias atraídos");
    }

    private static AwardTitle tituloDe(List<Award> premios, int heroId) {
        return premios.stream().filter(a -> a.heroId() == heroId)
                .map(Award::title).findFirst().orElseThrow();
    }

    /** «El Demoledor»: más bloques rotos. */
    @Test
    void elDemoledorGanaRotandoMasBloques() {
        List<Stats> stats = List.of(
                stats(1, 0, 0f, 0, 7, 0, 0),
                stats(2, 0, 0f, 0, 2, 0, 0));
        assertEquals(AwardTitle.DEMOLEDEDOR,
                AwardsComputer.compute(stats).get(0).title());
        // Caso que la viola: empate → sin título.
        List<Stats> empatados = List.of(
                stats(1, 0, 0f, 0, 3, 0, 0),
                stats(2, 0, 0f, 0, 3, 0, 0));
        assertTrue(AwardsComputer.compute(empatados).isEmpty());
    }

    /** «El Artificiero»: más daño con trampas acreditado. */
    @Test
    void elArtificieroGanaConMasDanioDeTrampas() {
        List<Stats> stats = List.of(
                stats(1, 0, 0f, 0, 0, 70, 0),
                stats(2, 0, 0f, 0, 0, 35, 0));
        assertEquals(AwardTitle.ARTIFICIERO,
                AwardsComputer.compute(stats).get(0).title());
        // Caso que la viola: empate → sin título.
        List<Stats> empatados = List.of(
                stats(1, 0, 0f, 0, 0, 35, 0),
                stats(2, 0, 0f, 0, 0, 35, 0));
        assertTrue(AwardsComputer.compute(empatados).isEmpty());
    }

    /** «El Cebo»: más guardias atraídos hacia él. */
    @Test
    void elCeboGanaAtrayendoMasGuardias() {
        List<Stats> stats = List.of(
                stats(1, 0, 0f, 6, 0, 0, 0),
                stats(2, 0, 0f, 2, 0, 0, 0));
        assertEquals(AwardTitle.CEBO, AwardsComputer.compute(stats).get(0).title());
        // Caso que la viola: empate → sin título.
        List<Stats> empatados = List.of(
                stats(1, 0, 0f, 3, 0, 0, 0),
                stats(2, 0, 0f, 3, 0, 0, 0));
        assertTrue(AwardsComputer.compute(empatados).isEmpty());
    }

    /** «El Superviviente»: MENOS muertes es mejor (invertido). */
    @Test
    void elSupervivienteGanaConMenosMuertes() {
        List<Stats> stats = List.of(
                stats(1, 0, 0f, 0, 0, 0, 1), // Ana: 1 muerte
                stats(2, 0, 0f, 0, 0, 0, 4)); // Beto: 4
        assertEquals(AwardTitle.SUPERVIVIENTE,
                AwardsComputer.compute(stats).get(0).title(),
                "gana Ana, que murió menos");
        // Caso que la viola: muertes empatadas → sin título.
        List<Stats> empatados = List.of(
                stats(1, 0, 0f, 0, 0, 0, 2),
                stats(2, 0, 0f, 0, 0, 0, 2));
        assertTrue(AwardsComputer.compute(empatados).isEmpty());
    }

    // ------------------------------------------------------------------
    // Determinismo (regla de oro 4) y estabilidad de códigos (V8).
    // ------------------------------------------------------------------

    /** El cálculo es determinista: la misma entrada da la misma salida,
     *  y el orden de entrada no cambia quiénes ganan (solo el orden de
     *  salida, que sigue el orden de entrada). */
    @Test
    void elCalculoEsDeterministaIndependienteDelOrdenDeEntrada() {
        List<Stats> a = List.of(
                stats(1, 5, 2f, 1, 3, 35, 1),
                stats(2, 3, 6f, 4, 1, 0, 2),
                stats(3, 5, 2f, 1, 3, 35, 0));
        List<Stats> b = new ArrayList<>(a);
        java.util.Collections.reverse(b);
        List<Award> premiosA = AwardsComputer.compute(a);
        List<Award> premiosB = AwardsComputer.compute(b);
        assertEquals(premiosA.size(), premiosB.size(), "mismo número de premios");
        for (Award premio : premiosA) {
            Award equivalente = premiosB.stream()
                    .filter(x -> x.heroId() == premio.heroId())
                    .findFirst().orElseThrow();
            assertEquals(premio.title(), equivalente.title(),
                    "el título de cada jugador no depende del orden de entrada");
        }
        // Dos corridas con la misma entrada: idénticas.
        assertEquals(premiosA, AwardsComputer.compute(a));
    }

    /** Los códigos de título son estables (protocolo V8): 0-5 en orden de
     *  tabla y {@link AwardTitle#fromCode(int)} los recupera. Mover un
     *  código rompería a los clientes vieos — este test lo casa. */
    @Test
    void losCodigosDeTituloSonEstables() {
        assertEquals(0, AwardTitle.CODICIOSO.code());
        assertEquals(1, AwardTitle.FANTASMA.code());
        assertEquals(2, AwardTitle.DEMOLEDEDOR.code());
        assertEquals(3, AwardTitle.ARTIFICIERO.code());
        assertEquals(4, AwardTitle.CEBO.code());
        assertEquals(5, AwardTitle.SUPERVIVIENTE.code());
        for (AwardTitle titulo : AwardTitle.values()) {
            assertEquals(titulo, AwardTitle.fromCode(titulo.code()),
                    "fromCode recupera " + titulo);
        }
        assertEquals(null, AwardTitle.fromCode(99), "código desconocido: null");
    }
}