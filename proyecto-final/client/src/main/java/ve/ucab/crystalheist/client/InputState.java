package ve.ucab.crystalheist.client;

/**
 * Instantánea de input de un fotograma (doc 07: WASD/flechas mover,
 * J disparar, K habilidad, Esc pausa). Es puro (sin libGDX) para que
 * {@link LocalSession} se pruebe sin GL: la vista traduce el teclado de
 * libGDX a este record en cada fotograma.
 *
 * @param moveX       componente X del movimiento pedido (−1..1)
 * @param moveY       componente Y del movimiento pedido (−1..1; +abajo)
 * @param shooting    true mientras se mantiene pulsado J
 * @param ability     true mientras se mantiene pulsado K (el disparo es a
 *                    arista: solo el primer fotograma cuenta)
 * @param pause       true mientras se mantiene pulsado Esc (también a arista)
 */
public record InputState(float moveX, float moveY, boolean shooting,
        boolean ability, boolean pause) {

    /** Sin nada pulsado. */
    public static final InputState NONE = new InputState(0f, 0f, false, false, false);
}
