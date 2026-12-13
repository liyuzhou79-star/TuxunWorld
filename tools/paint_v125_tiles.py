#!/usr/bin/env python3
"""Paint ecosystem tiles 69..79 into both shipped atlases (v1.25.0).

Original procedural drawing: cherry leaves, bamboo, maple leaves,
pink/orange coral, stalactite, basalt, mangrove root, mushroom cap,
mycelium, snow layer. Plant/coral tiles keep a transparent
background so 3D shape boxes show no black border. Atlases stay
8x10, re-quantized to 256-colour palette. Run from repo root.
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

def leaves(base, accents):
    def paint(img, tile, realistic):
        ox, oy = origin(tile); d = ImageDraw.Draw(img)
        rnd = random.Random(12500 + tile)
        d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
        grain(d, ox, oy, rnd, base, 650 if realistic else 240, 20)
        for _ in range(150 if realistic else 70):
            x = ox + rnd.randrange(TILE); y = oy + rnd.randrange(TILE)
            r = rnd.randint(4, 9)
            d.ellipse([x-r, y-r//2, x+r, y+r//2],
                      fill=accents[rnd.randrange(len(accents))])
    return paint

def paint_bamboo(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12500 + tile)
    for sx in (34, 62, 92):
        d.rectangle([ox+sx-7, oy, ox+sx+7, oy+TILE-1], fill=(86, 160, 66))
        d.rectangle([ox+sx-7, oy, ox+sx-3, oy+TILE-1], fill=(118, 196, 92))
        for y in range(24, TILE, 32):
            d.rectangle([ox+sx-8, oy+y, ox+sx+8, oy+y+4], fill=(58, 122, 48))
    for _ in range(26):
        x = ox + rnd.randrange(TILE); y = oy + rnd.randrange(70)
        d.line([x, y, x + rnd.randint(-18, 18), y + rnd.randint(6, 16)],
               fill=(64, 150, 58), width=3)

def coral(base, accent):
    def paint(img, tile, realistic):
        ox, oy = origin(tile); d = ImageDraw.Draw(img)
        rnd = random.Random(12500 + tile)
        for (x0, y0, x1, y1, w) in [
                (64, 128, 64, 58, 13), (64, 84, 34, 44, 9),
                (64, 76, 94, 38, 9), (34, 44, 24, 22, 7),
                (94, 38, 106, 18, 7), (64, 58, 52, 28, 7)]:
            d.line([ox+x0, oy+y0, ox+x1, oy+y1], fill=base, width=w)
            d.ellipse([ox+x1-w//2, oy+y1-w//2, ox+x1+w//2, oy+y1+w//2],
                      fill=accent)
        grain(d, ox, oy, rnd, base, 80, 16, 2)
    return paint

def paint_stalactite(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12500 + tile)
    base = (168, 154, 132)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
    grain(d, ox, oy, rnd, base, 600 if realistic else 220, 18)
    for y in range(0, TILE, 18):
        d.line([ox, oy+y, ox+TILE-1, oy+y+rnd.randint(-3, 3)],
               fill=(140, 126, 104), width=3)
    for _ in range(40):
        x = ox + rnd.randrange(TILE); y = oy + rnd.randrange(TILE)
        d.line([x, y, x, y+rnd.randint(5, 12)], fill=(196, 184, 160), width=2)

def paint_basalt(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12500 + tile)
    base = (56, 56, 64)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
    grain(d, ox, oy, rnd, base, 500 if realistic else 200, 12)
    for x in range(10, TILE, 22):
        d.line([ox+x, oy, ox+x+rnd.randint(-4, 4), oy+TILE-1],
               fill=(36, 36, 44), width=4)
        d.line([ox+x+5, oy, ox+x+5, oy+TILE-1], fill=(84, 84, 96), width=2)

def paint_root(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12500 + tile)
    base = (88, 64, 44)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=(70, 54, 40))
    grain(d, ox, oy, rnd, (70, 54, 40), 400, 16)
    for sx in (22, 50, 80, 106):
        d.line([ox+sx, oy, ox+sx+rnd.randint(-14, 14), oy+TILE-1],
               fill=base, width=11)
        d.line([ox+sx-3, oy, ox+sx-5, oy+TILE-1], fill=(118, 90, 60), width=3)

def paint_cap(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12500 + tile)
    base = (186, 52, 48)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
    grain(d, ox, oy, rnd, base, 500 if realistic else 200, 18)
    for _ in range(26):
        x = ox + rnd.randrange(TILE); y = oy + rnd.randrange(TILE)
        r = rnd.randint(5, 12)
        d.ellipse([x-r, y-r//2, x+r, y+r//2], fill=(244, 238, 224))

def paint_mycelium(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12500 + tile)
    base = (122, 106, 138)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
    grain(d, ox, oy, rnd, base, 650 if realistic else 240, 20)
    for _ in range(60):
        x = ox + rnd.randrange(TILE); y = oy + rnd.randrange(TILE)
        d.line([x, y, x+rnd.randint(-12, 12), y+rnd.randint(-6, 6)],
               fill=(168, 152, 186), width=2)

def paint_snow_layer(img, tile, realistic):
    ox, oy = origin(tile); d = ImageDraw.Draw(img)
    rnd = random.Random(12500 + tile)
    base = (240, 246, 250)
    d.rectangle([ox, oy, ox+TILE-1, oy+TILE-1], fill=base)
    grain(d, ox, oy, rnd, base, 300 if realistic else 120, 8)
    for _ in range(40):
        x = ox + rnd.randrange(TILE); y = oy + rnd.randrange(TILE)
        d.point((x, y), fill=(255, 255, 255))

PAINTERS = {
    69: leaves((238, 168, 198), [(250, 196, 218), (226, 138, 178),
                                 (255, 220, 234)]),
    70: paint_bamboo,
    71: leaves((206, 96, 40), [(232, 140, 44), (188, 64, 34),
                                (244, 180, 60)]),
    72: coral((240, 120, 172), (255, 178, 208)),
    73: coral((242, 128, 66), (255, 180, 104)),
    74: paint_stalactite,
    75: paint_basalt,
    76: paint_root,
    77: paint_cap,
    78: paint_mycelium,
    79: paint_snow_layer,
}

def process(path, realistic):
    img = Image.open(path).convert("RGBA")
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
