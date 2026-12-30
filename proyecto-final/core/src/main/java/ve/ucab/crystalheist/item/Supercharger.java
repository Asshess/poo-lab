package ve.ucab.crystalheist.item;

import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Supercargador (RF-19, {@code 01} §4.4): «cooldown a cero 5 s». Al
 * recogerse la habilidad especial queda lista de inmediato
 * ({@link ve.ucab.crystalheist.ability.Cooldown#reset()}); durante {@link
 * GameConfig#SUPERCHARGER_DURATION_SECONDS} segundos usarla no consume
 * cooldown (el héroe puede encadenar activaciones); vencido el plazo, los
 * cooldowns vuelven a su curso normal.
 *
 * <p>Decisión anotada en {@code docs/decisiones.md}: la tabla de {@code 01}
 * §4.4 no distingue «reset único» de «ventana sin cooldown»; se implementó
 * la ventana porque le da sentido al «5 s» del valor.</p>
 *
 * <p>El reloj de los 5 s lo lleva el {@link ve.ucab.crystalheist.World}
 * (caduca el bonus activo y llama a {@code expire}); el héroe solo guarda el
 * estado {@code supercharged}.</p>
 */
public final class Supercharger extends Bonus {

    /**
     * @param id identificador único del bonus
     * @param position casilla donde aparece
     */
    public Supercharger(int id, Vec2 position) {
        super(id, position);
    }

    /**
     * Deja la habilidad lista de inmediato (cooldown a cero) y activa la
     * ventana sin cooldown.
     *
     * @param hero héroe que recogió el supercargador
     */
    @Override
    public void apply(Hero hero) {
        hero.abilityCooldown().reset();
        hero.setSupercharged(true);
    }

    /**
     * Cierra la ventana sin cooldown: los enfriamientos vuelven a su curso
     * normal.
     *
     * @param hero héroe que llevaba el efecto
     */
    @Override
    public void expire(Hero hero) {
        hero.setSupercharged(false);
    }

    /** @return {@link GameConfig#SUPERCHARGER_DURATION_SECONDS} segundos. */
    @Override
    public float getDuration() {
        return GameConfig.SUPERCHARGER_DURATION_SECONDS;
    }

    /** @return {@link #CODE_SUPERCHARGER}: código de tipo para el snapshot y el codec. */
    @Override
    public int typeCode() {
        return CODE_SUPERCHARGER;
    }
}