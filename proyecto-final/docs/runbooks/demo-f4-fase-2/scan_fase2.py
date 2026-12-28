#!/usr/bin/env python3
"""Escáner de píxeles de los efectos de F4 fase 2 (PROMPT-F4 §7).

Capturas de `import -window root` en Xvfb :95 (1024x520); la ventana de
Ana es 768x448 en x=0, y=36. Las coordenadas son relativas a la ventana
(se les suma wx, wy).

Geometría (derivada del código, no inventada):
  - Mapa 31x19 casillas, TILE_SIZE=32 → mundo 992x608 px.
  - Viewport 768x448. La cámara (CameraController.follow) sigue a Ana pero
    se recorta (clamp) a los bordes del mundo. Ana (jugador 3) aparece en
    (28.5, 9.5) casillas (MapTemplate SPAWN_COLS/ROWS, fijo) → posición de
    pantalla DETERMINISTA: se calcula con `pos` abajo.
  - El HUD (nombre, barra de vida, cooldown, ping) vive ARRIBA: filas de
    pantalla y∈[0,55] (lo confirma el runbook DoD: «franja del HUD filas
    0-55»). La barra de vida queda en y∈[20,28], x∈[8,168].
  - La viñeta (MatchEffects.drawVignette) pinta 4 bordes de 44 px en GUARD
    (#ff4d5e) con alfa = alphaAt(hp)·(0.55+0.45·pulso). Se dibuja tras la
    niebla y ANTES del HUD (el HUD tapa el borde superior).

Comandos:

    scan_fase2.py pos <ax> <ay>
        Posición de pantalla (sx sy, relativas a la ventana) del héroe en
        (ax, ay) casillas, con la fórmula de cámara de OnlineView. Se usa
        para centrar los escaneos de número/destello sin assumptions.

    scan_fase2.py vignette <png> <wx> <wy>
        CUENTO DURO de la viñeta (A11): píxeles de los bordes izquierdo,
        derecho e inferior (se omite el superior: lo tapa el HUD) que casan
        con GUARD mezclado sobre la niebla oscura. Umbral: r∈[55,180],
        r>1.6g, r>1.3b, g<80 — excluye fondo/niebla (r<55), GUARD puro
        (r>180), crates (r/g<1.6), cian/naranja/púrpura (r>1.6g o r>180).
        Con Ana a vida crítica el pulso pico da r≈65 sobre la niebla; el
        umbral 55 cazа los pulsos medios-altos. Imprime un número.

    scan_fase2.py effects <png> <wx> <wy> <ax> <ay>
        MEJOR ESFUERZO de los efectos transitorios sobre Ana:
          num   = píxeles «blanco tenue neutral» (r>85,g>95,b>100,
                  spread<48) en TODO el recorrido del número (y∈[sy-56,
                  sy-12]: nace en sy-16 y sube a sy-56 en su vida de 0.9 s).
                  El nombre «Ana» NO contamina: se pinta en el color de la
                  clase (Tirador = cian, spread 185) y el filtro neutral lo
                  excluye; GLOW (chispas, spread 87) y cian (proyectiles /
                  cristales) también fuera. Solo casan los «-N» WHITE.
          flash = píxeles brillantes (r>150) en la caja del sprite (±10 px):
                  el destello S1 sube la r del sprite cian (70) hacia 232.
                  Las chispas de impacto (GLOW, r=168) también casan: ambas
                  son efecto de daño, pero no se separan (mejor esfuerzo).
        Imprime «num=N flash=M».

    scan_fase2.py trail <png> <wx> <wy> <hp> <maxhp>
        MEJOR ESFUERZO de la copia roja retrasada (S6): píxeles GUARD en la
        franja de la barra de vida (y∈[18,30]) a la DERECHA del borde de la
        barra principal (x = 8 + 160·hp/maxhp, +4 px de margen). Solo hay
        rojo ahí mientras la copia roja va retrasada (durante la ráfaga de
        daño); cuando alcanza, el conteo cae a 0. Imprime un número.
"""
import math
import sys

from PIL import Image

# Geometría del cliente (ver docstring).
TILE = 32
MAP_W, MAP_H = 31, 19          # MapTemplate.WIDTH/HEIGHT
WORLD_W, WORLD_H = MAP_W * TILE, MAP_H * TILE   # 992 x 608
VIEW_W, VIEW_H = 768, 448      # ventana de Ana
BORDER = 44                    # MatchEffects.VIGNETTE_BORDER_PX
HUD_Y1 = 56                    # el HUD (filas 0-55) se omite en la viñeta


