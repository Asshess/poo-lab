package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.GuardAlerted;
import ve.ucab.crystalheist.guard.Guard;
import ve.ucab.crystalheist.guard.PatrolRoute;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de las estadísticas de premios (F4 M8, doc 16 §M8): el {@link World}
 * y el {@link ve.ucab.crystalheist.hero.Hero} acumulan peso máximo, segundos
 * de camuflaje, guardias atraídos y daño de trampas —las cuatro entradas de
 * {@link ve.ucab.crystalheist.rules.AwardsComputer}— sin depender de él.
 * Cada regla lleva su caso que la viola y el que la cumple.
 */
class WorldAwardCountersTest {

    private static final float DT = 1f / 30f;

    /** Mapa abierto 9x7 sin guardias ni núcleo. */
    private static final String MAPA = """
            #########
            #.......#
            #.......#
            #.......#
            #.......#
            #.......#
            #########
            """;

    private World nuevoWorld(long semilla) throws Exception {
        WorldMap map = MapLoader.load(new StringReader(MAPA));
        return new World(map, new Random(semilla));
    }

    /** Semilla cuya primera tirada de {@code nextInt(4)} es el tipo pedido
     *  (mismo truco que {@code WorldBonusTest} para el drop de bonus). */
    private static long semillaParaTipo(int tipo) {
        for (long semilla = 0; ; semilla++) {
            if (new Random(semilla).nextInt(4) == tipo) {
                return semilla;
            }
        }
    }

    // ------------------------------------------------------------------
    // «El Codicioso»: peso máximo cargado a la vez.
    // ------------------------------------------------------------------

