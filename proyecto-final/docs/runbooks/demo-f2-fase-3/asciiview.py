#!/usr/bin/env python3
"""Render ASCII de un PNG (brillo -> bloques). Uso: asciiview.py <png> [cols]"""
import sys
from PIL import Image

SCALE = " .:-=+*#%@"


def main():
    path = sys.argv[1]
    cols = int(sys.argv[2]) if len(sys.argv) > 2 else 100
    im = Image.open(path).convert("L")
    W, H = im.size
    rows = max(1, int(H / (W / cols) / 2.0))
    im = im.resize((cols, rows))
    px = im.load()
    out = []
    for y in range(rows):
        out.append("".join(SCALE[min(len(SCALE) - 1, px[x, y] * len(SCALE) // 256)]
                           for x in range(cols)))
    print(f"({W}x{H} -> {cols}x{rows}) {path}")
    print("\n".join(out))


if __name__ == "__main__":
    main()
