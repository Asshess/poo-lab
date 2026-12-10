package ve.ucab.crystalheist.ability;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Shield;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Habilidad del Tanque (RF-06b): escudo temporal que absorbe hasta
 * {@link GameConfig#SHIELD_ABSORB} de daño durante
 * {@link GameConfig#SHIELD_DURATION_SECONDS}, más una embestida de
 * {@link GameConfig#CHARGE_DURATION_SECONDS} a
 * {@link GameConfig#CHARGE_SPEED_MULT} de velocidad que rompe los bloques
 * que toca (ver {@code Tank#update}).
 */
public final class TankShield implements SpecialAbility {

    @Override
    public AbilityType type() {
        return AbilityType.TANK_SHIELD;
    }

    @Override
    public boolean activate(Hero hero, World world) {
        hero.setShield(new Shield(GameConfig.SHIELD_ABSORB,
                GameConfig.SHIELD_DURATION_SECONDS));
        hero.setCharge(GameConfig.CHARGE_DURATION_SECONDS);
        return true;
    }
}
