package ve.ucab.crystalheist.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.map.DestructibleBlock;
import ve.ucab.crystalheist.map.FloorTile;
import ve.ucab.crystalheist.map.IndestructibleWall;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.net.HeroState;
import ve.ucab.crystalheist.net.MoveIntent;
import ve.ucab.crystalheist.net.Snapshot;

/**
 * Tests de la {@link HeroPrediction} (plan 04 §5, decisión 5 de
 * {@code docs/PROMPT-F2.md}): anclaje al primer snapshot, corrección por
 * delta cuando la predicción va en sintonía, pegado al servidor en
 * divergencia, y avance de la predicción espejando la colisión del
 * servidor.
 */
class HeroPredictionTest {

    private static CollisionGrid piso(int cols, int rows) {
        Tile[][] grid = new Tile[rows][cols];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                grid[r][c] = FloorTile.INSTANCE;
            }
        }
        return new CollisionGrid(cols, rows, grid);
    }

    private static Snapshot.SnapshotHero hero(int id, int xTenths, int yTenths,
            short hp, boolean alive, HeroState state) {
        return new Snapshot.SnapshotHero(id, (short) xTenths, (short) yTenths, hp,
                alive, state, HeroClass.SHOOTER, 0, 0, 0);
    }

    private static HeroPrediction prediccion() {
        return new HeroPrediction(1, HeroClass.SHOOTER);
    }

    @Test
    void sinSnapshotElHeroeNoTienePosicion() {
        HeroPrediction p = prediccion();
        assertFalse(p.isSynced());
        assertFalse(p.hasPosition());
    }

    @Test
    void onSpawnLeDaPosicionInicialAntesDelPrimerSnapshot() {
        HeroPrediction p = prediccion();
        p.onSpawn(5.5f, 3.5f);
        assertTrue(p.hasPosition(), "el spawn debe permitir dibujar antes del snapshot");
        assertEquals(5.5f, p.x(), 0.001f);
        assertEquals(3.5f, p.y(), 0.001f);
        assertFalse(p.isSynced());
    }

    @Test
    void elPrimerSnapshotAnclaALaPosicionDelServidor() {
        HeroPrediction p = prediccion();
        boolean anclado = p.onSnapshot(hero(1, 120, 80, (short) 100, true, HeroState.ACTIVE));
        assertTrue(anclado);
        assertTrue(p.isSynced());
        assertEquals(12.0f, p.x(), 0.001f);
        assertEquals(8.0f, p.y(), 0.001f);
    }

    @Test
    void snapshotRepetidoConMismaPosicionNoCorrige() {
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        boolean corregio = p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        assertFalse(corregio, "sin movimiento de ninguno de los dos: nada que corregir");
        assertEquals(10.0f, p.x(), 0.001f);
    }

    /**
     * Regresión (en vivo, F2 fase 3): estando en sintonía, no se suma el
     * delta del servidor a la posición ya avanzada por {@code advance()};
     * antes se duplicaba el movimiento.
     */
    @Test
    void enSintoniaNoSumaElDeltaDelServidorSobreLaPrediccionLocal() {
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE)); // (10, 5)
        CollisionGrid grid = piso(20, 20);
        // el cliente mueve hacia este entre snapshots: 1 tick (1/30 s)
        p.onIntentSent(MoveIntent.EAST_BIT, 1);
        p.advance(1f / 30f, grid);
        float esperado = 10f + HeroClass.SHOOTER.baseSpeed() / 30f;
        assertEquals(esperado, p.x(), 0.001f, "la predicción avanza al instante");
        // llega el snapshot del servidor (10.2), dentro de la tolerancia
        boolean corregio = p.onSnapshot(hero(1, 102, 50, (short) 100, true, HeroState.ACTIVE));
        assertFalse(corregio, "en sintonía no hay corrección de posición");
        assertEquals(esperado, p.x(), 0.001f,
                "no debe sumarse el delta del servidor (duplicaría el avance local)");
    }

    /**
     * Regresión (en vivo, F2 fase 3): 1 s a 30 Hz con snapshots cada 2
     * ticks (20 Hz). La posición local debe avanzar de forma monótona al
     * ritmo del servidor; con el doble conteo daba saltos hacia atrás cada
     * pocos snapshots al superar la tolerancia.
     */
    @Test
    void avanceContinuoConSnapshotsNoDaSaltosAtras() {
        HeroPrediction p = prediccion();
        CollisionGrid grid = piso(30, 20);
        float serverPos = 10f;
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        p.onIntentSent(MoveIntent.EAST_BIT, 1);
        float anterior = p.x();
        for (int tick = 1; tick <= 30; tick++) {
            p.advance(1f / 30f, grid);
            assertTrue(p.x() >= anterior - 1e-4f,
                    "tick " + tick + ": retrocedió de " + anterior + " a " + p.x());
            anterior = p.x();
            if (tick % 2 == 0) {
                serverPos += HeroClass.SHOOTER.baseSpeed() * 2f / 30f;
                int tenths = Math.round(serverPos * 10f);
                p.onSnapshot(hero(1, tenths, 50, (short) 100, true, HeroState.ACTIVE));
                assertEquals(tenths / 10f, p.x(), 0.51f,
                        "tick " + tick + ": la predicción debe seguir al servidor");
            }
        }
        assertEquals(10f + HeroClass.SHOOTER.baseSpeed(), p.x(), 0.01f,
                "tras 1 s la predicción debe haber avanzado 4.5 casillas, no el doble");
    }

    @Test
    void divergenciaMayorQueLaToleranciaSePegaAlServidor() {
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE)); // (10, 5)
        CollisionGrid grid = piso(30, 20);
        p.onIntentSent(MoveIntent.EAST_BIT, 1);
        for (int tick = 0; tick < 30; tick++) {
            p.advance(1f / 30f, grid); // 1 s hacia este: ~4.5 casillas
        }
        float local = p.x();
        assertTrue(local > 14f, "la predicción se fue lejos del servidor");
        // el servidor dice que el héroe sigue en (10, 5) (p. ej. lo detuvo un golpe)
        boolean corregio = p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        assertTrue(corregio, "divergencia: debe corregirse");
        assertEquals(10.0f, p.x(), 0.001f, "divergencia grande: pegar a la posición del servidor");
    }

    @Test
    void noTocaElHeroeRemoto() {
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        boolean tocado = p.onSnapshot(hero(2, 300, 70, (short) 80, true, HeroState.ACTIVE));
        assertFalse(tocado, "el héroe local no debe reaccionar a un snapshot ajeno");
        assertEquals(10.0f, p.x(), 0.001f);
    }

    @Test
    void hpVidaYEstadoSeActualizanDesdeElSnapshot() {
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        p.onSnapshot(hero(1, 100, 50, (short) 60, true, HeroState.ACTIVE));
        assertEquals(60, p.hp());
        assertTrue(p.alive());
        assertFalse(p.isDimmed());
        p.onSnapshot(hero(1, 100, 50, (short) 0, false, HeroState.DORMANT));
        assertEquals(0, p.hp());
        assertFalse(p.alive());
        assertTrue(p.isDimmed(), "dormido o muerto: dibujar translúcido");
    }

    @Test
    void advanceConMuroDetieneAlHeroeEnLaCara() {
        // 20x20 piso con un muro en la columna 12 (fila 0..19)
        CollisionGrid grid = piso(20, 20);
        for (int r = 0; r < 20; r++) {
            grid.setTile(12, r, IndestructibleWall.INSTANCE);
        }
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 113, 50, (short) 100, true, HeroState.ACTIVE)); // x=11.3
        p.onIntentSent(MoveIntent.EAST_BIT, 1);
        for (int tick = 0; tick < 30; tick++) {
            p.advance(1f / 30f, grid);
        }
        assertEquals(12f - 0.6f / 2f, p.x(), 0.001f,
                "contra un muro, la predicción se acomoda a la cara del tile");
    }

    @Test
    void advanceConMuroDestructibleTambienDetiene() {
        CollisionGrid grid = piso(20, 20);
        grid.setTile(12, 5, new DestructibleBlock(3));
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 113, 50, (short) 100, true, HeroState.ACTIVE));
        p.onIntentSent(MoveIntent.EAST_BIT, 1);
        for (int tick = 0; tick < 30; tick++) {
            p.advance(1f / 30f, grid);
        }
        assertEquals(12f - 0.6f / 2f, p.x(), 0.001f,
                "los bloques destructibles también bloquean la predicción");
    }

    @Test
    void maskCeroNoSeMueve() {
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        CollisionGrid grid = piso(20, 20);
        p.onIntentSent(0, 1);
        p.advance(0.1f, grid);
        assertEquals(10.0f, p.x(), 0.001f);
        assertEquals(5.0f, p.y(), 0.001f);
    }

    @Test
    void sinSincronizarLaPredccionNoAvanza() {
        HeroPrediction p = prediccion();
        p.onSpawn(5.5f, 3.5f);
        CollisionGrid grid = piso(20, 20);
        p.onIntentSent(MoveIntent.EAST_BIT, 1);
        p.advance(0.1f, grid);
        assertEquals(5.5f, p.x(), 0.001f,
                "sin ancla del servidor, la predicción no se inventa posición");
    }

    @Test
    void losBitsDeLaMascaraSeInterpretanComoEnElServidor() {
        // este+norte: diagonal normalizada (misma convención que maskToVec2 del servidor)
        HeroPrediction p = prediccion();
        p.onSnapshot(hero(1, 100, 50, (short) 100, true, HeroState.ACTIVE));
        CollisionGrid grid = piso(30, 30);
        p.onIntentSent(MoveIntent.EAST_BIT | MoveIntent.NORTH_BIT, 1);
        p.advance(1f / 30f, grid);
        float paso = HeroClass.SHOOTER.baseSpeed() / 30f;
        assertEquals(10f + paso / Math.sqrt(2f), p.x(), 0.01f, "componente X de la diagonal");
        assertEquals(5f - paso / Math.sqrt(2f), p.y(), 0.01f, "componente Y de la diagonal");
    }
}
