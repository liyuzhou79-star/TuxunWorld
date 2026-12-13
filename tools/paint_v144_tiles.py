#!/usr/bin/env python3
"""Paint building-VI tiles 119..122 into both shipped atlases (v1.44.0).

Original procedural drawing: woven yellow/green/purple/white
carpet with border and diamond motif, same family as the red/blue
carpet of v1.36.0. Atlases grow from 8x15 to 8x16; old tile
numbers unchanged. Re-quantized to 256-colour palette. Run from
repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 16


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


def carpet(base, trim, motif):
    def paint(img, tile, realistic):
        ox, oy = origin(tile)
        d = ImageDraw.Draw(img)
        rnd = random.Random(14400 + tile)
        d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
        grain(d, ox, oy, rnd, base, 650 if realistic else 240, 12, 2)
        # Woven cross-hatch.
        step = 6 if realistic else 8
        for i in range(0, TILE, step):
            d.line([ox + i, oy, ox + i, oy + TILE - 1],
                   fill=tuple(max(0, v - 18) for v in base), width=1)
        # Double border.
        for inset, w in ((6, 5), (16, 3)):
            d.rectangle([ox + inset, oy + inset,
                         ox + TILE - 1 - inset, oy + TILE - 1 - inset],
                        outline=trim, width=w)
        # Centre diamond motif + corner diamonds.
        for cx, cy, r in ((64, 64, 26), (30, 30, 10), (98, 30, 10),
                          (30, 98, 10), (98, 98, 10)):
            d.polygon([(ox + cx, oy + cy - r), (ox + cx + r, oy + cy),
                       (ox + cx, oy + cy + r), (ox + cx - r, oy + cy)],
                      outline=motif, width=4)
            d.ellipse([ox + cx - 4, oy + cy - 4,
                       ox + cx + 4, oy + cy + 4], fill=motif)
    return paint


PAINTERS = {
    119: carpet((214, 168, 52), (150, 96, 40), (250, 232, 170)),
    120: carpet((72, 140, 64), (226, 238, 190), (240, 248, 210)),
    121: carpet((116, 72, 150), (232, 206, 248), (248, 236, 255)),
    122: carpet((238, 234, 222), (178, 164, 140), (196, 178, 148)),
}


def process(path, realistic):
    img = Image.open(path).convert("RGBA")
    if img.height < ROWS * TILE:
        grown = Image.new("RGBA", (img.width, ROWS * TILE), (0, 0, 0, 0))
        grown.paste(img, (0, 0))
        img = grown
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
