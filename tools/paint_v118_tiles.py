#!/usr/bin/env python3
"""Extend both shipped atlases to 8x7 and paint the waterfall tile.

Original procedural drawing (v1.18.0): tile 48 is the waterfall
curtain — vertical falling-water streaks with white foam flecks.
Pixel atlas gets crisp streaks; realistic atlas gets the same layout
with grain and soft shading. Existing tiles keep their numbers.
Run from repo root. Safe to re-run (height is set, not grown twice).
"""
import random
from PIL import Image, ImageDraw

TILE = 128
COLS = 8
ROWS = 7


def paint_waterfall(img, realistic):
    ox, oy = 0, 6 * TILE  # tile 48
    d = ImageDraw.Draw(img)
    rnd = random.Random(11848)
    base = (74, 164, 214)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Vertical falling streaks, alternating deep / pale water.
    for x in range(TILE):
        band = (x // 9) % 3
        shade = (-26, 6, 34)[band]
        if realistic:
            shade += rnd.randint(-12, 12)
        d.line([ox + x, oy, ox + x, oy + TILE - 1],
               fill=tuple(max(0, min(255, c + shade)) for c in base))
    # Bright rivulet cores.
    for x in range(4, TILE, 18):
        d.line([ox + x, oy, ox + x, oy + TILE - 1],
               fill=(196, 236, 250), width=3)
    # Foam flecks, denser toward the bottom.
    for _ in range(420 if realistic else 260):
        x = rnd.randrange(TILE)
        y = int(TILE * (rnd.random() ** 0.55))
        r = rnd.randint(1, 3 if realistic else 2)
        d.ellipse([ox + x - r, oy + y - r, ox + x + r, oy + y + r],
                  fill=(240, 250, 255))
    # Foamy base band.
    for y in range(TILE - 16, TILE):
        for x in range(TILE):
            if rnd.random() < (y - (TILE - 16)) / 22.0:
                d.point((ox + x, oy + y), fill=(246, 252, 255))


for name, realistic in (("atlas.png", True), ("atlas_pixel.png", False)):
    path = f"app/src/main/assets/textures/{name}"
    img = Image.open(path).convert("RGB")
    if img.size != (COLS * TILE, ROWS * TILE):
        grown = Image.new("RGB", (COLS * TILE, ROWS * TILE), (0, 0, 0))
        grown.paste(img, (0, 0))
        img = grown
    paint_waterfall(img, realistic)
    img.save(path, optimize=True)
    print(name, img.size)
