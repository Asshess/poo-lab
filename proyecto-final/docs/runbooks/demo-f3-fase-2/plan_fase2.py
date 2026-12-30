#!/usr/bin/env python3
"""Plan de movimiento para el recorrido vivo de F3 fase 2.

Lee la cuadrícula que imprime GenMap (# muro, + bloque destructible, . piso;
la primera línea "seed=..." se ignora) y calcula, comprimidas en tramos
rectos, las rutas del DoD de fase 2 (PROMPT-F3 §Fase 2):

  1. PATH_ANA    — spawn de Ana (15,2) → Núcleo (15,9): recoge cristales.
  2. SOFI_TARGET — casilla desde la que Sofi (SHOOTER) dispara a Ana: la
     primera de [(16,9),(17,9),(18,9),(19,9),(20,9)] que sea piso, alcanzable
     desde el spawn de Sofi (28,9) y con línea de visión libre al Núcleo
     (la fila 9 nunca tiene LOS desde el spawn: el generador siempre pone
     muros en cols 4-9 y 21-26, pero el interior del anillo está libre).
  3. PATH_SOFI   — spawn de Sofi → SOFI_TARGET.
  4. INVULN      — posición para probar la invulnerabilidad de respawn
     (RF-17) en vivo: primera casilla contigua al spawn de Ana (15,2) con
     LOS libre, alcanzable desde SOFI_TARGET; imprime también la dirección
     hacia la que mira (facing). Si no hay, INVULN_NONE.
  5. PATH_SOFI2  — SOFI_TARGET → INVULN.
  6. PATH_LUIS   — spawn de Luis (2,9) → Núcleo: recoge el derrame.
  7. DEPOT_CELL / PATH_DEPOT — Núcleo → zona de Luis (col 0, filas 8-10).

Uso: plan_fase2.py <cuadricula.txt>
Coordenadas: (col, fila), fila 0 arriba (como las imprime GenMap).
"""
import sys
from collections import deque

SPAWN_ANA = (15, 2)
SPAWN_LUIS = (2, 9)
SPAWN_SOFI = (28, 9)
CORE = (15, 9)
DIRS = {"up": (0, -1), "down": (0, 1), "left": (-1, 0), "right": (1, 0)}
# Candidatos de la posición de disparo a Ana (fila 9, este/interior del anillo)
SOFI_CANDS = [(16, 9), (17, 9), (18, 9), (19, 9), (20, 9)]
# Candidatos de la posición junto al spawn de Ana: (casilla, facing hacia Ana)
INVULN_CANDS = [((15, 3), "up"), ((15, 4), "up"), ((15, 5), "up"),
                ((16, 2), "left"), ((14, 2), "right")]
# Celdas de la zona de escape de Luis (MapTemplate.ZONES[1]: col 0, filas 8-10)
DEPOT_CANDS = [(0, 9), (0, 8), (0, 10)]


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


def floor(grid, col, row):
    return 0 <= row < len(grid) and 0 <= col < len(grid[row]) and grid[row][col] == "."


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


def los_row9(grid, col_a, col_b, row=9):
    """Línea de visión horizontal libre entre dos columnas (extremos fuera)."""
    lo, hi = sorted((col_a, col_b))
    return all(floor(grid, c, row) for c in range(lo + 1, hi))


def main():
    grid = load_grid(sys.argv[1])

    # 1. Ana: spawn → Núcleo
    p_ana = bfs(grid, SPAWN_ANA, CORE)
    if p_ana is None:
        sys.exit("FALLO: sin ruta spawn-Ana → Núcleo")

    # 2-3. Sofi: spawn → casilla con LOS al Núcleo
    sofi_target = None
    for cand in SOFI_CANDS:
        if floor(grid, *cand) and los_row9(grid, cand[0], CORE[0]) \
                and bfs(grid, SPAWN_SOFI, cand) is not None:
            sofi_target = cand
            break
    if sofi_target is None:
        sys.exit("FALLO: ninguna casilla de la fila 9 con LOS al Núcleo y "
                 "alcanzable desde el spawn de Sofi")
    p_sofi = bfs(grid, SPAWN_SOFI, sofi_target)

    # 4-5. Invulnerabilidad: casilla junto al spawn de Ana con LOS
    invuln = None
    for cand, facing in INVULN_CANDS:
        c, r = cand
        if not floor(grid, c, r) or bfs(grid, sofi_target, cand) is None:
            continue
        # LOS de la casilla al spawn de Ana (15,2)
        if c == 15:  # vertical: (15,3)..(15,r-1) deben ser piso
            ok = all(floor(grid, 15, rr) for rr in range(3, r))
        else:  # horizontal en fila 2: contigua al spawn
            ok = floor(grid, 15, 2)
        if ok:
            invuln = (cand, facing)
            break
    p_sofi2 = bfs(grid, sofi_target, invuln[0]) if invuln else None

    # 6. Luis: spawn → Núcleo (recoge el derrame)
    p_luis = bfs(grid, SPAWN_LUIS, CORE)
    if p_luis is None:
        sys.exit("FALLO: sin ruta spawn-Luis → Núcleo")

    # 7. Luis: Núcleo → su zona de escape
    depot = None
    for cand in DEPOT_CANDS:
        if bfs(grid, CORE, cand) is not None:
            depot = cand
            break
    if depot is None:
        sys.exit("FALLO: la zona de Luis no es alcanzable desde el Núcleo")
    p_depot = bfs(grid, CORE, depot)

    def segs(path):
        return " ".join(compress(path))

    print(f"SOFI_TARGET {sofi_target[0]} {sofi_target[1]}")
    if invuln:
        print(f"INVULN {invuln[0][0]} {invuln[0][1]} {invuln[1]}")
        print(f"PATH_SOFI2 {segs(p_sofi2)}")
    else:
        print("INVULN_NONE")
    print(f"DEPOT_CELL {depot[0]} {depot[1]}")
    print(f"PATH_ANA {segs(p_ana)}")
    print(f"PATH_SOFI {segs(p_sofi)}")
    print(f"PATH_LUIS {segs(p_luis)}")
    print(f"PATH_DEPOT {segs(p_depot)}")


if __name__ == "__main__":
    main()