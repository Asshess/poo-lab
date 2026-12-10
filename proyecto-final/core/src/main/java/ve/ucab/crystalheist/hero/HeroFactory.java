package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.model.Vec2;

/**
 * Fábrica de héroes (patrón Factory, doc 02 §5): el llamador pide un héroe
 * por su {@link HeroClass} sin conocer las subclases. Concentra en un punto
 * la construcción y deja a los subtipos {@code final}.
 */
public final class HeroFactory {

    private HeroFactory() {
    }

    /**
     * Crea el héroe de la clase pedida en el spawn indicado.
     *
     * @param id identificador único en la partida
     * @param name nombre del jugador
     * @param heroClass clase elegida (RF-04)
     * @param position spawn del héroe
     * @return el héroe ya construido (Tirador, Tanque o Saboteador)
     */
    public static Hero create(int id, String name, HeroClass heroClass, Vec2 position) {
        return switch (heroClass) {
            case SHOOTER -> new Shooter(id, name, position);
            case TANK -> new Tank(id, name, position);
            case SABOTEUR -> new Saboteur(id, name, position);
        };
    }
}
