#!/usr/bin/env python3
"""Paint building-VII tile 123 into both shipped atlases (v1.46.0).

Original procedural drawing: mossy stone brick — grey brick
courses with green moss creeping over the mortar joints and
lower corners. Atlas stays 8x16 (slot 123 was empty); old tile
numbers unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 16


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_mossy_stone_brick(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14600 + tile)
    base = (128, 130, 124)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone grain.
    for _ in range(900 if realistic else 320):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE)
        shade = rnd.randint(-16, 16)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        size = 3 if realistic else 4
        d.rectangle([ox + x, oy + y, ox + x + size - 1,
                     oy + y + size - 1], fill=c)
    # Brick courses: 4 rows, staggered vertical joints.
    mortar = (92, 96, 90)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 3],
                    fill=mortar)
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1,
                     oy + y0 + 31], fill=(104, 108, 100))
        off = 0 if row % 2 == 0 else 32
        for x in range(off, TILE, 64):
            d.rectangle([ox + x, oy + y0, ox + x + 3,
                         oy + y0 + 31], fill=mortar)
    # Moss: blotches along joints, denser toward the bottom.
    moss = [(86, 122, 64), (64, 98, 52), (104, 140, 76)]
    for _ in range(260 if realistic else 150):
        x = rnd.randrange(TILE)
        # Bias y downward.
        y = int(TILE * (rnd.random() ** 0.55))
        r = rnd.randint(3, 9 if realistic else 7)
        c = moss[rnd.randrange(len(moss))]
        d.ellipse([ox + x - r, oy + y - r // 2,
                   ox + x + r, oy + y + r // 2], fill=c)
    # Bright moss tips.
    for _ in range(120 if realistic else 60):
        x = rnd.randrange(TILE)
        y = int(TILE * (rnd.random() ** 0.6))
        d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 2],
                    fill=(132, 168, 92))


PAINTERS = {123: paint_mossy_stone_brick}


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
