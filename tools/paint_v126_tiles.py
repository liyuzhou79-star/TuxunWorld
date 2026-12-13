#!/usr/bin/env python3
"""Paint piston tiles 80..85 into both shipped atlases (v1.26.0).

Original procedural drawing: piston side (wooden housing, iron
bands, guide slot), push face, sticky (green) push face, back
(socket), extended front (rod hole), head side (rod + plate).
Atlases grow from 8x10 to 8x11; old tile numbers unchanged.
Re-quantized to 256-colour palette. Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 11


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def grain(d, ox, oy, rnd, base, count, spread, size=3):
    for _ in range(count):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE)
        shade = rnd.randint(-spread, spread)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + size - 1, oy + y + size - 1],
                    fill=c)


def housing(img, tile, realistic):
    """Wooden housing with iron bands and corner rivets."""
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12600 + tile)
    base = (168, 128, 84)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 550 if realistic else 200, 16)
    # Wood planks seams.
    for y in (32, 64, 96):
        d.line([ox, oy + y, ox + TILE - 1, oy + y],
               fill=(138, 102, 62), width=3)
    # Iron bands on every edge.
    band = (104, 108, 118)
    hi = (150, 154, 164)
    d.rectangle([ox, oy, ox + TILE - 1, oy + 9], fill=band)
    d.rectangle([ox, oy + TILE - 10, ox + TILE - 1, oy + TILE - 1],
                fill=band)
    d.rectangle([ox, oy, ox + 9, oy + TILE - 1], fill=band)
    d.rectangle([ox + TILE - 10, oy, ox + TILE - 1, oy + TILE - 1],
                fill=band)
    d.line([ox, oy + 10, ox + TILE - 1, oy + 10], fill=hi, width=2)
    d.line([ox, oy + TILE - 11, ox + TILE - 1, oy + TILE - 11],
           fill=(70, 74, 84), width=2)
    for (px, py) in [(18, 18), (104, 18), (18, 104), (104, 104)]:
        d.ellipse([ox + px - 5, oy + py - 5, ox + px + 5, oy + py + 5],
                  fill=(210, 214, 222))
        d.ellipse([ox + px - 2, oy + py - 2, ox + px + 2, oy + py + 2],
                  fill=(120, 124, 134))
    return d, ox, oy, rnd


def paint_side(img, tile, realistic):
    d, ox, oy, rnd = housing(img, tile, realistic)
    # Horizontal guide slot the rod slides in.
    d.rectangle([ox + 20, oy + 52, ox + 107, oy + 75],
                fill=(128, 132, 142))
    d.rectangle([ox + 20, oy + 52, ox + 107, oy + 58],
                fill=(190, 194, 204))
    d.rectangle([ox + 20, oy + 70, ox + 107, oy + 75],
                fill=(84, 88, 98))
    for x in (34, 60, 86):
        d.ellipse([ox + x - 4, oy + 60, ox + x + 4, oy + 68],
                  fill=(70, 74, 84))


def face(sticky):
    def paint(img, tile, realistic):
        d, ox, oy, rnd = housing(img, tile, realistic)
        plate = (96, 168, 74) if sticky else (196, 152, 96)
        rim = (58, 122, 48) if sticky else (140, 104, 60)
        d.rectangle([ox + 20, oy + 20, ox + 107, oy + 107], fill=plate)
        grain(d, ox + 20, oy + 20, rnd, plate,
              300 if realistic else 110, 14, 3)
        d.rectangle([ox + 20, oy + 20, ox + 107, oy + 107],
                    outline=rim, width=6)
        d.rectangle([ox + 34, oy + 34, ox + 93, oy + 93],
                    outline=rim, width=3)
        if sticky:
            for _ in range(36 if realistic else 18):
                x = ox + 26 + rnd.randrange(76)
                y = oy + 26 + rnd.randrange(76)
                r = rnd.randint(3, 7)
                d.ellipse([x - r, y - r, x + r, y + r],
                          fill=(140, 210, 110))
    return paint


def paint_back(img, tile, realistic):
    d, ox, oy, rnd = housing(img, tile, realistic)
    d.rectangle([ox + 38, oy + 38, ox + 89, oy + 89],
                fill=(110, 114, 124))
    d.rectangle([ox + 38, oy + 38, ox + 89, oy + 89],
                outline=(70, 74, 84), width=5)
    d.rectangle([ox + 52, oy + 52, ox + 75, oy + 75],
                fill=(70, 74, 84))
    d.ellipse([ox + 58, oy + 58, ox + 69, oy + 69],
              fill=(150, 154, 164))


def paint_front_open(img, tile, realistic):
    d, ox, oy, rnd = housing(img, tile, realistic)
    # Dark cavity with the rod coming out of the middle.
    d.rectangle([ox + 22, oy + 22, ox + 105, oy + 105],
                fill=(74, 62, 48))
    grain(d, ox + 22, oy + 22, rnd, (74, 62, 48),
          260 if realistic else 90, 12, 3)
    d.rectangle([ox + 22, oy + 22, ox + 105, oy + 105],
                outline=(48, 40, 30), width=5)
    d.rectangle([ox + 46, oy + 46, ox + 81, oy + 81],
                fill=(168, 172, 182))
    d.rectangle([ox + 46, oy + 46, ox + 63, oy + 81],
                fill=(216, 220, 228))
    d.rectangle([ox + 74, oy + 46, ox + 81, oy + 81],
                fill=(120, 124, 134))


def paint_head_side(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12600 + tile)
    base = (150, 116, 76)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 450 if realistic else 160, 14)
    # Push plate across the top.
    d.rectangle([ox, oy, ox + TILE - 1, oy + 30], fill=(196, 152, 96))
    grain(d, ox, oy, rnd, (196, 152, 96),
          200 if realistic else 70, 12, 3)
    d.line([ox, oy + 30, ox + TILE - 1, oy + 30],
           fill=(140, 104, 60), width=5)
    d.line([ox, oy + 4, ox + TILE - 1, oy + 4],
           fill=(232, 196, 140), width=3)
    # Central rod below the plate.
    d.rectangle([ox + 48, oy + 31, ox + 79, oy + TILE - 1],
                fill=(168, 172, 182))
    d.rectangle([ox + 48, oy + 31, ox + 58, oy + TILE - 1],
                fill=(216, 220, 228))
    d.rectangle([ox + 72, oy + 31, ox + 79, oy + TILE - 1],
                fill=(120, 124, 134))
    for y in (58, 86, 112):
        d.line([ox + 48, oy + y, ox + 79, oy + y],
               fill=(110, 114, 124), width=3)


PAINTERS = {
    80: paint_side,
    81: face(False),
    82: face(True),
    83: paint_back,
    84: paint_front_open,
    85: paint_head_side,
}


def process(path, realistic):
    img = Image.open(path).convert("RGBA")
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
