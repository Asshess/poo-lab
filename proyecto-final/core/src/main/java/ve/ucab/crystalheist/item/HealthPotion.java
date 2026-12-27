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

    public HealthPotion(int id, Vec2 position) {
        super(id, position);
    }

    @Override
    public void apply(Hero hero) {
        hero.heal(GameConfig.HEAL_AMOUNT);
    }

    @Override
    public void expire(Hero hero) {
        // Instantáneo: no hay efecto que revertir.
    }

    @Override
    public float getDuration() {
        return 0f;
    }

    @Override
    public int typeCode() {
        return CODE_HEALTH;
    }
}