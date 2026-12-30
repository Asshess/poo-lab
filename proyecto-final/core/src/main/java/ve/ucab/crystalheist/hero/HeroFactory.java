package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.MatchRules;
import ve.ucab.crystalheist.rules.Mutator;

/**
 * Fábrica de héroes (patrón Factory, doc 02 §5): el llamador pide un héroe
 * por su {@link HeroClass} sin conocer las subclases. Concentra en un punto
 * la construcción y deja a los subtipos {@code final}.
 */
public final class HeroFactory {

    private HeroFactory() {
    }

    /**
     * Crea el héroe de la clase pedida en el spawn indicado, con las reglas por
     * defecto ({@link Mutator#NONE}: balance idéntico a {@code GameConfig}).
     *
     * @param id identificador único en la partida
     * @param name nombre del jugador
     * @param heroClass clase elegida (RF-04)
     * @param position spawn del héroe
     * @return el héroe ya construido (Tirador, Tanque o Saboteador)
     */
    public static Hero create(int id, String name, HeroClass heroClass, Vec2 position) {
        return create(id, name, heroClass, position, MatchRules.of(Mutator.NONE));
    }

    /**
     * Crea el héroe de la clase pedida con las reglas de balance de la partida
     * (Strategy, doc 16 §M3): el mutador elegido modifica cadencia, cooldowns,
     * brillo, peso y velocidad. Lo usa la sala del servidor al empezar la
     * partida con el mutador escogido en el lobby.
     *
     * @param id identificador único en la partida
     * @param name nombre del jugador
     * @param heroClass clase elegida (RF-04)
     * @param position spawn del héroe
     * @param rules reglas de balance de la partida (no nulas)
     * @return el héroe ya construido (Tirador, Tanque o Saboteador)
     */
    public static Hero create(int id, String name, HeroClass heroClass, Vec2 position,
            MatchRules rules) {
        return switch (heroClass) {
            case SHOOTER -> new Shooter(id, name, position, rules);
            case TANK -> new Tank(id, name, position, rules);
            case SABOTEUR -> new Saboteur(id, name, position, rules);
        };
    }
}
