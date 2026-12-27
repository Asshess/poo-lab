package ve.ucab.crystalheist.guard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import ve.ucab.crystalheist.World;
import ve.ucab.crystalheist.map.WorldMap;
import ve.ucab.crystalheist.model.Vec2;

/**
 * Búsqueda de caminos A* sobre la retícula viva del {@link World} (05 §4):
 * 4 vecinos (N/S/E/O), heurística de Manhattan y casillas no transitables
 * donde {@code isWalkable} es falso (muros indestructibles, bloques
 * destructibles y muros artificiales del Saboteador).
 *
 * <p>Rendimiento (05 §4): las estructuras se <b>reutilizan entre llamadas</b>
 * para no generar basura —un {@code Node} por casilla, creado perezosamente
 * y repuesto en cada búsqueda— y el {@link PriorityQueue} se vacía y
 * rellena. El doc 05 sugiere {@code HashMap&lt;Cell, Node&gt;}; aquí el mapa
 * casilla→nodo es un arreglo indexado por {@code row * width + col} (la
 * misma reutilización, sin hashing). El {@link World} es de un solo hilo
 * (regla 2 de {@code AGENTS.md}), así que no hay estado compartido que
 * sincronizar; cada guardia tiene su propia instancia.</p>
 *
 * <p>El recálculo NO es responsabilidad de esta clase: el {@link Guard}
 * lo throttla (cada {@link ve.ucab.crystalheist.rules.GameConfig#GUARD_REPATH_SECONDS}
 * o al cambiar la casilla objetivo, 05 §4).</p>
 */
public final class PathFinder {

    /** Nodo reutilizable del A*: casilla, costos y enlace al padre. */
    private static final class Node {
        int col;
        int row;
        int g;
        int f;
        /** Costo heurístico almacenado (Manhattan a la meta de la búsqueda
         *  en curso); se fija al relajar para que el comparador no necesite
         *  conocer la meta. */
        int hCost;
        Node parent;
        boolean closed;
    }

    private static final Comparator<Node> BY_F_THEN_H =
            Comparator.comparingInt((Node n) -> n.f).thenComparingInt(n -> n.hCost);

    private final int width;
    private final Node[] nodesByCell;
    private final PriorityQueue<Node> open = new PriorityQueue<>(BY_F_THEN_H);

    /**
     * Crea un buscapaths para un mapa concreto (las dimensiones fijan el
     * arreglo de nodos reutilizables).
     *
     * @param map el mapa (solo para dimensiones; la transitabilidad se
     *            consulta en la retícula viva del {@link World} de cada
     *            llamada, para que los muros artificiales cuenten)
     */
    public PathFinder(WorldMap map) {
        this.width = map.width();
        this.nodesByCell = new Node[width * map.height()];
    }

    /**
     * Busca la ruta más corta de la casilla de origen a la de destino.
     *
     * @param world   el mundo (retícula viva: bloques rotos y muros
     *                artificiales ya aplicados)
     * @param fromCol columna de origen
     * @param fromRow fila de origen
     * @param toCol   columna de destino
     * @param toRow   fila de destino
     * @return la ruta como centros de casilla ({@code col + 0.5, row + 0.5})
     *         sin la casilla de origen e incluyendo la de destino; lista
     *         vacía si no hay camino, origen = destino o alguna casilla
     *         extrema no es transitable
     */
    public List<Vec2> findPath(World world, int fromCol, int fromRow, int toCol, int toRow) {
        // Lista local por llamada: devolver un campo mutable compartido
        // expondría la representación interna (SpotBugs EI_EXPOSE_REP) y la
        // siguiente búsqueda la vaciaría debajo del llamador. El arreglo de
        // nodos y la cola de prioridad sí se reutilizan (lo costoso); esta
        // lista es corta (la ruta) y se construye una por búsqueda.
        List<Vec2> result = new ArrayList<>();
        if (!world.isWalkable(fromCol, fromRow) || !world.isWalkable(toCol, toRow)) {
            return result;
        }
        if (fromCol == toCol && fromRow == toRow) {
            return result;
        }
        resetNodes();
        Node start = node(fromCol, fromRow);
        start.g = 0;
        start.hCost = Math.abs(fromCol - toCol) + Math.abs(fromRow - toRow);
        start.f = start.hCost;
        open.add(start);
        while (!open.isEmpty()) {
            Node current = open.poll();
            if (current.closed) {
                continue; // entrada obsoleta de una relajación previa
            }
            current.closed = true;
            if (current.col == toCol && current.row == toRow) {
                reconstruct(current, result);
                return result;
            }
            relax(world, current, current.col, current.row + 1, toCol, toRow);
            relax(world, current, current.col, current.row - 1, toCol, toRow);
            relax(world, current, current.col + 1, current.row, toCol, toRow);
            relax(world, current, current.col - 1, current.row, toCol, toRow);
        }
        return result; // vacío: no hay camino
    }

    /**
     * @return true si las dos casillas están conectadas por casillas
     *         pisables en la retícula viva (misma casilla → conectadas).
     *         Lo usa la validación del muro artificial (tarea 3.9) y las
     *         rutas de patrulla.
     */
    public boolean isConnected(World world, int fromCol, int fromRow, int toCol, int toRow) {
        if (fromCol == toCol && fromRow == toRow) {
            return world.isWalkable(fromCol, fromRow);
        }
        return !findPath(world, fromCol, fromRow, toCol, toRow).isEmpty();
    }

    /** Explora un vecino: si es transitable y mejora su costo, se relaja. */
    private void relax(World world, Node from, int col, int row, int toCol, int toRow) {
        if (!world.isWalkable(col, row)) {
            return;
        }
        Node neighbor = node(col, row);
        if (neighbor.closed) {
            return;
        }
        int tentativeG = from.g + 1;
        if (tentativeG < neighbor.g) {
            neighbor.g = tentativeG;
            neighbor.hCost = Math.abs(col - toCol) + Math.abs(row - toRow);
            neighbor.f = tentativeG + neighbor.hCost;
            neighbor.parent = from;
            open.add(neighbor); // borrado perezoso: el closed lo descarta luego
        }
    }

    /** Despeja los nodos reutilizados de la búsqueda anterior. */
    private void resetNodes() {
        for (Node node : nodesByCell) {
            if (node != null) {
                node.g = Integer.MAX_VALUE;
                node.parent = null;
                node.closed = false;
            }
        }
        open.clear();
    }

    /** Devuelve (creando si hace falta) el nodo reutilizable de una casilla. */
    private Node node(int col, int row) {
        int index = row * width + col;
        Node node = nodesByCell[index];
        if (node == null) {
            node = new Node();
            node.col = col;
            node.row = row;
            node.g = Integer.MAX_VALUE;
            nodesByCell[index] = node;
        }
        return node;
    }

    /** Reconstruye la ruta siguiendo los padres, del destino al origen. */
    private void reconstruct(Node goal, List<Vec2> result) {
        // Se dimensiona con un conteo previo para no generar un arreglo
        // intermedio de tamaño dinámico.
        int length = 0;
        for (Node n = goal; n.parent != null; n = n.parent) {
            length++;
        }
        Node[] chain = new Node[length];
        Node n = goal;
        for (int i = length - 1; i >= 0; i--) {
            chain[i] = n;
            n = n.parent;
        }
        for (Node cell : chain) {
            result.add(new Vec2(cell.col + 0.5f, cell.row + 0.5f));
        }
    }
}