#!/usr/bin/env python3
"""
Prototipo del generador de mapas de Crystal Heist 2D (31 x 19).

NO es el generador final: es la ESPECIFICACION EJECUTABLE. Sirve para ajustar
estilos y reglas en segundos antes de portarlo a Java (ver 14-mapas-procedurales.md).
El generador Java no tiene que producir los mismos mapas, pero SI debe pasar las
mismas reglas.

Uso:
    python3 mapgen_prototype.py --seed 123 --style LABERINTO
    python3 mapgen_prototype.py --bench 300
"""
import argparse
import random
import statistics
import time
from collections import deque

W, H = 31, 19
CORE = (9, 15)
SPAWNS = {"a": (2, 15), "b": (9, 2), "c": (9, 28)}          # P1 arriba, P2 izq, P3 der
ZONES = {"1": [(0, 14), (0, 15), (0, 16)],
         "2": [(8, 0), (9, 0), (10, 0)],
         "3": [(8, 30), (9, 30), (10, 30)]}
SPAWN_ZONE = {"a": "1", "b": "2", "c": "3"}

# Cada estilo es solo un conjunto de parametros (patron Strategy / datos).
STYLES = {
    "LABERINTO": dict(walls=80, seg=(3, 6), blocks=46, barrier=0.7),
    "ABIERTO":   dict(walls=48, seg=(2, 4), blocks=56, barrier=0.5),
    "CRUCES":    dict(walls=64, seg=(2, 8), blocks=40, barrier=0.9),
}

# Tolerancias de justicia (en casillas)
T_SPAWN_CORE = 2      # diferencia maxima de distancia spawn -> nucleo entre jugadores
T_CORE_ZONE = 3       # diferencia maxima de distancia nucleo -> zona entre jugadores
FLOOR_RATIO = (0.55, 0.85)


def n4(r, c):
    return ((r + 1, c), (r - 1, c), (r, c + 1), (r, c - 1))


def is_floor(g, r, c):
    if not (0 <= r < H and 0 <= c < W):
        return False
    return g[r][c] not in "#+"


def mirror(r, c):
    return (r, W - 1 - c)


def base_grid():
    g = [["."] * W for _ in range(H)]
    for r in range(H):
        for c in range(W):
            if r in (0, H - 1) or c in (0, W - 1):
                g[r][c] = "#"
    for k, cells in ZONES.items():
        for r, c in cells:
            g[r][c] = k
    ring = [(7, c) for c in (11, 12, 13, 17, 18, 19)] + \
           [(11, c) for c in (11, 12, 13, 17, 18, 19)] + \
           [(8, 11), (10, 11), (8, 19), (10, 19)]
    for r, c in ring:
        g[r][c] = "#"
    return g


def protected_cells():
    p = set()
    for r in range(6, 13):                      # zona del nucleo
        for c in range(10, 21):
            p.add((r, c))
    for sr, sc in SPAWNS.values():              # radio 1 alrededor de cada spawn
        for dr in (-1, 0, 1):
            for dc in (-1, 0, 1):
                p.add((sr + dr, sc + dc))
    for r in (1, 2):                            # frente de la zona 1
        for c in range(13, 18):
            p.add((r, c))
    for r in range(7, 12):                      # frente de las zonas 2 y 3
        for c in (1, 2, 28, 29):
            p.add((r, c))
    return p


def can_close(g, r, c):
    """Cerrar (r,c) no desconecta a sus vecinos libres (prueba local conservadora)."""
    fl = [(nr, nc) for nr, nc in n4(r, c) if is_floor(g, nr, nc)]
    if len(fl) <= 1:
        return True
    win = set()
    for dr in (-1, 0, 1):
        for dc in (-1, 0, 1):
            if (dr, dc) == (0, 0):
                continue
            nr, nc = r + dr, c + dc
            if 0 <= nr < H and 0 <= nc < W and is_floor(g, nr, nc):
                win.add((nr, nc))
    seen = {fl[0]}
    q = deque([fl[0]])
    while q:
        cr, cc = q.popleft()
        for n in n4(cr, cc):
            if n in win and n not in seen:
                seen.add(n)
                q.append(n)
    return all(f in seen for f in fl)


def try_place(g, cells, ch, prot):
    """Coloca ch en cada celda y en su espejo. Devuelve cuantas puso, o -1 si falla (con rollback)."""
    placed = []
    for (r, c) in cells:
        for (rr, cc) in {(r, c), mirror(r, c)}:
            if (rr, cc) in prot or not (1 <= rr <= H - 2 and 1 <= cc <= W - 2):
                for (pr, pc) in placed:
                    g[pr][pc] = "."
                return -1
            if not is_floor(g, rr, cc):
                continue
            if not can_close(g, rr, cc):
                for (pr, pc) in placed:
                    g[pr][pc] = "."
                return -1
            g[rr][cc] = ch
            placed.append((rr, cc))
    return len(placed)


def fill_dead_ends(g, prot):
    changed = True
    while changed:
        changed = False
        for r in range(1, H - 1):
            for c in range(1, W - 1):
                if (r, c) in prot or not is_floor(g, r, c):
                    continue
                if sum(is_floor(g, *n) for n in n4(r, c)) <= 1:
                    g[r][c] = "#"
                    changed = True


def bfs(g, src, banned=None):
    dist = {src: 0}
    q = deque([src])
    while q:
        r, c = q.popleft()
        for n in n4(r, c):
            if n not in dist and is_floor(g, *n) and (banned is None or n != banned):
                dist[n] = dist[(r, c)] + 1
                q.append(n)
    return dist


