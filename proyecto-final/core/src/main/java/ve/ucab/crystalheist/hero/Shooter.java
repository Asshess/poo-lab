package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.model.Vec2;

/**
 * Tirador (RF-06a): la habilidad especial —disparo perforante que atraviesa
 * hasta 3 bloques— se conecta como {@code SpecialAbility} en la fase 2 de
 * F1. Aquí solo aporta su clase y sus stats (enunciado §4.2).
 */
public final class Shooter extends Hero {

    public Shooter(int id, String name, Vec2 position) {
        super(id, name, HeroClass.SHOOTER, position);
    }
}
