#!/usr/bin/env python3
"""Paint rainforest tiles 64..68 into both shipped atlases (v1.24.0).

Original procedural drawing: vine strands, rainforest grass top/side,
big-leaf plant, rain flower. Extends atlases 8x8 -> 8x10 (tiles
69..79 left blank for later ecology), re-quantizes to 256-colour
palette. Transparent background for plant tiles so shape boxes show
no black border. Run from repo root. Safe to re-run.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 10

def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE

def grain(d, ox, oy, rnd, base, count, spread, size=3):
    for _ in range(count):
        x = rnd.randrange(TILE); y = rnd.randrange(TILE)
        shade = rnd.randint(-spread, spread)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox+x, oy+y, ox+x+size-1, oy+y+size-1], fill=c)

def paint_vine(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12400 + tile)
    for sx in (18, 48, 78, 104):
        x = ox + sx
        d.line([x, oy, x + rnd.randint(-6, 6), oy + TILE - 1],
               fill=(34, 96, 40), width=7 if realistic else 9)
        for i in range(9):
            y = oy + 8 + i * 14
            side = 1 if i % 2 == 0 else -1
            d.ellipse([x + side*4 - 11, y - 6, x + side*4 + 11, y + 7],
                      fill=(46, 138, 56) if i % 3 else (30, 110, 44))

def paint_rain_top(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12400 + tile)
    base = (26, 104, 48)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
    grain(d, ox, oy, rnd, base, 700 if realistic else 260, 22)
    for _ in range(90):
        x = ox + rnd.randrange(TILE); y = oy + rnd.randrange(TILE)
        d.line([x, y, x + rnd.randint(-3, 3), y - rnd.randint(4, 9)],
               fill=(52, 160, 72), width=2)

def paint_rain_side(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12400 + tile)
    base = (92, 62, 36)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
    grain(d, ox, oy, rnd, base, 600 if realistic else 220, 18)
    d.rectangle([ox, oy, ox+TILE-1, oy+30], fill=(26, 104, 48))
    grain(d, ox, oy, rnd, (26, 104, 48), 160, 20)
    for _ in range(26):  # grass fringe dripping down the dirt
        x = ox + rnd.randrange(TILE)
        d.line([x, oy+26, x + rnd.randint(-2, 2), oy+34+rnd.randrange(16)],
               fill=(34, 122, 54), width=3)

def paint_big_leaf(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12400 + tile)
    d.line([ox+64, oy+TILE-1, ox+64, oy+62], fill=(40, 110, 48), width=8)
    for (cx, cy, rx, ry, col) in [
            (40, 52, 38, 20, (38, 140, 62)), (90, 44, 36, 19, (30, 122, 52)),
            (64, 26, 34, 17, (52, 158, 72))]:
        d.ellipse([ox+cx-rx, oy+cy-ry, ox+cx+rx, oy+cy+ry], fill=col)
        d.line([ox+cx-rx+4, oy+cy, ox+cx+rx-4, oy+cy],
               fill=(24, 96, 40), width=3)
    grain(d, ox, oy, rnd, (40, 130, 58), 120 if realistic else 40, 16)

def paint_rain_flower(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    d.line([ox+64, oy+TILE-1, ox+64, oy+58], fill=(40, 110, 48), width=7)
    d.ellipse([ox+30, oy+88, ox+62, oy+108], fill=(38, 140, 62))
    d.ellipse([ox+66, oy+96, ox+98, oy+114], fill=(30, 122, 52))
    for i in range(6):
        import math
        a = i * math.pi / 3
        cx = 64 + int(26 * math.cos(a)); cy = 40 + int(22 * math.sin(a))
        d.ellipse([ox+cx-17, oy+cy-14, ox+cx+17, oy+cy+14],
                  fill=(232, 90, 138) if i % 2 else (244, 120, 164))
    d.ellipse([ox+50, oy+26, ox+78, oy+54], fill=(255, 196, 64))

PAINTERS = {64: paint_vine, 65: paint_rain_top, 66: paint_rain_side,
            67: paint_big_leaf, 68: paint_rain_flower}

def process(path, realistic):
    img = Image.open(path).convert("RGBA")
    w, h = img.size
    if h < ROWS * TILE:
        new = Image.new("RGBA", (w, ROWS * TILE), (0, 0, 0, 0))
        new.paste(img, (0, 0)); img = new
    for tile, fn in PAINTERS.items():
        ox, oy = origin(tile)
        img.paste((0, 0, 0, 0), (ox, oy, ox+TILE, oy+TILE))
        fn(img, tile, realistic)
    q = img.quantize(colors=256, method=Image.FASTOCTREE,
                     dither=Image.FLOYDSTEINBERG)
    q.save(path, optimize=True)
    print(path, img.size)

if __name__ == "__main__":
    process("app/src/main/assets/textures/atlas.png", True)
    process("app/src/main/assets/textures/atlas_pixel.png", False)
