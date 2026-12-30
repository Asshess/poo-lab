package ve.ucab.crystalheist.server;

import ve.ucab.crystalheist.map.MapIntegrityException;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.WorldMap;

/**
 * Ayuda de tests: carga el mapa de respaldo sin que el test tenga que
 * declarar la {@link MapIntegrityException} (en un build correcto vault01
 * siempre carga; si falla es un bug del build, no un caso de juego).
 */
final class TestMaps {

    private TestMaps() {
    }

    /** @return el mapa vault01, o {@link IllegalStateException} si no carga. */
    static WorldMap vault01() {
        try {
            return MapLoader.loadVault01();
        } catch (MapIntegrityException e) {
            throw new IllegalStateException("vault01 no carga del build", e);
        }
    }
}
