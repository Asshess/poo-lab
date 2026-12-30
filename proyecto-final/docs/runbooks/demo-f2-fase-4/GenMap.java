import ve.ucab.crystalheist.map.GeneratedMap;
import ve.ucab.crystalheist.map.MapStyle;
import ve.ucab.crystalheist.map.RuleBasedMapGenerator;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;

/**
 * Herramienta de verificación en vivo (fase 4): imprime la cuadrícula que
 * genera {@code RuleBasedMapGenerator} para una semilla y un estilo, en
 * caracteres {@code #} muro, {@code +} bloque y {@code .} piso, para
 * compararla con lo que dibujan las ventanas por pixel scan.
 *
 * <p>Uso: {@code java -cp core/target/classes:<work> GenMap <seed> <ESTILO>}.</p>
 */
public final class GenMap {

    private GenMap() {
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
        for (int row = 0; row < map.height(); row++) {
            StringBuilder sb = new StringBuilder();
            for (int col = 0; col < map.width(); col++) {
                Tile tile = map.tileAt(col, row);
                sb.append(tile.code() == 1 ? '#' : tile.code() == 2 ? '+' : '.');
            }
            System.out.println(sb);
        }
    }
}
