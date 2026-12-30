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

    /** Tipo de habilidad: {@link AbilityType#PIERCING_SHOT}. */
    @Override
    public AbilityType type() {
        return AbilityType.PIERCING_SHOT;
    }

    /**
     * Lanza el disparo perforante en la dirección a la que mira el héroe
     * (atraviesa hasta {@link GameConfig#PIERCE_MAX_BLOCKS} bloques) y emite
     * el ruido ampliado de M1 (doc 16 §M1).
     *
     * @param hero tirador que activa la habilidad
     * @param world mundo donde se crea el proyectil
     * @return {@code true}: la activación siempre surte efecto
     */
    @Override
    public boolean activate(Hero hero, World world) {
        world.spawnProjectile(hero, hero.facing(), GameConfig.PIERCE_DAMAGE,
                GameConfig.PIERCE_MAX_BLOCKS);
        // M1 (F4, doc 16 §M1): el disparo perforante hace más ruido que el
        // primario (9 casillas por camino vs 6). Interruptor noise.
        world.emitNoise(hero.id(), hero.position(), GameConfig.NOISE_RADIUS_PIERCE,
                GameConfig.NOISE_SOURCE_PIERCE);
        return true;
    }
}
