package ve.ucab.crystalheist.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests por bonus (RF-19, F3 fase 4): un test por subtipo de {@link Bonus}
 * con su caso que viola el efecto y el que lo cumple. El reloj de los efectos
 * de duración lo lleva el {@link World} (caduca el bonus activo y llama a
 * {@code expire}); aquí se prueban {@code apply}/{@code expire} directamente
 * sobre el héroe.
 */
class BonusTest {

    /** Mapa abierto 9x7 con bordes de muro: el interior es todo piso. */
    private static final String MAPA_ABIERTO = """
            #########
            #.......#
            #.......#
            #.......#
            #.......#
            #.......#
            #########
            """;

    private World world;

    @BeforeEach
    void prepararMundo() throws Exception {
        world = new World(MapLoader.load(new StringReader(MAPA_ABIERTO)), new Random(42));
    }

    private static Hero hero(int id, HeroClass clase, Vec2 pos) {
        return HeroFactory.create(id, "H", clase, pos);
    }

    // --- Poción de Salud (RF-19): +30 HP hasta el máximo -----------------

    /** Cura 30 HP al que está herido (caso que la viola: no cura). */
    @Test
    void pocionDeSaludCuraTreintaHp() {
        Hero tank = hero(1, HeroClass.TANK, new Vec2(1.5f, 1.5f));
        tank.takeDamage(100); // 140 -> 40
        new HealthPotion(1, tank.position()).apply(tank);
        assertEquals(70, tank.hp(), "la poción cura 30 HP (40 + 30)");
    }

    /** No excede el máximo (caso que la viola: HP por encima del máximo). */
    @Test
    void pocionDeSaludNoExcedeElMaximo() {
        Hero tank = hero(1, HeroClass.TANK, new Vec2(1.5f, 1.5f));
        new HealthPotion(1, tank.position()).apply(tank);
        assertEquals(tank.maxHp(), tank.hp(), "curar con HP lleno no pasa del máximo");
    }

    /** Un muerto no se cura (caso que la viola: HP > 0 con el héroe muerto). */
    @Test
    void pocionDeSaludNoCuraAUnMuerto() {
        Hero tank = hero(1, HeroClass.TANK, new Vec2(1.5f, 1.5f));
        tank.takeDamage(999);
        assertFalse(tank.isAlive(), "el daño letal mata al Tanque");
        new HealthPotion(1, tank.position()).apply(tank);
        assertEquals(0, tank.hp(), "un muerto no se cura");
    }

    // --- Propulsor (RF-19): coeficiente 0,075 y +25 % de velocidad -------

