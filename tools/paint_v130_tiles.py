#!/usr/bin/env python3
"""Paint building tiles 92..102 into both shipped atlases (v1.30.0).

Original procedural drawing: dyed wool in four colours (fleece
clumps), overlapping roof tiles, a framed glass window, a fluted
stone pillar (side + top), a wooden beam (grain side + end rings)
and a glowing lantern. Atlases grow from 8x12 to 8x13; old tile
numbers unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import math
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 13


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


def wool(base, hi, lo):
    def paint(img, tile, realistic):
        ox, oy = origin(tile)
        d = ImageDraw.Draw(img)
        rnd = random.Random(13000 + tile)
        d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
        grain(d, ox, oy, rnd, base, 700 if realistic else 260, 14)
        # Curly fleece clumps: light rounded blobs, dark underside.
        for _ in range(90 if realistic else 54):
            x = rnd.randrange(-6, TILE - 12)
            y = rnd.randrange(-6, TILE - 12)
            w = rnd.randint(13, 22)
            d.ellipse([ox + x, oy + y, ox + x + w, oy + y + w * 3 // 4],
                      fill=hi)
            d.arc([ox + x, oy + y, ox + x + w, oy + y + w * 3 // 4],
                  start=15, end=165, fill=lo, width=3)
    return paint


def paint_roof(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13000 + tile)
    base = (122, 74, 82)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Four rows of overlapping curved tiles, staggered seams.
    for row in range(4):
        y0 = row * 32
        off = 0 if row % 2 == 0 else 16
        for col in range(-1, 5):
            x0 = col * 32 + off
            shade = rnd.randint(-10, 10)
            c = tuple(max(0, min(255, v + shade)) for v in (138, 86, 94))
            d.rectangle([ox + x0, oy + y0, ox + x0 + 31, oy + y0 + 31],
                        fill=c)
            # Curved highlight down the tile centre.
            d.rectangle([ox + x0 + 11, oy + y0 + 2,
                         ox + x0 + 20, oy + y0 + 29],
                        fill=(166, 110, 116))
            d.line([ox + x0, oy + y0, ox + x0, oy + y0 + 31],
                   fill=(80, 46, 54), width=3)
        d.rectangle([ox, oy + y0, ox + TILE - 1, oy + y0 + 3],
                    fill=(176, 124, 128))
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1, oy + y0 + 31],
                    fill=(70, 40, 48))
    grain(d, ox, oy, rnd, base, 420 if realistic else 150, 12, 2)


def paint_window(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13000 + tile)
    glass = (176, 220, 238)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=glass)
    grain(d, ox, oy, rnd, glass, 320 if realistic else 110, 8, 3)
    # Diagonal sky sheen across the panes.
    for i in range(3):
        x0 = 8 + i * 38
        d.polygon([(ox + x0, oy + 108), (ox + x0 + 26, oy + 20),
                   (ox + x0 + 40, oy + 20), (ox + x0 + 14, oy + 108)],
                  fill=(226, 244, 250))
    frame = (150, 104, 58)
    dark = (116, 78, 42)
    # Outer frame + cross mullions.
    d.rectangle([ox, oy, ox + TILE - 1, oy + 13], fill=frame)
    d.rectangle([ox, oy + TILE - 14, ox + TILE - 1, oy + TILE - 1],
                fill=dark)
    d.rectangle([ox, oy, ox + 13, oy + TILE - 1], fill=frame)
    d.rectangle([ox + TILE - 14, oy, ox + TILE - 1, oy + TILE - 1],
                fill=dark)
    d.rectangle([ox + 60, oy, ox + 67, oy + TILE - 1], fill=frame)
    d.rectangle([ox, oy + 60, ox + TILE - 1, oy + 67], fill=frame)
    d.line([ox, oy + 13, ox + TILE - 1, oy + 13], fill=dark, width=2)
    d.line([ox + 13, oy, ox + 13, oy + TILE - 1], fill=dark, width=2)
    grain(d, ox, oy, rnd, frame, 140 if realistic else 50, 12, 2)


def paint_pillar_side(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13000 + tile)
    base = (154, 154, 162)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 620 if realistic else 220, 10)
    # Vertical flutes: dark groove + light ridge.
    for x in (14, 42, 70, 98):
        d.rectangle([ox + x, oy, ox + x + 5, oy + TILE - 1],
                    fill=(116, 116, 126))
        d.rectangle([ox + x + 6, oy, ox + x + 9, oy + TILE - 1],
                    fill=(192, 192, 200))
    # Capital and plinth bands.
    d.rectangle([ox, oy, ox + TILE - 1, oy + 15], fill=(180, 180, 188))
    d.rectangle([ox, oy + 16, ox + TILE - 1, oy + 20],
                fill=(102, 102, 112))
    d.rectangle([ox, oy + TILE - 16, ox + TILE - 1, oy + TILE - 1],
                fill=(130, 130, 140))
    d.rectangle([ox, oy + TILE - 21, ox + TILE - 1, oy + TILE - 17],
                fill=(102, 102, 112))


def paint_pillar_top(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13000 + tile)
    base = (168, 168, 176)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 560 if realistic else 200, 10)
    d.rectangle([ox + 3, oy + 3, ox + TILE - 4, oy + TILE - 4],
                outline=(200, 200, 208), width=4)
    d.rectangle([ox + 20, oy + 20, ox + TILE - 21, oy + TILE - 21],
                outline=(130, 130, 140), width=5)
    d.ellipse([ox + 48, oy + 48, ox + 79, oy + 79],
              outline=(140, 140, 150), width=4)


def paint_beam_side(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13000 + tile)
    base = (130, 88, 50)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 520 if realistic else 190, 12)
    # Long grain streaks along the beam.
    for _ in range(26 if realistic else 14):
        y = rnd.randrange(TILE)
        dark = rnd.random() < 0.6
        c = (96, 62, 34) if dark else (164, 116, 68)
        x0 = rnd.randrange(0, 40)
        d.line([ox + x0, oy + y, ox + x0 + rnd.randint(50, 110), oy + y],
               fill=c, width=rnd.randint(2, 4))
    # One knot.
    d.ellipse([ox + 84, oy + 52, ox + 106, oy + 74], fill=(104, 68, 38))
    d.ellipse([ox + 91, oy + 59, ox + 99, oy + 67], fill=(74, 46, 26))


def paint_beam_end(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13000 + tile)
    base = (198, 156, 98)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 380 if realistic else 140, 9, 2)
    # Concentric growth rings around an off-centre heart.
    cx, cy = 62, 66
    for r in range(58, 4, -9):
        d.ellipse([ox + cx - r, oy + cy - r, ox + cx + r, oy + cy + r],
                  outline=(152, 110, 64), width=3)
    d.ellipse([ox + cx - 5, oy + cy - 5, ox + cx + 5, oy + cy + 5],
              fill=(122, 84, 46))
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1],
                outline=(110, 74, 42), width=5)


def paint_lantern(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(13000 + tile)
    base = (250, 196, 92)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 420 if realistic else 150, 10, 3)
    # Vertical ribs of the paper shade.
    for x in (18, 46, 74, 102):
        d.rectangle([ox + x, oy, ox + x + 4, oy + TILE - 1],
                    fill=(216, 142, 54))
    # Bright core.
    for r, c in ((34, (255, 222, 140)), (24, (255, 234, 170)),
                 (14, (255, 244, 204))):
        d.ellipse([ox + 64 - r, oy + 64 - r, ox + 64 + r, oy + 64 + r],
                  fill=c)
    # Dark cap and base.
    d.rectangle([ox, oy, ox + TILE - 1, oy + 13], fill=(84, 56, 36))
    d.rectangle([ox, oy + TILE - 14, ox + TILE - 1, oy + TILE - 1],
                fill=(84, 56, 36))
    d.rectangle([ox, oy + 14, ox + TILE - 1, oy + 17],
                fill=(196, 128, 48))
    d.rectangle([ox, oy + TILE - 18, ox + TILE - 1, oy + TILE - 15],
                fill=(196, 128, 48))


PAINTERS = {
    92: wool((186, 52, 52), (214, 84, 84), (140, 36, 36)),
    93: wool((58, 86, 186), (92, 122, 220), (40, 60, 140)),
    94: wool((232, 186, 52), (250, 214, 96), (190, 146, 32)),
    95: wool((72, 150, 62), (106, 184, 92), (48, 112, 42)),
    96: paint_roof,
    97: paint_window,
    98: paint_pillar_side,
    99: paint_pillar_top,
    100: paint_beam_side,
    101: paint_beam_end,
    102: paint_lantern,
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
