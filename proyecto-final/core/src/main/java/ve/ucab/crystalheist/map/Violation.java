package ve.ucab.crystalheist.map;

/**
 * Violación de una regla de validación de mapas (plan 14 §6).
 *
 * @param rule identificador de la regla (p. ej. {@code "R1"})
 * @param detail explicación legible de qué falló y dónde
 */
public record Violation(String rule, String detail) {

    public Violation {
        if (rule == null || rule.isBlank()) {
            throw new IllegalArgumentException("la regla debe tener id");
        }
        if (detail == null) {
            throw new NullPointerException("detail no puede ser null");
        }
    }

    /** @return representación legible: {@code "regla: detalle"}. */
    @Override
    public String toString() {
        return rule + ": " + detail;
    }
}
