package ve.ucab.crystalheist.map;

import java.util.Optional;

/**
 * Regla de validación de un mapa (plan 14 §6, patrón Strategy): cada regla
 * es un objeto intercambiable que se prueba sola y que el
 * {@link MapValidator} recorre en orden.
 */
public interface MapRule {

    /**
     * @return identificador corto de la regla ({@code "R1"}…{@code "R8"})
     */
    String id();

    /**
     * Comprueba la regla sobre un mapa.
     *
     * @param map mapa a validar
     * @return una {@link Violation} si el mapa la incumple, vacío si la cumple
     */
    Optional<Violation> check(WorldMap map);
}
