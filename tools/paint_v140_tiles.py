#!/usr/bin/env python3
"""Paint building-IV tiles 112..114 into both shipped atlases (v1.40.0).

Original procedural drawing: a wooden table top with a red cloth
edge, a slatted wooden chair back, and bench planks. The atlas
grows from 8x14 to 8x15 (1024x1920); old tile numbers unchanged.
Re-quantized to 256-colour palette. Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 15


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


def planks(d, ox, oy, rnd, base, dark, light, realistic, step=32):
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 520 if realistic else 190, 12, 2)
    for y in range(0, TILE, step):
        d.line([ox, oy + y, ox + TILE - 1, oy + y], fill=dark, width=3)
        d.line([ox, oy + y + 3, ox + TILE - 1, oy + y + 3],
               fill=light, width=2)
    # Wood knots.
    for cx, cy in ((30, 46), (92, 78), (58, 108)):
        d.ellipse([ox + cx - 7, oy + cy - 5, ox + cx + 7, oy + cy + 5],
                  outline=dark, width=3)
        d.ellipse([ox + cx - 3, oy + cy - 2, ox + cx + 3, oy + cy + 2],
                  fill=dark)


def paint_table(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14000 + tile)
    planks(d, ox, oy, rnd, (168, 116, 62), (128, 84, 42),
           (196, 150, 92), realistic)
    # Red cloth runner down the middle with a cream stripe.
    d.rectangle([ox + 44, oy, ox + 83, oy + TILE - 1], fill=(188, 54, 54))
    grain(d, ox + 44, oy, rnd, (188, 54, 54), 160 if realistic else 60, 10, 2)
    d.rectangle([ox + 60, oy, ox + 67, oy + TILE - 1],
                fill=(240, 226, 196))
    d.line([ox + 44, oy, ox + 44, oy + TILE - 1], fill=(140, 36, 36),
           width=3)
    d.line([ox + 83, oy, ox + 83, oy + TILE - 1], fill=(140, 36, 36),
           width=3)
    # Cloth edge fringe top and bottom.
    for x in range(46, 84, 6):
        d.line([ox + x, oy, ox + x, oy + 7], fill=(240, 226, 196), width=2)
        d.line([ox + x, oy + TILE - 8, ox + x, oy + TILE - 1],
               fill=(240, 226, 196), width=2)


def paint_chair(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14000 + tile)
    base = (150, 104, 58)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 520 if realistic else 190, 12, 2)
    # Vertical slats with lit edges.
    for x in range(0, TILE, 32):
        d.line([ox + x, oy, ox + x, oy + TILE - 1], fill=(112, 74, 38),
               width=4)
        d.line([ox + x + 4, oy, ox + x + 4, oy + TILE - 1],
               fill=(182, 134, 80), width=2)
    # Two horizontal back rails.
    for y0 in (26, 82):
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 17],
                    fill=(172, 122, 68))
        d.line([ox, oy + y0, ox + TILE - 1, oy + y0],
               fill=(204, 160, 100), width=3)
        d.line([ox, oy + y0 + 17, ox + TILE - 1, oy + y0 + 17],
               fill=(112, 74, 38), width=3)
        for cx in (16, 112):
            d.ellipse([ox + cx - 4, oy + y0 + 5, ox + cx + 4,
                       oy + y0 + 13], fill=(96, 62, 32))


def paint_bench(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14000 + tile)
    planks(d, ox, oy, rnd, (176, 130, 74), (132, 92, 48),
           (208, 166, 106), realistic, step=42)
    # Worn pale patch in the middle of the seat.
    d.ellipse([ox + 34, oy + 44, ox + 94, oy + 84],
              fill=(196, 152, 96))
    grain(d, ox + 34, oy + 44, rnd, (196, 152, 96),
          120 if realistic else 40, 8, 2)


PAINTERS = {112: paint_table, 113: paint_chair, 114: paint_bench}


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
