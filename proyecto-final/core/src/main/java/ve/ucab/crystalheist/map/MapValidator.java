package ve.ucab.crystalheist.map;

import java.util.ArrayList;
import java.util.List;

/**
 * Validador de mapas (plan 14 §6): recorre una lista de {@link MapRule}
 * (composición) y devuelve todas las violaciones encontradas. Si la lista
 * está vacía, el mapa es válido.
 */
public final class MapValidator {

    private final List<MapRule> rules;

    /**
     * @param rules reglas a aplicar, en orden
     */
    public MapValidator(List<MapRule> rules) {
        this.rules = List.copyOf(rules);
    }

    /**
     * @return el validador con las 8 reglas del plan 14 (R1–R8, en orden)
     */
    public static MapValidator standard() {
        return new MapValidator(List.of(
                new ConnectivityRule(),
                new EssentialRoutesRule(),
                FairnessRule.ida(),
                FairnessRule.entrega(),
                new NoChokepointRule(),
                new DensityRule(),
                new NoDeadEndRule(),
                new GuardPlacementRule()));
    }

    /** @return las reglas que aplica este validador. */
    public List<MapRule> rules() {
        return rules;
    }

    /**
     * Valida un mapa contra todas las reglas.
     *
     * @param map mapa a validar
     * @return las violaciones encontradas (vacía si el mapa cumple todo)
     */
    public List<Violation> validate(WorldMap map) {
        List<Violation> violations = new ArrayList<>();
        for (MapRule rule : rules) {
            rule.check(map).ifPresent(violations::add);
        }
        return List.copyOf(violations);
    }
}
