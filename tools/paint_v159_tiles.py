#!/usr/bin/env python3
"""Paint building-XIV tile 130 into both shipped atlases (v1.59.0).

Original procedural drawing: bamboo stairs — green bamboo culm
bands with pale node rings and light bamboo-skin stripes.
Atlas stays 8x17 (slot 130 was empty); old tile numbers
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


def paint_bamboo_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(15900 + tile)
    base = (122, 184, 92)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Bamboo-skin stripes: short vertical flecks.
    for _ in range(420 if realistic else 220):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE - 10)
        length = rnd.randint(4, 12 if realistic else 8)
        shade = rnd.randint(-20, 20)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + 1, oy + y + length],
                    fill=c)
    # Culm bands: four vertical culms with shaded seams.
    seam = (86, 140, 62)
    for col in range(4):
        x0 = col * 32
        d.rectangle([ox + x0, oy, ox + x0 + 3, oy + TILE - 1],
                    fill=seam)
        d.rectangle([ox + x0 + 24, oy, ox + x0 + 27,
                     oy + TILE - 1], fill=(150, 204, 112))
    # Pale node rings across the culms, staggered per culm.
    for col in range(4):
        x0 = col * 32
        for y0 in ((28, 92) if col % 2 == 0 else (60, 116)):
            d.rectangle([ox + x0, oy + y0, ox + x0 + 31,
                         oy + y0 + 5], fill=(196, 222, 150))
            d.rectangle([ox + x0, oy + y0 + 6, ox + x0 + 31,
                         oy + y0 + 9], fill=(96, 152, 70))
    # A few leaf-green flecks.
    for _ in range(16 if realistic else 10):
        x = rnd.randrange(6, TILE - 12)
        y = rnd.randrange(6, TILE - 10)
        d.ellipse([ox + x, oy + y, ox + x + 8, oy + y + 4],
                  fill=(104, 164, 76))


PAINTERS = {130: paint_bamboo_stairs}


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
