package ve.ucab.crystalheist.model;

import ve.ucab.crystalheist.World;

/**
 * Objeto del mundo que se actualiza en cada tick (doc 02, sección 3). La
 * velocidad es el último vector de movimiento aplicado; {@link #update}
 * decide cómo evoluciona el objeto dentro del {@link World}.
 */
public abstract class Entity extends GameObject {

    private Vec2 velocity = Vec2.ZERO;

    /**
     * @param id identificador único de la entidad
     * @param position posición inicial
     */
    protected Entity(int id, Vec2 position) {
        super(id, position);
    }

    /** @return velocidad actual en casillas/segundo. */
    public Vec2 velocity() {
        return velocity;
    }

    /**
     * Fija la velocidad del último movimiento aplicado (el HUD, los tests y la
     * IA la leen).
     *
     * @param velocity velocidad en casillas/segundo
     */
    public void setVelocity(Vec2 velocity) {
        this.velocity = velocity;
    }

    /**
     * Avanza el estado del objeto un paso de simulación.
     *
     * @param dt duración del tick en segundos
     * @param world el mundo que contiene al objeto (mapa, colisiones)
     */
    public abstract void update(float dt, World world);
}
