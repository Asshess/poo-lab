package ve.ucab.crystalheist.guard;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.ArtificialWall;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de {@link VisionSensor} (05 §3): el cono de visión exige dirección
 * y línea de vista; el brillo del botín detecta sin cono pero con tope de
 * 2 muros; camuflaje, invulnerabilidad y muerte excluyen al héroe; y con
 * varios candidatos gana el más cercano, desempatabdo por más cristales.
 */
class VisionSensorTest {

    /** Mapa abierto 13x8: el interior (cols 1..11, filas 1..6) es todo piso. */
    private static final String MAPA = """
            #############
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #############
            """;

    private World world;
    private WorldMap map;
    private Guard guard;

    @BeforeEach
    void preparar() throws Exception {
        map = MapLoader.load(new StringReader(MAPA));
        world = new World(map, new Random(42));
        Vec2 origin = new Vec2(5.5f, 3.5f);
        guard = new Guard(1, origin, origin,
                PatrolRoute.compute(map, origin, new Random(7)), map);
        world.addHero(hero(2, "Ana", new Vec2(8.5f, 3.5f)), 1);
    }

    private static Hero hero(int id, String name, Vec2 pos) {
        return HeroFactory.create(id, name, HeroClass.SHOOTER, pos);
    }

    // --- Cono de visión (dirección + línea de vista) ---------------------

    /** En el cono, a distancia mayor que el brillo (4.0): lo detecta el cono. */
    @Test
    void detectaEnElConoConLineDeVistaLibre() {
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(10.0f, 3.5f)); // a 4.5: fuera del brillo, dentro del cono
        assertTrue(VisionSensor.canSee(guard, hero, world),
                "a 4.5 casillas en el cono con vista libre se detecta");
    }

    /** Detrás del guardia y fuera del brillo: no se detecta. */
    @Test
    void noDetectaDetrasFueraDelBrillo() {
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(1.0f, 3.5f)); // a 4.5 al oeste, el guardia mira al este
        assertFalse(VisionSensor.canSee(guard, hero, world),
                "de espaldas y fuera del radio de brillo no se detecta");
    }

    /** Un muro entre medias bloquea el cono (y a 4.5 el brillo tampoco alcanza). */
    @Test
    void muroEntreMediosBloqueaElCono() {
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(10.0f, 3.5f));
        world.placeTile(7, 3, ArtificialWall.INSTANCE);
        world.placeTile(8, 3, ArtificialWall.INSTANCE);
        assertFalse(VisionSensor.canSee(guard, hero, world),
                "sin línea de vista el cono no detecta (y el brillo no alcanza a 4.5)");
    }

    // --- Brillo del botín (sin cono, tope de 2 muros) --------------------

    /** Detecta de espaldas a través de 1 muro: el brillo no necesita cono. */
    @Test
    void brilloDetectaATravesDeHastaDosMuros() {
        guard.setFacing(new Vec2(-1f, 0f)); // mira al oeste; el héroe está al este (de espaldas)
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(8.5f, 3.5f)); // a 3.0 ≤ detectRadius(0 cristales)=4.0
        world.placeTile(7, 3, ArtificialWall.INSTANCE); // 1 muro entre medias
        assertTrue(VisionSensor.canSee(guard, hero, world),
                "el brillo detecta sin cono y con ≤ 2 muros entre medias");
    }

    /** Con 3 muros entre medias el brillo ya no alcanza (tope de 2). */
    @Test
    void brilloNoDetectaConMasDeDosMuros() {
        guard.setFacing(new Vec2(-1f, 0f));
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(9.5f, 3.5f)); // a 4.0 = detectRadius
        world.placeTile(6, 3, ArtificialWall.INSTANCE);
        world.placeTile(7, 3, ArtificialWall.INSTANCE);
        world.placeTile(8, 3, ArtificialWall.INSTANCE); // 3 muros entre medias
        assertFalse(VisionSensor.canSee(guard, hero, world),
                "con 3 muros el brillo no delata (tope de 2) y el cono no aplica");
    }

    // --- Exclusiones: camuflaje, invulnerabilidad, muerte ----------------

    /** Camuflado (RF-20): no se detecta ni por cono ni por brillo. */
    @Test
    void camufladoNoSeDetecta() {
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(7.5f, 3.5f)); // a 2.0, bien dentro del cono y del brillo
        hero.setCamouflaged(true);
        assertFalse(VisionSensor.canSee(guard, hero, world),
                "un héroe camuflado no lo detectan los guardias");
    }

    /** Invulnerable (RF-17 o los 0.5 s post-golpe): no se detecta. */
    @Test
    void invulnerableNoSeDetecta() {
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(7.5f, 3.5f));
        hero.setInvulnerable(2f);
        assertFalse(VisionSensor.canSee(guard, hero, world),
                "un héroe invulnerable no delata su posición");
    }

    /** Muerto: no se detecta. */
    @Test
    void muertoNoSeDetecta() {
        Hero hero = world.hero(2);
        hero.setPosition(new Vec2(7.5f, 3.5f));
        hero.takeDamage(GameConfig.SHOOTER_MAX_HP); // lo abate
        assertFalse(hero.isAlive());
        assertFalse(VisionSensor.canSee(guard, hero, world),
                "un héroe muerto no se detecta");
    }

    // --- Elección de objetivo --------------------------------------------

    /** Con varios visibles, gana el más cercano. */
    @Test
    void pickTargetEligeElMasCercano() {
        Hero cercano = world.hero(2); // a 3.0
        Hero lejano = hero(3, "Beto", new Vec2(10.5f, 3.5f)); // a 5.0, también en el cono
        world.addHero(lejano, 2);
        Hero elegido = VisionSensor.pickTarget(guard, world.heroes(), world);
        assertNotNull(elegido);
        assertSame(cercano, elegido, "gana el héroe más cercano");
    }

    /** A igual distancia, desempata por el que trae más cristales. */
    @Test
    void pickTargetDesempataPorCristales() {
        Hero sinCristales = world.hero(2); // a 3.0 al este
        Hero conCristales = hero(3, "Beto", new Vec2(5.5f, 6.5f)); // a 3.0 al sur
        conCristales.pickUp(new Crystal(101, conCristales.position()));
        conCristales.pickUp(new Crystal(102, conCristales.position()));
        world.addHero(conCristales, 2);
        Hero elegido = VisionSensor.pickTarget(guard, world.heroes(), world);
        assertNotNull(elegido);
        assertSame(conCristales, elegido, "a igual distancia gana el que trae más cristales");
    }

    /** Sin héroes visibles: no hay objetivo. */
    @Test
    void pickTargetSinCandidatosDevuelveNull() {
        world.removeHero(2);
        assertNull(VisionSensor.pickTarget(guard, List.of(), world),
                "sin candidatos no hay objetivo");
    }
}