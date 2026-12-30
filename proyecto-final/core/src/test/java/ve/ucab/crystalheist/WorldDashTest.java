package ve.ucab.crystalheist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.StringReader;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.event.DashUsed;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Crystal;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.Features;
import ve.ucab.crystalheist.rules.GameConfig;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Tests de la esquiva (F4 M9, doc 16 §M9): {@link World#dash} valida el
 * interruptor {@code dash} y la clase (el Tanque no lo tiene), y {@link
 * Hero#tryDash} consume el cooldown, acorta la distancia con el peso y emite
 * {@link DashUsed}. Cada regla lleva su caso que la viola y el que la cumple.
 */
class WorldDashTest {

    private static final float DT = 1f / 30f;

    /** Mapa abierto 13x8 sin guardias ni núcleo: el interior es todo piso. */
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

    /** Interruptores solo con {@code dash} encendido (bit 8). */
    private static final Features SOLO_DASH = Features.fromMask(1 << 8);

    private WorldMap map;

    @BeforeEach
    void preparar() throws Exception {
        map = MapLoader.load(new StringReader(MAPA));
    }

    private World worldConDash() {
        return new World(map, new Random(42), MatchRules.of(Mutator.NONE), SOLO_DASH);
    }

    private World worldSinDash() {
        return new World(map, new Random(42), MatchRules.of(Mutator.NONE), Features.NONE);
    }

    private Hero anaNorte(World world) {
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(6.5f, 3.5f));
        world.addHero(ana, 1);
        return ana;
    }

    /** Tiquea hasta que el dash termine (o un tope razonable de seguridad). */
    private void tiquearHastaTerminarDash(World world, Hero hero) {
        for (int i = 0; i < 30 && hero.isDashing(); i++) {
            world.tick(DT);
        }
    }

    // ------------------------------------------------------------------
    // El interruptor (regla dura de F4: con Features.NONE el PDF exacto).
    // ------------------------------------------------------------------

    /** Caso que cumple: con {@code dash} encendido el salto ejecuta, emite
     *  {@link DashUsed} y recorre ≈ {@link GameConfig#DASH_DISTANCE_TILES}. */
    @Test
    void conElInterruptorEncendidoElDashEjecutaYEmiteEvento() {
        World world = worldConDash();
        Hero ana = anaNorte(world);
        ana.setMoveIntent(new Vec2(1f, 0f)); // hacia el este, camino libre
        world.drainEvents();

        assertTrue(world.dash(1), "con el flag encendido el dash se ejecuta");
        assertTrue(ana.isDashing(), "el héroe queda en pleno salto");
        assertTrue(world.drainEvents().stream().anyMatch(e -> e instanceof DashUsed used
                && used.heroId() == 1), "el dash emite DashUsed(1)");

        float antesX = ana.position().x();
        tiquearHastaTerminarDash(world, ana);
        float recorrido = ana.position().x() - antesX;
        assertEquals(GameConfig.DASH_DISTANCE_TILES, recorrido, 0.01f,
                "el salto recorre la distancia de config (sin obstáculos)");
    }

    /** Caso que la viola: con {@code dash} apagado (Features.NONE) no hay
     *  salto, no hay evento y el héroe no se mueve — el PDF exacto. */
    @Test
    void conElInterruptorApagadoNoHayDashNiEvento() {
        World world = worldSinDash();
        Hero ana = anaNorte(world);
        ana.setMoveIntent(new Vec2(1f, 0f));
        world.drainEvents();

        assertFalse(world.dash(1), "con el flag apagado el dash no se ejecuta");
        assertFalse(ana.isDashing(), "el héroe no queda saltando");
        // El dash rechazado no dejó movimiento pendiente: sin intención el
        // héroe queda quieto (un tick de movimiento normal no es del dash).
        ana.setMoveIntent(Vec2.ZERO);
        world.tick(DT);
        assertTrue(world.drainEvents().stream().noneMatch(DashUsed.class::isInstance),
                "ningún DashUsed con la mecánica apagada");
        assertEquals(6.5f, ana.position().x(), 0.001f,
                "el héroe no se movió por un dash inexistente");
    }

    // ------------------------------------------------------------------
    // La clase: el Tanque no lo tiene (doc 16 §M9).
    // ------------------------------------------------------------------

    /** Caso que la viola: el Tanque no puede esquivar aunque el flag esté
     *  encendido (su embestida es su versión del dash). */
    @Test
    void elTanqueNoPuedeEsquivar() {
        World world = worldConDash();
        Hero beto = HeroFactory.create(2, "Beto", HeroClass.TANK, new Vec2(6.5f, 3.5f));
        world.addHero(beto, 2);
        world.drainEvents();

        assertFalse(world.dash(2), "el Tanque no tiene esquiva");
        assertFalse(beto.isDashing());
        assertTrue(world.drainEvents().stream().noneMatch(DashUsed.class::isInstance),
                "sin DashUsed del Tanque");
    }

    /** Caso que cumple: el Tirador sí (misma partida, mismo flag). */
    @Test
    void elTiradorSiPuedeEsquivar() {
        World world = worldConDash();
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, new Vec2(6.5f, 3.5f));
        Hero beto = HeroFactory.create(2, "Beto", HeroClass.TANK, new Vec2(8.5f, 3.5f));
        world.addHero(ana, 1);
        world.addHero(beto, 2);
        assertTrue(world.dash(1), "el Tirador esquiva");
        assertFalse(world.dash(2), "el Tanque no");
    }

    // ------------------------------------------------------------------
    // El cooldown: se consume al ejecutar y vence a los
    // {@link GameConfig#DASH_COOLDOWN_SECONDS} (reloj del mundo).
    // ------------------------------------------------------------------

    /** Caso que la viola: un segundo dash inmediato no pasa (cooldown). */
    @Test
    void elCooldownImpideUnSegundoDashInmediato() {
        World world = worldConDash();
        Hero ana = anaNorte(world);
        ana.setMoveIntent(Vec2.ZERO);
        assertTrue(world.dash(1), "el primer dash pasa");
        // El dash dura 0,15 s; lo terminamos para que el cooldown cuente solo.
        tiquearHastaTerminarDash(world, ana);
        assertFalse(world.dash(1), "inmediatamente después el cooldown no ha vencido");
    }

    /** Caso que cumple: vencido el cooldown (reloj del mundo, no del
     *  sistema) el salto vuelve a estar disponible. */
    @Test
    void vencidoElCooldownElDashVuelve() {
        World world = worldConDash();
        Hero ana = anaNorte(world);
        ana.setMoveIntent(Vec2.ZERO);
        assertTrue(world.dash(1));
        tiquearHastaTerminarDash(world, ana);
        // Avanzamos el reloj del mundo más allá del cooldown (4 s + margen).
        float objetivo = GameConfig.DASH_COOLDOWN_SECONDS + 0.1f;
        for (float t = world.now(); t < objetivo; t += DT) {
            world.tick(DT);
        }
        assertTrue(world.dash(1), "vencidos los 4 s el cooldown permite otro dash");
    }

    // ------------------------------------------------------------------
    // El peso acorta la distancia (doc 16 §M9: «más corto cuanto más peso»).
    // ------------------------------------------------------------------

    /** Caso que cumple: con cristales en el inventario el salto recorre
     *  menos que con el inventario vacío (misma clase, mismo mundo). */
    @Test
    void elPesoAcortaLaDistanciaDelDash() {
        World ligero = worldConDash();
        Hero anaLigera = anaNorte(ligero);
        anaLigera.setMoveIntent(new Vec2(1f, 0f));
        assertTrue(ligero.dash(1));
        float xAntes = anaLigera.position().x();
        tiquearHastaTerminarDash(ligero, anaLigera);
        float recorridoLigero = anaLigera.position().x() - xAntes;

        World pesado = worldConDash();
        Hero anaPesada = anaNorte(pesado);
        // Tres cristales normales: 3 unidades de peso → factor 1/(1+0,15·3).
        anaPesada.pickUp(new Crystal(10, anaPesada.position()));
        anaPesada.pickUp(new Crystal(11, anaPesada.position()));
        anaPesada.pickUp(new Crystal(12, anaPesada.position()));
        assertEquals(3, anaPesada.weightUnits());
        anaPesada.setMoveIntent(new Vec2(1f, 0f));
        assertTrue(pesado.dash(1));
        xAntes = anaPesada.position().x();
        tiquearHastaTerminarDash(pesado, anaPesada);
        float recorridoPesado = anaPesada.position().x() - xAntes;

        assertTrue(recorridoPesado < recorridoLigero,
                "con peso el salto es más corto (" + recorridoPesado + " < "
                        + recorridoLigero + ")");
        float esperado = GameConfig.DASH_DISTANCE_TILES
                * GameConfig.effectiveSpeed(1f, 3, GameConfig.WEIGHT_COEFFICIENT);
        assertEquals(esperado, recorridoPesado, 0.01f,
                "la distancia pesada sigue la fórmula de peso de 01 §4.3");
    }

    // ------------------------------------------------------------------
    // La dirección y la muerte.
    // ------------------------------------------------------------------

    /** Caso que cumple: la dirección es la de la intención de movimiento;
     *  sin intención, la mirada (facing) del héroe. */
    @Test
    void laDireccionEsLaIntencionOLaMirada() {
        World world = worldConDash();
        Hero ana = anaNorte(world);
        ana.setMoveIntent(new Vec2(0f, 1f)); // sur (+y)
        assertTrue(world.dash(1));
        float yAntes = ana.position().y();
        tiquearHastaTerminarDash(world, ana);
        assertTrue(ana.position().y() > yAntes + 1f,
                "el dash siguió la intención (sur)");

        // Sin intención: usa la mirada. La mirada por defecto es el este.
        Hero carmen = HeroFactory.create(3, "Carmen", HeroClass.SHOOTER,
                new Vec2(6.5f, 5.5f));
        world.addHero(carmen, 3);
        carmen.setMoveIntent(Vec2.ZERO);
        assertTrue(world.dash(3));
        float xAntes = carmen.position().x();
        tiquearHastaTerminarDash(world, carmen);
        assertEquals(carmen.facing().x() > 0 ? 1 : -1,
                Math.signum(carmen.position().x() - xAntes), 0f,
                "sin intención el dash sigue la mirada");
    }

    /** Caso que la viola: morir cancela el dash en curso — el respawn no
     *  hereda movimiento pendiente ({@link Hero#beginDeath}). */
    @Test
    void morirCancelaElDashEnCurso() {
        World world = worldConDash();
        Hero ana = anaNorte(world);
        ana.setMoveIntent(new Vec2(1f, 0f));
        assertTrue(world.dash(1));
        assertTrue(ana.isDashing(), "el dash empezó");
        // Daño letal atribuido: el mundo procesa la muerte en el tick.
        ana.takeDamage(9999, 2);
        world.tick(DT);
        assertFalse(ana.isDashing(), "la muerte canceló el dash pendiente");
        assertFalse(ana.isAlive(), "y el héroe quedó muerto");
    }

    /** Caso que la viola: el dash NO otorga invulnerabilidad (doc 16 §M9) —
     *  el daño entra normal durante el salto. */
    @Test
    void elDashNoDaInvulnerabilidad() {
        World world = worldConDash();
        Hero ana = anaNorte(world);
        ana.setMoveIntent(new Vec2(1f, 0f));
        assertTrue(world.dash(1));
        int hpAntes = ana.hp();
        boolean mato = ana.takeDamage(10, 2);
        assertFalse(mato, "10 no matan al Tirador");
        assertEquals(hpAntes - 10, ana.hp(),
                "el daño entra completo durante el dash (sin invulnerabilidad)");
    }

    /** Caso que la viola: un héroe inexistente no revienta la sala — el
     *  mundo lanza {@link IllegalArgumentException} (lo captura el hilo de
     *  la sala y lo registra; el cliente nunca recibe un dash fantasma). */
    @Test
    void unHeroeInexistenteLanzaExcepcion() {
        World world = worldConDash();
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> world.dash(99));
    }
}