#!/usr/bin/env python3
"""Paint building-III tiles 109..111 into both shipped atlases (v1.38.0).

Original procedural drawing: a bookshelf front with three shelves
of coloured book spines, a gilt picture frame holding a hill-and-sun
painting, and a terracotta flower pot with a pink bloom. Tiles
109..111 are the last free slots of the 8x14 atlas; old tile
numbers unchanged. Re-quantized to 256-colour palette. Run from
repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128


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


SPINES = [(168, 52, 52), (52, 92, 168), (62, 140, 74),
          (196, 150, 52), (128, 74, 150), (210, 196, 170),
          (64, 150, 160), (190, 96, 60)]


def paint_bookshelf(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13800 + tile)
    frame = (122, 82, 48)
    dark = (84, 54, 30)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=dark)
    # Three shelves of book spines between wooden uprights.
    for shelf in range(3):
        y0 = 8 + shelf * 40
        d.rectangle([ox + 6, oy + y0, ox + TILE - 7, oy + y0 + 31],
                    fill=(58, 40, 26))
        x = 10
        i = shelf * 5
        while x < TILE - 16:
            w = 9 + (i * 7) % 8
            col = SPINES[i % len(SPINES)]
            shade = rnd.randint(-10, 10)
            c = tuple(max(0, min(255, v + shade)) for v in col)
            d.rectangle([ox + x, oy + y0 + 3, ox + x + w - 2,
                         oy + y0 + 30], fill=c)
            # Title band + gilt line near the top of each spine.
            d.rectangle([ox + x + 1, oy + y0 + 6, ox + x + w - 3,
                         oy + y0 + 9], fill=(240, 226, 190))
            d.line([ox + x + 1, oy + y0 + 24, ox + x + w - 3,
                    oy + y0 + 24], fill=(226, 196, 110), width=2)
            x += w
            i += 1
        # Shelf board with a lit top edge.
        d.rectangle([ox + 4, oy + y0 + 32, ox + TILE - 5,
                     oy + y0 + 39], fill=frame)
        d.line([ox + 4, oy + y0 + 32, ox + TILE - 5, oy + y0 + 32],
               fill=(168, 122, 76), width=3)
    for x0 in (0, TILE - 7):
        d.rectangle([ox + x0, oy, ox + x0 + 6, oy + TILE - 1],
                    fill=frame)
    grain(d, ox, oy, rnd, frame, 380 if realistic else 140, 10, 2)


def paint_frame(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13800 + tile)
    gilt = (196, 168, 106)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=gilt)
    grain(d, ox, oy, rnd, gilt, 420 if realistic else 150, 12, 2)
    # Canvas: sky gradient bands, sun, two green hills, path.
    for i in range(10):
        y0 = 14 + i * 6
        c = (150 + i * 6, 196 + i * 3, 226)
        d.rectangle([ox + 14, oy + y0, ox + TILE - 15,
                     oy + y0 + 5], fill=c)
    d.ellipse([ox + 82, oy + 24, ox + 108, oy + 50],
              fill=(248, 208, 84), outline=(232, 176, 60), width=3)
    d.polygon([(ox + 14, oy + 86), (ox + 58, oy + 56),
               (ox + 96, oy + 86), (ox + 96, oy + 114),
               (ox + 14, oy + 114)], fill=(96, 156, 82))
    d.polygon([(ox + 62, oy + 92), (ox + 96, oy + 68),
               (ox + TILE - 15, oy + 92), (ox + TILE - 15, oy + 114),
               (ox + 62, oy + 114)], fill=(72, 132, 66))
    d.polygon([(ox + 58, oy + 114), (ox + 68, oy + 88),
               (ox + 76, oy + 88), (ox + 80, oy + 114)],
              fill=(222, 204, 160))
    # Gilt frame rails with bevel lines + corner rosettes.
    for inset, col, w in ((2, (150, 120, 66), 4), (10, (226, 200, 138), 3)):
        d.rectangle([ox + inset, oy + inset,
                     ox + TILE - 1 - inset, oy + TILE - 1 - inset],
                    outline=col, width=w)
    for cx, cy in ((9, 9), (TILE - 10, 9), (9, TILE - 10),
                   (TILE - 10, TILE - 10)):
        d.ellipse([ox + cx - 5, oy + cy - 5, ox + cx + 5, oy + cy + 5],
                  fill=(232, 204, 140), outline=(150, 120, 66), width=2)


def paint_pot(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13800 + tile)
    terra = (184, 90, 58)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=terra)
    grain(d, ox, oy, rnd, terra, 520 if realistic else 190, 12, 2)
    # Foliage band across the top with a pink bloom.
    d.rectangle([ox, oy, ox + TILE - 1, oy + 52], fill=(86, 148, 72))
    grain(d, ox, oy, rnd, (86, 148, 72), 300 if realistic else 110, 14, 3)
    for cx, cy, r in ((64, 26, 17), (30, 36, 10), (98, 36, 10)):
        for k in range(6):
            import math
            a = k * math.pi / 3
            px = cx + int(math.cos(a) * r * 0.62)
            py = cy + int(math.sin(a) * r * 0.62)
            d.ellipse([ox + px - r // 2, oy + py - r // 2,
                       ox + px + r // 2, oy + py + r // 2],
                      fill=(232, 92, 120))
        d.ellipse([ox + cx - 6, oy + cy - 6, ox + cx + 6, oy + cy + 6],
                  fill=(250, 220, 110))
    # Pot rim, body shading and a painted stripe.
    d.rectangle([ox, oy + 52, ox + TILE - 1, oy + 66],
                fill=(204, 112, 74))
    d.line([ox, oy + 52, ox + TILE - 1, oy + 52],
           fill=(140, 62, 40), width=4)
    d.line([ox, oy + 66, ox + TILE - 1, oy + 66],
           fill=(140, 62, 40), width=3)
    d.rectangle([ox, oy + 88, ox + TILE - 1, oy + 97],
                fill=(240, 226, 200))
    for x in range(8, TILE, 24):
        d.polygon([(ox + x, oy + 97), (ox + x + 8, oy + 88),
                   (ox + x + 16, oy + 97)], fill=(168, 72, 48))
    d.rectangle([ox, oy + TILE - 12, ox + TILE - 1, oy + TILE - 1],
                fill=(152, 72, 46))


PAINTERS = {109: paint_bookshelf, 110: paint_frame, 111: paint_pot}


def process(path, realistic):
    img = Image.open(path).convert("RGBA")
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
