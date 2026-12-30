package ve.ucab.crystalheist.item;

import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.GameObject;
import ve.ucab.crystalheist.model.Rect;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Bonus recolectable del mapa (RF-18, RF-19): concepto abstracto del doc 02
 * §3 — aporta identidad y posición ({@link GameObject}) y define, por
 * polimorfismo, el efecto que produce al recogerse. Existen exactamente
 * cuatro subtipos ({@link HealthPotion}, {@link SpeedBooster},
 * {@link Supercharger}, {@link Camouflage}); {@link BonusFactory} los crea
 * con el {@link java.util.Random} inyectado (determinismo, regla de oro 4).
 *
 * <p>Ciclo de vida: el {@code World} lo suelta al romper un bloque con
 * probabilidad {@link GameConfig#BONUS_DROP_CHANCE} (RF-18), lo retira cuando
 * un héroe vivo lo pisa (colisión AABB) llamando a {@link #apply}, y llama a
 * {@link #expire} cuando vence {@link #getDuration()} —o cuando el héroe
 * recoge un bonus de duración que lo reemplaza (un efecto a la vez; el
 * instantáneo no desplaza al activo). El reloj lo lleva el {@code World}, no
 * el héroe. Los efectos de duración cero se aplican y terminan en el acto
 * ({@code expire} es un no-op).</p>
 *
 * <p>El cliente lo dibuja a partir del {@code Snapshot} (lista
 * {@code bonuses[]}); el servidor es el único que lo crea y lo retira.</p>
 */
public abstract class Bonus extends GameObject {

    /** Código de {@link HealthPotion} en el snapshot/codec. */
    public static final int CODE_HEALTH = 0;
    /** Código de {@link SpeedBooster} en el snapshot/codec. */
    public static final int CODE_BOOSTER = 1;
    /** Código de {@link Supercharger} en el snapshot/codec. */
    public static final int CODE_SUPERCHARGER = 2;
    /** Código de {@link Camouflage} en el snapshot/codec. */
    public static final int CODE_CAMOUFLAGE = 3;

    /**
     * @param id identificador único del bonus en la partida
     * @param position casilla donde aparece (el sprite se centra ahí)
     */
    protected Bonus(int id, Vec2 position) {
        super(id, position);
    }

    /**
     * @return área cuadrada de {@link GameConfig#BONUS_SIZE} de lado, centrada
     *         en la posición (la colisión de recogida la resuelve el
     *         {@code World})
     */
    @Override
    public Rect bounds() {
        float s = GameConfig.BONUS_SIZE;
        return new Rect(position().x() - s / 2f, position().y() - s / 2f, s, s);
    }

    /**
     * Aplica el efecto al héroe que recoge el bonus (RF-19). Lo llama el
     * {@code World} al resolver la colisión de recogida.
     *
     * @param hero héroe que recogió el bonus
     */
    public abstract void apply(Hero hero);

    /**
     * Revierte el efecto cuando vence la duración. Lo llama el {@code Hero}
     * cuando su temporizador de bonus llega a cero. Los efectos instantáneos
     * no tienen nada que revertir.
     *
     * @param hero héroe que llevaba el efecto
     */
    public abstract void expire(Hero hero);

    /** @return duración del efecto en segundos ({@code 0} = instantáneo). */
    public abstract float getDuration();

    /** @return código de tipo para el snapshot y el codec ({@code 0..3}). */
    public abstract int typeCode();

    /**
     * @param code código de tipo ({@code 0..3})
     * @return nombre legible del tipo (logs, HUD y mensajes de test)
     */
    public static String codeName(int code) {
        return switch (code) {
            case CODE_HEALTH -> "HEALTH";
            case CODE_BOOSTER -> "BOOSTER";
            case CODE_SUPERCHARGER -> "SUPERCHARGER";
            case CODE_CAMOUFLAGE -> "CAMOUFLAGE";
            default -> throw new IllegalArgumentException("código de bonus desconocido: " + code);
        };
    }
}