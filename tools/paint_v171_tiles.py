#!/usr/bin/env python3
"""Paint building-XX tile 136 into both shipped atlases (v1.71.0).

Original procedural drawing: stone balustrade — pale stone
face with turned-baluster silhouettes between two horizontal
rails and end-post bands.
Atlas grows 8x17 -> 8x18 (slot 136 starts the new
row; the old 136 slots were full); old tile numbers
unchanged. Mapped into the existing 256-colour palette;
old tiles stay pixel-identical.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 18


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_balustrade(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(17100 + tile)
    base = (184, 184, 192)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone flecks.
    for _ in range(520 if realistic else 300):
        x = rnd.randrange(TILE - 4)
        y = rnd.randrange(TILE - 4)
        shade = rnd.randint(-14, 14)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 2], fill=c)
    # Top and bottom rails with worn highlight edges.
    for ry in (8, 104):
        d.rectangle([ox, oy + ry, ox + TILE - 1, oy + ry + 13],
                    fill=(140, 140, 150))
        d.rectangle([ox, oy + ry, ox + TILE - 1, oy + ry + 3],
                    fill=(214, 214, 220))
        d.rectangle([ox, oy + ry + 11, ox + TILE - 1, oy + ry + 13],
                    fill=(108, 108, 118))
    # End-post bands.
    for px in (2, TILE - 14):
        d.rectangle([ox + px, oy, ox + px + 11, oy + TILE - 1],
                    fill=(156, 156, 166))
        d.rectangle([ox + px, oy, ox + px + 2, oy + TILE - 1],
                    fill=(214, 214, 220))
        d.rectangle([ox + px + 9, oy, ox + px + 11, oy + TILE - 1],
                    fill=(108, 108, 118))
    # Three turned balusters: narrow neck, round belly.
    for cx in (38, 64, 90):
        for y in range(22, 104):
            t = (y - 22) / 82.0
            # Belly profile: wide in the middle-lower third.
            import math
            half = 4 + int(7 * math.sin(math.pi * min(1.0, t * 1.15)) ** 1.5)
            d.rectangle([ox + cx - half, oy + y, ox + cx + half, oy + y],
                        fill=(206, 206, 214))
            d.rectangle([ox + cx - half, oy + y, ox + cx - half + 2, oy + y],
                        fill=(120, 120, 130))
            d.rectangle([ox + cx + half - 2, oy + y, ox + cx + half, oy + y],
                        fill=(226, 226, 232))
        # Collar rings top and bottom.
        for ry in (24, 96):
            d.rectangle([ox + cx - 8, oy + ry, ox + cx + 8, oy + ry + 5],
                        fill=(140, 140, 150))


PAINTERS = {136: paint_balustrade}


def process(path, realistic):
    # Map only the new tile into the atlas's existing palette,
    # so every old tile stays pixel-identical (no whole-atlas
    # re-quantize dither drift).
    img = Image.open(path)
    assert img.mode == "P", (path, img.mode)
    if img.height == (ROWS - 1) * TILE:
        # Grow one row (v1.71.0): palette and old pixels
        # carry over untouched, the new row starts empty.
        grown = Image.new("P", (img.width, ROWS * TILE), 0)
        grown.putpalette(img.getpalette())
        if "transparency" in img.info:
            grown.info["transparency"] = img.info["transparency"]
        grown.paste(img, (0, 0))
        img = grown
    assert img.height == ROWS * TILE, (path, img.size)
    canvas = img.convert("RGBA")
    for tile, fn in PAINTERS.items():
        ox, oy = origin(tile)
        canvas.paste((0, 0, 0, 0), (ox, oy, ox + TILE, oy + TILE))
        fn(canvas, tile, realistic)
        patch = canvas.crop((ox, oy, ox + TILE, oy + TILE))
        mapped = patch.convert("RGB").quantize(
            palette=img, dither=Image.FLOYDSTEINBERG)
        img.paste(mapped, (ox, oy))
    img.save(path, optimize=True)
    print(path, img.size)


if __name__ == "__main__":
    process("app/src/main/assets/textures/atlas.png", True)
    process("app/src/main/assets/textures/atlas_pixel.png", False)
