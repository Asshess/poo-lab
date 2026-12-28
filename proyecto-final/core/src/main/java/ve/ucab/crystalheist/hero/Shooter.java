package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.ability.PiercingShot;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.MatchRules;

/**
 * Tirador (RF-06a): rápido y frágil; su habilidad es el disparo perforante
 * ({@link PiercingShot}).
 */
public final class Shooter extends Hero {

    public Shooter(int id, String name, Vec2 position) {
        super(id, name, HeroClass.SHOOTER, position, new PiercingShot());
    }

    public Shooter(int id, String name, Vec2 position, MatchRules rules) {
        super(id, name, HeroClass.SHOOTER, position, new PiercingShot(), rules);
    }
}
