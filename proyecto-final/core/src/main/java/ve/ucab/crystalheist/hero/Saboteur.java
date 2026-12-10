package ve.ucab.crystalheist.hero;

import ve.ucab.crystalheist.model.Vec2;

/**
 * Saboteador (RF-06c): la habilidad especial —muro artificial que bloquea o
 * altera rutas, validado por BFS en el {@code World}— se conecta como
 * {@code SpecialAbility} en la fase 2 de F1. Aquí solo aporta su clase y sus
 * stats (enunciado §4.2).
 */
public final class Saboteur extends Hero {

    public Saboteur(int id, String name, Vec2 position) {
        super(id, name, HeroClass.SABOTEUR, position);
    }
}
