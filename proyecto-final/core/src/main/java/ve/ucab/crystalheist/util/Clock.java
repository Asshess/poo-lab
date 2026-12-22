package ve.ucab.crystalheist.util;

/**
 * Reloj de tiempo de pared en milisegundos (regla de oro 4: los
 * temporizadores de red y de sala se miden contra un reloj inyectable,
 * nunca contra {@code System.currentTimeMillis()} regado).
 *
 * <p>El servidor lo usa para el game loop (acumulador), los timeouts
 * (Hello, inactividad, cierre de sala vacía) y las cuentas regresivas;
 * los tests inyectan un reloj falso que avanza a voluntad.</p>
 */
@FunctionalInterface
public interface Clock {

    /** @return el tiempo de pared actual en milisegundos. */
    long millis();
}
