import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.hero.Hero;
import ve.ucab.crystalheist.hero.HeroClass;
import ve.ucab.crystalheist.hero.HeroFactory;
import ve.ucab.crystalheist.item.Bonus;
import ve.ucab.crystalheist.map.MapLoader;
import ve.ucab.crystalheist.map.Tile;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;

import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Random;

/**
 * Sonda headless del recorrido vivo de F3 fase 4 (RF-18..20).
 *
 * <p>Reproduce —con las clases reales del juego— la partida en solitario que
 * ejecuta {@code run-fase4.sh}: mapa {@code vault01}, semilla fija y una
 * espera inicial para que el {@link ve.ucab.crystalheist.map.EnergyCore}
 * llene el tope de cristales sueltos ({@code MAX_LOOSE_CRYSTALS}). Con el
 * tope lleno el Núcleo deja de spawnear y <b>el consumo de
 * {@link Random} queda congelado</b>: a partir de ahí el schedule de drops
 * de bloques es determinista y la sonda puede predecir qué bloque suelta
 * CAMUFLAJE (el único efecto cuyo cambio se ve en pantalla en fase 4: el
 * héroe se dibuja translúcido α=0.35, RF-20).</p>
 *
 * <p>Además calcula el plan del recorrido: el bloque destructible del norte
 * (fila ≤ filaDelNúcleo−2, para que Ana no pise cristales y congele el RNG)
 * más cercano al spawn, la celda de disparo ortogonalmente adyacente, la
 * ruta BFS del héroe y la geometría de pantalla (fórmula de
 * {@code GameView} + {@code CameraController}: cámara con clamp, tile 32,
 * ventana 768×448).</p>
 *
 * <p>Uso: {@code java -cp core/target/classes:. PlanFase4 <mapa.txt>
 * <semilla> <espera_segundos>} — imprime un plan máquina-legible.</p>
 */
public final class PlanFase4 {

    private static final int TILE = 32;
    private static final int VIEW_W = 768;
    private static final int VIEW_H = 448;

