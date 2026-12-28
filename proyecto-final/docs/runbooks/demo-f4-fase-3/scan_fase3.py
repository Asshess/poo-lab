#!/usr/bin/env python3
"""Escáner de píxeles de F4 fase 3 (PROMPT-F4 §8): niebla con luces (A1),
minimapa (A2) y flecha de zona (A3).

Capturas de `import -window root` en Xvfb :95 (1024x520); la ventana del
cliente es 768x448 en x=0, y=36. Las coordenadas de región son relativas a
la ventana (se les suma wx, wy).

Geometría (derivada del código, no inventada) — modo SOLO, mapa fijo
vault01 (31x19, TILE_SIZE=32 → mundo 992x608), viewport 768x448, héroe
Tirador (4.5 casillas/s) en el spawn P1 (15.5, 1.5) tras confirmar la
selección de clase con J:

  - Cámara (CameraController.follow, clamp al mundo): en el spawn
    camX = clamp(15.5*32-384, 0, 224) = 112, camY = clamp(560-224, 0, 160)
    = 160. Mundo→pantalla: sx = col*32 - camX, sy(Y-up) = 608-(row+1)*32
    - camY; imagen (desde arriba): iy = 448 - sy.
  - Núcleo (15, 9): celda en imagen x∈[368,400], y∈[288,320]. A 8 casillas
    del spawn la rampa base le da alfa 0.4, pero el agujero de luz del
    Núcleo (radio 2.25-3.75 con seno) deja el centro en alfa 0: celda cian
    pura #46e0ff. Sin luz el cian quedaría en (42,134,153) — fuera de
    tolerancia: el conteo discrimina luz cableada vs no cableada.
  - Zona 1 (filas 0, cols 14-16): en imagen x∈[336,432], y∈[0,32], color
    ZONE #2c4a5e plano (la niebla no la toca: d<6 del héroe → alfa 0). En
    el spawn la zona SE VE (⇒ la flecha A3 no debe dibujarse: objetivo en
    pantalla). Tras el maniobra anclada el héroe baja a fila ~9.7 (camY
    ~74) y la zona queda fuera (y de pantalla 518 > 448): el conteo cae a
    ~0 y la flecha aparece en el borde superior.
  - Minimapa (Minimap): cuadro 150 px de ancho, margen 10, esquina
    inferior derecha, Y-up anclado desde abajo: bx=608, by=10,
    boxH=150*19/31≈91.9 → imagen x∈[608,758], y∈[346,438]. Borde blanco
    de 2 px; punto propio (blanco, 5.2 px) en el spawn en imagen
    (683, 353); punto del Núcleo (GLOW #a8f3ff, 6 px) en (683, 392).
  - Flecha A3 (EdgeArrow, margen 28): tras la maniobra el héroe baja a
    fila ~9.7 y la zona (fila 0) queda fuera por el borde superior; la
    colocación cae en el borde superior entre x≈320 y x≈430 según la
    columna final del héroe (el tramo D es el único por tiempo). Banda de
    escaneo ancha x∈[300,470], y∈[6,44]: ahí no hay nada más blanco tras
    la maniobra (el HUD termina ~210, el nombre sigue al héroe en el
    centro de la pantalla).

Comandos (imprimen una línea «clave= valor»):

    scan_fase3.py gradient <png> <wx> <wy>
        A1 gradiente: luminancia media de la caja central (alrededor del
        héroe, niebla alfa 0) vs las dos esquinas lejanas limpias
        (arriba-derecha y abajo-izquierda; arriba-izquierda tiene el HUD y
        abajo-derecha el minimapa). Imprime center= far= ratio=.

    scan_fase3.py core <png> <wx> <wy>
        A1 luz del Núcleo: píxeles cian puro (±35 de #46e0ff) en la celda
        del Núcleo. Umbral duro: ≥700 con la luz cableada, 0 sin ella.

    scan_fase3.py minimap <png> <wx> <wy>
        A2: borde= (px blancos ±25 en las 4 bandas del cuadro),
        self= (px blancos en la caja del punto propio),
        glow= (px GLOW ±30 en la caja del punto del Núcleo).

    scan_fase3.py zone <png> <wx> <wy>
        A3 precondition: píxeles ZONE exactos (±3 de #2c4a5e) en la región
        de la zona 1. La zona se pinta opaca y sin niebla (d<6 del héroe),
        así que en el spawn da ~3000 px (⇒ la flecha no debe dibujarse:
        objetivo en pantalla). ±3 es justo: el borde de muro con niebla
        tenue (WALL_TOP #3d5474 a alfa ~0.19) casa con la zona a ±18 pero
        nunca a ±3. Tras la maniobra ≤50 (fuera de pantalla).

    scan_fase3.py arrow <png> <wx> <wy>
        A3: píxeles blancos (±45) en la banda del borde superior donde se
        coloca la flecha. Tras la maniobra ≥40 (triángulo de ~150 px al
        90 % de alfa sobre fondo oscuro). La banda es ancha (x 300-470)
        porque la colocación depende de la columna final del héroe (el
        tramo D es el único por tiempo): entre 300 y 470 no hay nada más
        blanco tras la maniobra (el HUD termina ~210, el nombre del héroe
        sigue al héroe en el centro, la zona ya está fuera).

    scan_fase3.py minimapcrystals <png> <wx> <wy>
        A2 mejor esfuerzo: píxeles CRYSTAL (±30) en el interior del
        minimapa (puntos de cristales sueltos; el punto GLOW del Núcleo no
        casa). Tras los 6 s del Núcleo hay ≥1 cristal suelto salvo que el
        héroe se lo haya llevado.
"""
import sys

