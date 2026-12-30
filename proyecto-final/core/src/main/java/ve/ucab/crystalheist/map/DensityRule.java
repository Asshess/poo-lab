package ve.ucab.crystalheist.map;

import java.util.Locale;
import java.util.Optional;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * R6 — Densidad (plan 14 §6): entre el 55 % y el 85 % del mapa es piso.
 * Ni claustrofóbico ni un campo vacío. Los bloques cuentan como pared.
 */
public final class DensityRule implements MapRule {

    /** @return identificador corto de la regla: {@code "R6"}. */
    @Override
    public String id() {
        return "R6";
    }

    /**
     * Verifica que la proporción de piso esté entre
     * {@link GameConfig#MAP_FLOOR_MIN_RATIO} y
     * {@link GameConfig#MAP_FLOOR_MAX_RATIO} (los bloques cuentan como pared).
     *
     * @param map mapa candidato
     * @return la violación encontrada, o vacío si la cumple
     */
    @Override
    public Optional<Violation> check(WorldMap map) {
        int walkable = 0;
        for (int row = 0; row < map.height(); row++) {
            for (int col = 0; col < map.width(); col++) {
                if (map.isWalkable(col, row)) {
                    walkable++;
                }
            }
        }
        double ratio = (double) walkable / (map.width() * map.height());
        if (ratio < GameConfig.MAP_FLOOR_MIN_RATIO || ratio > GameConfig.MAP_FLOOR_MAX_RATIO) {
            return Optional.of(new Violation(id(),
                    String.format(Locale.ROOT, "densidad %.3f fuera de [%.2f, %.2f]",
                            ratio, GameConfig.MAP_FLOOR_MIN_RATIO,
                            GameConfig.MAP_FLOOR_MAX_RATIO)));
        }
        return Optional.empty();
    }
}
