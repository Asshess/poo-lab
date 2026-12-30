package ve.ucab.crystalheist.map;

import java.util.List;
import java.util.Optional;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * R8 — Guardias bien ubicados (plan 14 §6): cada guardia está a al menos
 * {@value GameConfig#MAP_GUARD_MIN_SPAWN_DISTANCE} pasos de todos los spawns
 * y al menos {@value GameConfig#MAP_GUARD_MIN_CORE_DISTANCE} del Núcleo,
 * contando la distancia en el grafo de piso (un guardia inalcanzable
 * incumple la regla: no se puede garantizar la distancia).
 */
public final class GuardPlacementRule implements MapRule {

    /** @return identificador corto de la regla: {@code "R8"}. */
    @Override
    public String id() {
        return "R8";
    }

    /**
     * Verifica que cada guardia esté a al menos
     * {@link GameConfig#MAP_GUARD_MIN_SPAWN_DISTANCE} pasos de todos los spawns
     * y a {@link GameConfig#MAP_GUARD_MIN_CORE_DISTANCE} del Núcleo, contando
     * la distancia en el grafo de piso.
     *
     * @param map mapa candidato
     * @return la violación encontrada, o vacío si la cumple
     */
    @Override
    public Optional<Violation> check(WorldMap map) {
        List<Vec2> guards = map.guardSpawns();
        if (guards.isEmpty()) {
            return Optional.empty();
        }
        Vec2 core = map.core();
        if (core == null) {
            return Optional.of(new Violation(id(), "el mapa no tiene Núcleo"));
        }
        int width = map.width();
        int[] coreDist = MapGraph.bfs(map, Math.round(core.x()), Math.round(core.y()), -1, -1);
        int[][] spawnDist = new int[3][];
        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                return Optional.of(new Violation(id(), "falta el spawn de P" + player));
            }
            spawnDist[player - 1] = MapGraph.bfs(map, Math.round(spawn.x()),
                    Math.round(spawn.y()), -1, -1);
        }
        for (Vec2 guard : guards) {
            int col = Math.round(guard.x());
            int row = Math.round(guard.y());
            int idx = row * width + col;
            for (int player = 1; player <= 3; player++) {
                int d = spawnDist[player - 1][idx];
                if (d < GameConfig.MAP_GUARD_MIN_SPAWN_DISTANCE) {
                    return Optional.of(new Violation(id(),
                            "guardia en (" + col + "," + row + ") a " + d
                                    + " pasos del spawn de P" + player + " (mínimo "
                                    + GameConfig.MAP_GUARD_MIN_SPAWN_DISTANCE + ")"));
                }
            }
            int dCore = coreDist[idx];
            if (dCore < GameConfig.MAP_GUARD_MIN_CORE_DISTANCE) {
                return Optional.of(new Violation(id(),
                        "guardia en (" + col + "," + row + ") a " + dCore
                                + " pasos del Núcleo (mínimo "
                                + GameConfig.MAP_GUARD_MIN_CORE_DISTANCE + ")"));
            }
        }
        return Optional.empty();
    }
}
