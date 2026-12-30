package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.BlockDestroyed;
import ve.ucab.crystalheist.event.BarrelExploded;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.event.HeroDamaged;
import ve.ucab.crystalheist.event.NoiseEmitted;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.GuardStateType;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.ExplosiveBarrel;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Tests de los barriles explosivos (F4 M6, doc 16 §M6): al romperse
 * detonan —{@value GameConfig#BARREL_DAMAGE} de daño en radio {@value
 * GameConfig#BARREL_RADIUS} a todos los vivos del radio, <b>incluido quien
 * los rompió</b>—, rompen los bloques vecinos (otros barriles encadenan con
 * {@value GameConfig#BARREL_CHAIN_DELAY_SECONDS} s de retraso visible) y
 * hacen el ruido de una explosión (radio {@value GameConfig#NOISE_RADIUS_TRAP},
 * M1). El daño a rivales se acredita al rompedor en {@code damageDealt} y en
 * su contador {@code trapDamage} («El Artificiero», M8); el daño propio no
 * se acredita (un suicidio no es una baja de nadie). Con el interruptor
 * {@code barrels} apagado el {@link World} convierte los barriles en bloques
 * comunes: el juego es el exacto del PDF.
 *
 * <p>Cada test lleva su caso que la viola y el que la cumple, con mapas
 * escritos a mano ({@code 'B'} = barril, {@code '+'} = bloque) para
 * geometría exacta.</p>
 */
class WorldBarrelTest {

    /** Solo barriles prendido: ni ruido ni mutadores (aisla M6). */
    private static final Features SOLO_BARRILES =
            new Features(false, false, false, false, false, true, false, false, false);

    /** Barriles + ruido: para el test de la onda sonora de la detonación. */
    private static final Features RUIDO_Y_BARRILES =
            new Features(true, false, false, false, false, true, false, false, false);

    private static final float DT = 1f / 30f;

    /**
     * 13x8 con un barril en (5,3): el héroe candado en (5.5,4.5) queda a 1
     * casilla del centro del barril (≤ radio 1.5) y recibe el daño.
     */
    private static final String MAPA_UN_BARRIL = """
            #############
            #...........#
            #...........#
            #....B......#
            #...........#
            #...........#
            #...........#
            #############
            """;

    /**
     * 13x8 con bloque + dos barriles encadenados en (5,3) y (6,3): el
     * héroe candado en (2.5,3.5) queda a 3 casillas (fuera del radio) y
     * solo rompe el barril.
     */
    private static final String MAPA_CADENA = """
            #############
            #...........#
            #...........#
            #...+BB.....#
            #...........#
            #...........#
            #...........#
            #############
            """;

    @Test
    void elBarrilDetonaYDañaAlRompedorIncluso() throws Exception {
        World world = nuevoWorld(MAPA_UN_BARRIL, SOLO_BARRILES);
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(5.5f, 4.5f));
        world.addHero(heroe, 1);
        world.drainEvents();
        int vidaInicial = heroe.maxHp();

        // Caso que cumple: romper el barril detona y el daño alcanza al
        // propio rompedor (está a 1 casilla ≤ radio 1.5).
        assertTrue(world.destroyBlockAt(5, 3, heroe.id()), "el barril debe aceptarse");
        world.tick(DT); // updateBarrels corre dentro del tick

        assertEquals(vidaInicial - GameConfig.BARREL_DAMAGE, heroe.hp(),
                "el rompedor también recibe el daño de su barril");
        assertTrue(world.tileAt(5, 3) instanceof FloorTile,
                "la casilla del barril detonado debe quedar piso");
        List<GameEvent> eventos = world.drainEvents();
        assertTrue(tieneEvento(eventos, BarrelExploded.class),
                "debe emitirse BarrelExploded(5,3)");
        BarrelExploded e = eventoDe(eventos, BarrelExploded.class);
        assertEquals(5, e.col());
        assertEquals(3, e.row());
        assertTrue(tieneEvento(eventos, HeroDamaged.class),
                "el daño al rompedor debe viajar como HeroDamaged");
    }

    @Test
    void unHerLeFueraDelRadioNoRecibeDaño() throws Exception {
        World world = nuevoWorld(MAPA_UN_BARRIL, SOLO_BARRILES);
        // Caso que viola: si la explosión ignorara el radio, este héroe a 3
        // casillas del centro también caería.
        Hero lejano = HeroFactory.create(1, "Bob", HeroClass.SHOOTER, new Vec2(8.5f, 3.5f));
        world.addHero(lejano, 1);
        Hero rompedor = HeroFactory.create(2, "Ana", HeroClass.SHOOTER, new Vec2(5.5f, 4.5f));
        world.addHero(rompedor, 2);
        world.drainEvents();

        world.destroyBlockAt(5, 3, rompedor.id());
        world.tick(DT);

        assertEquals(lejano.maxHp(), lejano.hp(),
                "un héroe a 3 casillas (> radio 1.5) no debe recibir daño");
        assertEquals(rompedor.maxHp() - GameConfig.BARREL_DAMAGE, rompedor.hp(),
                "el rompedor sí debe recibirlo (está a 1 casilla)");
    }

    @Test
    void laCadenaDetonaConRetrasoVisible() throws Exception {
        World world = nuevoWorld(MAPA_CADENA, SOLO_BARRILES);
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 3.5f));
        world.addHero(rompedor, 1);
        world.drainEvents();
        int vidaInicial = rompedor.maxHp();

        // Caso que cumple: el segundo barril NO detona en el mismo tick —
        // la cadena lleva BARREL_CHAIN_DELAY_SECONDS de retraso visible.
        world.destroyBlockAt(5, 3, rompedor.id());
        world.tick(DT);
        assertTrue(world.tileAt(6, 3) instanceof ExplosiveBarrel,
                "el barril encadenado debe seguir intacto un tick después");
        assertEquals(1, contarEventos(world.drainEvents(), BarrelExploded.class),
                "solo el primer barril debe haber detonado");

        // Pasan los 0.2 s de retraso y el segundo detona.
        for (int i = 0; i < 7; i++) {
            world.tick(DT); // 7/30 ≈ 0.233 s ≥ 0.2
        }
        assertTrue(world.tileAt(6, 3) instanceof FloorTile,
                "pasado el retraso, el barril encadenado debe detonar");
        assertEquals(1, contarEventos(world.drainEvents(), BarrelExploded.class),
                "el segundo barril debe emitir su BarrelExploded");
        assertEquals(vidaInicial, rompedor.hp(),
                "el héroe a 3 casillas no debe recibir daño de la cadena");
    }

    @Test
    void laExplosionRompeLosBloquesVecinos() throws Exception {
        World world = nuevoWorld(MAPA_CADENA, SOLO_BARRILES);
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 3.5f));
        world.addHero(rompedor, 1);
        world.drainEvents();

        // Caso que cumple: el bloque común '+' en (4,3) —vecino al barril—
        // se rompe por la puerta única (destroyBlockAt) con su evento.
        world.destroyBlockAt(5, 3, rompedor.id());
        world.tick(DT);

        assertTrue(world.tileAt(4, 3) instanceof FloorTile,
                "el bloque vecino debe romperse con la detonación");
        assertTrue(tieneEvento(world.drainEvents(), BlockDestroyed.class),
                "el bloque vecino roto debe emitir BlockDestroyed");
    }

    @Test
    void laDetonacionHaceRuidoDeExplosionYAlertaGuardias() throws Exception {
        // Mapa con guardia en (5,1): a 5 casillas por camino del barril —
        // dentro del radio 10 de la explosión— y fuera de su cono y brillo
        // (el héroe candado está a 5 del guardia: ni cono ni brillo).
        World world = nuevoWorld("""
                #############
                #...........#
                #.....G.....#
                #....B......#
                #...........#
                #...........#
                #...........#
                #...........#
                #############
                """, RUIDO_Y_BARRILES);
        world.spawnInitialGuards();
        Guard guardia = world.guards().get(0); // nace en (5.5,2.5)
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(5.5f, 7.5f));
        world.addHero(rompedor, 1);
        world.drainEvents();

        world.destroyBlockAt(5, 3, rompedor.id());
        world.tick(DT);

        // Caso que cumple: la detonación emite el ruido más fuerte (radio
        // 10, fuente trampa) y el guardia lo oye → Búsqueda.
        List<GameEvent> eventos = world.drainEvents();
        NoiseEmitted ruido = eventoDe(eventos, NoiseEmitted.class);
        assertEquals(GameConfig.NOISE_RADIUS_TRAP, ruido.radius(),
                "la detonación hace el ruido de una explosión (radio 10)");
        assertEquals(GameConfig.NOISE_SOURCE_TRAP, ruido.source(),
                "la fuente del ruido es la de trampa");
        assertEquals(GuardStateType.SEARCH, guardia.stateType(),
                "el guardia debe ir a Búsqueda hacia el barril");
    }

    @Test
    void elDañoARivalesSeAcreditaAlRompedor() throws Exception {
        World world = nuevoWorld(MAPA_UN_BARRIL, SOLO_BARRILES);
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(5.5f, 4.5f));
        Hero rival = HeroFactory.create(2, "Bob", HeroClass.TANK, new Vec2(5.5f, 2.5f));
        world.addHero(rompedor, 1);
        world.addHero(rival, 2);
        world.drainEvents();

        world.destroyBlockAt(5, 3, rompedor.id());
        world.tick(DT);

        // Caso que cumple (M8): el daño a rivales acredita al rompedor en
        // damageDealt y en su contador trapDamage («El Artificiero»).
        assertEquals(rompedor.maxHp() - GameConfig.BARREL_DAMAGE, rompedor.hp());
        assertEquals(rival.maxHp() - GameConfig.BARREL_DAMAGE, rival.hp(),
                "el rival también está dentro del radio");
        assertEquals(GameConfig.BARREL_DAMAGE, rompedor.trapDamageCount(),
                "el daño de barril cuenta como daño de trampa para el rompedor");
        assertEquals(GameConfig.BARREL_DAMAGE, rompedor.damageDealtCount(),
                "el daño a rivales se acredita en damageDealt");
        // Caso que viola: el daño propio NO se acredita (suicidio).
        assertEquals(0, rival.trapDamageCount(),
                "el rival no rompió el barril: sin crédito");
        assertEquals(0, rival.damageDealtCount());
    }

    @Test
    void conFlagApagadoLosBarrilesSonBloquesComunes() throws Exception {
        // Caso que viola (el juego exacto del PDF): con barrels apagado, la
        // retícula del World no puede tener barriles — el generador siembra
        // y stripBarrels convierte.
        World apagado = nuevoWorld(MAPA_UN_BARRIL, Features.NONE);
        assertTrue(apagado.tileAt(5, 3) instanceof DestructibleBlock,
                "con el flag apagado el barril debe ser un bloque común");
        assertEquals(GameConfig.CRATE_HP,
                ((DestructibleBlock) apagado.tileAt(5, 3)).hp(),
                "el bloque resultante lleva el HP de bloque");
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(5.5f, 4.5f));
        apagado.addHero(rompedor, 1);
        apagado.drainEvents();
        int vidaInicial = rompedor.maxHp();
        assertTrue(apagado.destroyBlockAt(5, 3, rompedor.id()));
        apagado.tick(DT);
        assertEquals(vidaInicial, rompedor.hp(),
                "un bloque común no detona: sin daño al rompedor");
        assertFalse(tieneEvento(apagado.drainEvents(), BarrelExploded.class),
                "sin barriles no hay BarrelExploded");

        // Caso que cumple: con el flag prendido, el barril existe tal cual.
        World prendido = nuevoWorld(MAPA_UN_BARRIL, SOLO_BARRILES);
        assertTrue(prendido.tileAt(5, 3) instanceof ExplosiveBarrel,
                "con el flag prendido el generador/loader deja el barril");
        assertEquals(GameConfig.BARREL_HP,
                ((ExplosiveBarrel) prendido.tileAt(5, 3)).hp());
    }

    @Test
    void dosImpactosEnElMismoTickDetonanUnaSolaVez() throws Exception {
        World world = nuevoWorld(MAPA_UN_BARRIL, SOLO_BARRILES);
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(5.5f, 4.5f));
        world.addHero(rompedor, 1);
        world.drainEvents();

        // Caso que viola: sin dedup por casilla, el segundo impacto agendaría
        // otra detonación y el héroe recibiría el daño dos veces.
        world.destroyBlockAt(5, 3, rompedor.id());
        world.destroyBlockAt(5, 3, rompedor.id());
        world.tick(DT);

        assertEquals(rompedor.maxHp() - GameConfig.BARREL_DAMAGE, rompedor.hp(),
                "la casilla ya pendiente no se re-agenda: un solo daño");
        assertEquals(1, contarEventos(world.drainEvents(), BarrelExploded.class),
                "una sola detonación por barril");
    }

    @Test
    void laExplosionTambienDañaAGuardiasCercanos() throws Exception {
        // Guardia en (5,2): a 1 casilla del barril (5,3). El héroe rompedor
        // en (1.5,6.5) queda a 5.66 del guardia (fuera de su brillo 4).
        World world = nuevoWorld("""
                #############
                #...........#
                #....G......#
                #....B......#
                #...........#
                #...........#
                #...........#
                #...........#
                #############
                """, SOLO_BARRILES);
        world.spawnInitialGuards();
        Guard guardia = world.guards().get(0); // (5.5,2.5)
        Hero rompedor = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 6.5f));
        world.addHero(rompedor, 1);
        world.drainEvents();
        int vidaGuardia = guardia.hp();

        world.destroyBlockAt(5, 3, rompedor.id());
        world.tick(DT);

        assertEquals(vidaGuardia - GameConfig.BARREL_DAMAGE, guardia.hp(),
                "los guardias dentro del radio también reciben el daño");
        assertTrue(guardia.isAlive(), "30 de daño no matan a un guardia de 80");
    }

    private static World nuevoWorld(String mapa, Features features) throws Exception {
        return new World(MapLoader.load(new StringReader(mapa)), new Random(42),
                MatchRules.of(Mutator.NONE), features);
    }

    private static boolean tieneEvento(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return eventos.stream().anyMatch(tipo::isInstance);
    }

    private static int contarEventos(List<GameEvent> eventos, Class<? extends GameEvent> tipo) {
        return (int) eventos.stream().filter(tipo::isInstance).count();
    }

    @SuppressWarnings("unchecked")
    private static <T extends GameEvent> T eventoDe(List<GameEvent> eventos,
            Class<T> tipo) {
        return (T) eventos.stream().filter(tipo::isInstance).findFirst()
                .orElseThrow(() -> new AssertionError("falta el evento " + tipo.getSimpleName()));
    }
}