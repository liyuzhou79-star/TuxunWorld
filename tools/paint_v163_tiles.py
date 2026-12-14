#!/usr/bin/env python3
"""Paint building-XVI tile 132 into both shipped atlases (v1.63.0).

Original procedural drawing: blue-pattern stairs — grey brick
courses with staggered joints, blue-grey fret bands and
diamond marks traced over the courses.
Atlas stays 8x17 (slot 132 was empty); old tile numbers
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


def paint_blue_pattern_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(16300 + tile)
    base = (132, 138, 150)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Stone flecks.
    for _ in range(520 if realistic else 300):
        x = rnd.randrange(TILE - 4)
        y = rnd.randrange(TILE - 4)
        shade = rnd.randint(-16, 16)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 2],
                    fill=c)
    # Brick courses with staggered joints.
    mortar = (96, 104, 118)
    for row in range(4):
        y0 = row * 32
        d.rectangle([ox, oy + y0 + 28, ox + TILE - 1, oy + y0 + 31],
                    fill=mortar)
        joint = 60 if row % 2 == 0 else 28
        for jx in (joint, joint + 64):
            if jx < TILE:
                d.rectangle([ox + jx, oy + y0, ox + jx + 3,
                             oy + y0 + 31], fill=mortar)
    # Blue fret bands along each course.
    blue = (70, 96, 150)
    blue_light = (120, 150, 196)
    for row in range(4):
        y0 = row * 32
        for x in range(0, TILE, 16):
            # Stepped fret segment.
            d.rectangle([ox + x + 2, oy + y0 + 4,
                         ox + x + 13, oy + y0 + 6], fill=blue)
            d.rectangle([ox + x + 11, oy + y0 + 4,
                         ox + x + 13, oy + y0 + 12], fill=blue)
            d.rectangle([ox + x + 5, oy + y0 + 10,
                         ox + x + 13, oy + y0 + 12], fill=blue)
            d.rectangle([ox + x + 5, oy + y0 + 10,
                         ox + x + 7, oy + y0 + 17], fill=blue)
            d.rectangle([ox + x + 5, oy + y0 + 15,
                         ox + x + 11, oy + y0 + 17], fill=blue)
        # Diamond marks between frets.
        for cx in (24, 56, 88, 120):
            cy = y0 + 21
            d.polygon([(ox + cx, oy + cy - 5), (ox + cx + 5, oy + cy),
                       (ox + cx, oy + cy + 5), (ox + cx - 5, oy + cy)],
                      outline=blue, width=2)
            d.rectangle([ox + cx - 1, oy + cy - 1,
                         ox + cx + 1, oy + cy + 1], fill=blue_light)
    # Pale worn tread band.
    d.rectangle([ox, oy + 56, ox + TILE - 1, oy + 61],
                fill=(168, 174, 186))


PAINTERS = {132: paint_blue_pattern_stairs}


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
