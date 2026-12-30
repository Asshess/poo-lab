package ve.ucab.crystalheist.item;

import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Propulsor (RF-19, {@code 01} §4.3): durante {@link
 * GameConfig#BOOSTER_DURATION_SECONDS} segundos el peso de los cristales
 * cuenta con el coeficiente {@link GameConfig#BOOSTER_WEIGHT_COEFFICIENT}
 * (0,075 en vez de 0,15) y la velocidad suma {@link
 * GameConfig#BOOSTER_SPEED_MULT} (+25 %). Al vencer, {@link #expire} devuelve
 * el coeficiente y el multiplicador a su valor normal.
 *
 * <p>El reloj de los 6 s lo lleva el {@link ve.ucab.crystalheist.World}
 * (caduca el bonus activo y llama a {@code expire}); el héroe solo guarda el
 * estado {@code boosterActive}.</p>
 */
public final class SpeedBooster extends Bonus {

    /**
     * @param id identificador único del bonus
     * @param position casilla donde aparece
     */
    public SpeedBooster(int id, Vec2 position) {
        super(id, position);
    }

    /**
     * Activa el propulsor: el peso de los cristales cuenta con el coeficiente
     * reducido y la velocidad suma {@link GameConfig#BOOSTER_SPEED_MULT}.
     *
     * @param hero héroe que recogió el propulsor
     */
    @Override
    public void apply(Hero hero) {
        hero.setBoosterActive(true);
    }

    /**
     * Devuelve el coeficiente de peso y el multiplicador de velocidad a su
     * valor normal.
     *
     * @param hero héroe que llevaba el efecto
     */
    @Override
    public void expire(Hero hero) {
        hero.setBoosterActive(false);
    }

    /** @return {@link GameConfig#BOOSTER_DURATION_SECONDS} segundos. */
    @Override
    public float getDuration() {
        return GameConfig.BOOSTER_DURATION_SECONDS;
    }

    /** @return {@link #CODE_BOOSTER}: código de tipo para el snapshot y el codec. */
    @Override
    public int typeCode() {
        return CODE_BOOSTER;
    }
}