package ve.ucab.crystalheist.map;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import ve.ucab.crystalheist.model.Vec2;
import ve.ucab.crystalheist.rules.GameConfig;

/**
 * Generador procedural de mapas (puerto de
 * {@code docs/plan/mapgen_prototype.py}, plan 14 §4): parte de la plantilla
 * fija de 31 × 19, coloca la barrera superior, segmentos de muro y bloques
 * en la mitad izquierda con su espejo (prueba local de conexión 3 × 3 y
 * <i>rollback</i> del segmento que falla), rellena callejones, coloca los
 * guardias y valida el resultado con el {@link MapValidator}. Si un intento
 * falla, deriva otra semilla del generador maestro; tras {@code maxAttempts}
 * intentos cae al generador de respaldo.
 *
 * <p>Determinismo (regla 4 de {@code AGENTS.md}): un único
 * {@link Random} maestro con la semilla pedida, un {@code Random} derivado
 * por intento, listas con orden fijo y {@link Collections#shuffle} con el
 * generador del intento. Nunca {@code Math.random()}.</p>
 *
 * <p>Desviación documentada respecto al prototipo (plan 14, decisión del
 * 24/12): tras colocar los bloques se vuelve a ejecutar
 * {@link #fillDeadEnds}; el prototipo no lo hacía y los bloques dejaban
 * callejones que violaban R7 en la mayoría de los intentos.</p>
 */
public final class RuleBasedMapGenerator implements MapGenerator {

    /** Tope de intentos al colocar segmentos de muro (plan 14 §4, paso 4). */
    private static final int MAX_SEGMENT_ATTEMPTS = 600;
    /** Fila mínima de la barrera superior (plan 14 §4, paso 3). */
    private static final int BARRIER_MIN_ROW = 3;
    /** Fila máxima de la barrera superior (plan 14 §4, paso 3). */
    private static final int BARRIER_MAX_ROW = 5;
    /** Largo mínimo de la barrera superior. */
    private static final int BARRIER_MIN_LENGTH = 3;
    /** Largo máximo de la barrera superior. */
    private static final int BARRIER_MAX_LENGTH = 9;
    /** Fila mínima donde se colocan guardias (mitad inferior, plan 14 §4 paso 8). */
    private static final int GUARD_MIN_ROW = 12;
    /** Columna máxima de la mitad izquierda donde se colocan guardias. */
    private static final int GUARD_MAX_COL = 14;
    /**
     * Máximo de barriles por mapa (F4 M6, doc 16 §M6: «convierte 2 a 4
     * bloques en barriles»). El mínimo lo impone el propio conteo de
     * bloques: con ≥ 2 bloques el conversor siempre deja ≥ 2 barriles.
     */
    private static final int BARREL_MAX = 4;
    /** Mínimo de cámaras por mapa (F4 M7, doc 16 §M7; el valor lo fija F4 fase 9). */
    private static final int CAMERA_MIN = 1;
    /** Máximo de cámaras por mapa (F4 M7, doc 16 §M7; el valor lo fija F4 fase 9). */
    private static final int CAMERA_MAX = 2;

    private final MapValidator validator;
    private final MapGenerator fallback;
    private final int maxAttempts;

    /**
     * @param validator validador que debe aceptar cada mapa
     * @param fallback generador de respaldo si se agotan los intentos
     * @param maxAttempts tope de intentos antes de usar el respaldo (≥ 1)
     */
    public RuleBasedMapGenerator(MapValidator validator, MapGenerator fallback, int maxAttempts) {
        if (validator == null) {
            throw new NullPointerException("validator no puede ser null");
        }
        if (fallback == null) {
            throw new NullPointerException("fallback no puede ser null");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts debe ser >= 1: " + maxAttempts);
        }
        this.validator = validator;
        this.fallback = fallback;
        this.maxAttempts = maxAttempts;
    }

    /**
     * @return el generador estándar: validador con R1–R8, respaldo
     *         {@link FixedMapGenerator} y {@value GameConfig#MAP_GENERATION_ATTEMPTS}
     *         intentos
     */
    public static RuleBasedMapGenerator standard() {
        return new RuleBasedMapGenerator(MapValidator.standard(), new FixedMapGenerator(),
                GameConfig.MAP_GENERATION_ATTEMPTS);
    }

