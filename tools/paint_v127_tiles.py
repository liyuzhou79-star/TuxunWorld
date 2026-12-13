#!/usr/bin/env python3
"""Paint rail tiles 86..91 into both shipped atlases (v1.27.0).

Original procedural drawing: straight rail (sleepers + steel
rails), curve rail (quarter arc), slope rail, powered rail off
(red centre strip), powered rail on (gold centre strip), and a
minecart side. Atlases grow from 8x11 to 8x12; old tile numbers
unchanged. Re-quantized to 256-colour palette. Run from repo root.
"""
import math
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 12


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


def bed(img, tile, realistic):
    """Gravel bed the track sits on."""
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12700 + tile)
    base = (96, 84, 70)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 650 if realistic else 240, 16)
    grain(d, ox, oy, rnd, (124, 110, 92),
          220 if realistic else 80, 14, 2)
    return d, ox, oy, rnd


def sleeper(d, ox, oy, rnd, x0, y0, x1, y1, realistic):
    wood = (122, 88, 54)
    d.rectangle([ox + x0, oy + y0, ox + x1, oy + y1], fill=wood)
    grain(d, ox + x0, oy + y0, rnd, wood,
          60 if realistic else 20, 13, 2)
    d.line([ox + x0, oy + y0, ox + x1, oy + y0],
           fill=(150, 112, 72), width=2)


def steel(d, ox, oy, x):
    """One vertical steel rail centred on x."""
    d.rectangle([ox + x - 6, oy, ox + x + 6, oy + TILE - 1],
                fill=(110, 116, 126))
    d.rectangle([ox + x - 3, oy, ox + x + 1, oy + TILE - 1],
                fill=(205, 210, 220))
    d.rectangle([ox + x + 4, oy, ox + x + 6, oy + TILE - 1],
                fill=(76, 82, 92))


def straight(strip):
    def paint(img, tile, realistic):
        d, ox, oy, rnd = bed(img, tile, realistic)
        for y in (10, 52, 94):
            sleeper(d, ox, oy, rnd, 8, y, TILE - 9, y + 20, realistic)
        steel(d, ox, oy, 34)
        steel(d, ox, oy, TILE - 35)
        if strip is not None:
            d.rectangle([ox + 56, oy, ox + TILE - 57, oy + TILE - 1],
                        fill=strip)
            hi = tuple(min(255, v + 55) for v in strip)
            d.rectangle([ox + 60, oy, ox + 66, oy + TILE - 1], fill=hi)
            for y in range(8, TILE, 32):
                d.ellipse([ox + 60, oy + y, ox + 68, oy + y + 8],
                          fill=hi)
    return paint


def paint_curve(img, tile, realistic):
    d, ox, oy, rnd = bed(img, tile, realistic)
    # Quarter arc from the top edge to the right edge, centre at
    # the top-right corner, radius 62 through both edge midpoints.
    cx, cy = ox + TILE - 1, oy
    for i in range(5):
        ang = (i / 4) * math.pi / 2
        px = cx - math.cos(ang) * 62
        py = cy + math.sin(ang) * 62
        d.rectangle([px - 34, py - 11, px + 34, py + 11],
                    fill=(122, 88, 54))
        grain(d, int(px - 30), int(py - 8), rnd, (122, 88, 54),
              40 if realistic else 14, 13, 2)
    for radius in (34, 90):
        pts = []
        for i in range(33):
            ang = (i / 32) * math.pi / 2
            pts.append((cx - math.cos(ang) * radius,
                        cy + math.sin(ang) * radius))
        d.line(pts, fill=(110, 116, 126), width=13)
        d.line(pts, fill=(205, 210, 220), width=5)


def paint_slope(img, tile, realistic):
    d, ox, oy, rnd = bed(img, tile, realistic)
    # Sleepers climb toward the top: closer together and darker
    # shadow bands between treads sell the rise.
    for i, y in enumerate((96, 58, 22)):
        sleeper(d, ox, oy, rnd, 8, y, TILE - 9, y + 18, realistic)
        d.rectangle([ox + 8, oy + y + 18, ox + TILE - 9, oy + y + 24],
                    fill=(64, 54, 44))
    steel(d, ox, oy, 34)
    steel(d, ox, oy, TILE - 35)
    # Rising chevrons between the rails.
    for y in (104, 66, 30):
        d.line([ox + 52, oy + y, ox + 64, oy + y - 12],
               fill=(232, 196, 120), width=5)
        d.line([ox + 64, oy + y - 12, ox + 76, oy + y],
               fill=(232, 196, 120), width=5)


def paint_cart(img, tile, realistic):
    d, ox, oy, rnd = bed(img, tile, realistic)
    # Steel tub with a rolled rim and rivets.
    d.polygon([(ox + 14, oy + 30), (ox + TILE - 15, oy + 30),
               (ox + TILE - 28, oy + 82), (ox + 27, oy + 82)],
              fill=(110, 118, 132))
    grain(d, ox + 20, oy + 34, rnd, (110, 118, 132),
          320 if realistic else 110, 12)
    d.rectangle([ox + 12, oy + 24, ox + TILE - 13, oy + 40],
                fill=(154, 162, 176))
    d.rectangle([ox + 12, oy + 24, ox + TILE - 13, oy + 29],
                fill=(205, 210, 220))
    d.rectangle([ox + 24, oy + 74, ox + TILE - 25, oy + 84],
                fill=(72, 78, 90))
    for x in (26, 52, 78, 102):
        d.ellipse([ox + x - 4, oy + 52, ox + x + 4, oy + 60],
                  fill=(190, 196, 206))
    # Wheels on a sleeper line.
    for wx in (38, TILE - 39):
        d.ellipse([ox + wx - 15, oy + 88, ox + wx + 15, oy + 118],
                  fill=(52, 56, 66))
        d.ellipse([ox + wx - 6, oy + 97, ox + wx + 6, oy + 109],
                  fill=(160, 166, 178))
    d.rectangle([ox + 4, oy + 118, ox + TILE - 5, oy + 126],
                fill=(122, 88, 54))


PAINTERS = {
    86: straight(None),
    87: paint_curve,
    88: paint_slope,
    89: straight((160, 52, 42)),
    90: straight((255, 196, 64)),
    91: paint_cart,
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
