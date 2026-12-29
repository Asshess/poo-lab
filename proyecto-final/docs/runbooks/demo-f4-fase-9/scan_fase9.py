#!/usr/bin/env python3
"""Cuenta píxeles de un color objetivo en una captura (F4 fase 9, M6/M7).

Uso: scan_fase9.py <png> <barrel|sabueso> [tolerancia]

Colores de GameView.Palette (placeholders hasta el arte final):
    barrel  = #c2452d (194, 69, 45)  — barril explosivo (M6)
    sabueso = #c44dff (196, 77, 255) — sabueso (M7)

La tolerancia por canal (default 28) excluye los colores cercanos:
CRATE #7a5c3e, GUARD #ff4d5e, TRAP #ffc93d y BONUS_SUPERCHARGER
#ff7ad9 (ver docs/decisiones.md, fila F4 fase 9). Imprime el conteo.
"""
import sys

from PIL import Image

COLORES = {
    "barrel": (194, 69, 45),
    "sabueso": (196, 77, 255),
}


def main():
    if len(sys.argv) < 3:
        print("uso: scan_fase9.py <png> <barrel|sabueso> [tol]")
        sys.exit(2)
    png = sys.argv[1]
    nombre = sys.argv[2]
    tol = int(sys.argv[3]) if len(sys.argv) > 3 else 28
    if nombre not in COLORES:
        print("color desconocido: " + nombre)
        sys.exit(2)
    r, g, b = COLORES[nombre]
    im = Image.open(png).convert("RGB")
    px = im.load()
    n = 0
    for y in range(im.height):
        for x in range(im.width):
            pr, pg, pb = px[x, y]
            if abs(pr - r) <= tol and abs(pg - g) <= tol and abs(pb - b) <= tol:
                n += 1
    print(n)


if __name__ == "__main__":
    main()