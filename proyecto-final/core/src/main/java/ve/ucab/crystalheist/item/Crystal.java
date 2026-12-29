package ve.ucab.crystalheist.item;

import ve.ucab.crystalheist.model.Vec2;

/**
 * Un cristal de energía (RF-10..13): el objeto recolectable que genera el
 * Núcleo y que los héroes llevan a su Zona de Escape.
 *
 * <p>Un cristal está <b>suelto</b> ({@link #LOOSE} como {@link #carrierId()})
 * esperando ser recogido, o <b>llevado</b> por un héroe: en ese caso cuenta
 * para el peso (velocidad) y el brillo (detección) del portador y su
 * posición sigue a la del héroe (lo sincroniza el {@code World} en su tick).
 * Los cristales los crea y los registra únicamente el servidor; el cliente
 * los dibuja a partir del snapshot.</p>
 */
public final class Crystal {

    /** Valor de {@code carrierId} de un cristal suelto (también en el snapshot). */
    public static final int LOOSE = -1;

    private final int id;
    private Vec2 position;
    private int carrierId = LOOSE;
    /**
     * {@code true} si nació de la ráfaga de una sobrecarga del Núcleo (F4
     * M2, doc 16 §M2): <b>no cuenta para el tope de cristales sueltos</b>
     * ({@link ve.ucab.crystalheist.rules.GameConfig#MAX_LOOSE_CRYSTALS}),
     * así la ráfaga nunca tapa al generador normal del Núcleo.
     */
    private boolean surge;

    /**
     * @param id identificador único dentro de la partida
     * @param position posición inicial en casillas (coordenadas flotantes)
     */
    public Crystal(int id, Vec2 position) {
        this.id = id;
        this.position = position;
    }

    /** @return identificador único del cristal. */
    public int id() {
        return id;
    }

    /** @return posición actual en casillas (la del portador si lo lleva). */
    public Vec2 position() {
        return position;
    }

    /** @return id del héroe que lo lleva, o {@link #LOOSE} si está suelto. */
    public int carrierId() {
        return carrierId;
    }

    /** @return true si el cristal espera en el mapa (nadie lo lleva). */
    public boolean isLoose() {
        return carrierId == LOOSE;
    }

    /**
     * Marca el cristal como recogido por un héroe (lo llama el {@code World}
     * al resolver la colisión de recogida).
     *
     * @param heroId id del héroe que lo recoge
     */
    public void assignTo(int heroId) {
        this.carrierId = heroId;
    }

    /**
     * Suelta el cristal en su posición actual: lo usa el {@code World} cuando
     * el portador deja la partida y, en la fase 2, el derrame por muerte.
     */
    public void release() {
        this.carrierId = LOOSE;
    }

    /**
     * Mueve el cristal (el {@code World} hace seguir al portador y reubica
     * los cristales derramados).
     *
     * @param position nueva posición en casillas
     */
    public void setPosition(Vec2 position) {
        this.position = position;
    }

    /**
     * Marca el cristal como de sobrecarga (F4 M2). Lo llama el
     * {@link ve.ucab.crystalheist.World} al crearlo para la ráfaga; los
     * cristales normales nacen con {@code false}.
     */
    public void markSurge() {
        this.surge = true;
    }

    /** @return {@code true} si nació de la ráfaga de una sobrecarga (F4 M2). */
    public boolean isSurge() {
        return surge;
    }
}
