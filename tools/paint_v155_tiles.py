#!/usr/bin/env python3
"""Paint building-XII tile 128 into both shipped atlases (v1.55.0).

Original procedural drawing: cherry-wood stairs — pink-brown
planks with dark grain lines, plank seams and pale petal flecks.
Atlas grows 8x16 -> 8x17 (slot 127 was the last empty slot);
old tile numbers unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 17


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_cherry_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(15500 + tile)
    base = (196, 138, 122)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Wood grain: long horizontal streaks in lighter/darker pink-brown.
    for _ in range(260 if realistic else 130):
        x = rnd.randrange(TILE - 36)
        y = rnd.randrange(TILE)
        length = rnd.randint(14, 36 if realistic else 22)
        shade = rnd.randint(-16, 16)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        if rnd.random() < 0.30:
            c = (168, 110, 96)
        d.rectangle([ox + x, oy + y, ox + x + length, oy + y + 1],
                    fill=c)
    # Plank seams: four boards with staggered end joints.
    seam = (150, 96, 84)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 3],
                    fill=seam)
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1,
                     oy + y0 + 31], fill=(176, 118, 102))
        off = 30 if row % 2 == 0 else 86
        d.rectangle([ox + off, oy + y0, ox + off + 3,
                     oy + y0 + 31], fill=seam)
    # Pale petal flecks scattered over the boards.
    for _ in range(90 if realistic else 45):
        x = rnd.randrange(TILE - 6)
        y = rnd.randrange(TILE - 4)
        c = (244, 198, 206) if rnd.random() < 0.6 else (226, 160, 168)
        d.ellipse([ox + x, oy + y, ox + x + 5, oy + y + 3], fill=c)
    # A few darker knots.
    for _ in range(6 if realistic else 3):
        x = rnd.randrange(10, TILE - 14)
        y = rnd.randrange(10, TILE - 14)
        d.ellipse([ox + x, oy + y, ox + x + 9, oy + y + 6],
                  fill=(146, 92, 80))
        d.ellipse([ox + x + 3, oy + y + 2, ox + x + 6, oy + y + 4],
                  fill=(120, 72, 62))


PAINTERS = {128: paint_cherry_stairs}


def process(path, realistic):
    img = Image.open(path).convert("RGBA")
    assert img.height in ((ROWS - 1) * TILE, ROWS * TILE), (path, img.size)
    if img.height < ROWS * TILE:
        grown = Image.new("RGBA", (img.width, ROWS * TILE), (0, 0, 0, 0))
        grown.paste(img, (0, 0))
        img = grown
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
