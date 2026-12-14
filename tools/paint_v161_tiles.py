#!/usr/bin/env python3
"""Paint building-XV tile 131 into both shipped atlases (v1.61.0).

Original procedural drawing: mossy stairs — grey brick
courses with staggered joints and moss-green patches
creeping over the mortar lines.
Atlas stays 8x17 (slot 131 was empty); old tile numbers
unchanged. Mapped into the existing 256-colour palette;
old tiles stay pixel-identical.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 17


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_mossy_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(16100 + tile)
    base = (128, 134, 122)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone flecks.
    for _ in range(520 if realistic else 300):
        x = rnd.randrange(TILE - 4)
        y = rnd.randrange(TILE - 4)
        shade = rnd.randint(-18, 18)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 2],
                    fill=c)
    # Brick courses with staggered joints.
    mortar = (92, 98, 88)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1, oy + y0 + 31],
                    fill=mortar)
        joint = 60 if row % 2 == 0 else 28
        for jx in (joint, joint + 64):
            if jx < TILE:
                d.rectangle([ox + jx, oy + y0, ox + jx + 3,
                             oy + y0 + 31], fill=mortar)
    # Moss patches creeping over the joints.
    moss = (96, 138, 78)
    moss_dark = (74, 112, 60)
    moss_light = (128, 166, 96)
    for _ in range(46 if realistic else 30):
        x = rnd.randrange(4, TILE - 24)
        y = rnd.randrange(4, TILE - 16)
        w = rnd.randint(10, 26 if realistic else 18)
        h = rnd.randint(5, 12)
        d.ellipse([ox + x, oy + y, ox + x + w, oy + y + h],
                  fill=moss_dark)
        d.ellipse([ox + x + 2, oy + y + 1, ox + x + w - 3,
                   oy + y + h - 2], fill=moss)
        for _ in range(6):
            fx = x + rnd.randrange(max(2, w - 4))
            fy = y + rnd.randrange(max(2, h - 2))
            d.rectangle([ox + fx, oy + fy, ox + fx + 2, oy + fy + 1],
                        fill=moss_light)
    # Pale worn tread band.
    d.rectangle([ox, oy + 56, ox + TILE - 1, oy + 61],
                fill=(158, 164, 150))


PAINTERS = {131: paint_mossy_stairs}


def process(path, realistic):
    # Map only the new tile into the atlas's existing palette,
    # so every old tile stays pixel-identical (no whole-atlas
    # re-quantize dither drift).
    img = Image.open(path)
    assert img.height == ROWS * TILE, (path, img.size)
    assert img.mode == "P", (path, img.mode)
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
