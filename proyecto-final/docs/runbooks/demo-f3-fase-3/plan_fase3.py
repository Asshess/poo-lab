#!/usr/bin/env python3
"""Plan de movimiento para el recorrido vivo de F3 fase 3 (guardias).

Lee la cuadrícula que imprime GenSpawns (# muro, + bloque, . piso, G casilla
de aparición de guardia; la línea "seed=..." se ignora y la línea "# core=..."
da Núcleo y spawns) y calcula, comprimidas en tramos rectos, las rutas del
DoD de fase 3 (PROMPT-F3 §Fase 3):

  1. PATH_ANA   — spawn de Ana → Núcleo: recoge cristales (el brillo amplía
                  la detección por glow del guardia) y pasa por la trampa.
  2. PATH_SOUTH — Núcleo → casilla de guardia: Ana baja a la zona sur donde
                  los guardias aparecen y patrullan.
  3. TRAP_CELL  — casilla de la trampa del Saboteador: una casilla de
                  PATH_ANA (cerca del Núcleo) donde Luis se para, activa la
                  habilidad (K) y deja la trampa en su propia casilla. Ana la
                  pisa al pasar → explosión determinista.
                  PATH_LUIS — spawn de Luis → TRAP_CELL. La casilla del muro
                  (TRAP_WALL) es la contigua en la dirección del último paso
                  de Luis: el plan la elige para NO caer sobre PATH_ANA ni
                  PATH_SOUTH (si cayera, el muro podría bloquear a Ana antes
                  de la trampa). Si ninguna candidata es segura, se marca
                  TRAP_RISKY y la trampa se coloca igual (el muro puede ser
                  rechazado por el servidor: comportamiento válido).

Uso: plan_fase3.py <cuadricula.txt>
Coordenadas: (col, fila), fila 0 arriba (como las imprime GenSpawns).
"""
import sys
from collections import deque

DIRS = {"up": (0, -1), "down": (0, 1), "left": (-1, 0), "right": (1, 0)}


def load(path):
    meta = {}
    grid = []
    with open(path) as fh:
        for line in fh:
            line = line.strip()
            # La línea de metadatos es «# core=… spawn1=…» (almohadilla +
            # espacio); las filas de la cuadrícula nunca llevan espacios y
            # pueden empezar por '#' (muros completos), así que el prefijo
            # con espacio las distingue.
            if line.startswith("# "):
                for tok in line[1:].split():
                    if "=" in tok:
                        k, v = tok.split("=", 1)
                        meta[k] = tuple(int(x) for x in v.split(","))
            elif line and set(line) <= set("#+.G") and len(line) > 10:
                grid.append(line)
    if not grid:
        sys.exit("FALLO: la cuadrícula no tiene filas válidas")
    return meta, grid


def floor(grid, col, row):
    return (0 <= row < len(grid) and 0 <= col < len(grid[row])
            and grid[row][col] in ".G")


def bfs(grid, start, goal):
    """Ruta más corta (4-direcciones) como lista de (col, fila), o None."""
    if not floor(grid, *goal):
        return None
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
            if floor(grid, *nxt) and nxt not in prev:
                prev[nxt] = cell
                queue.append(nxt)
    return None


def compress(path):
    """[(col,fila),...] → ['up:3', 'left:2', ...] (tramos rectos)."""
    segs = []
    for (c0, r0), (c1, r1) in zip(path, path[1:]):
        dc, dr = c1 - c0, r1 - r0
        d = ("right" if dc > 0 else "left" if dc < 0
             else "down" if dr > 0 else "up")
        if segs and segs[-1].split(":")[0] == d:
            head, n = segs[-1].split(":")
            segs[-1] = f"{head}:{int(n) + 1}"
        else:
            segs.append(f"{d}:1")
    return segs


def segs(path):
    return " ".join(compress(path))


def main():
    meta, grid = load(sys.argv[1])
    for key in ("core", "spawn1", "spawn2", "spawn3"):
        if key not in meta:
            sys.exit(f"FALLO: falta {key} en la línea de metadatos")
    core = meta["core"]
    spawn_ana, spawn_luis, spawn_sofi = meta["spawn1"], meta["spawn2"], meta["spawn3"]
    rows, cols = len(grid), len(grid[0])
    guards = [(c, r) for r, line in enumerate(grid)
              for c, ch in enumerate(line) if ch == "G"]

    # 1. Ana: spawn → Núcleo
    p_ana = bfs(grid, spawn_ana, core)
    if p_ana is None:
        sys.exit("FALLO: sin ruta spawn-Ana → Núcleo")

    # 2. Ana: Núcleo → primera casilla de guardia (zona sur)
    p_south = None
    if guards:
        p_south = bfs(grid, core, guards[0])
        if p_south is None:
            sys.exit("FALLO: la casilla de guardia no es alcanzable desde el Núcleo")

    # Casillas que Ana recorre (para no poner el muro encima)
    ana_cells = set(p_ana)
    if p_south:
        ana_cells |= set(p_south)

    # 3. Trampa: casilla de PATH_ANA cerca del Núcleo; el muro (casilla del
    # último paso de Luis + 1) no puede caer sobre la ruta de Ana. Se prefiere
    # la candidata con la casilla del muro más abierta (menos chokepoint: el
    # servidor aún puede rechazar el muro si cierra rutas de patrulla).
    candidates = [c for c in p_ana if c != spawn_ana and c != core]
    candidates.sort(key=lambda c: abs(c[0] - core[0]) + abs(c[1] - core[1]))
    best = None  # (abertura, C, W, p_luis)
    for cand in candidates:
        p_luis = bfs(grid, spawn_luis, cand)
        if p_luis is None or len(p_luis) < 2:
            continue
        dc = cand[0] - p_luis[-2][0]
        dr = cand[1] - p_luis[-2][1]
        wall = (cand[0] + dc, cand[1] + dr)
        if not floor(grid, *wall):
            continue  # muro rechazado automáticamente: sin riesgo pero sin muro
        if wall in ana_cells:
            continue  # el muro podría bloquear a Ana antes de la trampa
        opening = sum(1 for d in DIRS.values()
                      if floor(grid, wall[0] + d[0], wall[1] + d[1]))
        if best is None or opening > best[0]:
            best = (opening, cand, wall, p_luis)
    if best is None:
        sys.exit("FALLO: ninguna casilla de trampa segura en PATH_ANA")
    _, trap_cell, trap_wall, p_luis = best
    risky = "" if best[0] >= 2 else " TRAP_RISKY"

    print(f"COLS {cols}")
    print(f"ROWS {rows}")
    print(f"CORE {core[0]} {core[1]}")
    print(f"SPAWN1 {spawn_ana[0]} {spawn_ana[1]}")
    print(f"SPAWN2 {spawn_luis[0]} {spawn_luis[1]}")
    print(f"SPAWN3 {spawn_sofi[0]} {spawn_sofi[1]}")
    print("GUARD_CELLS " + " ".join(f"{c},{r}" for c, r in guards))
    print(f"PATH_ANA {segs(p_ana)}")
    if p_south:
        print(f"PATH_SOUTH {segs(p_south)}")
    print(f"TRAP_CELL {trap_cell[0]} {trap_cell[1]}")
    print(f"TRAP_WALL {trap_wall[0]} {trap_wall[1]}{risky}")
    # Casilla a la que Luis retrocede tras activar (penúltima de su ruta):
    # desde ahí su cámara sigue cubriendo la casilla del muro.
    print(f"LUIS_OFF {p_luis[-2][0]} {p_luis[-2][1]}")
    print(f"PATH_LUIS {segs(p_luis)}")


if __name__ == "__main__":
    main()