def shortest_path(g, src, targets):
    prev = {src: None}
    q = deque([src])
    while q:
        cur = q.popleft()
        if cur in targets:
            path = []
            while cur is not None:
                path.append(cur)
                cur = prev[cur]
            return path[::-1]
        for n in n4(*cur):
            if n not in prev and is_floor(g, *n):
                prev[n] = cur
                q.append(n)
    return None


def build(rnd, style):
    st = STYLES[style]
    g = base_grid()
    prot = protected_cells()
    if rnd.random() < st["barrier"]:                       # barrera superior (equilibra a P1)
        rb, hl = rnd.randint(3, 5), rnd.randint(3, 9)
        try_place(g, [(rb, 15 - i) for i in range(hl + 1)], "#", prot)
    walls, attempts = 0, 0
    while walls < st["walls"] and attempts < 600:           # segmentos de muro
        attempts += 1
        L = rnd.randint(*st["seg"])
        r, c = rnd.randint(1, H - 2), rnd.randint(1, 15)
        if rnd.random() < 0.5:
            cells = [(r, c + i) for i in range(L) if c + i <= 15]
        else:
            cells = [(r + i, c) for i in range(L)]
        n = try_place(g, cells, "#", prot)
        if n > 0:
            walls += n
    fill_dead_ends(g, prot)
    cand = [(r, c) for r in range(1, H - 1) for c in range(1, 16)
            if is_floor(g, r, c) and (r, c) not in prot]
    rnd.shuffle(cand)
    blocks = 0
    for (r, c) in cand:                                     # bloques destructibles
        if blocks >= st["blocks"]:
            break
        n = try_place(g, [(r, c)], "+", prot)
        if n > 0:
            blocks += n
    return g, prot


def violations(g, prot):
    v = []
    floor = [(r, c) for r in range(H) for c in range(W) if is_floor(g, r, c)]
    dc = bfs(g, CORE)
    if len(dc) != len(floor):
        v.append("conectividad")
    ratio = len(floor) / (W * H)
    if not (FLOOR_RATIO[0] <= ratio <= FLOOR_RATIO[1]):
        v.append("densidad")
    dsc, dcz = {}, {}
    for k, s in SPAWNS.items():
        dsc[k] = bfs(g, s).get(CORE, 10 ** 9)
        dcz[k] = min(dc.get(z, 10 ** 9) for z in ZONES[SPAWN_ZONE[k]])
    if max(dsc.values()) - min(dsc.values()) > T_SPAWN_CORE:
        v.append("justicia spawn-nucleo")
    if max(dcz.values()) - min(dcz.values()) > T_CORE_ZONE:
        v.append("justicia nucleo-zona")
    for k, s in SPAWNS.items():                             # cuellos de botella unicos
        for src, dst in ((s, {CORE}), (CORE, set(ZONES[SPAWN_ZONE[k]]))):
            path = shortest_path(g, src, dst)
            if not path:
                v.append("sin ruta")
                continue
            for cell in path[1:-1]:
                if cell in prot:
                    continue
                if not any(d for d in [bfs(g, src, banned=cell)] if any(t in d for t in dst)):
                    v.append("cuello de botella")
                    break
    return sorted(set(v)), dsc, dcz


def guards(g, rnd):
    allcells = [(r, c) for r in range(12, H - 1) for c in range(1, 15) if is_floor(g, r, c)]
    ds = {k: bfs(g, s) for k, s in SPAWNS.items()}
    dcore = bfs(g, CORE)
    ok = [x for x in allcells
          if all(ds[k].get(x, 0) >= 9 for k in SPAWNS) and dcore.get(x, 0) >= 6]
    if not ok:
        return []
    r, c = rnd.choice(ok)
    return [(r, c), mirror(r, c)]


def generate_valid(seed, style, max_attempts=200):
    master = random.Random(seed)
    for attempt in range(1, max_attempts + 1):
        rnd = random.Random(master.getrandbits(48))
        g, prot = build(rnd, style)
        v, dsc, dcz = violations(g, prot)
        if v:
            continue
        gs = guards(g, rnd)
        if not gs:
            continue
        for k, (r, c) in SPAWNS.items():
            g[r][c] = k
        g[CORE[0]][CORE[1]] = "C"
        for (r, c) in gs:
            g[r][c] = "G"
        return g, attempt, dsc, dcz
    return None


def show(g):
    return "\n".join("".join(r) for r in g)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--seed", type=int, default=1)
    ap.add_argument("--style", default="LABERINTO", choices=list(STYLES))
    ap.add_argument("--bench", type=int, default=0, help="N semillas por estilo")
    a = ap.parse_args()
    if a.bench:
        for style in STYLES:
            ok, attempts, times, blocks, walls = 0, [], [], [], []
            for s in range(a.bench):
                t = time.perf_counter()
                res = generate_valid(s, style)
                times.append((time.perf_counter() - t) * 1000)
                if res:
                    ok += 1
                    g, att, _, _ = res
                    attempts.append(att)
                    flat = "".join("".join(r) for r in g)
                    blocks.append(flat.count("+"))
                    walls.append(flat.count("#"))
            print(f"{style:10} generados={ok}/{a.bench}  intentos medios={statistics.mean(attempts):.1f}"
                  f"  max={max(attempts)}  ms medio={statistics.mean(times):.0f}  ms max={max(times):.0f}"
                  f"  bloques={statistics.mean(blocks):.0f}  muros={statistics.mean(walls):.0f}")
        return
    res = generate_valid(a.seed, a.style)
    if not res:
        print("sin mapa valido (usar mapa de respaldo)")
        return
    g, att, dsc, dcz = res
    print(show(g))
    print(f"\nestilo={a.style} semilla={a.seed} intentos={att}")
    print("spawn->nucleo:", dsc, " nucleo->zona:", dcz)


if __name__ == "__main__":
    main()
