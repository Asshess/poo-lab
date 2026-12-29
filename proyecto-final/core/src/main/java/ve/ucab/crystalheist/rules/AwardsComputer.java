package ve.ucab.crystalheist.rules;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Premios de cierre de partida (F4 M8, doc 16 §M8): asigna <b>un título por
 * jugador</b>, en la categoría donde más destaca. Puro y determinista — no
 * toca el {@link ve.ucab.crystalheist.World}: recibe las estadísticas ya
 * acumuladas (el servidor las lee de los {@link ve.ucab.crystalheist.hero.Hero}
 * o de la instantánea de un retirado) y devuelve los premios.
 *
 * <p><b>Algoritmo</b> (determinista, regla de oro 4):</p>
 * <ol>
 *   <li>Por categoría ({@link AwardTitle}, en orden de tabla) se ordenan las
 *       estadísticas de mejor a peor — empates rotos por <b>id de héroe más
 *       bajo</b>— y se calcula el margen del primero sobre el segundo. La
 *       categoría solo se asigna si el margen es estrictamente positivo: un
 *       empate no «destaca», así que se queda sin título.</li>
 *   <li>Cada jugador conserva <b>un solo título</b>: la categoría que ganó
 *       con mayor margen (empate de márgenes → ordinal de título más bajo).
 *       Las categorías cuyo ganador se quedó con otro título quedan sin
 *       asignar — el doc pide un título por jugador, no por categoría, y no
 *       hay promoción del segundo puesto (decisión en
 *       {@code docs/decisiones.md}).</li>
 * </ol>
 *
 * <p>Con menos de dos jugadores no hay contra quién destacar: la lista de
 * premios sale vacía. La categoría «El Fantasma» desempata por menos
 * guardias atraídos (la mitad «sin ser detectado» del doc 16 §M8); el resto
 * de categorías desempata solo por id.</p>
 */
public final class AwardsComputer {

    private AwardsComputer() {
    }

    /**
     * Estadísticas de un jugador para el cálculo de premios (F4 M8). Las
     * acumula el {@link ve.ucab.crystalheist.World} y los
     * {@link ve.ucab.crystalheist.hero.Hero} durante la partida; el servidor
     * las lee al cerrar el encuentro.
     *
     * @param heroId héroe (jugador) del que se calcula el premio
     * @param maxWeightUnits unidades de peso máximas cargadas a la vez
     *        («El Codicioso»)
     * @param camouflageSeconds segundos con Camuflaje activo («El Fantasma»)
     * @param guardsAttracted guardias que pasaron a Persecución contra él
     *        («El Cebo»; desempate de «El Fantasma»)
     * @param blocksBroken bloques destructibles rotos («El Demoledor»)
     * @param trapDamage daño con trampas acreditado («El Artificiero»)
     * @param deaths muertes («El Superviviente»: menos es mejor)
     */
    public record Stats(int heroId, int maxWeightUnits, float camouflageSeconds,
            int guardsAttracted, int blocksBroken, int trapDamage, int deaths) {
    }

    /**
     * Premio asignado: el título que un jugador ganó al cerrar la partida.
     *
     * @param heroId héroe (jugador) premiado
     * @param title título ganado
     */
    public record Award(int heroId, AwardTitle title) {
    }

