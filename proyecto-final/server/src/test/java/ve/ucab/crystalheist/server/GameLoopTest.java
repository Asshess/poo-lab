package ve.ucab.crystalheist.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.net.MapStyle;
import ve.ucab.crystalheist.net.MoveIntent;
import org.junit.jupiter.api.Test;

/**
 * Tests de {@link GameLoop} (test (a) de la fase 2 de
 * {@code docs/PROMPT-F2.md}): determinismo con reloj inyectado y semilla
 * fija, cadencia de ticks a 30 Hz, snapshots a 20 Hz y tope de
 * recuperación de atraso.
 */
class GameLoopTest {

    private static World worldConHeroes(int seed) {
        WorldMap map = TestMaps.vault01();
        World world = new World(map, new Random(seed));
        for (int i = 1; i <= 3; i++) {
            world.addHero(HeroFactory.create(i, "j" + i, HeroClass.SHOOTER, map.spawnCenter(i)), i);
        }
        return world;
    }

    private static MatchSession session(World world) {
        return new MatchSession(world, 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.DEFAULT,
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(new MatchSession.MatchPlayer(1, "j1", HeroClass.SHOOTER, 0)),
                message -> { }, 900);
    }

    @Test
    void mismaSemillaYMismaSecuenciaDeIntencionesDanMundosIdenticos() throws Exception {
        WorldMap map = MapLoader.loadVault01();
        World mundo1 = new World(map, new Random(42L));
        mundo1.addHero(HeroFactory.create(1, "A", HeroClass.SHOOTER, map.spawnCenter(1)), 1);
        World mundo2 = new World(map, new Random(42L));
        mundo2.addHero(HeroFactory.create(1, "A", HeroClass.SHOOTER, map.spawnCenter(1)), 1);
        MatchSession sesion1 = session(mundo1);
        MatchSession sesion2 = session(mundo2);
        GameLoop loop1 = new GameLoop(sesion1);
        GameLoop loop2 = new GameLoop(sesion2);
        FakeClock reloj = new FakeClock();

        for (long t = 0; t <= 3000; t += 33) {
            // Secuencia idéntica de intenciones en ambos mundos.
            int mask = t < 1000 ? MoveIntent.SOUTH_BIT : (t < 2000 ? MoveIntent.EAST_BIT : 0);
            sesion1.applyMove(1, mask);
            sesion2.applyMove(1, mask);
            reloj.millis();
            loop1.advance(reloj.millis());
            loop2.advance(reloj.millis());
            assertEquals(mundo1.tickCount(), mundo2.tickCount(), "los mundos deben estar al mismo tick");
            assertEquals(mundo1.hero(1).position(), mundo2.hero(1).position(),
                    "a tick " + mundo1.tickCount() + " la posición debe ser idéntica");
            reloj.advance(33);
        }
        assertTrue(mundo1.tickCount() > 0);
    }

    @Test
    void losTicksCorrenA30HzYSnapshotsA20Hz() {
        AtomicInteger snapshots = new AtomicInteger();
        MatchSession contadora = new MatchSession(worldConHeroes(1), 12345L, MapStyle.LABERINTO,
                ve.ucab.crystalheist.rules.Features.DEFAULT,
                ve.ucab.crystalheist.rules.Mutator.NONE,
                List.of(), message -> {
                    if (message instanceof ve.ucab.crystalheist.net.Snapshot) {
                        snapshots.incrementAndGet();
                    }
                }, 900);
        GameLoop loop = new GameLoop(contadora);

        for (long t = 0; t <= 1000; t += 50) {
            loop.advance(t);
        }
        // 1000 ms a 30 Hz son 30 ticks; el acumulador en double puede quedarse
        // a un tick por el error de redondeo de 1000/33,33 (29 o 30).
        assertTrue(loop.tickCount() >= 29 && loop.tickCount() <= 30,
                "1000 ms a 30 Hz ≈ 30 ticks (fue " + loop.tickCount() + ")");
        assertEquals(21, snapshots.get(), "snapshot inicial + uno cada 50 ms durante 1000 ms");
    }

    @Test
    void elAtrasoSeLimitaParaNoPerseguirElReloj() {
        MatchSession session = session(worldConHeroes(1));
        GameLoop loop = new GameLoop(session);

        loop.advance(0);
        loop.advance(100_000); // 100 s de golpe: solo debe recuperar ~100 ms

        // El tope es 100 ms ≈ 3 ticks; el redondeo deja 2 o 3, nunca más.
        assertTrue(loop.tickCount() >= 2 && loop.tickCount() <= 3,
                "el atraso máximo es 100 ms ≈ 3 ticks (fue " + loop.tickCount() + ")");
    }

    @Test
    void elRelojQueNoAvanzaNoEjecutaTicks() {
        MatchSession session = session(worldConHeroes(1));
        GameLoop loop = new GameLoop(session);

        loop.advance(0);   // fije el punto de partida
        loop.advance(100); // 100 ms de simulación
        long tick = loop.tickCount();
        loop.advance(100); // mismo instante: no pasa tiempo

        assertEquals(tick, loop.tickCount());
        assertTrue(tick >= 2 && tick <= 3, "100 ms ≈ 3 ticks (fue " + tick + ")");
    }
}
