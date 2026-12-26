#!/usr/bin/env python3
"""Cuenta píxeles casi blancos (r,g,b > 230) en el área de mundo de una ventana.

Sirve para confirmar un proyectil en vuelo (blanco 6x6, fase 3 DoD (5)):
el tile del mundo es oscuro (FLOOR_A/B, muros, crates) y el HUD vive
arriba (y_screen < 30), así que el blanco casi solo es el proyectil.
Informativo: si la captura se desfasa del vuelo (~1,3 s de traverse),
el conteo sale bajo y no invalida la evidencia (la barra de vida sí).

Uso: white_pixels.py <png> <x_abs_de_la_ventana>
"""
import sys

from PIL import Image

WINDOW_Y = 36
WINDOW_H = 448


def main() -> None:
    path = sys.argv[1]
    win_x = int(sys.argv[2])
    im = Image.open(path).convert("RGB")
    px = im.load()
    w, h = im.size
    n = 0
    for y in range(WINDOW_Y + 30, WINDOW_Y + WINDOW_H):
        for x in range(win_x + 2, min(w, win_x + 766)):
            r, g, b = px[x, y]
            if r > 230 and g > 230 and b > 230:
                n += 1
    print(n)


if __name__ == "__main__":
    main()