    /** Activo: el peso cuenta 0,075 y la velocidad suma 25 % (caso que la
     *  viola: la velocidad con el coeficiente normal). */
    @Test
    void propulsorReduceElPesoYAumentaLaVelocidad() {
        Hero hero = hero(1, HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        float coefNormal = hero.weightCoefficient();
        float multNormal = hero.speedMultiplier();
        new SpeedBooster(1, hero.position()).apply(hero);
        assertTrue(hero.isBoosterActive(), "el propulsor queda activo");
        assertEquals(GameConfig.BOOSTER_WEIGHT_COEFFICIENT, hero.weightCoefficient(), 1e-6,
                "con propulsor el coeficiente de peso baja a 0,075");
        assertEquals(multNormal * GameConfig.BOOSTER_SPEED_MULT, hero.speedMultiplier(), 1e-6,
                "la velocidad suma el 25 % del propulsor");
        // y en la fórmula de 01 §4.3 la diferencia se nota con el botín
        float conPropulsor = GameConfig.effectiveSpeed(GameConfig.SHOOTER_BASE_SPEED, 4,
                hero.weightCoefficient());
        float sinPropulsor = GameConfig.effectiveSpeed(GameConfig.SHOOTER_BASE_SPEED, 4,
                coefNormal);
        assertTrue(conPropulsor > sinPropulsor,
                "con 4 cristales el propulsor hace notar la diferencia");
    }

    /** Al expirar vuelve al coeficiente normal (caso que la viola: quedarse
     *  en 0,075 para siempre). */
    @Test
    void propulsorAlExpirarVuelveALaNormalidad() {
        Hero hero = hero(1, HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        SpeedBooster booster = new SpeedBooster(1, hero.position());
        booster.apply(hero);
        booster.expire(hero);
        assertFalse(hero.isBoosterActive(), "expire apaga el propulsor");
        assertEquals(GameConfig.WEIGHT_COEFFICIENT, hero.weightCoefficient(), 1e-6);
        assertEquals(1f, hero.speedMultiplier(), 1e-6);
    }

    // --- Supercargador (RF-19): cooldown a cero + ventana de 5 s ---------

    /** La ventana permite encadenar activaciones y al cerrar el cooldown
     *  vuelve su curso (caso que la viola: la segunda activación dentro de la
     *  ventana falla por cooldown). */
    @Test
    void supercargadorPoneCooldownAZeroYPermiteEncadenar() {
        Hero tank = hero(1, HeroClass.TANK, new Vec2(1.5f, 1.5f));
        world.addHero(tank, 1);
        assertTrue(tank.useAbility(world), "la primera activación funciona");
        assertFalse(tank.useAbility(world), "en cooldown la segunda falla");

        Supercharger supercargador = new Supercharger(1, tank.position());
        supercargador.apply(tank);
        assertTrue(tank.isSupercharged(), "la ventana «cooldown a cero» queda abierta");
        assertTrue(tank.abilityCooldown().isReady(world.now()),
                "apply deja la habilidad lista de inmediato");
        assertTrue(tank.useAbility(world), "dentro de la ventana no consume cooldown");
        assertTrue(tank.useAbility(world), "y se puede encadenar");

        supercargador.expire(tank);
        assertFalse(tank.isSupercharged(), "expire cierra la ventana");
        assertTrue(tank.useAbility(world),
                "tras la ventana la habilidad sigue lista (el reset no se consumió)");
        assertFalse(tank.useAbility(world),
                "y desde ahora la activación vuelve a consumir cooldown");
    }

    // --- Camuflaje (RF-19/20): brillo y detección a cero -----------------

    /** Camuflado: glowRadius y detectRadius valen cero (caso que la viola:
     *  el brillo sigue delatando al héroe). */
    @Test
    void camuflajeAnulaBrilloYDeteccion() {
        Hero hero = hero(1, HeroClass.SHOOTER, new Vec2(1.5f, 1.5f));
        Camouflage camuflaje = new Camouflage(1, hero.position());
        camuflaje.apply(hero);
        assertTrue(hero.isCamouflaged(), "el camuflaje queda activo");
        assertEquals(0f, hero.glowRadius(), 1e-6, "RF-20: el brillo vale cero");
        assertEquals(0f, hero.detectRadius(), 1e-6, "RF-20: el radio de detección vale cero");
        camuflaje.expire(hero);
        assertFalse(hero.isCamouflaged(), "expire apaga el camuflaje");
        assertEquals(GameConfig.glowRadius(0), hero.glowRadius(), 1e-6,
                "vencido, el héroe recupera su brillo normal");
        assertEquals(GameConfig.detectRadius(0), hero.detectRadius(), 1e-6);
    }

    // --- Contrato común del paquete --------------------------------------

    /** Las duraciones son las de {@code 01} §4.4 (caso que la viola: otra
     *  duración en cualquier subtipo). */
    @Test
    void duracionesSegun01() {
        Vec2 pos = new Vec2(1.5f, 1.5f);
        assertEquals(0f, new HealthPotion(1, pos).getDuration(), "la poción es instantánea");
        assertEquals(6f, new SpeedBooster(1, pos).getDuration(), "propulsor: 6 s");
        assertEquals(5f, new Supercharger(1, pos).getDuration(), "supercargador: 5 s");
        assertEquals(5f, new Camouflage(1, pos).getDuration(), "camuflaje: 5 s");
    }

    /** Los códigos de tipo son distintos y se nombran (caso que la viola:
     *  dos subtipos comparten código). */
    @Test
    void codigosDeTipoDistintosYNombrables() {
        Vec2 pos = new Vec2(1.5f, 1.5f);
        assertEquals(Bonus.CODE_HEALTH, new HealthPotion(1, pos).typeCode());
        assertEquals(Bonus.CODE_BOOSTER, new SpeedBooster(1, pos).typeCode());
        assertEquals(Bonus.CODE_SUPERCHARGER, new Supercharger(1, pos).typeCode());
        assertEquals(Bonus.CODE_CAMOUFLAGE, new Camouflage(1, pos).typeCode());
        assertEquals("HEALTH", Bonus.codeName(Bonus.CODE_HEALTH));
        assertEquals("BOOSTER", Bonus.codeName(Bonus.CODE_BOOSTER));
        assertEquals("SUPERCHARGER", Bonus.codeName(Bonus.CODE_SUPERCHARGER));
        assertEquals("CAMOUFLAGE", Bonus.codeName(Bonus.CODE_CAMOUFLAGE));
        assertThrows(IllegalArgumentException.class, () -> Bonus.codeName(9),
                "un código desconocido se rechaza");
    }
}