package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.CrystalDeposited;
import ve.ucab.crystalheist.event.CrystalDropped;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDied;
import ve.ucab.crystalheist.event.HeroRespawned;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de muerte, respawn, invulnerabilidad y depósito en el {@link World}
 * (RF-11, RF-14, RF-17; fase 2 de F3). Cada test de regla lleva su caso que
 * la viola y el que la cumple. El mapa de test tiene spawns (a/b/c), zonas
 * (1/2/3) y sin Núcleo (así no interfieren cristales del {@code EnergyCore}).
 */
class WorldLifeTest {

    /**
     * Mapa abierto 9x7 con bordes de muro. Marcadores: spawns de P1 (2,2),
     * P2 (5,5) y P3 (7,5); zonas de P1 (7,2), P2 (1,4) y P3 (7,4).
     */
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
    private Hero ana; // jugador 1: spawn (2.5, 2.5), zona (7, 2)

    @BeforeEach
    void prepararMundo() throws Exception {
        world = new World(MapLoader.load(new StringReader(MAPA)), new Random(42));
        ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, world.map().spawnCenter(1));
        world.addHero(ana, 1);
    }

    // ------------------------------------------------------------------
    // RF-14: el inventario se derrama al morir y cualquiera lo recoge
    // ------------------------------------------------------------------

    // Caso que cumple: los cristales que llevaba el héroe muerto quedan
    // sueltos en el sitio de la muerte (caso que la viola: se pierden o
    // siguen «llevados» por un cadáver).

    @Test
    void alMorirElInventarioSeDerramaEnElSitio() throws Exception {
        world.spawnCrystal(ana.position());
        world.spawnCrystal(ana.position());
        world.tick(DT);
        assertEquals(2, ana.crystalCount(), "el héroe debe recoger los 2 cristales");
        Vec2 sitioMuerte = ana.position();
        ana.takeDamage(9999);
        world.tick(DT); // procesa la muerte
        assertTrue(ana.isDead(), "el héroe debe quedar muerto");
        assertEquals(0, ana.crystalCount(), "el inventario debe vaciarse al morir");
        List<Crystal> sueltos = world.crystals().stream().filter(Crystal::isLoose).toList();
        assertEquals(2, sueltos.size(), "los 2 cristales deben derramar sueltos");
        for (Crystal cristal : sueltos) {
            assertEquals(sitioMuerte.x(), cristal.position().x(), 1e-4f,
                    "el cristal derramado debe quedar en el sitio de la muerte (X «en el sitio»)");
            assertEquals(sitioMuerte.y(), cristal.position().y(), 1e-4f,
                    "el cristal derramado debe quedar en el sitio de la muerte (Y «en el sitio»)");
        }
    }

    @Test
    void alMorirEmiteHeroDiedYCrystalDropped() throws Exception {
        world.spawnCrystal(ana.position());
        world.tick(DT);
        world.drainEvents();
        ana.takeDamage(9999);
        world.tick(DT);
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(eventos.stream().anyMatch(e -> e instanceof HeroDied muerto
                        && muerto.heroId() == 1),
                "la muerte debe emitir HeroDied con el id del héroe");
        assertEquals(1, eventos.stream().filter(e -> e instanceof CrystalDropped).count(),
                "cada cristal derramado debe emitir CrystalDropped");
    }

    // RF-14 «cualquiera puede recogerlo»: un rival que está encima del
    // cadáver recoge el derrame (caso que la viola: el derrame queda
    // bloqueado para los vivos).

    @Test
    void otroHeroeRecogeElDerrameDeUnMuerto() throws Exception {
        Hero beto = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, ana.position());
        world.addHero(beto, 2);
        world.spawnCrystal(ana.position());
        world.tick(DT);
        assertEquals(1, ana.crystalCount());
        ana.takeDamage(9999);
        world.tick(DT); // muere, derrama y Beto (encima) lo recoge en el tick
        assertEquals(1, beto.crystalCount(),
                "RF-14: cualquiera puede recoger el derrame de un muerto");
        assertEquals(0, ana.crystalCount(), "el muerto no conserva cristales");
    }

    // ------------------------------------------------------------------
    // RF-17: respawn a los 5 s en el Spawn Point con HP completo
    // ------------------------------------------------------------------

    // Caso que viola: respawn inmediato (o que nunca llega). El héroe debe
    // seguir muerto 149 ticks (4,97 s) y renacer a las 5 s.

    @Test
    void elRespawnOcurreALosCincoSegundosEnElSpawn() throws Exception {
        ana.setPosition(new Vec2(4.5f, 3.5f)); // muere lejos del spawn (2.5, 2.5)
        ana.takeDamage(9999);
        world.tick(DT); // procesa la muerte
        assertTrue(ana.isDead());
        assertEquals(GameConfig.RESPAWN_SECONDS, ana.respawnSecondsLeft(), 1e-4f,
                "la muerte debe arrancar una cuenta de 5 s");
        for (int i = 0; i < 149; i++) {
            world.tick(DT);
        }
        assertTrue(ana.isDead(), "a los 4,97 s el héroe debe seguir muerto");
        world.drainEvents();
        for (int i = 0; i < 5 && ana.isDead(); i++) {
            world.tick(DT);
        }
        assertFalse(ana.isDead(), "el héroe debe renacer a los 5 s (RF-17)");
        assertEquals(ana.maxHp(), ana.hp(), "el respawn debe restaurar el HP");
        Vec2 spawn = world.map().spawnCenter(1);
        assertEquals(spawn.x(), ana.position().x(), 1e-4f,
                "el respawn debe devolver al Spawn Point (X)");
        assertEquals(spawn.y(), ana.position().y(), 1e-4f,
                "el respawn debe devolver al Spawn Point (Y)");
        assertTrue(world.drainEvents().stream()
                        .anyMatch(e -> e instanceof HeroRespawned renacio
                                && renacio.heroId() == 1),
                "el respawn debe emitir HeroRespawned");
    }

    // El héroe muerto queda congelado: ni se mueve con intención de
    // movimiento (caso que la viola: el cadáver se desliza).

    @Test
    void elHeroeMuertoNoSeMueve() throws Exception {
        ana.takeDamage(9999);
        world.tick(DT);
        Vec2 posicionMuerte = ana.position();
        world.setMoveIntent(1, new Vec2(1, 0));
        for (int i = 0; i < 10; i++) {
            world.tick(DT);
        }
        assertEquals(posicionMuerte.x(), ana.position().x(), 1e-4f,
                "un héroe muerto no debe moverse en X");
        assertEquals(posicionMuerte.y(), ana.position().y(), 1e-4f,
                "un héroe muerto no debe moverse en Y");
    }

    // ------------------------------------------------------------------
    // RF-17: invulnerabilidad de 2 s al reaparecer — takeDamage la ignora
    // ------------------------------------------------------------------

    // Caso que viola: el daño entra durante la invulnerabilidad (el héroe
    // renacido moriría al instante).

    @Test
    void laInvulnerabilidadDeSpawnIgnoraElDano() throws Exception {
        ana.takeDamage(9999);
        world.tick(DT);
        for (int i = 0; i < 200 && ana.isDead(); i++) {
            world.tick(DT);
        }
        assertFalse(ana.isDead(), "el héroe debe haber renacido");
        assertTrue(ana.isInvulnerable(), "el respawn debe dar invulnerabilidad");
        int hp = ana.hp();
        assertFalse(ana.takeDamage(50), "el daño durante la invulnerabilidad no debe matar");
        assertEquals(hp, ana.hp(), "RF-17: la invulnerabilidad debe ignorar el daño");
        // Caso que cumple: vencidos los 2 s, el daño vuelve a aplicar.
        for (int i = 0; i < 61; i++) {
            world.tick(DT);
        }
        assertFalse(ana.isInvulnerable(), "la invulnerabilidad debe caducar a los 2 s");
        ana.takeDamage(10);
        assertEquals(hp - 10, ana.hp(), "vencida la invulnerabilidad el daño aplica");
    }

    // ------------------------------------------------------------------
    // RF-11: depósito al entrar a la propia Zona de Escape
    // ------------------------------------------------------------------

    // Caso que cumple: pisar la zona propia con cristales los deposita
    // (caso que la viola: no pasa nada o se queda el cristal en el mapa).

    @Test
    void entrarAPropiaZonaDepositaLosCristales() throws Exception {
        world.spawnCrystal(ana.position());
        world.tick(DT);
        assertEquals(1, ana.crystalCount());
        ana.setPosition(new Vec2(7.5f, 2.5f)); // centro de su zona (7, 2)
        world.drainEvents();
        world.tick(DT);
        assertEquals(1, ana.depositedCount(), "el cristal debe contar como depositado");
        assertEquals(0, ana.crystalCount(), "el inventario debe vaciarse al depositar");
        assertTrue(world.crystals().isEmpty(),
                "los cristales depositados salen del mapa (van a la bóveda/puntaje)");
        assertTrue(world.drainEvents().stream().anyMatch(e -> e instanceof CrystalDeposited
                        depositado && depositado.heroId() == 1 && depositado.count() == 1),
                "el depósito debe emitir CrystalDeposited con el número de cristales");
    }

    // El depósito lleva todos los cristales de una vez (RF-11).

    @Test
    void elDepositoLlevaTodosLosCristalesDeUna() throws Exception {
        for (int i = 0; i < 3; i++) {
            world.spawnCrystal(ana.position());
        }
        world.tick(DT);
        assertEquals(3, ana.crystalCount());
        ana.setPosition(new Vec2(7.5f, 2.5f));
        world.tick(DT);
        assertEquals(3, ana.depositedCount(), "los 3 cristales deben depositarse de una vez");
        assertEquals(0, ana.crystalCount());
        assertTrue(world.crystals().isEmpty());
    }

    // Caso que viola: la zona de otro jugador deposita (depósito global).
    // La zona de P2 está en (1, 4); Ana es la jugadora 1.

    @Test
    void entrarAZonaAjenaNoDeposita() throws Exception {
        world.spawnCrystal(ana.position());
        world.tick(DT);
        ana.setPosition(new Vec2(1.5f, 4.5f)); // centro de la zona de P2 (1, 4)
        world.tick(DT);
        assertEquals(0, ana.depositedCount(),
                "la zona de otro jugador no debe depositar (es la zona individual)");
        assertEquals(1, ana.crystalCount(), "los cristales deben quedar llevados");
    }

    // ------------------------------------------------------------------
    // Validación del índice de jugador (define spawn y zona)
    // ------------------------------------------------------------------

    @Test
    void addHeroRechazaIndiceFueraDeUnoATres() throws Exception {
        Hero extra = HeroFactory.create(9, "Zeta", HeroClass.SHOOTER,
                world.map().spawnCenter(1));
        assertThrows(IllegalArgumentException.class, () -> world.addHero(extra, 0),
                "el índice 0 no existe (los jugadores son 1..3)");
        assertThrows(IllegalArgumentException.class, () -> world.addHero(extra, 4),
                "el índice 4 no existe (la partida es de 3 jugadores)");
    }
}