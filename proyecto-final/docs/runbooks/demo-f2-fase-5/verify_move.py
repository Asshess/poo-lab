#!/usr/bin/env python3
"""Pixel diff entre dos capturas para probar que un héroe se movió de verdad.

Uso:
    verify_move.py <antes.png> <despues.png> <indice_ventana 0|1|2> <min_px>

Cuenta píxeles cambiados (diferencia > 30 en algún canal) en la ventana
indicada: si el héroe que movimos es el local de esa ventana, la cámara
también se desplaza y cambian cientos o miles de píxeles.
Sale con código 0 si cambió al menos min_px; si no, rojo con el conteo.
"""
import sys

from PIL import Image

WINDOWS = [("Ana/Alojador", 0), ("Luis", 768), ("Sofi", 1536)]
WIN_W, WIN_H, TOP = 768, 448, 36
THRESHOLD = 30


def changed_pixels(before, after, wx):
    changed = 0
    for y in range(TOP, TOP + WIN_H):
        for x in range(wx, wx + WIN_W):
            r1, g1, b1 = before.getpixel((x, y))
            r2, g2, b2 = after.getpixel((x, y))
            if (abs(r1 - r2) > THRESHOLD or abs(g1 - g2) > THRESHOLD
                    or abs(b1 - b2) > THRESHOLD):
                changed += 1
    return changed


def main():
    before = Image.open(sys.argv[1]).convert("RGB")
    after = Image.open(sys.argv[2]).convert("RGB")
    index = int(sys.argv[3])
    min_px = int(sys.argv[4])
    name, wx = WINDOWS[index]
    changed = changed_pixels(before, after, wx)
    if changed >= min_px:
        print(f"OK: {name} — {changed} píxeles cambiados (min {min_px})")
    else:
        print(f"FALLO: {name} — {changed} píxeles cambiados (min {min_px})")
        sys.exit(1)


if __name__ == "__main__":
    main()
