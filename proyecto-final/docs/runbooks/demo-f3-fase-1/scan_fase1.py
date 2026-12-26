#!/usr/bin/env python3
"""Escáner de píxeles para el recorrido vivo de F3 fase 1 (cristales).

Uso (capturas de `import -window root` en Xvfb :95, 2400x520; ventanas
768x448 en x=0/768/1536, y=36):

    scan_fase1.py borders <png> <wx> <wy> <x0> <y0> <x1> <y1>
        Cuenta píxeles casi negros (r,g,b < 20) en la región: los bordes
        oscuros que el cliente dibuja alrededor de cada cristal (la casilla
        del Núcleo ya es color CRYSTAL y sin borde serían invisibles).
        Excluye el HUD pasando una región que no lo incluya.

    scan_fase1.py glow <png> <wx> <wy> <cx> <cy> <radio>
        Cuenta píxeles a distancia <= radio de (cx,cy) —coordenadas
        relativas a la ventana, origen arriba— que casen con el halo de
        brillo (RF-13): GLOW #a8f3ff al 35 % sobre FLOOR_A/B, es decir
        (79,114,133) con tolerancia ±18 por canal. WALL_TOP (#3d5474)
        queda fuera (canal g con diferencia 30).

    scan_fase1.py hero <png> <wx> <wy> <hex> <tol> <bandy> <bandhalf>
        ... (como centroid pero en una banda horizontal; imprime "count cx cy")

    scan_fase1.py centroid <png> <wx> <wy> <hex> <tol> <x0> <y0> <x1> <y1>
        Centroide de un color en una región (coords relativas a la ventana).
        Imprime "count cx cy" en píxeles de la ventana (0 0 0 si no hay).

Imprime un único número (o "count cx cy") para consumirlo desde bash.
"""
import sys

from PIL import Image

# Halo de brillo: 0.35*(168,243,255) + 0.65*(piso medio) ≈ (79,114,133).
GLOW_BLEND = (79, 114, 133)
GLOW_TOL = 18
NEAR_BLACK = 20


def load(png):
    im = Image.open(png).convert("RGB")
    return im, im.load()


def cmd_borders(args):
    png, wx, wy, x0, y0, x1, y1 = args[0], *map(int, args[1:7])
    im, px = load(png)
    count = 0
    for y in range(wy + y0, wy + y1):
        for x in range(wx + x0, wx + x1):
            r, g, b = px[x, y]
            if r < NEAR_BLACK and g < NEAR_BLACK and b < NEAR_BLACK:
                count += 1
    print(count)


def cmd_glow(args):
    # args = [png, wx, wy, cx, cy, radio]; cx cy vienen del centroide
    # (flotantes), por eso se parsean con int(float(...)).
    png, wx, wy = args[0], *map(int, args[1:3])
    cx, cy, radio = (int(float(v)) for v in args[3:6])
    im, px = load(png)
    count = 0
    r2 = radio * radio
    for y in range(max(0, cy - radio), min(im.height, cy + radio)):
        for x in range(max(0, cx - radio), min(im.width, cx + radio)):
            if (x - cx) ** 2 + (y - cy) ** 2 > r2:
                continue
            pr, pg, pb = px[wx + x, wy + y]
            if (abs(pr - GLOW_BLEND[0]) <= GLOW_TOL
                    and abs(pg - GLOW_BLEND[1]) <= GLOW_TOL
                    and abs(pb - GLOW_BLEND[2]) <= GLOW_TOL):
                count += 1
    print(count)


def cmd_hero(args):
    png = args[0]
    wx, wy = int(args[1]), int(args[2])
    hexcolor, tol, bandy, bandhalf = args[3], int(args[4]), int(args[5]), int(args[6])
    target = (int(hexcolor[0:2], 16), int(hexcolor[2:4], 16), int(hexcolor[4:6], 16))
    im, px = load(png)
    count = 0
    sx = sy = 0
    y_lo = max(0, bandy - bandhalf)
    y_hi = min(im.height, bandy + bandhalf)
    for y in range(y_lo, y_hi):
        for x in range(im.width):
            r, g, b = px[wx + x, wy + y]
            if (abs(r - target[0]) <= tol and abs(g - target[1]) <= tol
                    and abs(b - target[2]) <= tol):
                count += 1
                sx += x
                sy += y
    if count == 0:
        print("0 0 0")
    else:
        print(f"{count} {sx / count:.1f} {sy / count:.1f}")


def cmd_centroid(args):
    """Centroide de un color en una región (coordenadas relativas a la
    ventana). Sirve para medir el desplazamiento de Ana (TANK naranja)
    entre dos capturas con la cámara estática de Luis. Imprime
    "count cx cy" (cx cy en píxeles de la ventana, 0 0 0 si no hay píxeles)."""
    png, wx, wy = args[0], int(args[1]), int(args[2])
    hexcolor, tol = args[3], int(args[4])
    x0, y0, x1, y1 = map(int, args[5:9])
    target = (int(hexcolor[0:2], 16), int(hexcolor[2:4], 16), int(hexcolor[4:6], 16))
    im, px = load(png)
    count = sx = sy = 0
    for y in range(max(0, wy + y0), min(im.height, wy + y1)):
        for x in range(max(0, wx + x0), min(im.width, wx + x1)):
            r, g, b = px[x, y]
            if (abs(r - target[0]) <= tol and abs(g - target[1]) <= tol
                    and abs(b - target[2]) <= tol):
                count += 1
                sx += x - wx
                sy += y - wy
    if count == 0:
        print("0 0 0")
    else:
        print(f"{count} {sx / count:.1f} {sy / count:.1f}")


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        sys.exit(2)
    cmd = sys.argv[1]
    args = sys.argv[2:]
    if cmd == "borders":
        cmd_borders(args)
    elif cmd == "glow":
        cmd_glow(args)
    elif cmd == "hero":
        cmd_hero(args)
    elif cmd == "centroid":
        cmd_centroid(args)
    else:
        print(f"comando desconocido: {cmd}")
        sys.exit(2)


if __name__ == "__main__":
    main()
