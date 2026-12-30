package ve.ucab.crystalheist.map;

import java.util.Optional;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * R3 / R4 — Justicia (plan 14 §6): la diferencia máxima entre jugadores de
 * la distancia medida no puede superar la tolerancia.
 *
 * <ul>
 *   <li><b>R3 (ida, {@link #ida()}):</b> distancia {@code spawn → Núcleo},
 *       tolerancia {@value GameConfig#MAP_FAIRNESS_SPAWN_CORE} pasos.</li>
 *   <li><b>R4 (entrega, {@link #entrega()}):</b> distancia
 *       {@code Núcleo → zona propia}, tolerancia
 *       {@value GameConfig#MAP_FAIRNESS_CORE_ZONE} pasos.</li>
 * </ul>
 *
 * <p>Es una sola clase parametrizada por la magnitud que mide (Strategy):
 * agregar otro criterio de justicia es una instancia nueva, no una clase
 * nueva.</p>
 */
public final class FairnessRule implements MapRule {

    /** Magnitud que mide la regla. */
    enum Kind {
        /** Distancia desde el spawn de cada jugador al Núcleo (R3). */
        SPAWN_TO_CORE,
        /** Distancia del Núcleo a la zona de escape de cada jugador (R4). */
        CORE_TO_ZONE
    }

    private final Kind kind;
    private final int tolerance;

    private FairnessRule(Kind kind, int tolerance) {
        this.kind = kind;
        this.tolerance = tolerance;
    }

    /** @return la regla R3 (justicia de ida, spawn → Núcleo). */
    public static FairnessRule ida() {
        return new FairnessRule(Kind.SPAWN_TO_CORE, GameConfig.MAP_FAIRNESS_SPAWN_CORE);
    }

    /** @return la regla R4 (justicia de entrega, Núcleo → zona). */
    public static FairnessRule entrega() {
        return new FairnessRule(Kind.CORE_TO_ZONE, GameConfig.MAP_FAIRNESS_CORE_ZONE);
    }

    /** @return {@code "R3"} (ida, spawn → Núcleo) o {@code "R4"} (entrega, Núcleo → zona) según la magnitud medida. */
    @Override
    public String id() {
        return kind == Kind.SPAWN_TO_CORE ? "R3" : "R4";
    }

    /**
     * Mide la distancia por jugador ({@code spawn → Núcleo} en R3;
     * {@code Núcleo → zona} en R4, BFS por camino) y verifica que la diferencia
     * máxima no supere la tolerancia de la magnitud.
     *
     * @param map mapa candidato
     * @return la violación con las distancias por jugador, o vacío si la cumple
     */
    @Override
    public Optional<Violation> check(WorldMap map) {
        Vec2 core = map.core();
        if (core == null) {
            return Optional.of(new Violation(id(), "el mapa no tiene Núcleo"));
        }
        int coreCol = Math.round(core.x());
        int coreRow = Math.round(core.y());
        int width = map.width();
        int[] dist;
        if (kind == Kind.SPAWN_TO_CORE) {
            dist = null;
        } else {
            dist = MapGraph.bfs(map, coreCol, coreRow, -1, -1);
        }
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        int[] distances = new int[3];
        for (int player = 1; player <= 3; player++) {
            int value;
            if (kind == Kind.SPAWN_TO_CORE) {
                Vec2 spawn = map.spawn(player);
                if (spawn == null) {
                    return Optional.of(new Violation(id(), "falta el spawn de P" + player));
                }
                int[] fromSpawn = MapGraph.bfs(map, Math.round(spawn.x()),
                        Math.round(spawn.y()), -1, -1);
                value = fromSpawn[coreRow * width + coreCol];
                if (value < 0) {
                    return Optional.of(new Violation(id(),
                            "P" + player + " no llega al Núcleo"));
                }
            } else {
                value = Integer.MAX_VALUE;
                for (Vec2 cell : map.zoneCells(player)) {
                    int d = dist[Math.round(cell.y()) * width + Math.round(cell.x())];
                    if (d >= 0 && d < value) {
                        value = d;
                    }
                }
                if (value == Integer.MAX_VALUE) {
                    return Optional.of(new Violation(id(),
                            "P" + player + " no tiene ruta del Núcleo a su zona"));
                }
            }
            distances[player - 1] = value;
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        if (max - min > tolerance) {
            String magnitude = kind == Kind.SPAWN_TO_CORE
                    ? "spawn→Núcleo" : "Núcleo→zona";
            return Optional.of(new Violation(id(),
                    "distancias " + magnitude + " por jugador = ["
                            + distances[0] + ", " + distances[1] + ", " + distances[2]
                            + "]; diferencia " + (max - min)
                            + " supera la tolerancia " + tolerance));
        }
        return Optional.empty();
    }
}