    private PlanFase4() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("uso: PlanFase4 <mapa.txt> <semilla> <espera_segundos>");
            System.exit(2);
        }
        WorldMap map;
        try (InputStreamReader reader = new InputStreamReader(
                new FileInputStream(args[0]), StandardCharsets.UTF_8)) {
            map = MapLoader.load(reader);
        }
        long semilla = Long.parseLong(args[1]);
        float espera = Float.parseFloat(args[2]);
        int worldW = map.width() * TILE;
        int worldH = map.height() * TILE;

        World world = new World(map, new Random(semilla));
        Hero ana = HeroFactory.create(1, "Ana", HeroClass.SHOOTER, map.spawnCenter(1));
        world.addHero(ana, 1);

        // 1) Espera: los cristales llenan el tope y el consumo de Random se
        //    congela (cada spawn gasta 2 nextFloat; con el tope lleno, cero).
        float dt = 1f / 30f;
        for (float t = 0; t < espera; t += dt) {
            world.tick(dt);
        }
        System.out.println("ESPERA " + espera);
        System.out.println("CRISTALES " + world.looseCrystalCount());

        // 2) Bloque del norte más cercano al spawn con celda de disparo
        //    ortogonal pisable (el proyectil básico golpea el primer tile no
        //    pisable: adyacente ortogonal = impacto garantizado).
        Vec2 spawn = map.spawnCenter(1);
        Vec2 core = map.core();
        int spawnCol = (int) spawn.x();
        int spawnRow = (int) spawn.y();
        int limiteFila = (int) core.y() - 2; // alejado de los cristales del núcleo

        Plan mejor = null;
        for (int row = 1; row <= limiteFila; row++) {
            for (int col = 1; col < map.width() - 1; col++) {
                Tile tile = map.tileAt(col, row);
                if (tile == null || !tile.isDestructible()) {
                    continue;
                }
                for (int[] vec : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
                    int fc = col + vec[0];
                    int fr = row + vec[1];
                    if (fr < 0 || fr > limiteFila || !map.isWalkable(fc, fr)) {
                        continue;
                    }
                    List<int[]> path = bfs(map, spawnCol, spawnRow, fc, fr, limiteFila);
                    if (path == null) {
                        continue;
                    }
                    Plan candidato = new Plan(col, row, fc, fr, path);
                    if (mejor == null || candidato.pasos() < mejor.pasos()) {
                        mejor = candidato;
                    }
                }
            }
        }
        if (mejor == null) {
            System.out.println("FALLO: ningún bloque del norte alcanzable con celda de disparo");
            System.exit(1);
        }

        // 3) Simula la rotura del bloque planeado y reporta el drop real.
        boolean roto = world.destroyBlockAt(mejor.col, mejor.row);
        List<Bonus> sueltos = world.bonuses();
        System.out.println("BLOQUE_ROTO " + (roto ? 1 : 0));
        System.out.println("CRATE " + mejor.col + " " + mejor.row);
        System.out.println("FIRE_CELL " + mejor.fireCol + " " + mejor.fireRow);
        System.out.println("FACING " + facing(mejor.col, mejor.row, mejor.fireCol, mejor.fireRow));
        System.out.println("PATH " + segmentos(mejor.path));
        if (sueltos.size() == 1) {
            Bonus bonus = sueltos.get(0);
            System.out.println("DROP_TIPO " + bonus.typeCode());
            System.out.println("DROP_NOMBRE " + Bonus.codeName(bonus.typeCode()));
        } else {
            System.out.println("DROP_TIPO -1");
            System.out.println("DROP_NOMBRE NINGUNO");
        }

        // 4) Geometría de pantalla (GameView + CameraController): cámara con
        //    clamp alrededor del héroe; x_img = x*32 - camX,
        //    y_img = y*32 + camY - (worldH - VIEW_H).
        int[] camSpawn = camara(spawn.x(), spawn.y(), worldW, worldH);
        int[] camFire = camara(mejor.fireCol + 0.5f, mejor.fireRow + 0.5f, worldW, worldH);
        int[] camCrate = camara(mejor.col + 0.5f, mejor.row + 0.5f, worldW, worldH);
        System.out.println("ANA_SPAWN_IMG " + img(spawn.x(), spawn.y(), camSpawn, worldH));
        System.out.println("CORE_IMG "
                + img(core.x() + 0.5f, core.y() + 0.5f, camSpawn, worldH));
        System.out.println("ANA_FIRE_IMG "
                + img(mejor.fireCol + 0.5f, mejor.fireRow + 0.5f, camFire, worldH));
        System.out.println("BONUS_IMG "
                + img(mejor.col + 0.5f, mejor.row + 0.5f, camFire, worldH));
        // Tras la recogida Ana queda sobre la casilla del bloque (el bonus
        // cayó en su centro); la cámara la sigue a ella.
        System.out.println("CAMO_IMG "
                + img(mejor.col + 0.5f, mejor.row + 0.5f, camCrate, worldH));

        // 5) Schedule de los 4 bloques siguientes (evidencia de
        //    determinismo: con el RNG congelado la secuencia es fija). Cada
        //    entrada «k:TIPO» o «k:.» si el bloque no soltó nada.
        StringBuilder schedule = new StringBuilder();
        int extra = 0;
        outer:
        for (int row = 1; row <= limiteFila && extra < 4; row++) {
            for (int col = 1; col < map.width() - 1; col++) {
                Tile tile = map.tileAt(col, row);
                if (tile == null || !tile.isDestructible()
                        || (col == mejor.col && row == mejor.row)) {
                    continue;
                }
                int antes = world.bonuses().size();
                world.destroyBlockAt(col, row);
                List<Bonus> despues = world.bonuses();
                if (schedule.length() > 0) {
                    schedule.append(' ');
                }
                schedule.append(extra + 1).append(':');
                if (despues.size() > antes) {
                    schedule.append(Bonus.codeName(despues.get(despues.size() - 1).typeCode()));
                } else {
                    schedule.append('.');
                }
                extra++;
                if (extra == 4) {
                    break outer;
                }
            }
        }
        System.out.println("SCHEDULE " + schedule.toString().trim());
    }

    /** Plan de un bloque: casilla, celda de disparo y ruta BFS desde spawn. */
    private record Plan(int col, int row, int fireCol, int fireRow, List<int[]> path) {
        int pasos() {
            return path.size() - 1;
        }
    }

    /** BFS 4-direcciones restringido a filas ≤ limiteFila; null si no hay ruta. */
    private static List<int[]> bfs(WorldMap map, int fromCol, int fromRow,
            int toCol, int toRow, int limiteFila) {
        int width = map.width();
        int[][] prev = new int[map.height()][width];
        for (int[] fila : prev) {
            java.util.Arrays.fill(fila, -1); // -1 = sin visitar
        }
        prev[fromRow][fromCol] = -2; // sentinel: origen visitado
        Deque<int[]> cola = new ArrayDeque<>();
        cola.add(new int[]{fromCol, fromRow});
        boolean encontrado = fromCol == toCol && fromRow == toRow;
        while (!cola.isEmpty() && !encontrado) {
            int[] cur = cola.poll();
            for (int[] vec : new int[][]{{0, -1}, {0, 1}, {-1, 0}, {1, 0}}) {
                int nc = cur[0] + vec[0];
                int nr = cur[1] + vec[1];
                if (nr < 0 || nr > limiteFila || nc < 0 || nc >= width) {
                    continue;
                }
                if (prev[nr][nc] != -1 || !map.isWalkable(nc, nr)) {
                    continue;
                }
                prev[nr][nc] = cur[1] * width + cur[0];
                cola.add(new int[]{nc, nr});
                if (nc == toCol && nr == toRow) {
                    encontrado = true;
                    break;
                }
            }
        }
        if (!encontrado) {
            return null;
        }
        // Reconstruye la ruta caminando hacia atrás hasta el sentinel del
        // origen y la devuelve en orden spawn→destino.
        List<int[]> ruta = new ArrayList<>();
        int c = toCol;
        int r = toRow;
        while (prev[r][c] != -2) {
            ruta.add(new int[]{c, r});
            int anterior = prev[r][c];
            c = anterior % width;
            r = anterior / width;
        }
        ruta.add(new int[]{fromCol, fromRow});
        java.util.Collections.reverse(ruta);
        return ruta;
    }

    /** Convierte la ruta BFS en tramos «dir:n» separados por ';' (formato del runbook). */
    private static String segmentos(List<int[]> path) {
        if (path.size() <= 1) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int i = 1;
        while (i < path.size()) {
            int dc = path.get(i)[0] - path.get(i - 1)[0];
            int dr = path.get(i)[1] - path.get(i - 1)[1];
            String dir = dr < 0 ? "up" : dr > 0 ? "down" : dc < 0 ? "left" : "right";
            int n = 1;
            while (i + n < path.size()
                    && path.get(i + n)[0] - path.get(i + n - 1)[0] == dc
                    && path.get(i + n)[1] - path.get(i + n - 1)[1] == dr) {
                n++;
            }
            if (sb.length() > 0) {
                sb.append(';');
            }
            sb.append(dir).append(':').append(n);
            i += n;
        }
        return sb.toString();
    }

    /** Dirección cardinal de fireCell hacia la casilla del bloque. */
    private static String facing(int crateCol, int crateRow, int fireCol, int fireRow) {
        int dr = crateRow - fireRow;
        int dc = crateCol - fireCol;
        if (dr > 0) {
            return "down";
        }
        if (dr < 0) {
            return "up";
        }
        return dc > 0 ? "right" : "left";
    }

    /** Cámara con clamp de CameraController para un héroe en (x, y) en celdas. */
    private static int[] camara(float xCells, float yCells, int worldW, int worldH) {
        float heroPxX = xCells * TILE;
        float heroPxY = worldH - yCells * TILE; // eje Y del modelo hacia abajo
        int camX = (int) clamp(heroPxX - VIEW_W / 2f, 0, Math.max(0, worldW - VIEW_W));
        int camY = (int) clamp(heroPxY - VIEW_H / 2f, 0, Math.max(0, worldH - VIEW_H));
        return new int[]{camX, camY};
    }

    /** Coordenadas de imagen (origen arriba-izquierda) de un punto del mundo. */
    private static String img(float xCells, float yCells, int[] cam, int worldH) {
        int x = Math.round(xCells * TILE - cam[0]);
        int y = Math.round(yCells * TILE + cam[1] - (worldH - VIEW_H));
        return x + " " + y;
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }
}