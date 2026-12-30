package ve.ucab.crystalheist.map;

import java.util.Optional;
import ve.ucab.crystalheist.model.Vec2;

/**
 * R1 — Conectividad total (plan 14 §6): todas las casillas libres forman un
 * solo grupo alcanzable desde el Núcleo (los bloques y muros cuentan como
 * pared). Evita guardias, jugadores o bonus aislados.
 */
public final class ConnectivityRule implements MapRule {

    /** @return identificador corto de la regla: {@code "R1"}. */
    @Override
    public String id() {
        return "R1";
    }

    /**
     * Verifica que todas las casillas libres formen un solo grupo alcanzable
     * desde el Núcleo (BFS): ni guardias, jugadores ni bonus aislados.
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
        int[] dist = MapGraph.bfs(map, Math.round(core.x()), Math.round(core.y()), -1, -1);
        int walkable = 0;
        int reached = 0;
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                if (map.isWalkable(col, row)) {
                    walkable++;
                    if (dist[row * map.width() + col] >= 0) {
                        reached++;
                    }
                }
            }
        }
        if (reached != walkable) {
            return Optional.of(new Violation(id(),
                    "hay " + (walkable - reached) + " casillas libres aisladas del Núcleo"));
        }
        return Optional.empty();
    }
}
