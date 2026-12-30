package ve.ucab.crystalheist.map;

import java.util.List;
import java.util.Optional;
import ve.ucab.crystalheist.model.Vec2;

/**
 * R5 — Sin cuello de botella único (plan 14 §6): quitar cualquier casilla
 * intermedia de la ruta más corta (spawn → Núcleo y Núcleo → zona) sigue
 * dejando camino. Así un solo muro artificial del Saboteador no puede
 * encerrar a nadie. Las casillas protegidas (plan 14 §4) no se consideran.
 */
public final class NoChokepointRule implements MapRule {

    /** @return identificador corto de la regla: {@code "R5"}. */
    @Override
    public String id() {
        return "R5";
    }

    /**
     * Verifica que quitar cualquier casilla intermedia de la ruta más corta
     * ({@code spawn → Núcleo} y {@code Núcleo → zona}) siga dejando camino: un
     * solo muro artificial del Saboteador no puede encerrar a nadie. Las
     * casillas protegidas (plan 14 §4) no se consideran.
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
        boolean[][] prot = ProtectedCells.forMap(map);
        int width = map.width();
        int coreCol = Math.round(core.x());
        int coreRow = Math.round(core.y());
        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                return Optional.of(new Violation(id(), "falta el spawn de P" + player));
            }
            List<Vec2> zone = map.zoneCells(player);
            if (zone.isEmpty()) {
                return Optional.of(new Violation(id(),
                        "falta la zona de escape de P" + player));
            }
            boolean[] coreGoal = new boolean[width * map.height()];
            coreGoal[coreRow * width + coreCol] = true;
            Optional<Violation> route = checkRoute(map, prot, player, "spawn→Núcleo",
                    Math.round(spawn.x()), Math.round(spawn.y()), coreGoal);
            if (route.isPresent()) {
                return route;
            }
            boolean[] zoneGoals = new boolean[width * map.height()];
            for (Vec2 cell : zone) {
                zoneGoals[Math.round(cell.y()) * width + Math.round(cell.x())] = true;
            }
            route = checkRoute(map, prot, player, "Núcleo→zona", coreCol, coreRow, zoneGoals);
            if (route.isPresent()) {
                return route;
            }
        }
        return Optional.empty();
    }

    private Optional<Violation> checkRoute(WorldMap map, boolean[][] prot, int player,
            String name, int srcCol, int srcRow, boolean[] goals) {
        List<int[]> path = MapGraph.shortestPath(map, srcCol, srcRow, goals);
        if (path == null) {
            return Optional.of(new Violation(id(),
                    "P" + player + " sin ruta " + name));
        }
        for (int i = 1; i < path.size() - 1; i++) {
            int col = path.get(i)[0];
            int row = path.get(i)[1];
            if (prot[row][col]) {
                continue;
            }
            int[] without = MapGraph.bfs(map, srcCol, srcRow, col, row);
            boolean stillReachable = false;
            for (int idx = 0; idx < goals.length; idx++) {
                if (goals[idx] && without[idx] >= 0) {
                    stillReachable = true;
                    break;
                }
            }
            if (!stillReachable) {
                return Optional.of(new Violation(id(),
                        "cuello de botella en (" + col + "," + row + ") en la ruta "
                                + name + " de P" + player));
            }
        }
        return Optional.empty();
    }
}
