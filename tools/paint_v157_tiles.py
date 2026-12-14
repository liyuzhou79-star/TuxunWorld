#!/usr/bin/env python3
"""Paint building-XIII tile 129 into both shipped atlases (v1.57.0).

Original procedural drawing: stone-brick stairs — grey brick
courses with staggered joints, pale worn tread bands and
speckled stone. Atlas stays 8x17 (slot 129 was empty); old
tile numbers unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 17


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_stone_brick_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(15700 + tile)
    base = (138, 138, 146)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone speckle: short flecks in lighter/darker grey.
    for _ in range(420 if realistic else 220):
        x = rnd.randrange(TILE - 8)
        y = rnd.randrange(TILE)
        length = rnd.randint(3, 9 if realistic else 6)
        shade = rnd.randint(-18, 18)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + length, oy + y + 1],
                    fill=c)
    # Brick courses: four rows, staggered vertical joints.
    mortar = (96, 96, 104)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 3],
                    fill=mortar)
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1,
                     oy + y0 + 31], fill=(116, 116, 124))
        off = 30 if row % 2 == 0 else 86
        d.rectangle([ox + off, oy + y0, ox + off + 3,
                     oy + y0 + 31], fill=mortar)
        off2 = (off + 64) % TILE
        d.rectangle([ox + off2, oy + y0, ox + off2 + 3,
                     oy + y0 + 31], fill=mortar)
    # Pale worn tread bands across the middle courses.
    for y0 in (44, 108):
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 7],
                    fill=(176, 176, 184))
    # A few darker chips.
    for _ in range(14 if realistic else 8):
        x = rnd.randrange(6, TILE - 12)
        y = rnd.randrange(6, TILE - 10)
        d.ellipse([ox + x, oy + y, ox + x + 7, oy + y + 5],
                  fill=(108, 108, 116))


PAINTERS = {129: paint_stone_brick_stairs}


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
