#!/usr/bin/env python3
"""Localiza heroes por color: centroide (px) por clase.
Uso: locate_heroes.py <png> [ymin] [ymax] [xmin] [xmax]
"""
import sys
from PIL import Image


def match(c, name):
    r, g, b = c[0], c[1], c[2]
    if name == "shooter":
        return r < 150 and g > 170 and b > 200 and (b - r) > 70
    if name == "tank":
        return r > 200 and 110 < g < 200 and b < 120
    if name == "saboteur":
        return 130 < r < 215 and 80 < g < 160 and b > 210
    if name == "guard":
        return r > 210 and g < 115 and b < 125
    return False


def main():
    path = sys.argv[1]
    ymin = int(sys.argv[2]) if len(sys.argv) > 2 else 0
    ymax = int(sys.argv[3]) if len(sys.argv) > 3 else 10**9
    xmin = int(sys.argv[4]) if len(sys.argv) > 4 else 0
    xmax = int(sys.argv[5]) if len(sys.argv) > 5 else 10**9
    im = Image.open(path).convert("RGB")
    W, H = im.size
    px = im.load()
    for name in ("shooter", "tank", "saboteur", "guard"):
        sx = sy = n = 0
        minx = miny = 10**9
        maxx = maxy = -1
        for y in range(max(0, ymin), min(H, ymax)):
            for x in range(max(0, xmin), min(W, xmax)):
                if match(px[x, y], name):
                    sx += x
                    sy += y
                    n += 1
                    minx = min(minx, x)
                    maxx = max(maxx, x)
                    miny = min(miny, y)
                    maxy = max(maxy, y)
        if n >= 8:
            print(f"  {name:9s} n={n:4d} centroide=({sx//n},{sy//n}) "
                  f"bbox=x[{minx}-{maxx}] y[{miny}-{maxy}]")
        else:
            print(f"  {name:9s} (no detectado, n={n})")


if __name__ == "__main__":
    main()
