package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.LeaderCleared;
import ve.ucab.crystalheist.event.LeaderMarked;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Tests de la marca de líder (F4 M4, doc 16 §M4): el héroe con el mayor
 * <b>total</b> (depositados + unidades de peso cargadas) desde
 * {@value GameConfig#LEADER_MARK_TOTAL} se marca con {@link LeaderMarked}
 * (los demás ven la flecha pulsante, él el ícono «Marcado»); se cancela con
 * {@link LeaderCleared} cuando baja del umbral o se va de la partida; un
 * retador necesita superarlo de forma <b>estricta</b> (los empates dejan
 * firme al vigente: determinismo, regla de oro 4). Cada test lleva su caso
 * que la viola y el que la cumple.
 *
 * <p>Mapa con spawns a/b/c y zonas 1/2/3 (el mismo de {@code WorldLifeTest})
 * para poder probar también el total vía depósito.</p>
 */
class WorldLeaderTest {

    /** Solo marca de líder prendida: aísla M4 del resto de interruptores. */
    private static final Features SOLO_LIDER =
            new Features(false, false, false, true, false, false, false, false, false);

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

    private static final float DT = 1f / 30f;

    private World world;
    private Hero ana;  // jugadora 1
    private Hero beto; // jugador 2

    @BeforeEach
    void preparar() throws Exception {
        world = nuevoWorld(SOLO_LIDER);
        ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, world.map().spawnCenter(1));
        world.addHero(ana, 1);
        beto = HeroFactory.create(2, "Beto", HeroClass.TANK, world.map().spawnCenter(2));
        world.addHero(beto, 2);
        world.drainEvents();
    }

    private static World nuevoWorld(Features features) throws Exception {
        return new World(MapLoader.load(new StringReader(MAPA)), new Random(42),
                MatchRules.of(Mutator.NONE), features);
    }

    private static boolean hay(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return eventos.stream().anyMatch(tipo::isInstance);
    }

    // ------------------------------------------------------------------
    // Umbral: nadie se marca por debajo de LEADER_MARK_TOTAL
    // ------------------------------------------------------------------

    // Caso que viola: marcar con 5 (uno menos del umbral).

    @Test
    void bajoElUmbralNadieSeMarca() {
        ana.addDeposited(GameConfig.LEADER_MARK_TOTAL - 1); // 5: uno corto
        world.tick(DT);
        assertEquals(-1, world.markedLeaderId(),
                "con total 5 nadie debe estar marcado (umbral " + GameConfig.LEADER_MARK_TOTAL + ")");
        assertTrue(world.drainEvents().stream()
                        .noneMatch(e -> e instanceof LeaderMarked),
                "bajo el umbral no debe emitirse LeaderMarked");
    }

    // Caso que cumple: al cruzar el umbral sale LeaderMarked con su id.

    @Test
    void alAlcanzarElUmbralSeEmiteLeaderMarked() {
        ana.addDeposited(GameConfig.LEADER_MARK_TOTAL); // 6: exacto
        world.tick(DT);
        assertEquals(1, world.markedLeaderId(), "el héroe con total 6 debe quedar marcado");
        assertTrue(world.drainEvents().stream()
                        .anyMatch(e -> e instanceof LeaderMarked m && m.heroId() == 1),
                "al alcanzar el umbral debe emitirse LeaderMarked con el id del héroe");
    }

    // El botín CARGADO cuenta para el total (depósito + peso). Caso que
    // viola: contar solo los depositados (con 5 depositados + 1 cargado no
    // se marcaría).

    @Test
    void elBotinCargadoCuentaParaElTotal() {
        ana.addDeposited(GameConfig.LEADER_MARK_TOTAL - 1); // 5 depositados
        world.spawnCrystal(ana.position()); // + 1 cargado = 6
        world.tick(DT);
        assertEquals(1, ana.crystalCount(), "el cristal debe recogerse en el tick");
        assertEquals(1, world.markedLeaderId(),
                "5 depositados + 1 cargado = 6: el héroe debe quedar marcado");
    }

    // ------------------------------------------------------------------
    // Traspaso: un retador estrictamente mayor toma la marca
    // ------------------------------------------------------------------

    // Caso que viola: la marca no cambia de manos (Ana sigue marcada con
    // Beto por encima).

    @Test
    void unRetadorEstrictamenteMayorTomaLaMarca() {
        ana.addDeposited(6);
        world.tick(DT); // Ana marcada
        assertEquals(1, world.markedLeaderId());
        world.drainEvents();
        beto.addDeposited(7); // estrictamente mayor
        world.tick(DT);
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(hay(eventos, LeaderCleared.class),
                "el traspaso de marca debe cancelar la anterior (LeaderCleared)");
        assertTrue(eventos.stream()
                        .anyMatch(e -> e instanceof LeaderMarked m && m.heroId() == 2),
                "la marca debe pasar al retador (LeaderMarked con su id)");
        assertEquals(2, world.markedLeaderId(), "el retador debe quedar marcado");
    }

    // Caso que viola: el empate cambia la marca (parpadeo de eventos cada
    // tick). El vigente se queda.

    @Test
    void elEmpateDejaFirmeAlVigente() {
        ana.addDeposited(6);
        world.tick(DT); // Ana marcada
        world.drainEvents();
        beto.addDeposited(6); // empate exacto
        world.tick(DT);
        assertEquals(1, world.markedLeaderId(),
                "en el empate el líder vigente debe quedarse la marca");
        assertTrue(world.drainEvents().stream()
                        .noneMatch(e -> e instanceof LeaderMarked || e instanceof LeaderCleared),
                "el empate no debe emitir eventos (sin parpadeo)");
    }

    // ------------------------------------------------------------------
    // Cancelación: bajar del umbral o irse de la partida
    // ------------------------------------------------------------------

    // Caso que viola: la marca sobrevive a la muerte (Ana lleva 6, muere y
    // derrama: su total cae a 0 y nadie la señala).

    @Test
    void bajarDelUmbralCancelaLaMarca() {
        for (int i = 0; i < GameConfig.LEADER_MARK_TOTAL; i++) {
            world.spawnCrystal(ana.position()); // 6 cargados = total 6
        }
        world.tick(DT);
        assertEquals(6, ana.crystalCount(), "Ana debe recoger los 6 cristales");
        assertEquals(1, world.markedLeaderId(), "con 6 cargados Ana debe quedar marcada");
        world.drainEvents();
        ana.takeDamage(9999);
        world.tick(DT); // muere, derrama y el total cae a 0
        assertTrue(hay(world.drainEvents(), LeaderCleared.class),
                "al bajar del umbral la marca debe cancelarse (LeaderCleared)");
        assertEquals(-1, world.markedLeaderId(), "nadie debe quedar marcado");
    }

    // Caso que viola: al irse el líder marcado la marca queda colgando en
    // un id que ya no está en la partida.

    @Test
    void elLiderQueSeVaDeLaPartidaSeRecalcula() {
        ana.addDeposited(6);
        beto.addDeposited(6); // empate: Beto NO la toma (vigente firme)
        world.tick(DT);
        assertEquals(1, world.markedLeaderId());
        world.drainEvents();
        world.removeHero(1); // Ana se va (dormida retirada)
        world.tick(DT);
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(hay(eventos, LeaderCleared.class),
                "la marca colgante debe cancelarse al irse su portador");
        assertTrue(eventos.stream()
                        .anyMatch(e -> e instanceof LeaderMarked m && m.heroId() == 2),
                "la marca debe pasar a Beto (el de mayor total que queda)");
        assertEquals(2, world.markedLeaderId());
    }

    // ------------------------------------------------------------------
    // Interruptor: con leaderMark apagado no hay marca ni eventos (PDF)
    // ------------------------------------------------------------------

    @Test
    void conElFlagApagadoNoSeMarcaNadie() throws Exception {
        World w = nuevoWorld(Features.NONE);
        Hero h = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, w.map().spawnCenter(1));
        w.addHero(h, 1);
        h.addDeposited(10); // muy por encima del umbral
        w.tick(DT);
        assertEquals(-1, w.markedLeaderId(),
                "con leaderMark apagado nadie debe marcarse (juego exacto del PDF)");
        assertTrue(w.drainEvents().stream()
                        .noneMatch(e -> e instanceof LeaderMarked || e instanceof LeaderCleared),
                "con el flag apagado no deben emitirse eventos de marca");
    }
}