    /**
     * Calcula los premios de la partida.
     *
     * @param stats estadísticas por jugador (orden = orden de salida; sin
     *              elementos nulos)
     * @return un premio por jugador como máximo, en el orden de entrada;
     *         lista vacía si hay menos de dos jugadores o nadie destacó de
     *         forma estricta
     */
    public static List<Award> compute(List<Stats> stats) {
        List<Award> out = new ArrayList<>();
        if (stats == null || stats.size() < 2) {
            return out; // con uno solo (o nadie) no hay contra quién destacar
        }
        // 1) Ganador y margen por categoría, en orden de tabla.
        Map<AwardTitle, Stats> winners = new EnumMap<>(AwardTitle.class);
        Map<AwardTitle, Float> margins = new EnumMap<>(AwardTitle.class);
        for (AwardTitle title : AwardTitle.values()) {
            List<Stats> ordered = ordered(stats, title);
            Stats best = ordered.get(0);
            Stats second = ordered.get(1);
            float margin = marginOf(title, best, second);
            if (margin > 0f) { // liderazgo estricto: el empate no destaca
                winners.put(title, best);
                margins.put(title, margin);
            }
        }
        // 2) Un título por jugador: donde más destaca (mayor margen; empate
        //    de márgenes → ordinal de título más bajo, porque values() ya
        //    va en orden de tabla y solo se reemplaza con margen mayor).
        for (Stats s : stats) {
            AwardTitle standout = null;
            float bestMargin = 0f;
            for (AwardTitle title : AwardTitle.values()) {
                Stats winner = winners.get(title);
                if (winner != null && winner.heroId() == s.heroId()
                        && margins.get(title) > bestMargin) {
                    standout = title;
                    bestMargin = margins.get(title);
                }
            }
            if (standout != null) {
                out.add(new Award(s.heroId(), standout));
            }
        }
        return out;
    }

    /** Copia de {@code stats} ordenada de mejor a peor en una categoría. */
    private static List<Stats> ordered(List<Stats> stats, AwardTitle title) {
        List<Stats> copy = new ArrayList<>(stats);
        copy.sort((a, b) -> {
            int cmp = compareBy(title, a, b);
            return cmp != 0 ? cmp : Integer.compare(a.heroId(), b.heroId());
        });
        return copy;
    }

    /**
     * Compara dos estadísticas dentro de una categoría: negativo si
     * {@code a} es mejor que {@code b}, positivo si es peor, 0 si empatan en
     * el criterio de la categoría (el llamador rompe el empate final por id
     * de héroe).
     */
    private static int compareBy(AwardTitle title, Stats a, Stats b) {
        return switch (title) {
            case CODICIOSO -> Integer.compare(b.maxWeightUnits(), a.maxWeightUnits());
            case FANTASMA -> compareGhost(a, b);
            case DEMOLEDEDOR -> Integer.compare(b.blocksBroken(), a.blocksBroken());
            case ARTIFICIERO -> Integer.compare(b.trapDamage(), a.trapDamage());
            case CEBO -> Integer.compare(b.guardsAttracted(), a.guardsAttracted());
            case SUPERVIVIENTE -> Integer.compare(a.deaths(), b.deaths());
        };
    }

    /**
     * «El Fantasma» (doc 16 §M8: «más tiempo con Camuflaje <b>o sin ser
     * detectado</b>»): manda el tiempo de camuflaje; a igualdad, gana el que
     * menos guardias atraídos tiene.
     */
    private static int compareGhost(Stats a, Stats b) {
        int cmp = Float.compare(b.camouflageSeconds(), a.camouflageSeconds());
        return cmp != 0 ? cmp : Integer.compare(a.guardsAttracted(), b.guardsAttracted());
    }

    /**
     * Margen del primero sobre el segundo en una categoría (el criterio que
     * decide): en las de máximo, la diferencia de valores; en «El
     * Superviviente» (mínimo), la diferencia invertida; en «El Fantasma», el
     * tiempo de camuflaje y, si empatan, la diferencia de guardias atraídos
     * (menos es mejor).
     */
    private static float marginOf(AwardTitle title, Stats best, Stats second) {
        return switch (title) {
            case CODICIOSO -> best.maxWeightUnits() - second.maxWeightUnits();
            case FANTASMA -> best.camouflageSeconds() != second.camouflageSeconds()
                    ? best.camouflageSeconds() - second.camouflageSeconds()
                    : second.guardsAttracted() - best.guardsAttracted();
            case DEMOLEDEDOR -> best.blocksBroken() - second.blocksBroken();
            case ARTIFICIERO -> best.trapDamage() - second.trapDamage();
            case CEBO -> best.guardsAttracted() - second.guardsAttracted();
            case SUPERVIVIENTE -> second.deaths() - best.deaths();
        };
    }
}