#!/usr/bin/env python3
"""Paint building-XVII tile 133 into both shipped atlases (v1.65.0).

Original procedural drawing: sandstone stairs — warm sand
courses with bedding wave lines and carved ticks traced
over the courses.
Atlas stays 8x17 (slot 133 was empty); old tile numbers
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


def paint_sandstone_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(16500 + tile)
    base = (216, 196, 154)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Sand flecks.
    for _ in range(520 if realistic else 300):
        x = rnd.randrange(TILE - 4)
        y = rnd.randrange(TILE - 4)
        shade = rnd.randint(-14, 14)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 2],
                    fill=c)
    # Sandstone courses with staggered joints.
    mortar = (178, 154, 112)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1, oy + y0 + 31],
                    fill=mortar)
        joint = 60 if row % 2 == 0 else 28
        for jx in (joint, joint + 64):
            if jx < TILE:
                d.rectangle([ox + jx, oy + y0, ox + jx + 3,
                             oy + y0 + 31], fill=mortar)
    # Bedding wave lines and carved ticks per course.
    wave_c = (196, 170, 124)
    tick_c = (164, 138, 96)
    for row in range(4):
        y0 = row * 32
        for x in range(TILE):
            wave = 12 if (x // 16) % 2 == 0 else 16
            d.rectangle([ox + x, oy + y0 + wave,
                         ox + x, oy + y0 + wave + 2], fill=wave_c)
        for cx in (24, 56, 88, 120):
            d.rectangle([ox + cx - 1, oy + y0 + 20,
                         ox + cx + 1, oy + y0 + 26], fill=tick_c)
            d.rectangle([ox + cx - 4, oy + y0 + 22,
                         ox + cx + 4, oy + y0 + 24], fill=tick_c)
    # Pale worn tread band.
    d.rectangle([ox, oy + 56, ox + TILE - 1, oy + 61],
                fill=(234, 218, 182))


PAINTERS = {133: paint_sandstone_stairs}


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
