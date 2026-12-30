package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.ability.ArtificialWallAbility;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.MatchRules;

/**
 * Saboteador (RF-06c): su habilidad coloca muros artificiales validados por
 * BFS en el mundo ({@link ArtificialWallAbility}).
 */
public final class Saboteur extends Hero {

    /**
     * Crea el héroe con las reglas estándar (sin mutador).
     *
     * @param id identificador único en la partida
     * @param name nombre visible del jugador
     * @param position casilla de aparición
     */
    public Saboteur(int id, String name, Vec2 position) {
        super(id, name, HeroClass.SABOTEUR, position, new ArtificialWallAbility());
    }

    /**
     * Crea el héroe con las reglas de balance de la partida (Strategy del
     * mutador, doc 16 §M3).
     *
     * @param id identificador único en la partida
     * @param name nombre visible del jugador
     * @param position casilla de aparición
     * @param rules reglas de balance (cadencia, cooldowns, brillo, peso y velocidad)
     */
    public Saboteur(int id, String name, Vec2 position, MatchRules rules) {
        super(id, name, HeroClass.SABOTEUR, position, new ArtificialWallAbility(), rules);
    }
}
