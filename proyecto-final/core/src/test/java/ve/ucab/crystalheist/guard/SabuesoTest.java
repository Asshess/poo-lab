package ve.ucab.crystalheist.guard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests del sabueso (F4 M7, doc 16 §M7): <b>subclase</b> de {@link Guard}
 * (herencia y polimorfismo) que <b>no ve</b> —no tiene cono— y detecta por
 * <b>brillo</b> con el radio ×{@value GameConfig#SABUESO_SENSE_RADIUS_MUL}
 * y por <b>ruido</b> con la misma sensibilidad. Los números de balance son
 * los de la tabla: {@value GameConfig#SABUESO_MAX_HP} de HP, {@value
 * GameConfig#SABUESO_CONTACT_DAMAGE} de contacto y {@value
 * GameConfig#SABUESO_CHASE_SPEED} casillas/s en persecución.
 *
 * <p>Cada test lleva su caso que la viola y el que la cumple. La detección
 * se llama directo ({@link Guard#detectTarget}) para aislar el sentido del
 * sabueso del movimiento; el ruido se verifica por {@link
 * Guard#noiseSensitivity()}, que es el gancho que {@link World#emitNoise}
 * escala.</p>
 */
class SabuesoTest {

    /** 13x10 abierto: geometría limpia para brillo y muros. */
    private static final String MAPA_ABIERTO = """
            #############
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #############
            """;

    /** Muros en (4,1),(5,1),(6,1): 3 muros en la línea recta del este. */
    private static final String MAPA_CON_MUROS = """
            #############
            #...###.....#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #...........#
            #############
            """;

    private WorldMap mapa;
    private World world;

    @BeforeEach
    void preparar() throws Exception {
        mapa = MapLoader.load(new StringReader(MAPA_ABIERTO));
        world = new World(mapa, new Random(42));
    }

    private Sabueso sabuesoEn(Vec2 pos) {
        return new Sabueso(1, pos, pos,
                PatrolRoute.compute(mapa, pos, new Random(42)), mapa);
    }

    private Guard guardiaEn(Vec2 pos) {
        return new Guard(2, pos, pos,
                PatrolRoute.compute(mapa, pos, new Random(42)), mapa);
    }

    // ------------------------------------------------------------------
    // Detección por brillo ×1.5, sin cono.
    // ------------------------------------------------------------------

    @Test
    void detectaPorBrilloAUnoCincoVecesElRadio() {
        // Caso que cumple: héroe a 5.5 casillas —fuera del brillo común (4)
        // y del cono (miría al este, el héroe está al sur)— pero dentro del
        // ×1.5 del sabueso (6).
        Vec2 pos = new Vec2(1.5f, 1.5f);
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 7.0f));
        world.addHero(heroe, 1);

        Sabueso sabueso = sabuesoEn(pos);
        assertNotNull(sabueso.detectTarget(world),
                "a 5.5 ≤ 4×1.5 = 6 el sabueso huele el brillo del botín");

        // Caso que viola: el guardia común en el mismo puesto NO lo detecta
        // (ni cono —mira al este— ni brillo —5.5 > 4—).
        Guard guardia = guardiaEn(pos);
        assertNull(guardia.detectTarget(world),
                "el guardia común no debe ver a 5.5 al sur mirando al este");
    }

    @Test
    void noDetectaMásAlláDelRadioAmpliado() {
        // Caso que viola: si el ×1.5 no existiera… o más bien, si el radio
        // se aplicara sin límite, este héroe a 6.5 caería. Con ×1.5 el tope
        // es 6 y no debe detectarlo.
        Vec2 pos = new Vec2(1.5f, 1.5f);
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 8.0f));
        world.addHero(heroe, 1);
        assertNull(sabuesoEn(pos).detectTarget(world),
                "a 6.5 > 6 el sabueso no detecta");
    }

    @Test
    void losMurosCortanElBrilloMásAlláDelLímite() throws Exception {
        // Caso que viola: con brillo sin límite de muros, el héroe a 6.0 al
        // este —detrás de 3 muros— sería detectado. El límite de muros del
        // brillo es el del guardia común (2), 05 §3.
        WorldMap conMuros = MapLoader.load(new StringReader(MAPA_CON_MUROS));
        World mundoConMuros = new World(conMuros, new Random(42));
        Vec2 pos = new Vec2(1.5f, 1.5f);
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(7.5f, 1.5f));
        mundoConMuros.addHero(heroe, 1);
        // Distancia 6.0 ≤ 6 (dentro del radio) pero 3 muros en medio (> 2).
        Sabueso sabueso = new Sabueso(1, pos, pos,
                PatrolRoute.compute(conMuros, pos, new Random(42)), conMuros);
        assertNull(sabueso.detectTarget(mundoConMuros),
                "3 muros entre medias superan el límite de brillo (2)");
    }

    @Test
    void unHéroeCamufladoNoSeDetecta() {
        // Caso que viola: sin la comprobación de camuflaje (RF-20), el
        // sabueso olería al héroe invisible a 5.5 casillas.
        Vec2 pos = new Vec2(1.5f, 1.5f);
        Hero heroe = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(1.5f, 7.0f));
        world.addHero(heroe, 1);
        heroe.setCamouflaged(true);
        assertNull(sabuesoEn(pos).detectTarget(world),
                "camuflado, el brillo no delata (RF-20)");
        heroe.setCamouflaged(false);
        assertNotNull(sabuesoEn(pos).detectTarget(world),
                "sin camuflaje, vuelve a olerlo");
    }

    // ------------------------------------------------------------------
    // Números de balance y ganchos de subclase.
    // ------------------------------------------------------------------

    @Test
    void losNumerosDeBalanceSonLosDeLaTabla() {
        Sabueso sabueso = sabuesoEn(new Vec2(1.5f, 1.5f));
        Guard guardia = guardiaEn(new Vec2(1.5f, 1.5f));

        // Caso que cumple: los rasgos de la tabla de doc 16 §M7.
        assertEquals(GameConfig.SABUESO_MAX_HP, sabueso.hp(),
                "el sabueso tiene poco HP (40)");
        assertEquals(GameConfig.SABUESO_CONTACT_DAMAGE, sabueso.contactDamage(),
                "su golpe de contacto es de 15");
        assertEquals(GameConfig.SABUESO_CHASE_SPEED, sabueso.chaseSpeed(),
                "y persigue a 5.0 casillas/s");
        assertEquals(GameConfig.SABUESO_SENSE_RADIUS_MUL, sabueso.noiseSensitivity(),
                "oye a ×1.5 del radio");
        assertEquals(1, sabueso.kindCode(), "el snapshot lo marca como sabueso");

        // Caso que viola: el guardia común conserva los suyos — si los
        // hooks se filtraran, el sabueso cambiaría al guardia también.
        assertEquals(GameConfig.GUARD_MAX_HP, guardia.hp());
        assertEquals(GameConfig.GUARD_CONTACT_DAMAGE, guardia.contactDamage());
        assertEquals(GameConfig.GUARD_CHASE_SPEED, guardia.chaseSpeed());
        assertEquals(1.0f, guardia.noiseSensitivity());
        assertEquals(0, guardia.kindCode());
    }

    @Test
    void esSubclaseDeGuardYComparteMaquinaDeEstados() {
        // Herencia (doc 16 §M7: «otra subclase de Guard»): el sabueso es un
        // Guard y arranca en Patrulla con la misma máquina de estados.
        Sabueso sabueso = sabuesoEn(new Vec2(1.5f, 1.5f));
        assertTrue(sabueso instanceof Guard, "el sabueso es un Guard (herencia)");
        assertEquals(GuardStateType.PATROL, sabueso.stateType(),
                "arranca patrullando como cualquier guardia");
    }
}