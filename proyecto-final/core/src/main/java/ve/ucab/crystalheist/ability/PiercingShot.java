package ve.ucab.crystalheist.ability;

import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Habilidad del Tirador (RF-06a): disparo perforante en la dirección a la
 * que mira, con {@link GameConfig#PIERCE_DAMAGE} de daño que atraviesa
 * hasta {@link GameConfig#PIERCE_MAX_BLOCKS} bloques destructibles y se
 * detiene en el siguiente o en un muro fijo.
 */
public final class PiercingShot implements SpecialAbility {

    @Override
    public AbilityType type() {
        return AbilityType.PIERCING_SHOT;
    }

    @Override
    public boolean activate(Hero hero, World world) {
        world.spawnProjectile(hero, hero.facing(), GameConfig.PIERCE_DAMAGE,
                GameConfig.PIERCE_MAX_BLOCKS);
        return true;
    }
}
