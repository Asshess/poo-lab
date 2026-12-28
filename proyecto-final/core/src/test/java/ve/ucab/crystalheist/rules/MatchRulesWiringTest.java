package ve.ucab.crystalheist.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Tests de cableado del patrón Strategy (F4 fase 5, doc 16 §M3): verifican que
 * el {@link World} y sus subsistemas <b>leen de verdad</b> las {@link
 * MatchRules} inyectadas —no solo que {@link MatchRules#of(Mutator)} calcule
 * bien— inyectando un mutador y comprobando el efecto en la simulación. Con
 * {@link Mutator#NONE} (el default de estos tests) el comportamiento es el de
 * {@link GameConfig}.
 */
class MatchRulesWiringTest {

    /** Mapa 7x5 con Núcleo en la casilla (3,2). */
    private static final String MAPA_CON_NUCLEO = """
            #######
            #.....#
            #..C..#
            #.....#
            #######
            """;

    private static final float DT = 1f / 30f;

    /** Acumula {@code segundos} de reloj de mundo ticks a {@code TICK_RATE}. */
    private static void avanzarSegundos(World mundo, float segundos) {
        int ticks = Math.round(segundos * GameConfig.TICK_RATE);
        for (int i = 0; i < ticks; i++) {
            mundo.tick(DT);
        }
    }

    private static World mundoCon(Mutator mutador) throws Exception {
        return new World(MapLoader.load(new StringReader(MAPA_CON_NUCLEO)), new Random(42),
                MatchRules.of(mutador));
    }

    // EnergyCore lee el periodo y el tope de world.rules() (caso que lo viola:
    // el Núcleo de Frenesí spawning al periodo de GameConfig).

    @Test
    void elNucleoConFrenesiSpawnaCadaTresSegundos() throws Exception {
        World world = mundoCon(Mutator.FRENESI);
        avanzarSegundos(world, 2.9f);
        assertEquals(0, world.crystals().size(),
                "a los 2.9 s el Núcleo de Frenesí todavía no debe haber generado nada");
        avanzarSegundos(world, 0.3f);
        assertEquals(1, world.crystals().size(),
                "a los 3.2 s el Núcleo de Frenesí ya debe haber soltado el primer cristal");
    }

    @Test
    void elNucleoSinMutadorSpawnaAlPeriodoDeGameConfig() throws Exception {
        World world = mundoCon(Mutator.NONE);
        avanzarSegundos(world, GameConfig.CRYSTAL_SPAWN_SECONDS - 0.1f);
        assertEquals(0, world.crystals().size(),
                "sin mutador el cristal no sale antes del periodo de GameConfig");
        avanzarSegundos(world, 0.2f);
        assertEquals(1, world.crystals().size(),
                "sin mutador el cristal sale al periodo de GameConfig");
    }

    // Hero lee los cooldowns de world.rules() en el constructor (caso que lo
    // viola: el héroe de Turbo con los cooldowns de GameConfig).

    @Test
    void elHeroeConTurboTieneCooldownsCortos() {
        Hero normal = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, Vec2.ZERO);
        Hero turbo = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, Vec2.ZERO,
                MatchRules.of(Mutator.TURBO));
        float cadenciaBase = 1f / HeroClass.SHOOTER.fireRate();
        assertEquals(cadenciaBase, normal.attackCooldown().durationSeconds(), 1e-4f,
                "sin mutador la cadencia es la de GameConfig");
        assertEquals(cadenciaBase * 0.8f, turbo.attackCooldown().durationSeconds(), 1e-4f,
                "Turbo acorta la cadencia un 20 %");
        float cooldownBase = HeroClass.SHOOTER.abilityCooldownSeconds();
        assertEquals(cooldownBase, normal.abilityCooldown().durationSeconds(), 1e-4f,
                "sin mutador el cooldown de habilidad es el de GameConfig");
        assertEquals(cooldownBase * 0.8f, turbo.abilityCooldown().durationSeconds(), 1e-4f,
                "Turbo acorta el cooldown de habilidad un 20 %");
    }

    // Hero.glowRadius() multiplica por el brillo del mutador (caso que lo
    // viola: el héroe de Apagón brillando como si nada).

    @Test
    void elHeroeConApagonBrillaMenos() {
        Hero normal = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, Vec2.ZERO);
        Hero apagon = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, Vec2.ZERO,
                MatchRules.of(Mutator.APAGON));
        assertEquals(GameConfig.GLOW_BASE, normal.glowRadius(), 1e-4f,
                "sin mutador el brillo base es el de GameConfig");
        assertEquals(GameConfig.GLOW_BASE * 0.6f, apagon.glowRadius(), 1e-4f,
                "Apagón baja el brillo al 60 %");
    }

    // Hero.weightCoefficient() multiplica por el peso del mutador (caso que lo
    // viola: el héroe de Plomo con el coeficiente de GameConfig).

    @Test
    void elHeroeConPlomoPesaMas() {
        Hero normal = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, Vec2.ZERO);
        Hero plomo = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, Vec2.ZERO,
                MatchRules.of(Mutator.PLOMO));
        assertEquals(GameConfig.WEIGHT_COEFFICIENT, normal.weightCoefficient(), 1e-6f,
                "sin mutador el coeficiente de peso es el de GameConfig");
        assertEquals(GameConfig.WEIGHT_COEFFICIENT * 1.5f, plomo.weightCoefficient(), 1e-6f,
                "Plomo sube el coeficiente de peso un 50 %");
    }
}