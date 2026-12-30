#!/usr/bin/env python3
"""Escáner de píxeles para el recorrido vivo de F3 fase 5 (banner + ganador).

Capturas de `import -window root` en Xvfb :95 (1024x520); la ventana de
Ana es 768x448 en x=0, y=36. Las coordenadas son relativas a la ventana
(se les suma wx, wy):

    scan_fase5.py count <png> <wx> <wy> <hex> <tol> <x0> <y0> <x1> <y1>
        Cuenta píxeles de la región que casan con <hex> (RGB) dentro de
        ±tol por canal. Imprime un único número.

    scan_fase5.py mean <png> <wx> <wy> <x0> <y0> <x1> <y1>
        Brillo medio (0-255) de la región: el overlay negro al 0.75 de la
        pantalla de ganador la oscurece al ~25 % de lo que había en
        partida. Imprime un número con un decimal.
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
        total = 0
        n = 0
        for y in range(max(0, y0 + wy), min(img.height, y1 + wy)):
            for x in range(max(0, x0 + wx), min(img.width, x1 + wx)):
                r, g, b = px[x, y]
                total += (r + g + b) // 3
                n += 1
        print(f"{total / n:.1f}" if n else "0.0")
    else:
        print(f"comando desconocido: {cmd}")
        sys.exit(2)


if __name__ == "__main__":
    main()