#!/usr/bin/env python3
"""Paint building-IX tile 125 into both shipped atlases (v1.49.0).

Original procedural drawing: maple stairs — warm maple planks
with red-brown grain, board seams and a pale worn tread band.
Atlas stays 8x16 (slot 125 was empty); old tile numbers
unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 16


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_maple_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14900 + tile)
    base = (168, 92, 58)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Wood grain streaks along the boards.
    for _ in range(260 if realistic else 130):
        x = rnd.randrange(TILE - 24)
        y = rnd.randrange(TILE)
        length = rnd.randint(10, 30 if realistic else 18)
        shade = rnd.randint(-18, 18)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        if rnd.random() < 0.35:
            c = (196, 118, 72)
        d.rectangle([ox + x, oy + y, ox + x + length, oy + y + 1],
                    fill=c)
    # Board seams: four horizontal planks, staggered joints.
    seam = (128, 62, 38)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 3],
                    fill=seam)
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1,
                     oy + y0 + 31], fill=(148, 74, 44))
        off = 0 if row % 2 == 0 else 42
        for x in range(off, TILE, 84):
            d.rectangle([ox + x, oy + y0, ox + x + 3,
                         oy + y0 + 31], fill=seam)
    # Pale worn tread band across the middle.
    d.rectangle([ox, oy + 58, ox + TILE - 1, oy + 69],
                fill=(222, 158, 104))
    for _ in range(90 if realistic else 45):
        x = rnd.randrange(TILE)
        y = rnd.randrange(58, 70)
        d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 1],
                    fill=(204, 138, 86))
    # Red-brown flecks tying the maple colour together.
    for _ in range(110 if realistic else 55):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE)
        d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 2],
                    fill=(148, 52, 36))


PAINTERS = {125: paint_maple_stairs}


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
