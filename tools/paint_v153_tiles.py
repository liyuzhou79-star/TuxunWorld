#!/usr/bin/env python3
"""Paint building-XI tile 127 into both shipped atlases (v1.53.0).

Original procedural drawing: bluestone stairs — blue-grey stone
courses with darker mortar joints and a pale worn tread band.
Atlas stays 8x16 (slot 127 was the last empty slot); old tile
numbers unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 16


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_bluestone_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(15300 + tile)
    base = (110, 130, 150)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone grain: short horizontal streaks in lighter/darker blue-grey.
    for _ in range(300 if realistic else 150):
        x = rnd.randrange(TILE - 24)
        y = rnd.randrange(TILE)
        length = rnd.randint(8, 28 if realistic else 16)
        shade = rnd.randint(-18, 18)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        if rnd.random() < 0.35:
            c = (146, 168, 186)
        d.rectangle([ox + x, oy + y, ox + x + length, oy + y + 1],
                    fill=c)
    # Stone courses: four rows, staggered vertical joints.
    mortar = (78, 96, 116)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 3],
                    fill=mortar)
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1,
                     oy + y0 + 31], fill=(92, 112, 134))
        off = 0 if row % 2 == 0 else 42
        for x in range(off, TILE, 84):
            d.rectangle([ox + x, oy + y0, ox + x + 3,
                         oy + y0 + 31], fill=mortar)
    # Pale worn tread band across the middle.
    d.rectangle([ox, oy + 58, ox + TILE - 1, oy + 69],
                fill=(168, 188, 204))
    for _ in range(90 if realistic else 45):
        x = rnd.randrange(TILE)
        y = rnd.randrange(58, 70)
        d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 1],
                    fill=(146, 168, 186))
    # Blue-grey flecks.
    for _ in range(110 if realistic else 55):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE)
        d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 1],
                    fill=(92, 112, 134))


PAINTERS = {127: paint_bluestone_stairs}


def process(path, realistic):
    img = Image.open(path).convert("RGBA")
    assert img.height == ROWS * TILE, (path, img.size)
    for tile, fn in PAINTERS.items():
        ox, oy = origin(tile)
        img.paste((0, 0, 0, 0), (ox, oy, ox + TILE, oy + TILE))
        fn(img, tile, realistic)
    q = img.quantize(colors=256, method=Image.FASTOCTREE,
                     dither=Image.FLOYDSTEINBERG)
    q.save(path, optimize=True)
    print(path, img.size)


if __name__ == "__main__":
    process("app/src/main/assets/textures/atlas.png", True)
    process("app/src/main/assets/textures/atlas_pixel.png", False)
