package ve.ucab.crystalheist.map;

import java.util.List;
import java.util.Optional;
import ve.ucab.crystalheist.model.Vec2;

/**
 * R2 — Rutas esenciales (plan 14 §6): para cada jugador existe camino
 * {@code spawn → Núcleo} y {@code Núcleo → su zona de escape} sin romper
 * bloques. Los bloques son táctica, nunca un candado.
 */
public final class EssentialRoutesRule implements MapRule {

    /** @return identificador corto de la regla: {@code "R2"}. */
    @Override
    public String id() {
        return "R2";
    }

    /**
     * Verifica que para cada jugador existan rutas {@code spawn → Núcleo} y
     * {@code Núcleo → su zona} sin romper bloques (BFS): los bloques son
     * táctica, nunca un candado.
     *
     * @param map mapa candidato
     * @return la violación encontrada, o vacío si la cumple
     */
    @Override
    public Optional<Violation> check(WorldMap map) {
        Vec2 core = map.core();
        if (core == null) {
            return Optional.of(new Violation(id(), "el mapa no tiene Núcleo"));
        }
        int coreCol = Math.round(core.x());
        int coreRow = Math.round(core.y());
        int[] fromCore = MapGraph.bfs(map, coreCol, coreRow, -1, -1);
        int width = map.width();
        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                return Optional.of(new Violation(id(), "falta el spawn de P" + player));
            }
            int spawnCol = Math.round(spawn.x());
            int spawnRow = Math.round(spawn.y());
            int[] fromSpawn = MapGraph.bfs(map, spawnCol, spawnRow, -1, -1);
            if (fromSpawn[coreRow * width + coreCol] < 0) {
                return Optional.of(new Violation(id(),
                        "P" + player + " no tiene ruta spawn→Núcleo"));
            }
            List<Vec2> zone = map.zoneCells(player);
            if (zone.isEmpty()) {
                return Optional.of(new Violation(id(),
                        "falta la zona de escape de P" + player));
            }
            boolean zoneReached = false;
            for (Vec2 cell : zone) {
                if (fromCore[Math.round(cell.y()) * width + Math.round(cell.x())] >= 0) {
                    zoneReached = true;
                    break;
                }
            }
            if (!zoneReached) {
                return Optional.of(new Violation(id(),
                        "P" + player + " no tiene ruta Núcleo→zona"));
            }
        }
        return Optional.empty();
    }
}
