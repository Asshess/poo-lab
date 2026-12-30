#!/usr/bin/env python3
"""Busca componentes conexas de un color de clase en una captura.

Uso: find_blobs.py <png> <color> [min_px]
Colores: shooter | tank | saboteur | guard | white | glow
Devuelve cada componente >= min_px: bbox + centroide.
"""
import sys
from collections import deque
from PIL import Image

COLORS = {
    "shooter": (0x46, 0xe0, 0xff),
    "tank": (0xff, 0x9a, 0x3d),
    "saboteur": (0xb0, 0x7c, 0xff),
    "guard": (0xff, 0x4d, 0x5e),
    "white": (0xe8, 0xf4, 0xff),
    "glow": (0xa8, 0xf3, 0xff),
    "crystal": (0x46, 0xe0, 0xff),
    "wall_top": (0x3d, 0x54, 0x74),
}


def main():
    path = sys.argv[1]
    cname = sys.argv[2]
    min_px = int(sys.argv[3]) if len(sys.argv) > 3 else 50
    r, g, b = COLORS[cname]
    im = Image.open(path).convert("RGB")
    W, H = im.size
    px = im.load()
    seen = [[False] * W for _ in range(H)]
    blobs = []
    for y in range(H):
        for x in range(W):
            if seen[y][x]:
                continue
            pr, pg, pb = px[x, y]
            if not (abs(pr - r) < 40 and abs(pg - g) < 40 and abs(pb - b) < 40):
                continue
            q = deque([(x, y)])
            seen[y][x] = True
            n = 0
            sx = sy = 0
            x0 = x1 = x
            y0 = y1 = y
            while q:
                cx, cy = q.popleft()
                n += 1
                sx += cx
                sy += cy
                x0 = min(x0, cx)
                x1 = max(x1, cx)
                y0 = min(y0, cy)
                y1 = max(y1, cy)
                for nx, ny in ((cx + 1, cy), (cx - 1, cy), (cx, cy + 1), (cx, cy - 1)):
                    if 0 <= nx < W and 0 <= ny < H and not seen[ny][nx]:
                        pr2, pg2, pb2 = px[nx, ny]
                        if (abs(pr2 - r) < 40 and abs(pg2 - g) < 40 and abs(pb2 - b) < 40):
                            seen[ny][nx] = True
                            q.append((nx, ny))
            if n >= min_px:
                blobs.append((n, sx // n, sy // n, x0, x1, y0, y1))
    blobs.sort(reverse=True)
    if not blobs:
        print(f"  {cname}: sin componentes >= {min_px}px")
    for n, cx, cy, x0, x1, y0, y1 in blobs:
        print(f"  {cname}: n={n:4d} centro=({cx},{cy}) bbox=x[{x0}-{x1}] y[{y0}-{y1}]")


if __name__ == "__main__":
    main()
