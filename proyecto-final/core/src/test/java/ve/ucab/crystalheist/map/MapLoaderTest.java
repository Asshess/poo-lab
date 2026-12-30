package ve.ucab.crystalheist.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Tests de integridad del mapa de respaldo (los 6 del doc 12, sección 7)
 * más los casos de mapa mal formado que {@link MapLoader} debe rechazar.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class MapLoaderTest {

    private WorldMap vault01;

    @BeforeAll
    void cargarVault01() throws Exception {
        vault01 = MapLoader.loadVault01();
    }

    // Regla 1: 31 columnas x 19 filas, rectángulo completo.

    @Test
    void vault01Mide31Por19() {
        assertEquals(31, vault01.width());
        assertEquals(19, vault01.height());
    }

    // Regla 2: un Núcleo, un spawn y una zona por jugador (3 casillas), 2 guardias, 48 bloques.

    @Test
    void hayUnNucleoUnSpawnYUnaZonaPorJugador() {
        assertNotNull(vault01.core(), "debe existir el Núcleo de Energía");
        for (int p = 1; p <= 3; p++) {
            assertNotNull(vault01.spawn(p), "falta el spawn del jugador " + p);
            assertEquals(3, vault01.zoneCells(p).size(),
                    "la zona de escape del jugador " + p + " debe tener 3 casillas");
        }
        assertEquals(2, vault01.guardSpawns().size());
        assertEquals(48, vault01.crateCount(), "el doc 12 documenta 48 bloques");
    }

    // Regla 3: el borde es todo muro, salvo las zonas de escape.

    @Test
    void elBordeEsTodoMuroSalvoLasZonas() {
        int w = vault01.width();
        int h = vault01.height();
        for (int c = 0; c < w; c++) {
            assertTrue(bordeAceptable(c, 0, w, h), "borde superior abierto en columna " + c);
            assertTrue(bordeAceptable(c, h - 1, w, h), "borde inferior abierto en columna " + c);
        }
        for (int r = 0; r < h; r++) {
            assertTrue(bordeAceptable(0, r, w, h), "borde izquierdo abierto en fila " + r);
            assertTrue(bordeAceptable(w - 1, r, w, h), "borde derecho abierto en fila " + r);
        }
    }

    private boolean bordeAceptable(int col, int row, int w, int h) {
        if (!vault01.inBounds(col, row)) {
            return true;
        }
        return vault01.tileAt(col, row) instanceof IndestructibleWall || esCeldaDeZona(col, row);
    }

    /** Las zonas ya no son tiles: se registran como casillas en el WorldMap. */
    private boolean esCeldaDeZona(int col, int row) {
        for (int p = 1; p <= 3; p++) {
            for (Vec2 celda : vault01.zoneCells(p)) {
                if (celda.x() == col && celda.y() == row) {
                    return true;
                }
            }
        }
        return false;
    }

    // El Núcleo y las zonas se registran como posiciones y dejan piso en su casilla.

    @Test
    void elNucleoYLasZonasDejanPisoEnSuCasilla() {
        assertTrue(vault01.tileAt((int) vault01.core().x(), (int) vault01.core().y()) instanceof FloorTile,
                "la casilla del Núcleo debe quedar como piso");
        for (int p = 1; p <= 3; p++) {
            for (Vec2 celda : vault01.zoneCells(p)) {
                Tile t = vault01.tileAt((int) celda.x(), (int) celda.y());
                assertTrue(t instanceof FloorTile,
                        "la casilla de zona " + p + " en " + celda + " debe quedar como piso");
            }
        }
    }

    // Los bloques son DestructibleBlock con el HP de GameConfig.

    @Test
    void losBloquesLlevanElHpDeConfig() {
        int bloques = 0;
        for (int r = 0; r < vault01.height(); r++) {
            for (int c = 0; c < vault01.width(); c++) {
                Tile t = vault01.tileAt(c, r);
                if (t instanceof DestructibleBlock b) {
                    bloques++;
                    assertEquals(GameConfig.CRATE_HP, b.hp(),
                            "el bloque en (" + c + "," + r + ") no lleva el HP de GameConfig");
                }
            }
        }
        assertEquals(48, bloques, "el doc 12 documenta 48 bloques");
    }

    // Regla 4: desde cada spawn hay camino (sin romper bloques) hasta su zona.

    @Test
    void desdeCadaSpawnHayCaminoHastaSuZona() {
        for (int p = 1; p <= 3; p++) {
            Vec2 spawn = vault01.spawn(p);
            for (Vec2 destino : vault01.zoneCells(p)) {
                assertTrue(alcanzable(spawn, destino),
                        "el spawn del jugador " + p + " no llega a su zona sin romper bloques");
            }
        }
    }

    // Regla 5: desde cada spawn hay camino hasta el Núcleo.

    @Test
    void desdeCadaSpawnHayCaminoHastaElNucleo() {
        Vec2 nucleo = vault01.core();
        for (int p = 1; p <= 3; p++) {
            assertTrue(alcanzable(vault01.spawn(p), nucleo),
                    "el spawn del jugador " + p + " no llega al Núcleo sin romper bloques");
        }
    }

    /** BFS sobre casillas pisables (no muro ni bloque); las zonas y el Núcleo se pueden pisar. */
    private boolean alcanzable(Vec2 origen, Vec2 destino) {
        Set<String> visitados = new HashSet<>();
        Deque<Vec2> cola = new ArrayDeque<>();
        cola.add(origen);
        visitados.add(origen.x() + "," + origen.y());
        int[] dx = {0, 0, 1, -1};
        int[] dy = {-1, 1, 0, 0};
        while (!cola.isEmpty()) {
            Vec2 actual = cola.poll();
            if (actual.equals(destino)) {
                return true;
            }
            for (int i = 0; i < 4; i++) {
                int nx = (int) actual.x() + dx[i];
                int ny = (int) actual.y() + dy[i];
                if (vault01.isWalkable(nx, ny) && visitados.add(nx + "," + ny)) {
                    cola.add(new Vec2(nx, ny));
                }
            }
        }
        return false;
    }

    // Regla 6: simetría izquierda/derecha, salvo 2↔3 y b↔c.

    @Test
    void vault01EsSimetricoIzquierdaDerecha() throws Exception {
        String[] lineas = leerLineas();
        int w = vault01.width();
        for (int r = 0; r < lineas.length; r++) {
            String linea = lineas[r];
            for (int c = 0; c < w; c++) {
                char izq = linea.charAt(c);
                char der = linea.charAt(w - 1 - c);
                if (izq == der) {
                    continue;
                }
                assertTrue(esParSimetrico(izq, der),
                        "asimetría en (" + c + "," + r + "): '" + izq + "' vs '" + der + "'");
            }
        }
    }

    private boolean esParSimetrico(char a, char b) {
        return (a == '2' && b == '3') || (a == '3' && b == '2')
                || (a == 'b' && b == 'c') || (a == 'c' && b == 'b');
    }

    private String[] leerLineas() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/maps/vault01.txt");
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            List<String> lineas = new ArrayList<>();
            String linea;
            while ((linea = reader.readLine()) != null) {
                if (!linea.isBlank()) {
                    lineas.add(linea);
                }
            }
            return lineas.toArray(new String[0]);
        }
    }

    // Mapas mal formados: el loader debe rechazarlos.

    @Test
    void mapaVacioSeRechaza() {
        assertThrows(MapIntegrityException.class, () -> MapLoader.load(new StringReader("")));
    }

    @Test
    void mapaNoRectangularSeRechaza() {
        String mapa = """
                ####
                ####
                #####
                """;
        assertThrows(MapIntegrityException.class, () -> MapLoader.load(new StringReader(mapa)));
    }

    @Test
    void dosNucleosSeRechazan() {
        String mapa = """
                ###C###
                #a.C...#
                #......#
                ###C###
                """;
        assertThrows(MapIntegrityException.class, () -> MapLoader.load(new StringReader(mapa)));
    }

    @Test
    void spawnRepetidoSeRechaza() {
        String mapa = """
                #####
                #a#a#
                #####
                """;
        assertThrows(MapIntegrityException.class, () -> MapLoader.load(new StringReader(mapa)));
    }

    @Test
    void caracterDesconocidoSeRechaza() {
        String mapa = """
                #####
                #aX.#
                #####
                """;
        MapIntegrityException e = assertThrows(
                MapIntegrityException.class, () -> MapLoader.load(new StringReader(mapa)));
        assertTrue(e.getMessage().contains("X"), "el mensaje debe nombrar el carácter");
    }
}
