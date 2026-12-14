#!/usr/bin/env python3
"""Paint building-XVIII tile 134 into both shipped atlases (v1.67.0).

Original procedural drawing: basalt stairs — dark grey
columnar jointing with worn tread bands traced over the
columns.
Atlas stays 8x17 (slot 134 was empty); old tile numbers
unchanged. Mapped into the existing 256-colour palette;
old tiles stay pixel-identical.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 17


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_basalt_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(16700 + tile)
    base = (62, 62, 70)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone flecks.
    for _ in range(520 if realistic else 300):
        x = rnd.randrange(TILE - 4)
        y = rnd.randrange(TILE - 4)
        shade = rnd.randint(-12, 12)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 2],
                    fill=c)
    # Columnar joints: dark seams with a lit edge.
    seam = (40, 40, 48)
    edge = (84, 84, 94)
    for cx in (12, 44, 76, 108):
        d.rectangle([ox + cx, oy, ox + cx + 3, oy + TILE - 1],
                    fill=seam)
        d.rectangle([ox + cx + 4, oy, ox + cx + 7, oy + TILE - 1],
                    fill=edge)
    # Cross joints staggered per column band.
    cross = (48, 48, 56)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1, oy + y0 + 31],
                    fill=cross)
    # Pale worn tread bands.
    d.rectangle([ox, oy + 52, ox + TILE - 1, oy + 57],
                fill=(104, 104, 114))
    d.rectangle([ox, oy + 116, ox + TILE - 1, oy + 121],
                fill=(96, 96, 106))


PAINTERS = {134: paint_basalt_stairs}


def process(path, realistic):
    # Map only the new tile into the atlas's existing palette,
    # so every old tile stays pixel-identical (no whole-atlas
    # re-quantize dither drift).
    img = Image.open(path)
    assert img.height == ROWS * TILE, (path, img.size)
    assert img.mode == "P", (path, img.mode)
    canvas = img.convert("RGBA")
    for tile, fn in PAINTERS.items():
        ox, oy = origin(tile)
        canvas.paste((0, 0, 0, 0), (ox, oy, ox + TILE, oy + TILE))
        fn(canvas, tile, realistic)
        patch = canvas.crop((ox, oy, ox + TILE, oy + TILE))
        mapped = patch.convert("RGB").quantize(
            palette=img, dither=Image.FLOYDSTEINBERG)
        img.paste(mapped, (ox, oy))
    img.save(path, optimize=True)
    print(path, img.size)


if __name__ == "__main__":
    process("app/src/main/assets/textures/atlas.png", True)
    process("app/src/main/assets/textures/atlas_pixel.png", False)
