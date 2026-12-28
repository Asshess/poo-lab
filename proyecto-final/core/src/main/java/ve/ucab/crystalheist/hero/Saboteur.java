package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.ability.ArtificialWallAbility;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.MatchRules;

/**
 * Saboteador (RF-06c): su habilidad coloca muros artificiales validados por
 * BFS en el mundo ({@link ArtificialWallAbility}).
 */
public final class Saboteur extends Hero {

    public Saboteur(int id, String name, Vec2 position) {
        super(id, name, HeroClass.SABOTEUR, position, new ArtificialWallAbility());
    }

    public Saboteur(int id, String name, Vec2 position, MatchRules rules) {
        super(id, name, HeroClass.SABOTEUR, position, new ArtificialWallAbility(), rules);
    }
}
