#!/usr/bin/env python3
"""Escáner de píxeles para el recorrido vivo de F3 fase 6 (niebla + HUD).

Capturas de `import -window root` en Xvfb :95 (1024x520); la ventana de
Ana es 768x448 en x=0, y=36. Las coordenadas son relativas a la ventana
(se les suma wx, wy):

    scan_fase6.py count <png> <wx> <wy> <hex> <tol> <x0> <y0> <x1> <y1>
        Cuenta píxeles de la región que casan con <hex> (RGB) dentro de
        ±tol por canal. Imprime un único número.

    scan_fase6.py mean <png> <wx> <wy> <x0> <y0> <x1> <y1>
        Brillo medio (0-255) de la región. Imprime un número con un
        decimal.

    scan_fase6.py grid <png> <wx> <wy> <x0> <y0> <x1> <y1> <cols> <rows>
        Divide la región en cols×rows celdas y de cada una calcula su
        brillo medio; imprime «max min ratio» (ratio = max/min). Es la
        métrica de la niebla de guerra: sin niebla la rejilla es plana
        (ratio ~1.3-1.6, medido sobre la captura de fase 5), con niebla
        las celdas cercanas al héroe quedan claras y las lejanas a ~20 %
        de su brillo (ratio > 3).
"""
import sys

from PIL import Image


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(2)
    cmd = sys.argv[1]
    a = sys.argv[2:]
    img = Image.open(a[0]).convert("RGB")
    wx, wy = int(a[1]), int(a[2])
    px = img.load()

    def region_mean(x0, y0, x1, y1):
        # el modo grid pasa bordes flotantes: se truncan a píxel
        x0, y0, x1, y1 = int(x0), int(y0), int(x1), int(y1)
        total = n = 0
        for y in range(max(0, y0 + wy), min(img.height, y1 + wy)):
            for x in range(max(0, x0 + wx), min(img.width, x1 + wx)):
                r, g, b = px[x, y]
                total += (r + g + b) // 3
                n += 1
        return total / n if n else 0.0

    if cmd == "count":
        hexv, tol = a[3], int(a[4])
        x0, y0, x1, y1 = (int(v) for v in a[5:9])
        r0, g0, b0 = (int(hexv[i:i + 2], 16) for i in (0, 2, 4))
        n = 0
        for y in range(max(0, y0 + wy), min(img.height, y1 + wy)):
            for x in range(max(0, x0 + wx), min(img.width, x1 + wx)):
                r, g, b = px[x, y]
                if abs(r - r0) <= tol and abs(g - g0) <= tol and abs(b - b0) <= tol:
                    n += 1
        print(n)
    elif cmd == "mean":
        x0, y0, x1, y1 = (int(v) for v in a[3:7])
        print(f"{region_mean(x0, y0, x1, y1):.1f}")
    elif cmd == "grid":
        x0, y0, x1, y1 = (int(v) for v in a[3:7])
        cols, rows = int(a[7]), int(a[8])
        cw = (x1 - x0) / cols
        ch = (y1 - y0) / rows
        means = [region_mean(x0 + ci * cw, y0 + ri * ch,
                             x0 + (ci + 1) * cw, y0 + (ri + 1) * ch)
                 for ri in range(rows) for ci in range(cols)]
        mx, mn = max(means), min(means)
        ratio = mx / mn if mn > 0 else float("inf")
        print(f"{mx:.1f} {mn:.1f} {ratio:.2f}")
    else:
        print(f"comando desconocido: {cmd}")
        sys.exit(2)


if __name__ == "__main__":
    main()