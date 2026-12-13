#!/usr/bin/env python3
"""Extend both texture atlases from 8x5 to 8x6 (v1.15.0).

Tiles 40..45 (red/brown mushroom, yellow/blue flower, dead bush,
reed) are original procedural drawings by this project — no third
party material — drawn twice: a detailed 128px version for the
realistic style (atlas.png) and a chunky 32px version upscaled with
nearest-neighbour for the pixel style (atlas_pixel.png). Existing
tiles are copied untouched. Safe to re-run.
"""
import os
import random
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), "..",
                    "app", "src", "main", "assets", "textures")
TILE = 128
COLS, ROWS = 8, 6


def noise_patch(draw, box, base, spread, rnd, count=500):
    x0, y0, x1, y1 = box
    for _ in range(count):
        x = rnd.randint(x0, x1)
        y = rnd.randint(y0, y1)
        d = rnd.randint(-spread, spread)
        c = tuple(max(0, min(255, v + d)) for v in base) + (255,)
        draw.point((x, y), fill=c)


def mushroom(size, cap, detailed):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    s = size / 32.0
    # Stem with soft side shading.
    d.rectangle([13 * s, 16 * s, 19 * s, 32 * s], fill=(238, 228, 204, 255))
    d.rectangle([17 * s, 16 * s, 19 * s, 32 * s], fill=(214, 198, 168, 255))
    # Domed cap: stacked ellipses, darker rim.
    d.ellipse([3 * s, 3 * s, 29 * s, 19 * s], fill=cap + (255,))
    d.ellipse([6 * s, 3 * s, 26 * s, 15 * s],
              fill=tuple(min(255, v + 26) for v in cap) + (255,))
    d.rectangle([3 * s, 15 * s, 29 * s, 18 * s],
                fill=tuple(max(0, v - 42) for v in cap) + (255,))
    rnd = random.Random(7101 + cap[0])
    for _ in range(14 if detailed else 7):
        x = rnd.uniform(6, 24) * s
        y = rnd.uniform(5, 13) * s
        r = rnd.uniform(1.2, 2.6) * s
        d.ellipse([x - r, y - r * 0.7, x + r, y + r * 0.7],
                  fill=(250, 244, 224, 255))
    if detailed:
        noise_patch(d, (int(4 * s), int(4 * s), int(28 * s), int(17 * s)),
                    cap, 18, rnd, 700)
        im = im.filter(ImageFilter.GaussianBlur(0.6))
    return im


def flower(size, petal, detailed):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    s = size / 32.0
    d.line([16 * s, 32 * s, 16 * s, 13 * s], fill=(56, 120, 42, 255),
           width=max(2, int(2 * s)))
    d.ellipse([6 * s, 20 * s, 16 * s, 26 * s], fill=(76, 156, 52, 255))
    d.ellipse([16 * s, 23 * s, 26 * s, 29 * s], fill=(64, 138, 46, 255))
    rnd = random.Random(7301 + petal[0])
    for cx, cy in [(16, 4), (9, 8), (23, 8), (11, 15), (21, 15)]:
        d.ellipse([(cx - 4) * s, (cy - 4) * s, (cx + 4) * s, (cy + 4) * s],
                  fill=petal + (255,))
        d.ellipse([(cx - 2.4) * s, (cy - 2.8) * s,
                   (cx + 2.4) * s, (cy + 2) * s],
                  fill=tuple(min(255, v + 30) for v in petal) + (255,))
    d.ellipse([13 * s, 7 * s, 19 * s, 13 * s], fill=(248, 196, 64, 255))
    d.ellipse([14.5 * s, 8 * s, 17.5 * s, 11 * s], fill=(252, 220, 120, 255))
    if detailed:
        noise_patch(d, (int(5 * s), int(1 * s), int(27 * s), int(19 * s)),
                    petal, 16, rnd, 500)
        im = im.filter(ImageFilter.GaussianBlur(0.6))
    return im


