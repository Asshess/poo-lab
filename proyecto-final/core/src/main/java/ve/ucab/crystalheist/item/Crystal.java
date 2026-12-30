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

    /**
     * Kind de un cristal normal (F4 M5, doc 16 §M5): vale y pesa
     * {@code 1} unidad. Es el kind por defecto; viaja en el snapshot.
     */
    public static final int KIND_NORMAL = 1;

    /**
     * Kind del cristal mayor de la sobrecarga (F4 M5, doc 16 §M5): vale y
     * pesa {@code 3} unidades (brilla como tres). Viaja en el snapshot para
     * que el cliente lo pinte grande.
     */
    public static final int KIND_MAYOR = 3;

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
     * Kind del cristal (F4 M5, doc 16 §M5): {@link #KIND_NORMAL} (1) o
     * {@link #KIND_MAYOR} (3). Las unidades de peso del héroe suman este
     * valor (con el flag {@code bigCrystal} apagado todos son normales y
     * las fórmulas de {@code 01} §4.3 quedan idénticas al PDF).
     */
    private int kind = KIND_NORMAL;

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

    /**
     * Marca el cristal como mayor (F4 M5, doc 16 §M5): vale y pesa 3
     * unidades. Lo llama el {@link ve.ucab.crystalheist.map.EnergyCore} al
     * disparar la sobrecarga con el flag {@code bigCrystal} prendido; los
     * cristales normales nacen con {@link #KIND_NORMAL}.
     */
    public void markMayor() {
        this.kind = KIND_MAYOR;
    }

    /** @return {@code true} si es el cristal mayor de la sobrecarga (F4 M5). */
    public boolean isMayor() {
        return kind == KIND_MAYOR;
    }

    /**
     * @return el kind del cristal: {@link #KIND_NORMAL} (1) o
     *         {@link #KIND_MAYOR} (3). Coincide con su valor en unidades de
     *         peso (las fórmulas de {@code 01} §4.3 lo suman tal cual).
     */
    public int kind() {
        return kind;
    }
}