    /**
     * Genera candidatos hasta {@code maxAttempts} veces: cada intento siembra
     * un {@link Random} derivado de la semilla maestra, construye la retícula,
     * coloca marcadores, guardias y cámaras, y la acepta si el validador no
     * encuentra violaciones. Si agota los intentos, delega en el respaldo
     * ({@link FixedMapGenerator}).
     *
     * @param seed semilla maestra de la partida (determinismo, regla 4)
     * @param style estilo de mapa elegido en la sala
     * @return el mapa generado, o el de respaldo si ninguno pasó la validación
     */
    @Override
    public GeneratedMap generate(long seed, MapStyle style) {
        if (style == null) {
            throw new NullPointerException("style no puede ser null");
        }
        Random master = seeded(seed);
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            Random rnd = new Random(master.nextLong());
            char[][] grid = build(rnd, style);
            placeMarkers(grid);
            WorldMap base = parse(grid);
            List<int[]> guards = chooseGuards(base, rnd);
            if (guards.isEmpty()) {
                continue;
            }
            for (int[] guard : guards) {
                grid[guard[0]][guard[1]] = 'G';
            }
            // M7 (F4 fase 9, doc 16 §M7): las cámaras van al final de la
            // lista de colocación por su dificultad de validación — su
            // casilla ya era muro, así que la transitabilidad no cambia.
            placeCameras(grid, rnd);
            WorldMap candidate = parse(grid);
            if (validator.validate(candidate).isEmpty()) {
                return new GeneratedMap(candidate, seed, style, attempt, false);
            }
        }
        GeneratedMap backup = fallback.generate(seed, style);
        return new GeneratedMap(backup.map(), seed, style, maxAttempts, true);
    }

    /**
     * Crea el {@link Random} maestro de una generación. Se aísla en un
     * método para que el análisis estático no confunda el uso repetido de
     * {@code nextLong()} dentro del bucle con una creación de un solo uso.
     */
    private static Random seeded(long seed) {
        return new Random(seed);
    }

    /**
     * Construye el mapa de un intento: barrera, segmentos de muro,
     * callejones, bloques y callejones otra vez (ver Javadoc de la clase).
     */
    private static char[][] build(Random rnd, MapStyle style) {
        char[][] g = MapTemplate.baseGrid();
        boolean[][] prot = ProtectedCells.forTemplate();
        if (rnd.nextDouble() < style.barrierChance()) {
            int barrierRow = rnd.nextInt(BARRIER_MIN_ROW, BARRIER_MAX_ROW + 1);
            int barrierLength = rnd.nextInt(BARRIER_MIN_LENGTH, BARRIER_MAX_LENGTH + 1);
            List<int[]> cells = new ArrayList<>();
            for (int i = 0; i <= barrierLength; i++) {
                cells.add(new int[]{barrierRow, MapTemplate.CORE_COL - i});
            }
            tryPlace(g, cells, '#', prot);
        }
        int walls = 0;
        int attempts = 0;
        while (walls < style.targetWalls() && attempts < MAX_SEGMENT_ATTEMPTS) {
            attempts++;
            int length = rnd.nextInt(style.minSegment(), style.maxSegment() + 1);
            int row = rnd.nextInt(1, MapTemplate.HEIGHT - 1);
            int col = rnd.nextInt(1, MapTemplate.CORE_COL + 1);
            List<int[]> cells = new ArrayList<>();
            if (rnd.nextBoolean()) {
                for (int i = 0; i < length; i++) {
                    if (col + i <= MapTemplate.CORE_COL) {
                        cells.add(new int[]{row, col + i});
                    }
                }
            } else {
                for (int i = 0; i < length; i++) {
                    cells.add(new int[]{row + i, col});
                }
            }
            int placed = tryPlace(g, cells, '#', prot);
            if (placed > 0) {
                walls += placed;
            }
        }
        fillDeadEnds(g, prot);
        List<int[]> candidates = new ArrayList<>();
        for (int row = 1; row <= MapTemplate.HEIGHT - 2; row++) {
            for (int col = 1; col <= MapTemplate.CORE_COL; col++) {
                if (MapTemplate.isFloor(g, row, col) && !prot[row][col]) {
                    candidates.add(new int[]{row, col});
                }
            }
        }
        Collections.shuffle(candidates, rnd);
        int blocks = 0;
        for (int[] cell : candidates) {
            if (blocks >= style.targetBlocks()) {
                break;
            }
            int placed = tryPlace(g, List.of(cell), '+', prot);
            if (placed > 0) {
                blocks += placed;
            }
        }
        convertBlocksToBarrels(g, rnd);
        fillDeadEnds(g, prot);
        return g;
    }

    /**
     * Convierte bloques en barriles explosivos (F4 M6, doc 16 §M6): hasta
     * {@value #BARREL_MAX} bloques —fuente y su espejo— cambian de {@code '+'}
     * a {@code 'B'}. La casilla sigue siendo un bloque no pisable y
     * destructible, así que <b>ninguna regla de validación cambia</b>: para
     * caminos y conectividad cuentan como bloques (doc 14). Determinismo
     * (regla de oro 4): el orden de conversión sale del {@link Random} del
     * intento, nunca de {@code Math.random()}.
     *
     * @param g   la cuadrícula en construcción (mitad izquierda y espejos)
     * @param rnd el {@link Random} del intento
     */
    private static void convertBlocksToBarrels(char[][] g, Random rnd) {
        List<int[]> blockCells = new ArrayList<>();
        for (int row = 1; row <= MapTemplate.HEIGHT - 2; row++) {
            for (int col = 1; col <= MapTemplate.CORE_COL; col++) {
                if (g[row][col] == '+') {
                    blockCells.add(new int[]{row, col});
                }
            }
        }
        Collections.shuffle(blockCells, rnd);
        int barrels = 0;
        for (int[] cell : blockCells) {
            int row = cell[0];
            int col = cell[1];
            if (g[row][col] != '+') {
                continue; // ya convertido (como espejo de otra celda)
            }
            int mirrorCol = MapTemplate.WIDTH - 1 - col;
            // Par completo o nada: la conversión no puede dejar el espejo
            // atrás (la simetría izquierda/derecha del mapa es invariante
            // de los tests del generador).
            boolean emparejado = mirrorCol != col && g[row][mirrorCol] == '+';
            int costo = emparejado ? 2 : 1;
            if (barrels + costo > BARREL_MAX) {
                continue;
            }
            g[row][col] = 'B';
            barrels++;
            if (emparejado) {
                g[row][mirrorCol] = 'B';
                barrels++;
            }
        }
    }

    /**
     * Coloca cámaras de seguridad en muros (F4 M7, doc 16 §M7): casillas de
     * muro interior ({@code 'K'}, las conserva {@link MapLoader} como muro)
     * con al menos un vecino ortogonal de piso — el cono necesita algo que
     * mirar—. Va al final de la colocación (después de bloques y guardias)
     * por su dificultad de validación: la casilla ya era muro, así que la
     * transitabilidad y ninguna regla de validación cambian.
     *
     * <p>La colocación es <b>simétrica</b> (invariante de los tests del
     * generador): o un par espejo —la casilla y su reflejo
     * {@code WIDTH - 1 - col}, que por la simetría del mapa también es muro
     * con vecino de piso— o una sola casilla de la columna central (su
     * propio espejo). El sorteo pide entre {@value #CAMERA_MIN} y {@value
     * #CAMERA_MAX} cámaras; si el grupo simétrico preferido no existe, se
     * usa el otro, y si no hay ninguno, el mapa queda sin cámaras
     * (degenerado). Determinismo (regla de oro 4): los sorteos usan el
     * {@link Random} del intento.</p>
     *
     * @param g   la cuadrícula en construcción
     * @param rnd el {@link Random} del intento
     */
    private static void placeCameras(char[][] g, Random rnd) {
        List<int[]> pairs = new ArrayList<>();
        List<int[]> singles = new ArrayList<>();
        for (int row = 1; row <= MapTemplate.HEIGHT - 2; row++) {
            for (int col = 1; col <= MapTemplate.WIDTH / 2; col++) {
                if (g[row][col] != '#' || !looksAtFloor(g, row, col)) {
                    continue;
                }
                int mirrorCol = MapTemplate.WIDTH - 1 - col;
                if (col == mirrorCol) {
                    singles.add(new int[]{row, col});
                } else if (g[row][mirrorCol] == '#' && looksAtFloor(g, row, mirrorCol)) {
                    pairs.add(new int[]{row, col});
                }
            }
        }
        if (pairs.isEmpty() && singles.isEmpty()) {
            return; // mapa sin muros interiores: sin cámaras (degenerado)
        }
        Collections.shuffle(pairs, rnd);
        Collections.shuffle(singles, rnd);
        int wanted = rnd.nextInt(CAMERA_MIN, CAMERA_MAX + 1);
        if (wanted == 1 && !singles.isEmpty()) {
            int[] cell = singles.get(0);
            g[cell[0]][cell[1]] = 'K';
            return;
        }
        if (!pairs.isEmpty()) {
            int[] cell = pairs.get(0);
            g[cell[0]][cell[1]] = 'K';
            g[cell[0]][MapTemplate.WIDTH - 1 - cell[1]] = 'K';
            return;
        }
        int[] cell = singles.get(0); // par imposible y hay central: una sola
        g[cell[0]][cell[1]] = 'K';
    }

    /** @return true si la casilla de muro mira al menos un piso ortogonal. */
    private static boolean looksAtFloor(char[][] g, int row, int col) {
        return MapTemplate.isFloor(g, row + 1, col)
                || MapTemplate.isFloor(g, row - 1, col)
                || MapTemplate.isFloor(g, row, col + 1)
                || MapTemplate.isFloor(g, row, col - 1);
    }

    /**
     * Coloca {@code ch} en cada celda y en su espejo horizontal. Si alguna
     * celda está protegida o fuera del interior, o cerrarla desconecta su
     * vecindad, deshace todo lo colocado y devuelve {@code -1}.
     *
     * @return cuántas casillas colocó, o {@code -1} si el intento falló
     */
    private static int tryPlace(char[][] g, List<int[]> cells, char ch, boolean[][] prot) {
        List<int[]> placed = new ArrayList<>();
        for (int[] cell : cells) {
            int r = cell[0];
            int c = cell[1];
            int mirrorCol = MapTemplate.WIDTH - 1 - c;
            List<int[]> targets = new ArrayList<>(2);
            targets.add(new int[]{r, c});
            if (mirrorCol != c) {
                targets.add(new int[]{r, mirrorCol});
            }
            for (int[] target : targets) {
                int rr = target[0];
                int cc = target[1];
                if (rr < 1 || rr > MapTemplate.HEIGHT - 2
                        || cc < 1 || cc > MapTemplate.WIDTH - 2
                        || prot[rr][cc]) {
                    rollback(g, placed);
                    return -1;
                }
                if (!MapTemplate.isFloor(g, rr, cc)) {
                    continue;
                }
                if (!canClose(g, rr, cc)) {
                    rollback(g, placed);
                    return -1;
                }
                g[rr][cc] = ch;
                placed.add(target);
            }
        }
        return placed.size();
    }

    private static void rollback(char[][] g, List<int[]> placed) {
        for (int[] cell : placed) {
            g[cell[0]][cell[1]] = '.';
        }
    }

    /**
     * Prueba local conservadora (plan 14 §4): cerrar (r,c) no desconecta a
     * sus vecinos de piso dentro de la ventana 3 × 3 que los rodea.
     */
    private static boolean canClose(char[][] g, int r, int c) {
        List<int[]> floorNeighbors = new ArrayList<>(4);
        boolean[][] window = new boolean[3][3];
        for (int dr = -1; dr <= 1; dr++) {
            for (int dc = -1; dc <= 1; dc++) {
                if (dr == 0 && dc == 0) {
                    continue;
                }
                int nr = r + dr;
                int nc = c + dc;
                if (MapTemplate.isFloor(g, nr, nc)) {
                    window[dr + 1][dc + 1] = true;
                    if (Math.abs(dr) + Math.abs(dc) == 1) {
                        floorNeighbors.add(new int[]{dr, dc});
                    }
                }
            }
        }
        if (floorNeighbors.size() <= 1) {
            return true;
        }
        boolean[][] seen = new boolean[3][3];
        int[] start = floorNeighbors.get(0);
        seen[start[0] + 1][start[1] + 1] = true;
        java.util.ArrayDeque<int[]> queue = new java.util.ArrayDeque<>();
        queue.add(start);
        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int dr = cur[0] + d[0];
                int dc = cur[1] + d[1];
                if (Math.abs(dr) > 1 || Math.abs(dc) > 1) {
                    continue;
                }
                if (window[dr + 1][dc + 1] && !seen[dr + 1][dc + 1]) {
                    seen[dr + 1][dc + 1] = true;
                    queue.add(new int[]{dr, dc});
                }
            }
        }
        for (int[] neighbor : floorNeighbors) {
            if (!seen[neighbor[0] + 1][neighbor[1] + 1]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Rellena los callejones sin salida (celdas de piso con un solo vecino
     * libre fuera de lo protegido), en orden de filas y columnas, hasta que
     * no queden.
     */
    private static void fillDeadEnds(char[][] g, boolean[][] prot) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int r = 1; r <= MapTemplate.HEIGHT - 2; r++) {
                for (int c = 1; c <= MapTemplate.WIDTH - 2; c++) {
                    // El barril (F4 M6) nunca se mura: es un bloque
                    // destructible, no piso — si lo contara como callejón
                    // sin salida, la conversión a barriles perdería casillas
                    // en silencio (bug cazado por el test de 2 a 4 barriles).
                    if (prot[r][c] || g[r][c] == 'B' || !MapTemplate.isFloor(g, r, c)) {
                        continue;
                    }
                    int freeNeighbors = 0;
                    if (MapTemplate.isFloor(g, r + 1, c)) {
                        freeNeighbors++;
                    }
                    if (MapTemplate.isFloor(g, r - 1, c)) {
                        freeNeighbors++;
                    }
                    if (MapTemplate.isFloor(g, r, c + 1)) {
                        freeNeighbors++;
                    }
                    if (MapTemplate.isFloor(g, r, c - 1)) {
                        freeNeighbors++;
                    }
                    if (freeNeighbors <= 1) {
                        g[r][c] = '#';
                        changed = true;
                    }
                }
            }
        }
    }

    /** Marca en la cuadrícula los spawns y el Núcleo (las zonas ya están). */
    private static void placeMarkers(char[][] g) {
        for (int i = 0; i < MapTemplate.SPAWN_ROWS.length; i++) {
            g[MapTemplate.SPAWN_ROWS[i]][MapTemplate.SPAWN_COLS[i]] = MapTemplate.SPAWN_CHARS[i];
        }
        g[MapTemplate.CORE_ROW][MapTemplate.CORE_COL] = 'C';
    }

    /**
     * Elige los guardias (plan 14 §4, paso 8): una celda de la mitad
     * inferior izquierda lejos de todos los spawns y del Núcleo, y su espejo.
     *
     * @return las dos celdas {fila, columna}, o lista vacía si no hay
     *         candidatas
     */
    private static List<int[]> chooseGuards(WorldMap map, Random rnd) {
        Vec2 core = map.core();
        if (core == null) {
            return List.of();
        }
        int width = map.width();
        int[] coreDist = MapGraph.bfs(map, Math.round(core.x()), Math.round(core.y()), -1, -1);
        int[][] spawnDist = new int[3][];
        for (int player = 1; player <= 3; player++) {
            Vec2 spawn = map.spawn(player);
            if (spawn == null) {
                return List.of();
            }
            spawnDist[player - 1] = MapGraph.bfs(map, Math.round(spawn.x()),
                    Math.round(spawn.y()), -1, -1);
        }
        List<int[]> candidates = new ArrayList<>();
        for (int row = GUARD_MIN_ROW; row <= map.height() - 2; row++) {
            for (int col = 1; col <= GUARD_MAX_COL; col++) {
                if (!map.isWalkable(col, row)) {
                    continue;
                }
                int idx = row * width + col;
                boolean ok = coreDist[idx] >= GameConfig.MAP_GUARD_MIN_CORE_DISTANCE;
                for (int player = 0; player < 3 && ok; player++) {
                    ok = spawnDist[player][idx] >= GameConfig.MAP_GUARD_MIN_SPAWN_DISTANCE;
                }
                if (ok) {
                    candidates.add(new int[]{row, col});
                }
            }
        }
        if (candidates.isEmpty()) {
            return List.of();
        }
        int[] pick = candidates.get(rnd.nextInt(candidates.size()));
        int mirrorCol = width - 1 - pick[1];
        return List.of(pick, new int[]{pick[0], mirrorCol});
    }

    /**
     * Convierte la cuadrícula de caracteres en {@link WorldMap} reutilizando
     * el {@link MapLoader} (misma puerta de entrada que cualquier mapa).
     */
    private static WorldMap parse(char[][] grid) {
        StringBuilder text = new StringBuilder(MapTemplate.WIDTH * MapTemplate.HEIGHT
                + MapTemplate.HEIGHT);
        for (char[] row : grid) {
            text.append(row).append('\n');
        }
        try {
            return MapLoader.load(new StringReader(text.toString()));
        } catch (MapIntegrityException e) {
            throw new IllegalStateException(
                    "el generador produjo un mapa que no carga: " + e.getMessage(), e);
        }
    }
}
