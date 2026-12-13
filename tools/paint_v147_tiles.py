#!/usr/bin/env python3
"""Paint building-VIII tile 124 into both shipped atlases (v1.47.0).

Original procedural drawing: blue-pattern stone brick — pale
grey brick courses with a blue diamond motif painted on each
brick. Atlas stays 8x16 (slot 124 was empty); old tile numbers
unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 16


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_blue_pattern_brick(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14700 + tile)
    base = (150, 152, 156)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone grain.
    for _ in range(900 if realistic else 320):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE)
        shade = rnd.randint(-14, 14)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        size = 3 if realistic else 4
        d.rectangle([ox + x, oy + y, ox + x + size - 1,
                     oy + y + size - 1], fill=c)
    # Brick courses: 4 rows, staggered vertical joints.
    mortar = (104, 108, 116)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 3],
                    fill=mortar)
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1,
                     oy + y0 + 31], fill=(126, 130, 138))
        off = 0 if row % 2 == 0 else 32
        for x in range(off, TILE, 64):
            d.rectangle([ox + x, oy + y0, ox + x + 3,
                         oy + y0 + 31], fill=mortar)
        # Blue diamond motif centred on each brick.
        bx = off + 32
        while bx < TILE + 32:
            cx = ox + (bx % TILE)
            cy = oy + y0 + 16
            r = 9 if realistic else 10
            d.polygon([(cx, cy - r), (cx + r, cy),
                       (cx, cy + r), (cx - r, cy)],
                      fill=(62, 92, 168))
            r2 = 5 if realistic else 6
            d.polygon([(cx, cy - r2), (cx + r2, cy),
                       (cx, cy + r2), (cx - r2, cy)],
                      fill=(96, 128, 196))
            d.ellipse([cx - 2, cy - 2, cx + 2, cy + 2],
                      fill=(140, 180, 240))
            bx += 64
    # Faint blue wash speckles tying motif to brick.
    for _ in range(120 if realistic else 60):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE)
        d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 2],
                    fill=(110, 132, 178))


PAINTERS = {124: paint_blue_pattern_brick}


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
