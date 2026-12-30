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

    public SpeedBooster(int id, Vec2 position) {
        super(id, position);
    }

    @Override
    public void apply(Hero hero) {
        hero.setBoosterActive(true);
    }

    @Override
    public void expire(Hero hero) {
        hero.setBoosterActive(false);
    }

    @Override
    public float getDuration() {
        return GameConfig.BOOSTER_DURATION_SECONDS;
    }

    @Override
    public int typeCode() {
        return CODE_BOOSTER;
    }
}