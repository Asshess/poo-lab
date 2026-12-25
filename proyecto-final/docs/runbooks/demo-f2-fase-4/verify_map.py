#!/usr/bin/env python3
"""Pixel scan de la cuadrícula dibujada por las 3 ventanas (fase 4).

Compara lo que muestra cada ventana de la captura raíz de Xvfb (2400×520,
ventanas 768×448 en x=0/768/1536, y=36) contra la cuadrícula esperada del
generador (`GenMap`) para la semilla y el estilo anunciados en el lobby.

Uso:
    verify_map.py <captura-raiz.png> <cuadricula.txt>

La cámara de cada ventana sigue al héroe (que no se mueve en la prueba) y
se recorta a los bordes del mapa (992×608 lógicos con TILE_SIZE 32, vista
768×448): P1 en (15.5,2.5) → (112, 160); P2 en (2.5,9.5) → (0, 80);
P3 en (28.5,9.5) → (224, 80).
"""
import sys
from PIL import Image

TILE = 32
WIN_W, WIN_H = 768, 448
WINDOWS = [("Ana/P1", 0, 36, 112, 160), ("Luis/P2", 768, 36, 0, 80),
           ("Sofi/P3", 1536, 36, 224, 80)]

PALETTE = {
    "floor": [(0x22, 0x30, 0x47), (0x1c, 0x29, 0x40)],
    "wall": [(0x2c, 0x3e, 0x57), (0x3d, 0x54, 0x74)],
    "crate": [(0x7a, 0x5c, 0x3e)],
}
EXPECT = {"#": "wall", "+": "crate", ".": "floor"}


def classify(rgb):
    r, g, b = rgb
    for kind, colors in PALETTE.items():
        for cr, cg, cb in colors:
            if abs(r - cr) <= 6 and abs(g - cg) <= 6 and abs(b - cb) <= 6:
                return kind
    return None


def sample_tile(px, ox, oy, screen_x, screen_y):
    """Vota el tipo de casilla con 4 esquinas; devuelve tipo o None si todo es overlay."""
    votes = {}
    for dx, dy in ((5, 5), (26, 5), (5, 26), (26, 26), (16, 8), (16, 24)):
        kind = classify(px[ox + screen_x + dx, oy + screen_y + dy])
        if kind is not None:
            votes[kind] = votes.get(kind, 0) + 1
    if not votes:
        return None
    return max(votes, key=votes.get)


def main():
    png, grid_path = sys.argv[1], sys.argv[2]
    grid = [line.rstrip("\n") for line in open(grid_path) if line.strip()]
    rows, cols = len(grid), len(grid[0])
    im = Image.open(png).convert("RGB")
    px = im.load()
    total_ok = 0
    total_checked = 0
    for name, wx, wy, cam_x, cam_y in WINDOWS:
        ok = bad = skipped = 0
        bad_cells = []
        for row in range(rows):
            for col in range(cols):
                # GL dibuja con origen abajo (sy = worldH - (row+1)*tile - camY);
                # en la imagen (origen arriba) la casilla queda en
                # y = row*tile + camY - (worldH - viewH).
                sx = col * TILE - cam_x
                sy = row * TILE + cam_y - (rows * TILE - WIN_H)
                if sx < 0 or sx + TILE > WIN_W or sy < 0 or sy + TILE > WIN_H:
                    continue
                got = sample_tile(px, wx, wy, sx, sy)
                if got is None:
                    skipped += 1
                    continue
                want = EXPECT[grid[row][col]]
                if got == want:
                    ok += 1
                else:
                    bad += 1
                    if len(bad_cells) < 8:
                        bad_cells.append((col, row, got, want))
        total_ok += ok
        total_checked += ok + bad
        pct = 100.0 * ok / (ok + bad) if ok + bad else 0.0
        print(f"{name}: {ok}/{ok + bad} casillas coinciden ({pct:.1f} %), "
              f"no clasificadas={skipped}, discrepancias={bad_cells}")
    pct = 100.0 * total_ok / total_checked if total_checked else 0.0
    print(f"TOTAL: {total_ok}/{total_checked} ({pct:.2f} %)")
    # El HUD tapa unas pocas casillas arriba a la izquierda y los héroes
    # tapan su propia casilla; por eso se exige >= 96 % y se reporta el resto.
    if pct < 96.0:
        sys.exit(1)


if __name__ == "__main__":
    main()
