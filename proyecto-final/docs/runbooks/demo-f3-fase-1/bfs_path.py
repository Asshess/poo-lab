#!/usr/bin/env python3
"""Plan de movimiento para el recorrido vivo de F3 fase 1.

Lee la cuadrícula que imprime GenMap (# muro, + bloque destructible, . piso;
la primera línea "seed=..." se ignora) y calcula:

  1. PATH <dir> <celdas> ...  — ruta BFS del spawn de Ana (col 15, fila 2)
     al Núcleo (col 15, fila 9), comprimida en tramos rectos. '#' y '+' se
     tratan como infranqueables (los bloques caen con disparos, pero el
     recorrido no depende de combatir).
  2. MEASURE <dir> <celdas>   — el tramo recto caminable MÁS LARGO desde la
     casilla del Núcleo (mínimo pedido: 4 celdas), para la medición de
     velocidad con y sin botín. Se prefiere el que deja holgura para un
     sostén de 1.0 s a 3.4 celdas/s (~3.4 celdas de avance).

Uso: bfs_path.py <cuadricula.txt>   →  una línea PATH y una línea MEASURE.
Coordenadas de cuadrícula: fila 0 arriba (como las imprime GenMap).
"""
import sys
from collections import deque

SPAWN = (15, 2)   # (col, fila) del jugador 1 (MapTemplate.SPAWN_COLS/ROWS)
CORE = (15, 9)    # MapTemplate.CORE_COL/CORE_ROW (fijos en el generador)
DIRS = {"up": (0, -1), "down": (0, 1), "left": (-1, 0), "right": (1, 0)}


def load_grid(path):
    grid = []
    with open(path) as fh:
        for line in fh:
            line = line.strip()
            if line and set(line) <= set("#+.") and len(line) > 10:
                grid.append(line)
    if not grid:
        sys.exit("FALLO: la cuadrícula no tiene filas válidas")
    return grid


def walkable(grid, col, row):
    return 0 <= row < len(grid) and 0 <= col < len(grid[row]) and grid[row][col] == "."


def bfs(grid, start, goal):
    """Ruta más corta (4-direcciones) como lista de (col, fila), o None."""
    prev = {start: None}
    queue = deque([start])
    while queue:
        cell = queue.popleft()
        if cell == goal:
            path = []
            while cell is not None:
                path.append(cell)
                cell = prev[cell]
            return path[::-1]
        for dc, dr in DIRS.values():
            nxt = (cell[0] + dc, cell[1] + dr)
            if walkable(grid, *nxt) and nxt not in prev:
                prev[nxt] = cell
                queue.append(nxt)
    return None


def compress(path):
    """Comprime la ruta en tramos rectos: [(dir, celdas), ...]."""
    segs = []
    for i in range(1, len(path)):
        dc = path[i][0] - path[i - 1][0]
        dr = path[i][1] - path[i - 1][1]
        direction = next(n for n, (a, b) in DIRS.items() if (a, b) == (dc, dr))
        if segs and segs[-1][0] == direction:
            segs[-1][1] += 1
        else:
            segs.append([direction, 1])
    return [(d, n) for d, n in segs]


def in_view(col, row):
    """La ventana de Luis muestra columnas 0..24 y filas 2..16; el cuadrado
    del héroe (19 px) debe caber entero: columnas 1..23, filas 3..15."""
    return 1 <= col <= 23 and 3 <= row <= 15


def in_view_loose(col, row):
    """Vista de la cámara de Luis (columnas 0..24, filas 2..16): el cuadrado
    puede quedar recortado en un borde, pero el centroide naranja sigue
    siendo medible (sirve para la medición base en mapas cuyos tramos
    tempranos quedan en la fila 2)."""
    return 0 <= col <= 24 and 2 <= row <= 16


def measure_segment(grid):
    """Tramo recto más largo desde el Núcleo dentro de la vista de Luis."""
    best = ("right", 0)
    for name, (dc, dr) in DIRS.items():
        run = 0
        col, row = CORE
        while walkable(grid, col + dc, row + dr) and in_view(col + dc, row + dr):
            run += 1
            col += dc
            row += dr
        if run > best[1]:
            best = (name, run)
    return best


def base_segment(segs):
    """Tramo del PATH adecuado como medición base (sin botín), en ruta.
    Ana no debe estar junto al Núcleo cuando nazca el cristal de T0+6 (los
    cristales solo nacen ahí), así que se excluye el último tramo.

    Criterios EN CASCADA para no fallar en mapas cuyos tramos tempranos
    sean cortos o queden en el borde de la vista de Luis:
      1. >= 4 celdas, no último, dentro de la vista estricta (cuadrado
         entero: columnas 1..23, filas 3..15).
      2. >= 4 celdas, no último, dentro de la vista de cámara (columnas
         0..24, filas 2..16; el cuadrado puede ir recortado).
      3. >= 3 celdas, no último, vista de cámara.
      4. >= 2 celdas, no último, vista de cámara.
      5. último recurso: el tramo más largo que no sea el último.
    Devuelve (índice, dirección, celdas) o None si el PATH tiene un solo
    tramo."""
    # Celda inicial de cada tramo (acumulada desde el spawn).
    starts = []
    col, row = SPAWN
    for direction, cells in segs:
        starts.append((col, row))
        dc, dr = DIRS[direction]
        col += dc * cells
        row += dr * cells

    def run_in_view(idx, view):
        direction, cells = segs[idx]
        dc, dr = DIRS[direction]
        col, row = starts[idx]
        for _ in range(cells):
            col += dc
            row += dr
            if not view(col, row):
                return False
        return True

    for min_cells, view in ((4, in_view), (4, in_view_loose),
                            (3, in_view_loose), (2, in_view_loose)):
        for idx in range(len(segs) - 1):        # excluye el último tramo
            if segs[idx][1] >= min_cells and run_in_view(idx, view):
                return idx, segs[idx][0], segs[idx][1]
    # Último recurso: el tramo más largo que no sea el último.
    best = None
    for idx in range(len(segs) - 1):
        if best is None or segs[idx][1] > segs[best][1]:
            best = idx
    if best is None:
        return None
    return best, segs[best][0], segs[best][1]


def main():
    grid = load_grid(sys.argv[1])
    path = bfs(grid, SPAWN, CORE)
    if path is None:
        sys.exit("FALLO: no hay ruta caminable del spawn de Ana al Núcleo")
    segs = compress(path)
    print("PATH " + " ".join(f"{d}:{n}" for d, n in segs))
    direction, run = measure_segment(grid)
    if run < 5:
        sys.exit(f"FALLO: tramo de medición desde el Núcleo < 5 celdas ({run})")
    print(f"MEASURE {direction} {run}")
    base = base_segment(segs)
    if base is None:
        sys.exit("FALLO: ningún tramo del PATH sirve como medición base")
    print(f"BASE {base[0]} {base[1]} {base[2]}")


if __name__ == "__main__":
    main()