from PIL import Image

# Paleta (GameView.Palette) y colores medidos en código.
WHITE = (232, 244, 255)   # #e8f4ff
CRYSTAL = (70, 224, 255)  # #46e0ff (Núcleo y cristales)
GLOW = (168, 243, 255)    # #a8f3ff
ZONE = (44, 74, 94)       # #2c4a5e


def load(png, wx, wy):
    img = Image.open(png).convert("RGB")
    return img, wx, wy


def region(img, wx, wy, x0, y0, x1, y1):
    """Recorta la región [x0,x1)×[y0,y1) relativa a la ventana."""
    return img.crop((wx + x0, wy + y0, wx + x1, wy + y1))


def count_close(reg, color, tol):
    """Píxeles dentro de ±tol por canal de `color`."""
    n = 0
    for r, g, b in reg.getdata():
        if (abs(r - color[0]) <= tol and abs(g - color[1]) <= tol
                and abs(b - color[2]) <= tol):
            n += 1
    return n


def luma(reg):
    """Luminancia media (r+g+b)/3 de la región."""
    total = 0
    n = 0
    for r, g, b in reg.getdata():
        total += (r + g + b) / 3.0
        n += 1
    return total / n if n else 0.0


def main():
    if len(sys.argv) < 4:
        print(__doc__)
        sys.exit(2)
    cmd, png, wx, wy = sys.argv[1], sys.argv[2], int(sys.argv[3]), int(sys.argv[4])
    img, _, _ = load(png, wx, wy)

    if cmd == "gradient":
        # Caja central alrededor del héroe del spawn (imagen 384,48) y
        # esquinas lejanas limpias (sin HUD arriba-izquierda, sin minimapa
        # abajo-derecha).
        center = region(img, wx, wy, 344, 20, 424, 100)
        far_a = region(img, wx, wy, 688, 0, 768, 80)    # arriba-derecha
        far_b = region(img, wx, wy, 0, 368, 80, 448)    # abajo-izquierda
        c = luma(center)
        f = (luma(far_a) + luma(far_b)) / 2.0
        ratio = c / f if f > 0 else float("inf")
        print(f"center={c:.1f} far={f:.1f} ratio={ratio:.2f}")

    elif cmd == "core":
        reg = region(img, wx, wy, 368, 288, 400, 320)
        print(f"cyan={count_close(reg, CRYSTAL, 35)}")

    elif cmd == "minimap":
        # Bandas del borde (2 px blancos; strips de ~5 px por seguridad).
        strips = [
            region(img, wx, wy, 608, 345, 758, 349),   # superior
            region(img, wx, wy, 608, 435, 758, 439),   # inferior
            region(img, wx, wy, 607, 345, 611, 439),   # izquierda
            region(img, wx, wy, 755, 345, 759, 439),   # derecha
        ]
        border = sum(count_close(s, WHITE, 25) for s in strips)
        self_dot = count_close(region(img, wx, wy, 679, 349, 688, 358), WHITE, 25)
        glow_dot = count_close(region(img, wx, wy, 679, 388, 688, 396), GLOW, 30)
        print(f"border={border} self={self_dot} glow={glow_dot}")

    elif cmd == "zone":
        reg = region(img, wx, wy, 336, 0, 432, 32)
        print(f"zone={count_close(reg, ZONE, 3)}")

    elif cmd == "arrow":
        reg = region(img, wx, wy, 300, 6, 470, 44)
        print(f"arrow={count_close(reg, WHITE, 45)}")

    elif cmd == "minimapcrystals":
        # Interior del minimapa (sin bordes): puntos CRYSTAL de cristales.
        reg = region(img, wx, wy, 612, 350, 754, 434)
        print(f"crystals={count_close(reg, CRYSTAL, 30)}")

    else:
        print(f"comando desconocido: {cmd}", file=sys.stderr)
        sys.exit(2)


if __name__ == "__main__":
    main()