def dead_bush(size, detailed):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    s = size / 32.0
    rnd = random.Random(7501)
    branches = [((16, 32), (16, 16)), ((16, 24), (6, 9)),
                ((16, 22), (26, 7)), ((16, 26), (9, 14)),
                ((16, 25), (23, 15)), ((16, 18), (15, 4)),
                ((11, 16), (4, 18)), ((21, 14), (28, 17)),
                ((13, 20), (7, 22)), ((19, 19), (25, 23))]
    for (x0, y0), (x1, y1) in branches:
        d.line([x0 * s, y0 * s, x1 * s, y1 * s], fill=(128, 94, 54, 255),
               width=max(2, int(1.8 * s)))
        d.line([x0 * s, y0 * s, x1 * s, y1 * s], fill=(154, 118, 70, 255),
               width=max(1, int(0.9 * s)))
    if detailed:
        noise_patch(d, (int(3 * s), int(3 * s), int(29 * s), int(31 * s)),
                    (140, 106, 62), 22, rnd, 260)
    return im


def reed(size, detailed):
    im = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    s = size / 32.0
    rnd = random.Random(7601)
    for x in (7, 13, 19, 25):
        d.line([x * s, 32 * s, x * s, 7 * s], fill=(72, 138, 56, 255),
               width=max(2, int(2 * s)))
        d.line([(x + 1) * s, 32 * s, (x + 1) * s, 9 * s],
               fill=(56, 112, 44, 255), width=max(1, int(1 * s)))
        # Cattail head.
        d.rounded_rectangle([(x - 1.6) * s, 3 * s, (x + 1.6) * s, 11 * s],
                            radius=1.6 * s, fill=(122, 80, 44, 255))
        d.line([x * s, 3 * s, x * s, 0.5 * s], fill=(150, 112, 66, 255),
               width=max(1, int(1 * s)))
        # Long leaves.
        d.line([x * s, 24 * s, (x - 5) * s, 13 * s],
               fill=(96, 168, 70, 255), width=max(1, int(1.4 * s)))
        d.line([x * s, 27 * s, (x + 5) * s, 16 * s],
               fill=(82, 148, 60, 255), width=max(1, int(1.4 * s)))
    if detailed:
        noise_patch(d, (int(2 * s), int(8 * s), int(30 * s), int(31 * s)),
                    (80, 146, 60), 20, rnd, 420)
        im = im.filter(ImageFilter.GaussianBlur(0.5))
    return im


def tiles(size, detailed):
    return [
        mushroom(size, (198, 52, 48), detailed),
        mushroom(size, (154, 102, 62), detailed),
        flower(size, (244, 196, 52), detailed),
        flower(size, (96, 128, 236), detailed),
        dead_bush(size, detailed),
        reed(size, detailed),
    ]


def extend(name, detailed):
    path = os.path.join(ROOT, name)
    src = Image.open(path).convert("RGBA")
    out = Image.new("RGBA", (COLS * TILE, ROWS * TILE), (0, 0, 0, 0))
    out.paste(src, (0, 0))
    if detailed:
        new_tiles = tiles(TILE, True)
    else:
        new_tiles = [t.resize((TILE, TILE), Image.NEAREST)
                     for t in tiles(32, False)]
    for i, tile in enumerate(new_tiles):
        idx = 40 + i
        out.paste(tile, ((idx % COLS) * TILE, (idx // COLS) * TILE))
    # Ship paletted like the v1.11 atlases: full RGBA re-saves were
    # 3.5x larger for no visible gain at tile scale. Quantizing the
    # RGBA image keeps per-index alpha (glass/water/decorations).
    paletted = out.quantize(colors=256, method=Image.Quantize.FASTOCTREE)
    paletted.save(path, optimize=True)
    print("wrote", path, out.size, os.path.getsize(path))


if __name__ == "__main__":
    extend("atlas.png", detailed=True)
    extend("atlas_pixel.png", detailed=False)
