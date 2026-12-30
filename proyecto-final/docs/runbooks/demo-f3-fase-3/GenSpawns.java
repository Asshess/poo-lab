import ve.ucab.crystalheist.map.GeneratedMap;
import ve.ucab.crystalheist.map.MapStyle;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Herramienta de verificación en vivo (F3 fase 3): imprime la cuadrícula que
 * genera {@code RuleBasedMapGenerator} para una semilla y un estilo — igual
 * que GenMap (# muro, + bloque, . piso) — pero marcando con {@code G} las
 * casillas de aparición de guardias ({@code WorldMap.guardSpawns()}), y una
 * línea de comentarios con Núcleo y spawns. El runbook la usa para saber
 * dónde empiezan a patrullar los guardias y planear el recorrido.
 *
 * <p>Uso: {@code java -cp core/target/classes:<work> GenSpawns <seed> <ESTILO>}.</p>
 */
public final class GenSpawns {

    private GenSpawns() {
    }

    public static void main(String[] args) {
        long seed = Long.parseLong(args[0]);
        MapStyle style = switch (args[1]) {
            case "LABERINTO" -> MapStyle.LABERINTO;
            case "ABIERTO" -> MapStyle.ABIERTO;
            case "CRUCES" -> MapStyle.CRUCES;
            default -> throw new IllegalArgumentException("estilo desconocido: " + args[1]);
        };
        GeneratedMap generated = RuleBasedMapGenerator.standard().generate(seed, style);
        System.out.println("seed=" + generated.seed() + " style=" + generated.style().name()
                + " attempts=" + generated.attempts() + " fallback=" + generated.fallback());
        WorldMap map = generated.map();
        StringBuilder meta = new StringBuilder("# core=");
        meta.append((int) map.core().x()).append(',').append((int) map.core().y());
        for (int p = 1; p <= 3; p++) {
            Vec2 s = map.spawn(p);
            if (s != null) {
                meta.append(" spawn").append(p).append('=')
                        .append((int) s.x()).append(',').append((int) s.y());
            }
        }
        System.out.println(meta);
        for (int row = 0; row < map.height(); row++) {
            StringBuilder sb = new StringBuilder();
            for (int col = 0; col < map.width(); col++) {
                Tile tile = map.tileAt(col, row);
                char ch = tile.code() == 1 ? '#' : tile.code() == 2 ? '+' : '.';
                if (isGuardSpawn(map, col, row)) {
                    ch = 'G';
                }
                sb.append(ch);
            }
            System.out.println(sb);
        }
    }

    private static boolean isGuardSpawn(WorldMap map, int col, int row) {
        for (Vec2 g : map.guardSpawns()) {
            if ((int) g.x() == col && (int) g.y() == row) {
                return true;
            }
        }
        return false;
    }
}