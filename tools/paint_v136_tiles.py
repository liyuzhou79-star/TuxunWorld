#!/usr/bin/env python3
"""Paint building-II tiles 103..108 into both shipped atlases (v1.36.0).

Original procedural drawing: woven red/blue carpet with border and
diamond motif, a fence gate with rails and diagonal brace, sooty
chimney brick, and cyan/pink tinted glass with sky sheen. Atlases
grow from 8x13 to 8x14; old tile numbers unchanged. Re-quantized
to 256-colour palette. Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 14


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
        rnd = random.Random(13600 + tile)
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


def paint_gate(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13600 + tile)
    base = (196, 154, 92)
    dark = (132, 96, 54)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 520 if realistic else 190, 12)
    # Vertical pickets.
    for x in range(0, TILE, 32):
        d.rectangle([ox + x, oy, ox + x + 4, oy + TILE - 1], fill=dark)
        d.rectangle([ox + x + 5, oy, ox + x + 8, oy + TILE - 1],
                    fill=(222, 182, 118))
    # Two horizontal rails.
    for y0 in (22, 88):
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 17],
                    fill=(168, 124, 70))
        d.line([ox, oy + y0, ox + TILE - 1, oy + y0], fill=dark, width=3)
        d.line([ox, oy + y0 + 17, ox + TILE - 1, oy + y0 + 17],
               fill=dark, width=3)
    # Diagonal brace between the rails.
    d.polygon([(ox + 8, oy + 102), (ox + 104, oy + 28),
               (ox + 120, oy + 28), (ox + 24, oy + 102)],
              fill=(178, 134, 76), outline=dark)
    # Iron hinge straps + ring handle.
    for y0 in (26, 92):
        d.rectangle([ox, oy + y0, ox + 34, oy + y0 + 9],
                    fill=(70, 72, 80))
        d.ellipse([ox + 4, oy + y0 + 1, ox + 11, oy + y0 + 8],
                  fill=(150, 154, 164))
    d.ellipse([ox + 98, oy + 56, ox + 120, oy + 78],
              outline=(70, 72, 80), width=5)


def paint_chimney(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13600 + tile)
    base = (138, 74, 58)
    mortar = (150, 132, 118)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=mortar)
    # Staggered brick courses.
    for row in range(4):
        y0 = row * 32
        off = 0 if row % 2 == 0 else 32
        for col in range(-1, 3):
            x0 = col * 64 + off
            shade = rnd.randint(-12, 12)
            c = tuple(max(0, min(255, v + shade)) for v in base)
            d.rectangle([ox + x0 + 3, oy + y0 + 3,
                         ox + x0 + 60, oy + y0 + 28], fill=c)
            d.line([ox + x0 + 3, oy + y0 + 3, ox + x0 + 60, oy + y0 + 3],
                   fill=(176, 104, 84), width=3)
            d.line([ox + x0 + 3, oy + y0 + 28, ox + x0 + 60, oy + y0 + 28],
                   fill=(96, 48, 38), width=3)
    grain(d, ox, oy, rnd, base, 420 if realistic else 150, 12, 2)
    # Soot darkening toward the top.
    for _ in range(500 if realistic else 220):
        x = rnd.randrange(TILE)
        y = int(rnd.random() ** 2 * 52)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 3],
                    fill=(56, 48, 46))


def glass(base, sheen, edge):
    def paint(img, tile, realistic):
        ox, oy = origin(tile)
        d = ImageDraw.Draw(img)
        rnd = random.Random(13600 + tile)
        d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
        grain(d, ox, oy, rnd, base, 320 if realistic else 110, 8, 3)
        # Diagonal sky sheen bands.
        for i in range(3):
            x0 = 6 + i * 40
            d.polygon([(ox + x0, oy + 112), (ox + x0 + 24, oy + 16),
                       (ox + x0 + 38, oy + 16), (ox + x0 + 14, oy + 112)],
                      fill=sheen)
        # Bright edge frame so panes read as glass blocks.
        d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1],
                    outline=edge, width=6)
        d.rectangle([ox + 10, oy + 10, ox + TILE - 11, oy + TILE - 11],
                    outline=sheen, width=2)
    return paint


PAINTERS = {
    103: carpet((168, 48, 56), (232, 196, 120), (250, 226, 160)),
    104: carpet((52, 76, 168), (196, 220, 240), (240, 248, 255)),
    105: paint_gate,
    106: paint_chimney,
    107: glass((122, 216, 232), (220, 250, 252), (84, 190, 214)),
    108: glass((242, 168, 200), (255, 230, 242), (228, 128, 172)),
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
