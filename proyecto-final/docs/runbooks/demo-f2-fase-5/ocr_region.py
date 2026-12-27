#!/usr/bin/env python3
"""OCR de una región de una ventana en la captura raíz de Xvfb (fase 5).

Uso:
    ocr_region.py <captura.png> <win_x> <win_y> <x0> <y0> <x1> <y1>

Las coordenadas x0..y1 son relativas a la ventana (768×448, y=36 en la raíz
de 2400×520). Imprime el texto reconocido en una línea.

Variables de entorno (opcionales, con los valores históricos por defecto):
    OCR_SCALE  factor de reescalado (default 3; el código enorme del lobby
               de fase 7 se lee mejor a 4)
    OCR_LANG   idiomas de tesseract (default "spa+eng"; el código enorme
               del lobby se lee mejor con "eng" solo)
    OCR_PSM    modo de segmentación de tesseract (default 6, bloque
               uniforme; para una palabra suelta como el código del lobby
               usar 8 — con psm 6 el código enorme se leía vacío)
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
scale = int(os.environ.get("OCR_SCALE", "3"))
lang = os.environ.get("OCR_LANG", "spa+eng")
psm = os.environ.get("OCR_PSM", "6")
crop = crop.resize((crop.width * scale, crop.height * scale), Image.LANCZOS)
with tempfile.NamedTemporaryFile(suffix=".png", delete=False,
                                 dir=os.environ.get("TMPDIR", "/tmp/opencode")) as tmp:
    path = tmp.name
try:
    crop.save(path)
    out = subprocess.run(
        ["tesseract", path, "stdout", "-l", lang, "--psm", psm],
        capture_output=True, text=True)
    print(" ".join(out.stdout.split()))
finally:
    os.unlink(path)
