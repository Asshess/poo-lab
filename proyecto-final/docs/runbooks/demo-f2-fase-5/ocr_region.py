#!/usr/bin/env python3
"""OCR de una región de una ventana en la captura raíz de Xvfb (fase 5).

Uso:
    ocr_region.py <captura.png> <win_x> <win_y> <x0> <y0> <x1> <y1>

Las coordenadas x0..y1 son relativas a la ventana (768×448, y=36 en la raíz
de 2400×520). Imprime el texto reconocido en una línea.
"""
import os
import subprocess
import sys
import tempfile

from PIL import Image, ImageOps

png, wx, wy, x0, y0, x1, y1 = sys.argv[1], *map(int, sys.argv[2:8])
im = Image.open(png)
crop = im.crop((wx + x0, wy + y0, wx + x1, wy + y1))
if os.environ.get("OCR_INVERT") == "1":
    crop = ImageOps.invert(crop.convert("RGB"))
crop = crop.convert("L")
crop = ImageOps.autocontrast(crop)
thresh = os.environ.get("OCR_THRESH")
if thresh:
    level = int(thresh)
    crop = crop.point(lambda p: 255 if p > level else 0)
crop = crop.resize((crop.width * 3, crop.height * 3), Image.LANCZOS)
with tempfile.NamedTemporaryFile(suffix=".png", delete=False,
                                 dir=os.environ.get("TMPDIR", "/tmp/opencode")) as tmp:
    path = tmp.name
try:
    crop.save(path)
    out = subprocess.run(
        ["tesseract", path, "stdout", "-l", "spa+eng", "--psm", "6"],
        capture_output=True, text=True)
    print(" ".join(out.stdout.split()))
finally:
    os.unlink(path)