    /** Caso que cumple: {@code pickUp} sube el peso máximo; vaciar el
     *  inventario no lo baja (solo puede subir al recoger). */
    @Test
    void elPesoMaximoSoloSubeAlRecoger() throws Exception {
        World world = nuevoWorld(42);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 2.5f));
        world.addHero(ana, 1);
        assertEquals(0, ana.maxWeightUnits(), "un héroe nuevo no carga nada");

        ana.pickUp(new Crystal(10, ana.position()));
        assertEquals(1, ana.maxWeightUnits(), "un cristal normal pesa 1");
        ana.pickUp(new Crystal(11, ana.position()));
        assertEquals(2, ana.maxWeightUnits(), "dos cristales: peso máximo 2");

        ana.drainInventory(); // depósito o muerte: el peso baja…
        assertEquals(0, ana.weightUnits(), "el inventario queda vacío");
        assertEquals(2, ana.maxWeightUnits(),
                "…pero el peso MÁXIMO cargado a la vez no baja (M8)");
    }

    /** Caso que la viola: el peso máximo no puede quedar por debajo de lo
     *  que el héroe ya cargó (un contador que solo mirara el inventario
     *  actual daría 0 tras depositar y «El Codicioso» se perdería). */
    @Test
    void elPesoMaximoNuncaQuedaPorDebajoDeLoCargado() throws Exception {
        World world = nuevoWorld(7);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 2.5f));
        world.addHero(ana, 1);
        // Recoge por colisión real (cristal suelto bajo sus pies).
        world.spawnCrystal(ana.position());
        world.tick(DT);
        assertEquals(1, ana.crystalCount(), "Ana recogió el cristal que pisaba");
        assertEquals(1, ana.maxWeightUnits());
    }

    // ------------------------------------------------------------------
    // «El Fantasma»: segundos con Camuflaje activo.
    // ------------------------------------------------------------------

    /** Caso que cumple: el {@link World} acumula los segundos de camuflaje
     *  mientras el bonus está activo (y deja de acumular al caducar). */
    @Test
    void elCamuflajeAcumulaSegundosMientrasEstáActivo() throws Exception {
        World world = nuevoWorld(semillaParaTipo(Bonus.CODE_CAMOUFLAGE));
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.TANK, new Vec2(2.5f, 1.5f));
        world.addHero(ana, 1);
        world.dropBonusAt(2, 1); // bajo Ana
        world.tick(DT);
        assertTrue(ana.isCamouflaged(), "Ana recogió el camuflaje");
        assertEquals(0f, ana.camouflageSeconds() - DT, 0.001f,
                "el tick de recogida ya cuenta un poco");

        // Se tickea hasta pasarse los 5 s de duración.
        for (float t = 0; t < GameConfig.CAMOUFLAGE_DURATION_SECONDS + 0.1f; t += DT) {
            world.tick(DT);
        }
        assertFalse(ana.isCamouflaged(), "el camuflaje caducó");
        // ≈ la duración del bonus: la acumulación es un tick por cada
        // segundo de efecto, y el redondeo binario de 1/30 puede hacer que
        // el bonus caduque un tick más tarde (tolerancia de 1,5 ticks).
        assertEquals(GameConfig.CAMOUFLAGE_DURATION_SECONDS,
                ana.camouflageSeconds(), 0.05f,
                "los segundos acumulados ≈ la duración del bonus (M8)");
    }

    /** Caso que la viola: sin camuflaje el contador se queda en cero —un
     *  héroe normal no «destaca» como Fantasma por acumulación espuria. */
    @Test
    void sinCamuflajeElContadorQuedaEnCero() throws Exception {
        World world = nuevoWorld(42);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(2.5f, 2.5f));
        world.addHero(ana, 1);
        for (int i = 0; i < 60; i++) {
            world.tick(DT);
        }
        assertEquals(0f, ana.camouflageSeconds(), 0.0001f,
                "sin bonus de camuflaje no hay segundos que acumular");
    }

    // ------------------------------------------------------------------
    // «El Cebo» / desempate del Fantasma: guardias atraídos.
    // ------------------------------------------------------------------

    /** Caso que cumple: cada detección de un guardia ({@code startChase})
     *  acredita al héroe; seguir persiguiendo no vuelve a contar. */
    @Test
    void cadaDeteccionDeGuardiaAcreditaAlHeroe() throws Exception {
        WorldMap map = MapLoader.load(new StringReader("""
                #############
                #...........#
                #...........#
                #...........#
                #...........#
                #...........#
                #...........#
                #############
                """));
        World world = new World(map, new Random(42));
        Vec2 origin = new Vec2(1.5f, 1.5f);
        Guard guard = new Guard(1, origin, origin,
                PatrolRoute.compute(map, origin, new Random(7)), map);
        Hero hero = HeroFactory.create(2, "Ana", HeroClass.SHOOTER, new Vec2(4.5f, 1.5f));
        world.addHero(hero, 1);
        assertEquals(0, hero.guardsAttractedCount(), "nadie la ha detectado aún");

        guard.update(DT, world); // detecta al héroe en el cono → startChase
        assertEquals(1, hero.guardsAttractedCount(),
                "la detección acredita un guardia atraído (M8)");

        // Mientras sigue persiguiendo, la cuenta no se dispara por tick.
        for (int i = 0; i < 10; i++) {
            guard.update(DT, world);
        }
        assertEquals(1, hero.guardsAttractedCount(),
                "perseguir no vuelve a acreditar: solo cuenta la detección");
        // Y el evento de red es el mismo GuardAlerted de siempre.
        assertTrue(world.drainEvents().stream()
                .anyMatch(e -> e instanceof GuardAlerted));
    }

    /** Caso que la viola: con el héroe camuflado (RF-20) el guardia nunca
     *  lo detecta → cero guardias atraídos. */
    @Test
    void conElHeroeCamufladoNoAcreditaGuardias() throws Exception {
        WorldMap map = MapLoader.load(new StringReader("""
                #############
                #...........#
                #...........#
                #...........#
                #...........#
                #...........#
                #...........#
                #############
                """));
        World world = new World(map, new Random(42));
        Vec2 origin = new Vec2(1.5f, 1.5f);
        Guard guard = new Guard(1, origin, origin,
                PatrolRoute.compute(map, origin, new Random(7)), map);
        Hero hero = HeroFactory.create(2, "Ana", HeroClass.SHOOTER, new Vec2(4.5f, 1.5f));
        hero.setCamouflaged(true);
        world.addHero(hero, 1);
        guard.update(DT, world);
        assertEquals(0, hero.guardsAttractedCount(),
                "camuflada no es detectada: sin credibilidad para El Cebo");
    }

    // ------------------------------------------------------------------
    // «El Artificiero»: daño con trampas acreditado al dueño.
    // ------------------------------------------------------------------

    /** Caso que cumple: una trampa que explota daña al rival y acredita el
     *  daño {@link ve.ucab.crystalheist.rules.AwardsComputer} al dueño (aparte
     *  del {@code damageDealt} general). */
    @Test
    void laTrampaAcreditaSuDanioAlDueño() throws Exception {
        World world = nuevoWorld(42);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SABOTEUR, new Vec2(2.5f, 2.5f));
        Hero beto = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, new Vec2(6.5f, 2.5f));
        world.addHero(ana, 1);
        world.addHero(beto, 2);
        assertTrue(world.tryPlaceTrap(ana), "la trampa nace en la casilla de Ana");

        // Beto pisa la casilla de la trampa → explota en el tick.
        beto.setPosition(new Vec2(2.5f, 2.5f));
        world.tick(DT);

        assertEquals(GameConfig.TRAP_DAMAGE, ana.trapDamageCount(),
                "el daño de la trampa se acredita al dueño (M8)");
        assertTrue(beto.hp() < GameConfig.SHOOTER_MAX_HP,
                "y el rival recibió el daño");
    }

    /** Caso que la viola: sin explosión no hay daño acreditado —el contador
     *  no se infla por trampas que nunca pisó nadie. */
    @Test
    void unaTrampaSinVictimaNoAcreditaDanio() throws Exception {
        World world = nuevoWorld(42);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SABOTEUR, new Vec2(2.5f, 2.5f));
        world.addHero(ana, 1);
        assertTrue(world.tryPlaceTrap(ana));
        for (int i = 0; i < 30; i++) {
            world.tick(DT); // nadie pisa la trampa
        }
        assertEquals(0, ana.trapDamageCount(),
                "trampa intacta: cero daño acreditado");
        assertFalse(world.traps().isEmpty(), "la trampa sigue activa");
    }

    /** Caso que la viola: el daño de trampa no se infla con daño normal —
     *  son contadores distintos (premios M8 vs pantalla final S10) y el de
     *  trampas solo crece con explosiones. */
    @Test
    void elDanioDeTrampasEsDistinctoDelDanioGeneral() throws Exception {
        World world = nuevoWorld(42);
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SABOTEUR, new Vec2(2.5f, 2.5f));
        Hero beto = HeroFactory.create(2, "Beto", HeroClass.SHOOTER, new Vec2(6.5f, 2.5f));
        world.addHero(ana, 1);
        world.addHero(beto, 2);
        world.tryPlaceTrap(ana);
        beto.setPosition(new Vec2(2.5f, 2.5f));
        world.tick(DT);
        // El golpe de la trampa cuenta en LOS DOS contadores (S10 desde F3
        // fase 5 y M8 desde F4): una lectura, dos estadísticas.
        assertEquals(GameConfig.TRAP_DAMAGE, ana.trapDamageCount());
        assertEquals(GameConfig.TRAP_DAMAGE, ana.damageDealtCount(),
                "el golpe de la trampa también acredita el daño general");
        // Un golpe normal suma al general pero NO al de trampas.
        beto.takeDamage(10, ana.id());
        world.creditDamage(ana.id(), 10);
        assertEquals(GameConfig.TRAP_DAMAGE, ana.trapDamageCount(),
                "el daño normal no se cuenta como daño de trampas");
        assertEquals(GameConfig.TRAP_DAMAGE + 10, ana.damageDealtCount(),
                "y sí como daño general");
    }
}