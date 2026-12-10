package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.model.Vec2;

/**
 * Tanque (RF-06b): la habilidad especial —escudo temporal y embestida— se
 * conecta como {@code SpecialAbility} en la fase 2 de F1. Aquí solo aporta
 * su clase y sus stats (enunciado §4.2).
 */
public final class Tank extends Hero {

    public Tank(int id, String name, Vec2 position) {
        super(id, name, HeroClass.TANK, position);
    }
}
