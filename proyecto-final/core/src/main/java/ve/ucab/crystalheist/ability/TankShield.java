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

    /** Tipo de habilidad: {@link AbilityType#TANK_SHIELD}. */
    @Override
    public AbilityType type() {
        return AbilityType.TANK_SHIELD;
    }

    /**
     * Instala el escudo temporal (absorbe {@link GameConfig#SHIELD_ABSORB} de
     * daño durante {@link GameConfig#SHIELD_DURATION_SECONDS}), arranca la
     * embestida y emite su ruido (M1, doc 16 §M1).
     *
     * @param hero tanque que activa la habilidad
     * @param world mundo donde se emite el ruido
     * @return {@code true}: la activación siempre surte efecto
     */
    @Override
    public boolean activate(Hero hero, World world) {
        hero.setShield(new Shield(GameConfig.SHIELD_ABSORB,
                GameConfig.SHIELD_DURATION_SECONDS));
        hero.setCharge(GameConfig.CHARGE_DURATION_SECONDS);
        // M1 (F4, doc 16 §M1): la embestida hace ruido (7 casillas por
        // camino). Los bloques que atraviesa suman su propio ruido (5, fuente
        // bloque) al romperse. Interruptor noise.
        world.emitNoise(hero.id(), hero.position(), GameConfig.NOISE_RADIUS_CHARGE,
                GameConfig.NOISE_SOURCE_CHARGE);
        return true;
    }
}
