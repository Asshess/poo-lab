package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.combat.Trap;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.NoiseEmitted;
import ve.ucab.crystalheist.event.TrapExploded;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.GuardStateType;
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
 * Tests del ruido (F4 M1, doc 16 §M1): disparos, habilidades, trampas y
 * bloques rotos hacen ruido que lleva a los guardias a <b>Búsqueda</b> hacia
 * el punto —no a Persecución—; el radio se cuenta <b>por camino</b> (los muros
 * bloquean el sonido) y cada guardia reacciona como máximo cada 3 s. Cada
 * test lleva su caso que la viola (el guardia se queda en Patrulla o el evento
 * no sale) y el que la cumple.
 *
 * <p>Geometría de los mapas: el guardián nace mirando al este ({@code (1,0)})
 * y sus héroes candado quedan <b>fuera</b> del cono de visión (45° por lado,
 * alcance 5) y del radio de brillo ({@value GameConfig#DETECT_BASE} = 4 con 0
 * cristales), para que lo único que los relacione sea el ruido.</p>
 */
class WorldNoiseTest {

    /** Solo ruido prendido: ni sobrecarga ni mutadores (aisla M1). */
    private static final Features SOLO_RUIDO =
            new Features(true, false, false, false, false, false, false, false, false);

    /** 13x8 abierto con guardia en (1,1): el héroe candado en (2,5) oye. */
    private static final String MAPA_ABIERTO = """
            #############
            #G..........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #############
            """;

    /** 9x7 con muro completo en la columna 4: el sonido no atraviesa. */
    private static final String MAPA_MURO = """
            #########
            #G..#...#
            #...#...#
            #...#...#
            #...#...#
            #...#...#
            #########
            """;

    /** 13x10 abierto: distancias largas para el radio por camino. */
    private static final String MAPA_LARGO = """
            #############
            #G..........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #############
            """;

    private static final float DT = 1f / 30f;

    private World world;
    private Guard guard;
    private Hero heroe;

    @BeforeEach
    void preparar() throws Exception {
        world = nuevoWorld(MAPA_ABIERTO, SOLO_RUIDO, Mutator.NONE);
        world.spawnInitialGuards();
        guard = world.guards().get(0); // nace en (1.5,1.5) mirando al este
        // (2.5,5.5): a 5 casillas por camino (≤ 6, lo oye), a 4.12 en línea
        // recta (> 4 de brillo) y fuera del cono (cos 0.24 < 0.707).
        heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 5.5f));
        world.addHero(heroe, 1);
        world.drainEvents();
    }

    private static World nuevoWorld(String mapa, Features features, Mutator mutator)
            throws Exception {
        return new World(MapLoader.load(new StringReader(mapa)), new Random(42),
                MatchRules.of(mutator), features);
    }

    private static List<NoiseEmitted> ruidos(List<GameEvent> eventos) {
        return eventos.stream().filter(NoiseEmitted.class::isInstance)
                .map(NoiseEmitted.class::cast).toList();
    }

    @Test
    void unDisparoCercaDelGuardiaLoLlevaABusqueda() {
        // Caso que viola: sin el emitNoise de shoot(), el guardia sigue
        // patrullando (no ve al héroe: está fuera del cono y del brillo).
        assertTrue(world.shoot(heroe.id(), new Vec2(1f, 0f)), "el disparo debe salir");
        assertEquals(GuardStateType.SEARCH, guard.stateType(),
                "un disparo a 5 casillas por camino debe llevar al guardia a Búsqueda");
        List<NoiseEmitted> r = ruidos(world.drainEvents());
        assertEquals(1, r.size(), "debe emitirse un NoiseEmitted");
        NoiseEmitted e = r.get(0);
        assertEquals(heroe.id(), e.heroId(), "el autor del ruido es quien disparó");
        assertEquals(2, e.col());
        assertEquals(5, e.row());
        assertEquals(GameConfig.NOISE_RADIUS_SHOT, e.radius(),
                "el radio viaja entero (6 casillas con ruido normal)");
        assertEquals(GameConfig.NOISE_SOURCE_SHOT, e.source(),
                "la fuente es 1 (disparo primario)");
    }

    @Test
    void elMuroBloqueaElSonido() throws Exception {
        // Caso que viola: si el BFS ignorara los muros, el disparo a 5
        // casillas en línea recta (pero incomunicado) alertaría al guardia.
        World conMuro = nuevoWorld(MAPA_MURO, SOLO_RUIDO, Mutator.NONE);
        conMuro.spawnInitialGuards();
        Guard g = conMuro.guards().get(0); // (1.5,1.5)
        Hero h = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(6.5f, 3.5f));
        conMuro.addHero(h, 1);
        conMuro.drainEvents();
        // Muro completo en la columna 4: el sonido no llega aunque la línea
        // recta midiera 5.39 ≤ 6. Y el cono tampoco ve (5.39 > 5 de alcance
        // y el muro corta la línea de vista); el brillo tampoco (5.39 > 4).
        assertTrue(conMuro.shoot(h.id(), new Vec2(1f, 0f)), "el disparo debe salir");
        assertEquals(GuardStateType.PATROL, g.stateType(),
                "un disparo detrás de un muro no debe alertar a nadie");
        assertEquals(1, ruidos(conMuro.drainEvents()).size(),
                "el ruido se emite igual (el cliente dibuja las ondas)");
    }

    @Test
    void elRadioSeCuentaPorCaminoNoEnLineaRecta() throws Exception {
        // Caso que viola: con distancia euclídea, el héroe a 5.83 en línea
        // recta (≤ 6) alertaría; por camino son 3+5 = 8 (> 6) y no debe.
        World largo = nuevoWorld(MAPA_LARGO, SOLO_RUIDO, Mutator.NONE);
        largo.spawnInitialGuards();
        Guard g = largo.guards().get(0);
        Hero h = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(4.5f, 6.5f));
        largo.addHero(h, 1);
        largo.drainEvents();
        assertTrue(largo.shoot(h.id(), new Vec2(1f, 0f)), "el disparo debe salir");
        assertEquals(GuardStateType.PATROL, g.stateType(),
                "8 casillas por camino exceden el radio 6 aunque la recta midiera 5.83");
    }

    @Test
    void elMutadorOidoFineDuplicaElRadio() throws Exception {
        // Caso que viola: con ruido normal (radio 6), el héroe a 7 por camino
        // no alerta; OIDO_FINE (×2 → 12) sí debe.
        World fino = nuevoWorld(MAPA_LARGO, SOLO_RUIDO, Mutator.OIDO_FINE);
        fino.spawnInitialGuards();
        Guard g = fino.guards().get(0);
        Hero h = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 7.5f));
        fino.addHero(h, 1);
        fino.drainEvents();
        // (2.5,7.5) desde (1.5,1.5): 1+6 = 7 por camino; euclídea 6.08 > 5
        // (fuera del cono) y > 4 (fuera del brillo): solo el ruido lo relate.
        assertTrue(fino.shoot(h.id(), new Vec2(1f, 0f)), "el disparo debe salir");
        assertEquals(GuardStateType.SEARCH, g.stateType(),
                "OIDO_FINE duplica el radio: 7 ≤ 12 debe alertar");
        List<NoiseEmitted> r = ruidos(fino.drainEvents());
        assertEquals(1, r.size());
        assertEquals(GameConfig.NOISE_RADIUS_SHOT * 2, r.get(0).radius(),
                "el radio del evento ya viaja escalado (12)");
    }

    @Test
    void conElInterruptorApagadoNoHayRuido() throws Exception {
        // Caso que viola: si el gate de Features faltara, el disparo alertaría
        // y se emitiría el evento (el PDF no tiene ruido: debe ser exacto).
        World sinRuido = nuevoWorld(MAPA_ABIERTO, Features.NONE, Mutator.NONE);
        sinRuido.spawnInitialGuards();
        Guard g = sinRuido.guards().get(0);
        Hero h = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 5.5f));
        sinRuido.addHero(h, 1);
        sinRuido.drainEvents();
        assertTrue(sinRuido.shoot(h.id(), new Vec2(1f, 0f)), "el disparo debe salir");
        assertEquals(GuardStateType.PATROL, g.stateType(),
                "con el flag apagado nadie reacciona al disparo");
        assertTrue(ruidos(sinRuido.drainEvents()).isEmpty(),
                "con el flag apagado no se emite ningún NoiseEmitted");
    }

    @Test
    void elRuidoSeEmiteAunqueNadieLoOiga() throws Exception {
        // Caso que viola: si el evento solo se emitiera con guardias oyendo,
        // el cliente no dibuja las ondas en partidas sin guardias cercanos.
        World sinGuardias = nuevoWorld(MAPA_LARGO, SOLO_RUIDO, Mutator.NONE);
        // sin spawnInitialGuards(): el modo solo no tiene guardias.
        Hero h = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(6.5f, 4.5f));
        sinGuardias.addHero(h, 1);
        sinGuardias.drainEvents();
        assertTrue(sinGuardias.shoot(h.id(), new Vec2(1f, 0f)), "el disparo debe salir");
        List<NoiseEmitted> r = ruidos(sinGuardias.drainEvents());
        assertEquals(1, r.size(), "el ruido se emite siempre (aviso visual del cliente)");
        assertTrue(sinGuardias.guards().isEmpty(), "precondición: sin guardias");
    }

    @Test
    void laTrampaAlExplotarHaceElRuidoMasFuerte() throws Exception {
        // Caso que viola: sin el emitNoise de explodeTrap(), la explosión no
        // alertaría (radio 10, fuente 4, autor = dueño de la trampa).
        World trampa = nuevoWorld(MAPA_ABIERTO, SOLO_RUIDO, Mutator.NONE);
        trampa.spawnInitialGuards();
        Guard g = trampa.guards().get(0);
        Hero saboteador = HeroFactory.create(1, "Sam", HeroClass.SABOTEUR,
                new Vec2(3.5f, 3.5f));
        Hero pisoton = HeroFactory.create(2, "Beto", HeroClass.TANK,
                new Vec2(3.5f, 3.5f)); // encima de la trampa: explota al tick
        trampa.addHero(saboteador, 1);
        trampa.addHero(pisoton, 2);
        assertTrue(trampa.tryPlaceTrap(saboteador), "la trampa debe colocarse");
        trampa.drainEvents();
        trampa.tick(DT); // updateTraps: el pisón detona la trampa
        List<GameEvent> eventos = trampa.drainEvents();
        assertTrue(eventos.stream().anyMatch(TrapExploded.class::isInstance),
                "la trampa debe haber explosado");
        List<NoiseEmitted> r = ruidos(eventos);
        assertEquals(1, r.size(), "la explosión emite un ruido");
        NoiseEmitted e = r.get(0);
        assertEquals(saboteador.id(), e.heroId(), "el autor es el dueño de la trampa");
        assertEquals(GameConfig.NOISE_RADIUS_TRAP, e.radius());
        assertEquals(GameConfig.NOISE_SOURCE_TRAP, e.source());
        // El guardia está a 2+2 = 4 por camino ≤ 10: debe haber oído.
        assertEquals(GuardStateType.SEARCH, g.stateType(),
                "la explosión (radio 10) lleva al guardia a Búsqueda");
    }

    @Test
    void elBloqueRotoHaceUnRuidoMenor() throws Exception {
        // Caso que viola: sin el emitNoise de destroyBlockAt(), romper el
        // bloque no alertaría (radio 5, fuente 5).
        String mapa = """
                #############
                #G..+....+..#
                #...........#
                #...........#
                #...........#
                #...........#
                #...........#
                #############
                """;
        World bloques = nuevoWorld(mapa, SOLO_RUIDO, Mutator.NONE);
        bloques.spawnInitialGuards();
        Guard g = bloques.guards().get(0); // (1.5,1.5)
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(6.5f, 4.5f));
        bloques.addHero(rompedor, 1);
        bloques.drainEvents();
        // Bloque lejano (9,1): 8 por camino > 5 → el guardia no oye, pero el
        // evento sale igual (el cliente dibuja las ondas).
        assertTrue(bloques.destroyBlockAt(9, 1, rompedor.id()), "el bloque debe romperse");
        List<NoiseEmitted> r = ruidos(bloques.drainEvents());
        assertEquals(1, r.size(), "la rotura emite un ruido");
        assertEquals(GameConfig.NOISE_RADIUS_BLOCK, r.get(0).radius());
        assertEquals(GameConfig.NOISE_SOURCE_BLOCK, r.get(0).source());
        assertEquals(GuardStateType.PATROL, g.stateType(),
                "8 casillas por camino exceden el radio 5 de un bloque");
        // Bloque cercano (4,1): 3 por camino ≤ 5 → ahora sí alerta.
        assertTrue(bloques.destroyBlockAt(4, 1, rompedor.id()),
                "(4,1) también tenía bloque");
        assertEquals(GuardStateType.SEARCH, g.stateType(),
                "un bloque a 3 casillas por camino sí alerta");
    }

    @Test
    void lasHabilidadesEspecialesHacenSuRuido() throws Exception {
        // Caso que viola: sin los emitNoise de PiercingShot y TankShield, las
        // habilidades serían silenciosas (fuente 2 radio 9, fuente 3 radio 7).
        World habilidades = nuevoWorld(MAPA_ABIERTO, SOLO_RUIDO, Mutator.NONE);
        habilidades.spawnInitialGuards();
        Guard g = habilidades.guards().get(0);
        Hero tirador = HeroFactory.create(1, "Ana", HeroClass.SHOOTER,
                new Vec2(6.5f, 4.5f));
        Hero tanque = HeroFactory.create(2, "Tom", HeroClass.TANK,
                new Vec2(4.5f, 2.5f));
        habilidades.addHero(tirador, 1);
        habilidades.addHero(tanque, 2);
        habilidades.drainEvents();
        assertTrue(habilidades.activateAbility(tirador.id()), "el perforante debe salir");
        List<NoiseEmitted> r = ruidos(habilidades.drainEvents());
        assertEquals(1, r.size());
        assertEquals(GameConfig.NOISE_SOURCE_PIERCE, r.get(0).source());
        assertEquals(GameConfig.NOISE_RADIUS_PIERCE, r.get(0).radius());
        assertEquals(GuardStateType.SEARCH, g.stateType(),
                "el perforante (radio 9) alertó al guardia");
        // El Tanque: la embestida suena al activarse (fuente 3, radio 7). El
        // guardia ya está en Búsqueda y en cooldown de 3 s: el evento sale,
        // la reacción no (lo cubre GuardNoiseTest con rigor).
        habilidades.drainEvents();
        assertTrue(habilidades.activateAbility(tanque.id()), "la embestida debe activarse");
        r = ruidos(habilidades.drainEvents());
        assertEquals(1, r.size());
        assertEquals(GameConfig.NOISE_SOURCE_CHARGE, r.get(0).source());
        assertEquals(GameConfig.NOISE_RADIUS_CHARGE, r.get(0).radius());
    }

    @Test
    void elGuardiaNoReaccionaADosRuidosSeguidos() {
        // Caso que viola: sin el cooldown de Guard.hearNoise, cada disparo de
        // una ráfaga redirigiría al guardia al punto del último ruido.
        world.shoot(heroe.id(), new Vec2(1f, 0f));
        assertEquals(GuardStateType.SEARCH, guard.stateType());
        // Segundo ruido inmediato desde otro punto, dentro de los 3 s de
        // espera: la llamada directa no emite evento (lo hace el World).
        assertFalse(guard.hearNoise(new Vec2(8.5f, 1.5f)),
                "en los 3 s de espera el guardia no reacciona a otro ruido");
        assertEquals(1, ruidos(world.drainEvents()).size(),
                "solo el ruido del disparo se emitió");
    }
}