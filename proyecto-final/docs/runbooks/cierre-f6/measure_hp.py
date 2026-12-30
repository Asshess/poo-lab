#!/usr/bin/env python3
"""Mide el ancho (px) de la barra de vida del HUD del cliente online.

OnlineView.hud() dibuja: fondo BLACK 160x8 en (8, hudY-12) con origen
abajo-izquierda (libGDX, ventana de 448 px de alto) y relleno
FLOOR_A #223047 si hp > maxHp/3, GUARD si hp <= maxHp/3. La barra ocupa
y_screen 20..28 y x_screen 8..168 (relativo a la ventana).

Cuenta los píxeles de relleno (tolerancia ±18 por canal) en las filas
centrales 21..26 y devuelve el ancho medio por fila (160 = barra llena).
Con el daño de este escenario (máx. 40 sobre 140 HP) el relleno nunca
cambia a GUARD, así que basta FLOOR_A.

Uso: measure_hp.py <png> <x_abs_de_la_ventana>
"""
import sys

from PIL import Image

FLOOR_A = (0x22, 0x30, 0x47)
TOL = 18
WINDOW_Y = 36          # las ventanas viven en y=36 en la captura de Xvfb


def main() -> None:
    path = sys.argv[1]
    win_x = int(sys.argv[2])
    im = Image.open(path).convert("RGB")
    px = im.load()
    total = 0
    rows = 0
    for y in range(WINDOW_Y + 21, WINDOW_Y + 27):
        n = 0
        for x in range(win_x + 8, win_x + 168):
            r, g, b = px[x, y]
            if (abs(r - FLOOR_A[0]) <= TOL
                    and abs(g - FLOOR_A[1]) <= TOL
                    and abs(b - FLOOR_A[2]) <= TOL):
                n += 1
        total += n
        rows += 1
    print(total // rows)


if __name__ == "__main__":
    main()