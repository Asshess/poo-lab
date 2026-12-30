package ve.ucab.crystalheist.item;

import java.util.Random;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Crea los bonus del mapa (doc 02 §5, patrón Factory): {@link #create} elige
 * uno de los cuatro subtipos al azar con el {@link Random} inyectado
 * (determinismo con semilla fija, RF-18) y {@link #byCode} reconstruye el
 * subtipo por código (lo usa el codec al decodificar el {@code Snapshot}).
 */
public final class BonusFactory {

    private BonusFactory() {
        // factory estática
    }

    /**
     * Crea un bonus de tipo al azar.
     *
     * @param random   generador con semilla inyectada
     * @param id       identificador único dentro de la partida
     * @param position posición en casillas (centro de la casilla rota)
     * @return el bonus creado
     */
    public static Bonus create(Random random, int id, Vec2 position) {
        return byCode(random.nextInt(4), id, position);
    }

    /**
     * Reconstruye un bonus por su código de tipo.
     *
     * @param code     código ({@code 0..3}, ver {@link Bonus#CODE_HEALTH})
     * @param id       identificador único dentro de la partida
     * @param position posición en casillas
     * @return el bonus del subtipo correspondiente
     * @throws IllegalArgumentException si el código no existe
     */
    public static Bonus byCode(int code, int id, Vec2 position) {
        return switch (code) {
            case Bonus.CODE_HEALTH -> new HealthPotion(id, position);
            case Bonus.CODE_BOOSTER -> new SpeedBooster(id, position);
            case Bonus.CODE_SUPERCHARGER -> new Supercharger(id, position);
            case Bonus.CODE_CAMOUFLAGE -> new Camouflage(id, position);
            default -> throw new IllegalArgumentException("código de bonus desconocido: " + code);
        };
    }
}