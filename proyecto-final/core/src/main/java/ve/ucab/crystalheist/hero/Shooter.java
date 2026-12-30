package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.ability.PiercingShot;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.MatchRules;

/**
 * Tirador (RF-06a): rápido y frágil; su habilidad es el disparo perforante
 * ({@link PiercingShot}).
 */
public final class Shooter extends Hero {

    /**
     * Crea el héroe con las reglas estándar (sin mutador).
     *
     * @param id identificador único en la partida
     * @param name nombre visible del jugador
     * @param position casilla de aparición
     */
    public Shooter(int id, String name, Vec2 position) {
        super(id, name, HeroClass.SHOOTER, position, new PiercingShot());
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
    public Shooter(int id, String name, Vec2 position, MatchRules rules) {
        super(id, name, HeroClass.SHOOTER, position, new PiercingShot(), rules);
    }
}
