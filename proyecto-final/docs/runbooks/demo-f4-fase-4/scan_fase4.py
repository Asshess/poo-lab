#!/usr/bin/env python3
"""Escáner de píxeles de F4 fase 4 (PROMPT-F4 §8): barras de volumen del menú
de ajustes (A4).

Capturas de `import -window root` en Xvfb :95 (1024x520); la ventana del
cliente es 768x448 en x=0, y=36. Las coordenadas de región son relativas a la
ventana (se les suma wx, wy).

Geometría (derivada del código, no inventada) — SettingsView.renderMenu:
  - h=448. Las tres filas de volumen empiezan en y_libGDX = h-96 = 352 y cada
    fila baja 34 px: master y=352, música y=318, SFX y=284.
  - Cada barra (drawVolumeRow): barX = 60+200 = 260, barY = y-11 (Y-up),
    BAR_WIDTH=220, BAR_HEIGHT=14 → la barra abarca Y-up [y-11, y+3].
    Convertido a y-desde-arriba de ventana (448 - Y-up):
      master  → y∈[93, 107]
      música  → y∈[127, 141]
      SFX     → y∈[161, 175]
    El relleno empieza en x=260 y mide 220*volumen/100. El marco es WALL_TOP
    (#3d5474, lum ~87) y el fondo BG (#0a0e14, lum ~15); el relleno es GLOW
    (#a8f3ff, lum ~222) si la fila está seleccionada o WHITE (#e8f4ff, lum
    ~243) si no. La luminancia > 180 separa el relleno de marco y fondo.
  - Con los defaults (master 0.8, música 0.55, SFX 0.9) el relleno total es
    ~2464+1694+2772 ≈ 6900 px; el umbral duro es conservador (≥3000) porque
    un audio.properties previo puede cambiar los volúmenes → mejor esfuerzo.

Comando (imprime una línea «clave= valor»):

    scan_fase4.py volumebars <png> <wx> <wy>
        A4: píxeles brillantes (luminancia > 180) en las tres regiones de
        barra. Imprime master= music= sfx= total=.
"""
import sys

from PIL import Image


def region(img, wx, wy, x0, y0, x1, y1):
    """Recorta la región [x0,x1)×[y0,y1) relativa a la ventana."""
    return img.crop((wx + x0, wy + y0, wx + x1, wy + y1))


def bright_count(reg, lum_min=180):
    """Píxeles con luminancia media ≥ lum_min (relleno de barra)."""
    n = 0
    for r, g, b in reg.getdata():
        if (r + g + b) / 3.0 >= lum_min:
            n += 1
    return n


# Regiones de las tres barras (y-desde-arriba de ventana), x∈[260, 480).
BARS = {
    "master": (260, 93, 480, 107),
    "music": (260, 127, 480, 141),
    "sfx": (260, 161, 480, 175),
}


def main():
    if len(sys.argv) < 4:
        print(__doc__)
        sys.exit(2)
    cmd, png, wx, wy = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
    img = Image.open(png).convert("RGB")

    if cmd == "volumebars":
        counts = {}
        for name, (x0, y0, x1, y1) in BARS.items():
            counts[name] = bright_count(region(img, wx, wy, x0, y0, x1, y1))
        total = sum(counts.values())
        print(f"master={counts['master']} music={counts['music']} "
              f"sfx={counts['sfx']} total={total}")
    else:
        print(f"comando desconocido: {cmd}", file=sys.stderr)
        sys.exit(2)


if __name__ == "__main__":
    main()