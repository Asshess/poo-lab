package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Generador procedural (fase 4 de {@code docs/PROMPT-F2.md} y plan 14 §9):
 * puntos (b) determinismo, (c) 300 semillas por estilo, (d) simetría,
 * (e) celdas protegidas, (g) tiempo medio y el camino de respaldo.
 */
class RuleBasedMapGeneratorTest {

    private static final MapStyle[] ESTILOS = {
        MapStyle.LABERINTO, MapStyle.ABIERTO, MapStyle.CRUCES
    };

    private static final RuleBasedMapGenerator GENERATOR = RuleBasedMapGenerator.standard();

    /** @return los códigos de tile del mapa, fila a fila (para comparar mapas). */
    private static String firma(WorldMap map) {
        StringBuilder sb = new StringBuilder(map.width() * map.height());
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                sb.append(map.tileAt(col, row).code());
            }
        }
        return sb.toString();
    }

    /** (b) misma semilla + mismo estilo → mismo mapa, dos veces. */
    @Test
    void mismaSemillaYEstiloDanElMismoMapa() {
        for (MapStyle style : ESTILOS) {
            GeneratedMap first = GENERATOR.generate(2026L, style);
            GeneratedMap second = GENERATOR.generate(2026L, style);
            assertFalse(first.fallback(), "no debe caer al respaldo en " + style);
            assertEquals(first.attempts(), second.attempts(),
                    "los intentos deben coincidir en " + style);
            assertEquals(firma(first.map()), firma(second.map()),
                    "la misma semilla y estilo deben reproducir el mapa en " + style);
        }
    }

    /** (c) 900 mapas (300 semillas × 3 estilos): todos válidos, sin respaldo. */
    @Test
    void trescientasSemillasPorEstiloTodasValidas() {
        MapValidator validator = MapValidator.standard();
        int fallbacks = 0;
        int total = 0;
        for (MapStyle style : ESTILOS) {
            for (long seed = 0; seed < 300; seed++) {
                GeneratedMap generated = GENERATOR.generate(seed, style);
                total++;
                if (generated.fallback()) {
                    fallbacks++;
                } else {
                    List<Violation> violations = validator.validate(generated.map());
                    assertTrue(violations.isEmpty(),
                            "semilla " + seed + " estilo " + style + " inválida: " + violations);
                }
            }
        }
        assertEquals(900, total);
        assertEquals(0, fallbacks,
                "ninguna de las 900 semillas debe caer al mapa de respaldo");
    }

    /** (d) simetría izquierda/derecha ignorando marcadores (que son piso). */
    @Test
    void losMapasGeneradosSonSimetricosIzquierdaDerecha() {
        for (MapStyle style : ESTILOS) {
            for (long seed = 0; seed < 30; seed++) {
                WorldMap map = GENERATOR.generate(seed, style).map();
                for (int row = 0; row < map.height(); row++) {
                    for (int col = 0; col < map.width(); col++) {
                        byte left = map.tileAt(col, row).code();
                        byte right = map.tileAt(map.width() - 1 - col, row).code();
                        assertEquals(left, right,
                                "asimetría en estilo " + style + " semilla " + seed
                                        + " fila " + row + " col " + col);
                    }
                }
            }
        }
    }

    /** (e) ningún bloque ni muro generado cae en celda protegida. */
    @Test
    void ningunBloqueNiMuroCaeEnCeldaProtegida() {
        char[][] template = MapTemplate.baseGrid();
        boolean[][] prot = ProtectedCells.forTemplate();
        for (MapStyle style : ESTILOS) {
            for (long seed = 0; seed < 30; seed++) {
                GeneratedMap generated = GENERATOR.generate(seed, style);
                WorldMap map = generated.map();
                for (int row = 0; row < map.height(); row++) {
                    for (int col = 0; col < map.width(); col++) {
                        if (!prot[row][col]) {
                            continue;
                        }
                        // En lo protegido solo puede estar el esqueleto fijo:
                        // muro del anillo del Núcleo o piso/marcador.
                        byte expected = template[row][col] == '#' ? (byte) 1 : (byte) 0;
                        assertEquals(expected, map.tileAt(col, row).code(),
                                "celda protegida modificada en estilo " + style + " semilla "
                                        + seed + " (" + col + "," + row + ")");
                    }
                }
            }
        }
    }

    /**
     * (e, complemento) las celdas protegidas derivadas de los marcadores de
     * un mapa generado coinciden con las de la plantilla (vault01 tiene el
     * spawn de P1 en la fila 1, no en la 2, y por eso protege una fila más
     * arriba).
     */
    @Test
    void lasCeldasProtegidasDelMapaCoincidenConLaPlantilla() {
        boolean[][] template = ProtectedCells.forTemplate();
        boolean[][] fromMap = ProtectedCells.forMap(GENERATOR.generate(11L, MapStyle.CRUCES).map());
        for (int row = 0; row < template.length; row++) {
            for (int col = 0; col < template[0].length; col++) {
                assertEquals(template[row][col], fromMap[row][col],
                        "difiere la celda protegida (" + col + "," + row + ")");
            }
        }
    }

    /** (g) tiempo medio de generación menor a 200 ms (medido en esta máquina). */
    @Test
    void tiempoMedioDeGeneracionMenorADoscientosMs() {
        // Calentamiento para que la JIT no infle la primera medición.
        GENERATOR.generate(1L, MapStyle.LABERINTO);
        int samples = 90; // 30 semillas × 3 estilos
        long start = System.nanoTime();
        for (MapStyle style : ESTILOS) {
            for (long seed = 0; seed < 30; seed++) {
                GENERATOR.generate(seed, style);
            }
        }
        long elapsedNanos = System.nanoTime() - start;
        double averageMillis = elapsedNanos / 1_000_000.0 / samples;
        System.out.printf("RuleBasedMapGenerator: %.2f ms de media por mapa%n", averageMillis);
        assertTrue(averageMillis < 200.0,
                "el tiempo medio de generación debe ser < 200 ms, fue " + averageMillis + " ms");
    }

    /** Tarea 2.18: si los intentos se agotan, el generador devuelve el respaldo. */
    @Test
    void siSeAgotanLosIntentosUsaElRespaldo() {
        MapRule alwaysFails = new MapRule() {
            @Override
            public String id() {
                return "RX";
            }

            @Override
            public Optional<Violation> check(WorldMap map) {
                return Optional.of(new Violation("RX", "siempre falla"));
            }
        };
        RuleBasedMapGenerator imposible = new RuleBasedMapGenerator(
                new MapValidator(List.of(alwaysFails)), new FixedMapGenerator(), 3);
        GeneratedMap generated = imposible.generate(99L, MapStyle.CRUCES);
        assertTrue(generated.fallback(), "al agotar los intentos debe marcar fallback");
        assertEquals(3, generated.attempts(), "intentos consumidos = maxAttempts");
        assertEquals(99L, generated.seed(), "conserva la semilla pedida");
        assertEquals(48, generated.map().crateCount(), "el respaldo es vault01");
    }

    /** El mapa generado trae los 3 spawns, el Núcleo, 3 zonas y 2 guardias. */
    @Test
    void elMapaGeneradoTraeTodosLosMarcadores() {
        WorldMap map = GENERATOR.generate(5L, MapStyle.ABIERTO).map();
        assertEquals(31, map.width());
        assertEquals(19, map.height());
        assertEquals(3, map.spawnCount(), "tres spawns");
        assertTrue(map.core() != null, "hay Núcleo");
        for (int player = 1; player <= 3; player++) {
            assertEquals(3, map.zoneCells(player).size(), "zona de escape de P" + player);
        }
        assertEquals(2, map.guardSpawns().size(), "dos guardias simétricos");
        assertTrue(map.crateCount() > 0, "hay bloques destructibles");
    }

    /**
     * (h) F4 M6 (doc 16 §M6): el generador siembra barriles explosivos
     * (código 4) en todos los mapas — el flag de la sala no los toca; con
     * el flag apagado los convierte el {@link ve.ucab.crystalheist.World}.
     * De 2 a 4 por mapa: el mínimo lo impone el conteo de bloques (con ≥ 2
     * bloques el conversor siempre deja ≥ 2 barriles) y el máximo es
     * BARREL_MAX.
     */
    @Test
    void cadaMapaGeneraDe2A4Barriles() {
        for (MapStyle style : ESTILOS) {
            for (long seed = 0; seed < 300; seed++) {
                WorldMap map = GENERATOR.generate(seed, style).map();
                int barriles = 0;
                int bloques = 0;
                for (int row = 0; row < map.height(); row++) {
                    for (int col = 0; col < map.width(); col++) {
                        Tile tile = map.tileAt(col, row);
                        if (tile instanceof ExplosiveBarrel) {
                            barriles++;
                        } else if (tile instanceof DestructibleBlock) {
                            bloques++;
                        }
                    }
                }
                assertTrue(barriles <= 4,
                        "máximo 4 barriles en estilo " + style + " semilla " + seed);
                assertTrue(barriles >= 2 || bloques + barriles < 2,
                        "con ≥ 2 bloques debe quedar ≥ 2 barriles en estilo " + style
                                + " semilla " + seed);
            }
        }
    }

    /**
     * (i) F4 M7 (doc 16 §M7): las cámaras van en muros (su casilla queda
     * muro), son de 0 a 2 por mapa y su colocación es simétrica — par
     * espejo o casilla sola de la columna central—, igual que el resto del
     * mapa. Cada una mira al menos a un piso u obstáculo destructible (el
     * cono necesita algo que mirar).
     */
    @Test
    void lasCamerasGeneradasVanEnMurosYSonSimetricas() {
        for (MapStyle style : ESTILOS) {
            for (long seed = 0; seed < 300; seed++) {
                WorldMap map = GENERATOR.generate(seed, style).map();
                List<Vec2> cameras = map.cameraSpawns();
                assertTrue(cameras.size() <= 2,
                        "máximo 2 cámaras en estilo " + style + " semilla " + seed);
                for (Vec2 cam : cameras) {
                    int col = (int) Math.round(cam.x());
                    int row = (int) Math.round(cam.y());
                    assertEquals(1, map.tileAt(col, row).code(),
                            "la casilla de la cámara queda muro (estilo " + style
                                    + " semilla " + seed + ")");
                    // Simetría: su espejo es también cámara (o es la propia
                    // columna central, su único espejo).
                    int mirror = map.width() - 1 - col;
                    boolean simetrica = mirror == col || cameras.stream().anyMatch(
                            otra -> (int) Math.round(otra.x()) == mirror
                                    && (int) Math.round(otra.y()) == row);
                    assertTrue(simetrica,
                            "cámara asimétrica en estilo " + style + " semilla " + seed
                                    + " (" + col + "," + row + ")");
                    // El cono necesita algo que mirar: un vecino ortogonal
                    // pisable o un barril (lo que el generador cuenta piso).
                    boolean miraAlgo = esPisoOBarrel(map, col, row + 1)
                            || esPisoOBarrel(map, col, row - 1)
                            || esPisoOBarrel(map, col - 1, row)
                            || esPisoOBarrel(map, col + 1, row);
                    assertTrue(miraAlgo,
                            "la cámara de (" + col + "," + row + ") no mira a nada "
                                    + "en estilo " + style + " semilla " + seed);
                }
            }
        }
    }

    /** @return true si la casilla es piso pisable o un barril (lo que mira el cono). */
    private static boolean esPisoOBarrel(WorldMap map, int col, int row) {
        if (col < 0 || col >= map.width() || row < 0 || row >= map.height()) {
            return false;
        }
        Tile tile = map.tileAt(col, row);
        return tile.isWalkable() || tile instanceof ExplosiveBarrel;
    }
}
