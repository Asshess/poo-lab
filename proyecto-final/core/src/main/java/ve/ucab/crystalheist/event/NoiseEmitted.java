package ve.ucab.crystalheist.event;

/**
 * Un ruido sonó en el mapa (F4 M1, doc 16 §M1): disparos, embestidas,
 * trampas y bloques rotos hacen ruido que atrae a los guardias (los muros
 * bloquean el sonido). El {@link ve.ucab.crystalheist.World} lo emite en
 * cada fuente de ruido cuando el interruptor {@code noise} de
 * {@link ve.ucab.crystalheist.rules.Features} está encendido.
 *
 * <p>El cliente lo usa solo como aviso visual (ondas concéntricas tenues en
 * el punto del ruido, F4): la reacción de los guardias la decide el servidor
 * (BFS por camino hasta el radio, muros bloquean) y viaja en el
 * {@code Snapshot} (estado Búsqueda + signo «?»).</p>
 *
 * @param heroId héroe que produjo el ruido ({@code 0} = entorno o autor
 *               desconocido, p. ej. un bloque del mapa)
 * @param col    columna de la casilla del ruido
 * @param row    fila de la casilla del ruido
 * @param radius radio del ruido en casillas por camino (ya escalado por el
 *               mutador, p. ej. ×2 con OIDO_FINE)
 * @param source código de la fuente: 1 disparo, 2 perforante, 3 embestida,
 *               4 trampa, 5 bloque ({@link ve.ucab.crystalheist.rules.GameConfig#NOISE_SOURCE_SHOT}
 *               …{@code NOISE_SOURCE_BLOCK})
 */
public record NoiseEmitted(int heroId, int col, int row, int radius, int source)
        implements GameEvent {
}