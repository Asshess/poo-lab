package ve.ucab.crystalheist.item;

import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Camuflaje (RF-19, RF-20, {@code 01} §4.3): durante {@link
 * GameConfig#CAMOUFLAGE_DURATION_SECONDS} segundos el héroe queda oculto —
 * brillo y radio de detección a cero (los guardias no lo detectan, 05 §3) y
 * el cliente lo dibuja translúcido. Al vencer, {@link #expire} devuelve el
 * brillo normal.
 */
public final class Camouflage extends Bonus {

    /**
     * @param id identificador único del bonus
     * @param position casilla donde aparece
     */
    public Camouflage(int id, Vec2 position) {
        super(id, position);
    }

    /**
     * Pone al héroe en camuflaje (brillo y detección a cero) hasta que
     * {@link #expire} lo desactive.
     *
     * @param hero héroe que recogió el bonus
     */
    @Override
    public void apply(Hero hero) {
        hero.setCamouflaged(true);
    }

    /**
     * Devuelve el brillo normal al héroe (fin del camuflaje).
     *
     * @param hero héroe que llevaba el efecto
     */
    @Override
    public void expire(Hero hero) {
        hero.setCamouflaged(false);
    }

    /** @return {@link GameConfig#CAMOUFLAGE_DURATION_SECONDS} segundos. */
    @Override
    public float getDuration() {
        return GameConfig.CAMOUFLAGE_DURATION_SECONDS;
    }

    /** @return {@link #CODE_CAMOUFLAGE}: código de tipo para el snapshot y el codec. */
    @Override
    public int typeCode() {
        return CODE_CAMOUFLAGE;
    }
}