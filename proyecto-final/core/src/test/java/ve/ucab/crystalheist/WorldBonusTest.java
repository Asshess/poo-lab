package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.BonusPicked;
import ve.ucab.crystalheist.event.BonusSpawned;
import ve.ucab.crystalheist.event.GameEvent;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.PatrolRoute;
import ve.ucab.crystalheist.guard.VisionSensor;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de bonus en el {@link World} (RF-18..20, F3 fase 4): el drop con
 * probabilidad {@link GameConfig#BONUS_DROP_CHANCE} y semilla fija
 * (determinismo, regla de oro 4), la recogida por colisión, la caducidad de
 * los efectos de duración (el reloj lo lleva el {@code World}) y la
 * integración con la fase 3: un héroe camuflado por el bonus NO lo detecta
 * un guardia. Cada test de regla lleva su caso que la viola y el que la
 * cumple.
 */
class WorldBonusTest {

    /** Mapa abierto 13x8 con un crate ('+') en la casilla (7,3): el resto del
     *  interior es piso. */
    private static final String MAPA = """
            #############
            #...........#
            #...........#
            #......+....#
            #...........#
            #...........#
            #...........#
            #############
            """;

    private static final float DT = 1f / 30f;

    private World world;
    private WorldMap map;
    private Hero hero;

    @BeforeEach
    void prepararMundo() throws Exception {
        map = MapLoader.load(new StringReader(MAPA));
        world = new World(map, new Random(42));
        hero = HeroFactory.create(1, "Ana", HeroClass.TANK, new Vec2(2.5f, 1.5f));
        world.addHero(hero, 1);
    }

    /**
     * Busca una semilla cuya primera tirada de {@link Random#nextInt(int)}
     * devuelva el tipo pedido (cada {@code dropBonusAt} consume una tirada).
     */
    private static long semillaParaTipo(int tipo) {
        for (long semilla = 0; ; semilla++) {
            if (new Random(semilla).nextInt(4) == tipo) {
                return semilla;
            }
        }
    }

    /**
     * Busca una semilla cuya primera y segunda tirada de {@link
     * Random#nextInt(int)} devuelvan los tipos pedidos (dos {@code
     * dropBonusAt} consecutivos).
     */
    private static long semillaParaTipos(int primero, int segundo) {
        for (long semilla = 0; ; semilla++) {
            Random r = new Random(semilla);
            if (r.nextInt(4) == primero && r.nextInt(4) == segundo) {
                return semilla;
            }
        }
    }

    /**
     * Busca una semilla cuya primera tirada de {@link Random#nextFloat()}
     * cumpla la condición del drop ({@code < BONUS_DROP_CHANCE}).
     */
    private static long semillaParaDrop(boolean suelta) {
        for (long semilla = 0; ; semilla++) {
            if (suelta == (new Random(semilla).nextFloat() < GameConfig.BONUS_DROP_CHANCE)) {
                return semilla;
            }
        }
    }

    private World nuevoWorld(long semilla) throws Exception {
        map = MapLoader.load(new StringReader(MAPA));
        return new World(map, new Random(semilla));
    }

    // RF-18: romper un bloque suelta un bonus con probabilidad 25 % (semilla
    // fija = determinista). Caso que la viola: el drop sin Random inyectado
    // (dos corridas distintas darían resultados distintos).

    @Test
    void romperBloqueConSemillaFijaPuedeSoltarBonus() throws Exception {
        world = nuevoWorld(semillaParaDrop(true));
        world.drainEvents();
        assertTrue(world.destroyBlockAt(7, 3, 0), "la casilla (7,3) tenía un bloque");
        assertEquals(1, world.bonuses().size(), "con esta semilla el bloque suelta bonus");
        assertTrue(world.drainEvents().stream()
                .anyMatch(e -> e instanceof BonusSpawned spawned
                        && spawned.bonusType() >= Bonus.CODE_HEALTH
                        && spawned.bonusType() <= Bonus.CODE_CAMOUFLAGE),
                "la aparición debe emitir BonusSpawned con un tipo válido");
    }

    @Test
    void romperBloqueConSemillaFijaPuedeNoSoltarBonus() throws Exception {
        world = nuevoWorld(semillaParaDrop(false));
        world.destroyBlockAt(7, 3, 0);
        assertTrue(world.bonuses().isEmpty(),
                "con esta semilla el bloque no suelta bonus (75 % de las veces)");
    }

    /** Romper piso (no bloque) no suelta nada (caso que la viola: drop en
     *  cualquier casilla). */
    @Test
    void romperPisoNoSueltaBonus() {
        assertFalse(world.destroyBlockAt(2, 2, 0), "la casilla (2,2) es piso, no hay bloque");
        assertTrue(world.bonuses().isEmpty());
    }

    // RF-19: la recogida por colisión aplica el efecto y emite BonusPicked.
    // Caso que la viola: el bonus se queda en el mapa pese a estar bajo el
    // héroe.

    @Test
    void recogerBonusDeCamuflajeLoOcultaYEmiteEvento() throws Exception {
        world = nuevoWorld(semillaParaTipo(Bonus.CODE_CAMOUFLAGE));
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.TANK, new Vec2(2.5f, 1.5f));
        world.addHero(ana, 1);
        world.dropBonusAt(2, 1); // bajo Ana (2.5, 1.5)
        world.drainEvents();
        world.tick(DT);
        assertTrue(ana.isCamouflaged(), "el camuflaje recogido oculta a Ana");
        assertTrue(world.bonuses().isEmpty(), "el bonus recogido desaparece del mapa");
        assertTrue(world.drainEvents().stream()
                .anyMatch(e -> e instanceof BonusPicked picked
                        && picked.heroId() == 1
                        && picked.bonusType() == Bonus.CODE_CAMOUFLAGE),
                "la recogida debe emitir BonusPicked con el héroe y el tipo");
    }

    /** Un bonus lejano no se recoge (caso que la viola: recogida a distancia). */
    @Test
    void unBonusLejanoNoSeRecoge() throws Exception {
        world.dropBonusAt(10, 5);
        world.tick(DT);
        assertEquals(1, world.bonuses().size(), "el bonus lejano queda en el mapa");
        assertFalse(hero.isCamouflaged() || hero.isBoosterActive() || hero.isSupercharged(),
                "ningún efecto se aplica a distancia");
    }

    /** Un héroe muerto no recoge bonus (caso que la viola: el cadáver recoge). */
    @Test
    void unHeroeMuertoNoRecogeBonus() throws Exception {
        hero.takeDamage(999);
        assertFalse(hero.isAlive(), "el daño letal mata al Tanque");
        world.dropBonusAt(2, 1);
        world.tick(DT);
        assertEquals(1, world.bonuses().size(), "el bonus queda sin recoger");
        assertFalse(hero.isCamouflaged());
    }

    // El reloj del efecto lo lleva el World: al vencer llama a expire y el
    // héroe recupera su brillo (RF-20). Caso que la viola: camuflaje eterno.

    @Test
    void elCamuflajeCaducaTrasSuDuracion() throws Exception {
        world = nuevoWorld(semillaParaTipo(Bonus.CODE_CAMOUFLAGE));
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.TANK, new Vec2(2.5f, 1.5f));
        world.addHero(ana, 1);
        world.dropBonusAt(2, 1);
        world.tick(DT);
        assertTrue(ana.isCamouflaged(), "Ana recogió el camuflaje");
        // se tickea hasta pasarse los 5 s de duración (DT = 1/30 s)
        for (float t = 0; t < GameConfig.CAMOUFLAGE_DURATION_SECONDS + 0.1f; t += DT) {
            world.tick(DT);
        }
        assertFalse(ana.isCamouflaged(), "vencidos los 5 s el camuflaje se apaga");
        assertEquals(GameConfig.glowRadius(0), ana.glowRadius(), 1e-6,
                "el héroe recupera su brillo normal");
    }

    /** Un bonus de duración reemplaza al activo del héroe: el anterior se
     *  revierte (caso que la viola: los dos efectos a la vez). */
    @Test
    void unBonusDeDuracionReemplazaAlActivo() throws Exception {
        // primera tirada: BOOSTER; segunda: CAMOUFLAGE
        world = nuevoWorld(semillaParaTipos(Bonus.CODE_BOOSTER, Bonus.CODE_CAMOUFLAGE));
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.TANK, new Vec2(2.5f, 1.5f));
        world.addHero(ana, 1);
        world.dropBonusAt(2, 1); // BOOSTER bajo Ana
        world.tick(DT);
        assertTrue(ana.isBoosterActive(), "el propulsor recogido queda activo");
        world.dropBonusAt(2, 1); // CAMOUFLAGE bajo Ana
        world.tick(DT);
        assertTrue(ana.isCamouflaged(), "el camuflaje recogido queda activo");
        assertFalse(ana.isBoosterActive(),
                "el propulsor anterior fue reemplazado: su expire lo apagó");
    }

    // Integración con la fase 3 (RF-20): un guardia NO detecta al héroe
    // camuflado por el bonus, y sí lo detecta sin camuflaje (caso que la
    // viola: el guardia detecta igual con el camuflaje encima).

    @Test
    void unGuardiaNoDetectaAlCamufladoPorBonus() throws Exception {
        world = nuevoWorld(semillaParaTipo(Bonus.CODE_CAMOUFLAGE));
        Guard guard = new Guard(1, new Vec2(5.5f, 3.5f), new Vec2(1f, 0f),
                PatrolRoute.compute(map, new Vec2(5.5f, 3.5f), new Random(7)), map);
        Hero ana = HeroFactory.create(2, "Ana", HeroClass.SHOOTER, new Vec2(8.5f, 3.5f));
        world.addHero(ana, 2);
        // control: a 3 casillas, en el cono y dentro del brillo (4.0 sin
        // cristales), el guardia la detecta
        assertTrue(VisionSensor.canSee(guard, ana, world),
                "sin camuflaje, a 3 casillas en el cono el guardia detecta");
        world.dropBonusAt(8, 3); // CAMOUFLAGE bajo Ana
        world.tick(DT);
        assertTrue(ana.isCamouflaged(), "Ana recogió el camuflaje");
        assertFalse(VisionSensor.canSee(guard, ana, world),
                "RF-20: un héroe camuflado no lo detecta el guardia");
    }
}