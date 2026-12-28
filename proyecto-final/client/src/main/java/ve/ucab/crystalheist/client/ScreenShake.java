package ve.ucab.crystalheist.client;

import java.util.Random;

/**
 * Vibración de cámara (F4 fase 2, S2 de {@code 07} §2: «offset aleatorio
 * decreciente en la cámara, trauma² como en el GDC de Squirrel Eiserloh»).
 *
 * <p>Modelo de trauma: cada golpe {@linkplain #addTrauma suma} trauma (0..1)
 * y el trauma decae a razón constante; la vibración vale
 * {@code MAX_OFFSET_PX × trauma²} por eje, con ruido en [-1, 1] de un
 * {@link Random} <b>inyectado</b> (regla de oro 4: nada de
 * {@code Math.random()}; los tests fijan la semilla). El cuadrado hace que
 * los golpes suaves apenas se noten y los fuertes sacudan de verdad.</p>
 *
 * <p>Es pura (sin libGDX) y <b>solo display</b>: la simulación no la
 * conoce. El offset lo suma la cámara de la vista cada fotograma.</p>
 */
public final class ScreenShake {

    /** Desplazamiento máximo (px) con trauma 1. */
    public static final float MAX_OFFSET_PX = 9f;

    /** Decaimiento del trauma por segundo (lineal). */
    public static final float DECAY_PER_SECOND = 1.8f;

    private final Random rng;
    private float trauma;
    private float offsetX;
    private float offsetY;

    /**
     * @param seed semilla inyectada del ruido (los tests la fijan; regla de
     *             oro 4: nada de {@code Math.random()})
     */
    public ScreenShake(long seed) {
        this.rng = new Random(seed);
    }

    /**
     * Suma trauma (p. ej. 0.45 al recibir daño, 0.8 al explotar una trampa);
     * se aplasta a {@code [0, 1]}.
     *
     * @param amount trauma a sumar (se ignora si es negativo)
     */
    public void addTrauma(float amount) {
        if (amount <= 0f) {
            return;
        }
        trauma = Math.min(1f, trauma + amount);
    }

    /**
     * Decae el trauma y recalcula el offset del fotograma:
     * {@code ±MAX_OFFSET_PX × trauma²} por eje.
     *
     * @param dt segundos desde el último fotograma
     */
    public void update(float dt) {
        trauma = Math.max(0f, trauma - DECAY_PER_SECOND * Math.max(0f, dt));
        float magnitude = MAX_OFFSET_PX * trauma * trauma;
        offsetX = magnitude * (rng.nextFloat() * 2f - 1f);
        offsetY = magnitude * (rng.nextFloat() * 2f - 1f);
    }

    /** @return desplazamiento X de la cámara en px (suma al de la cámara). */
    public float offsetX() {
        return offsetX;
    }

    /** @return desplazamiento Y de la cámara en px (suma al de la cámara). */
    public float offsetY() {
        return offsetY;
    }

    /** @return el trauma actual en {@code [0, 1]}. */
    public float trauma() {
        return trauma;
    }

    /** Limpia el trauma y el offset (partida nueva / revancha). */
    public void reset() {
        trauma = 0f;
        offsetX = 0f;
        offsetY = 0f;
    }
}