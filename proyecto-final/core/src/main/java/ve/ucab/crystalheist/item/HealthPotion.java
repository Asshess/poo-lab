package ve.ucab.crystalheist.item;

import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Poción de Salud (RF-19, {@code 01} §4.4): cura {@link
 * GameConfig#HEAL_AMOUNT} HP al recogerse (hasta el máximo del héroe).
 * Efecto instantáneo: {@link #getDuration()} es cero y {@link #expire} no
 * tiene nada que revertir.
 */
public final class HealthPotion extends Bonus {

    /**
     * @param id identificador único del bonus
     * @param position casilla donde aparece
     */
    public HealthPotion(int id, Vec2 position) {
        super(id, position);
    }

    /**
     * Cura {@link GameConfig#HEAL_AMOUNT} HP al héroe (hasta su máximo).
     *
     * @param hero héroe que recogió la poción
     */
    @Override
    public void apply(Hero hero) {
        hero.heal(GameConfig.HEAL_AMOUNT);
    }

    /**
     * Efecto instantáneo: no hay nada que revertir (no-op).
     *
     * @param hero héroe que recogió la poción
     */
    @Override
    public void expire(Hero hero) {
        // Instantáneo: no hay efecto que revertir.
    }

    /** @return {@code 0}: la curación es instantánea. */
    @Override
    public float getDuration() {
        return 0f;
    }

    /** @return {@link #CODE_HEALTH}: código de tipo para el snapshot y el codec. */
    @Override
    public int typeCode() {
        return CODE_HEALTH;
    }
}