def _clamp(v, lo, hi):
    return max(lo, min(hi, v))


def ana_screen(ax, ay):
    """Posición de pantalla (sx, sy) de Ana, fórmula de OnlineView.drawMatch.

    heroScreenX = ax·tile; heroScreenY = worldH − ay·tile (libGDX, y hacia
    arriba). La cámara la sigue con clamp al mundo. sx = lx; sy = 448 − ly
    (paso de libGDX y-abajo a pantalla y-arriba).
    """
    hsx = ax * TILE
    hsy = WORLD_H - ay * TILE
    cam_x = _clamp(hsx - VIEW_W / 2.0, 0.0, max(0.0, WORLD_W - VIEW_W))
    cam_y = _clamp(hsy - VIEW_H / 2.0, 0.0, max(0.0, WORLD_H - VIEW_H))
    lx = hsx - cam_x
    ly = hsy - cam_y
    return lx, VIEW_H - ly


def _is_vignette(rgb):
    r, g, b = rgb
    return (55 <= r <= 180) and (r > 1.6 * g) and (r > 1.3 * b) and (g < 80)


def _is_faint_white(rgb):
    r, g, b = rgb
    if not (r > 85 and g > 95 and b > 100):
        return False
    return (max(r, g, b) - min(r, g, b)) < 48


def _is_bright(rgb):
    return rgb[0] > 150


def _is_guard_red(rgb):
    r, g, b = rgb
    return r > 180 and g < 120 and b < 130


def _count(px, wx, wy, x0, y0, x1, y1, pred):
    n = 0
    for y in range(max(0, y0), min(VIEW_H, y1)):
        for x in range(max(0, x0), min(VIEW_W, x1)):
            if pred(px[x + wx, y + wy]):
                n += 1
    return n


def cmd_vignette(px, wx, wy):
    n = 0
    # Borde izquierdo: x∈[0,BORDER), por debajo del HUD.
    n += _count(px, wx, wy, 0, HUD_Y1, BORDER, VIEW_H, _is_vignette)
    # Borde derecho.
    n += _count(px, wx, wy, VIEW_W - BORDER, HUD_Y1, VIEW_W, VIEW_H, _is_vignette)
    # Borde inferior (sin HUD ahí).
    n += _count(px, wx, wy, 0, VIEW_H - BORDER, VIEW_W, VIEW_H, _is_vignette)
    return n


def cmd_effects(px, wx, wy, ax, ay):
    sx, sy = ana_screen(ax, ay)
    # Banda de números: TODO el recorrido del «-N» (nace en y≈sy-16 y sube
    # hasta y≈sy-56 en su vida de 0.9 s). El nombre «Ana» NO contamina: se
    # pinta en el color de la clase (Tirador = cian #46e0ff, spread 185) y el
    # filtro neutral (spread<48) lo excluye; las chispas de impacto son GLOW
    # (spread 87, excluidas) y los proyectiles/cristales cian (excluidos).
    # Solo casan los números WHITE (spread 23-37) con alfa ≳0.26 (r>85).
    num = _count(px, wx, wy,
                 int(sx) - 18, int(sy) - 56, int(sx) + 18, int(sy) - 12,
                 _is_faint_white)
    # Caja del destello: sprite de Ana (±10 px).
    flash = _count(px, wx, wy,
                   int(sx) - 10, int(sy) - 10, int(sx) + 10, int(sy) + 10,
                   _is_bright)
    return num, flash


def cmd_trail(px, wx, wy, hp, maxhp):
    edge = 8 + 160 * (hp / max(1, maxhp)) + 4
    return _count(px, wx, wy, int(edge), 18, 168, 30, _is_guard_red)


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(2)
    cmd = sys.argv[1]
    a = sys.argv[2:]
    if cmd == "pos":
        sx, sy = ana_screen(float(a[0]), float(a[1]))
        print(f"{sx:.1f} {sy:.1f}")
        return
    img = Image.open(a[0]).convert("RGB")
    wx, wy = int(a[1]), int(a[2])
    px = img.load()
    if cmd == "vignette":
        print(cmd_vignette(px, wx, wy))
    elif cmd == "effects":
        num, flash = cmd_effects(px, wx, wy, float(a[3]), float(a[4]))
        print(f"num={num} flash={flash}")
    elif cmd == "trail":
        print(cmd_trail(px, wx, wy, float(a[3]), float(a[4])))
    else:
        print(f"comando desconocido: {cmd}", file=sys.stderr)
        sys.exit(2)


if __name__ == "__main__":
    main()