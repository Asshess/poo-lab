package ve.ucab.crystalheist.item;

import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Camuflaje (RF-19, RF-20, {@code 01} §4.3): durante {@link
 * GameConfig#CAMOUFLAGE_DURATION_SECONDS} segundos el héroe queda oculto —
 * brillo y radio de detección a cero (los guardias no lo detectan, 05 §3) y
 * el cliente lo dibuja translúcido. Al vencer, {@link #expire} devuelve el
 * brillo normal.
 */
public final class Camouflage extends Bonus {

    public Camouflage(int id, Vec2 position) {
        super(id, position);
    }

    @Override
    public void apply(Hero hero) {
        hero.setCamouflaged(true);
    }

    @Override
    public void expire(Hero hero) {
        hero.setCamouflaged(false);
    }

    @Override
    public float getDuration() {
        return GameConfig.CAMOUFLAGE_DURATION_SECONDS;
    }

    @Override
    public int typeCode() {
        return CODE_CAMOUFLAGE;
    }
}