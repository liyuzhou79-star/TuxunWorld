#!/usr/bin/env python3
"""Repaint alpha-cutout plant tiles in both atlases (v4.3.0).

Crossed plants were grey boards: several tiles in both
atlases were fully opaque and the opaque-pass grey
fallback painted the rest. Every tile here is painted
on a transparent background with a thin, pointed,
per-type silhouette. Realistic atlas is supersampled;
pixel atlas is drawn on a 32px grid and scaled nearest.
"""
import math
import random
from PIL import Image, ImageDraw

TILE = 128


def blade(d, x, base, h, lean, w, color):
    tip = (x + lean, base - h)
    d.polygon([(x - w, base), (x + w, base), tip], fill=color)
    d.line([(x, base), tip], fill=tuple(min(255, c + 28)
           for c in color[:3]) + (255,), width=max(1, int(w // 2)))


def leaf(d, cx, cy, length, angle, w, color):
    tip = (cx + math.cos(angle) * length,
           cy + math.sin(angle) * length)
    px, py = -math.sin(angle) * w, math.cos(angle) * w
    mid = (cx + math.cos(angle) * length * 0.45,
           cy + math.sin(angle) * length * 0.45)
    d.polygon([(cx, cy), (mid[0] + px, mid[1] + py), tip,
               (mid[0] - px, mid[1] - py)], fill=color)
    d.line([(cx, cy), tip], fill=tuple(max(0, c - 30)
           for c in color[:3]) + (255,), width=2)


def greens(r, n=4):
    return [(38 + r.randint(0, 30), 118 + r.randint(0, 60),
             40 + r.randint(0, 22), 255) for _ in range(n)]


def grass(d, r, s):
    cols = greens(r)
    for i in range(13):
        x = (14 + i * 8.5 + r.uniform(-3, 3)) * s
        blade(d, x, 128 * s, r.uniform(58, 112) * s,
              r.uniform(-20, 20) * s, 3.2 * s, cols[i % 4])


def flower(d, r, s, petal, center):
    d.line([(64 * s, 128 * s), (60 * s, 84 * s),
            (64 * s, 52 * s)], fill=(46, 112, 44, 255),
           width=int(5 * s))
    leaf(d, 62 * s, 102 * s, 34 * s, -2.75, 8 * s,
         (54, 132, 52, 255))
    leaf(d, 62 * s, 90 * s, 30 * s, -0.35, 7 * s,
         (66, 148, 58, 255))
    for i in range(6):
        a = i * math.pi / 3 + 0.3
        leaf(d, 64 * s, 42 * s, 27 * s, a, 10 * s, petal)
    d.ellipse([54 * s, 32 * s, 74 * s, 52 * s], fill=center)


def berry_bush(d, r, s, berries=18):
    cols = greens(r)
    for i in range(46):
        cx, cy = r.uniform(16, 112) * s, r.uniform(14, 116) * s
        leaf(d, cx, cy, r.uniform(16, 30) * s,
             r.uniform(0, 6.28), 6 * s, cols[i % 4])
    for _ in range(berries):
        cx, cy = r.uniform(14, 114) * s, r.uniform(14, 112) * s
        rad = r.uniform(4.5, 7) * s
        d.ellipse([cx - rad, cy - rad, cx + rad, cy + rad],
                  fill=(198, 42, 70, 255))
        d.ellipse([cx - rad * 0.4, cy - rad * 0.5,
                   cx, cy - rad * 0.1], fill=(250, 170, 180, 255))


def wheat(d, r, s, ripe):
    stalk = (196, 158, 62, 255) if ripe else (86, 150, 60, 255)
    grain = (232, 190, 84, 255) if ripe else (120, 178, 76, 255)
    for i in range(7):
        x = (24 + i * 13 + r.uniform(-3, 3)) * s
        top = r.uniform(18, 40) * s
        d.line([(x, 128 * s), (x + r.uniform(-6, 6) * s, top)],
               fill=stalk, width=int(4 * s))
        for k in range(5):
            y = top + k * 9 * s
            leaf(d, x, y, 15 * s, -2.5, 4 * s, grain)
            leaf(d, x, y, 15 * s, -0.65, 4 * s, grain)
        blade(d, x, 128 * s, 52 * s, r.uniform(-16, 16) * s,
              2.6 * s, (70, 140, 56, 255))


def mushroom(d, r, s, cap, spots):
    d.polygon([(54 * s, 128 * s), (58 * s, 74 * s),
               (70 * s, 74 * s), (74 * s, 128 * s)],
              fill=(236, 224, 200, 255))
    d.pieslice([18 * s, 18 * s, 110 * s, 92 * s], 180, 360,
               fill=cap)
    d.rectangle([18 * s, 54 * s, 110 * s, 58 * s], fill=cap)
    if spots:
        for _ in range(9):
            cx, cy = r.uniform(32, 96) * s, r.uniform(26, 50) * s
            rad = r.uniform(3, 6) * s
            d.ellipse([cx - rad, cy - rad, cx + rad, cy + rad],
                      fill=(250, 246, 235, 255))


def dead_bush(d, r, s):
    col = (122, 96, 66, 255)

    def branch(x, y, angle, length, w):
        if length < 12 * s or w < 1:
            return
        tip = (x + math.cos(angle) * length,
               y + math.sin(angle) * length)
        d.line([(x, y), tip], fill=col, width=max(1, int(w)))
        branch(tip[0], tip[1], angle - r.uniform(0.25, 0.6),
               length * 0.72, w * 0.7)
        branch(tip[0], tip[1], angle + r.uniform(0.25, 0.6),
               length * 0.72, w * 0.7)

    for a in (-1.95, -1.57, -1.2):
        branch(64 * s, 128 * s, a, 52 * s, 6 * s)


def reed(d, r, s):
    for i in range(6):
        x = (22 + i * 17 + r.uniform(-4, 4)) * s
        top = r.uniform(10, 34) * s
        d.line([(x, 128 * s), (x + r.uniform(-5, 5) * s, top)],
               fill=(74, 138, 66, 255), width=int(4 * s))
        blade(d, x, 128 * s, r.uniform(70, 108) * s,
              r.uniform(-22, 22) * s, 2.6 * s, (88, 156, 70, 255))
        if i % 2 == 0:
            d.rounded_rectangle(
                [x - 5 * s, top + 14 * s, x + 5 * s,
                 top + 48 * s], radius=5 * s,
                fill=(110, 72, 38, 255))


def vine(d, r, s):
    cols = greens(r)
    for i in range(7):
        x = (10 + i * 18 + r.uniform(-4, 4)) * s
        length = r.uniform(70, 124) * s
        pts = [(x + math.sin(y / (18 * s) + i) * 6 * s, y)
               for y in range(0, int(length), max(2, int(8 * s)))]
        d.line(pts, fill=(52, 116, 48, 255), width=int(4 * s))
        for k, (px, py) in enumerate(pts[::2]):
            leaf(d, px, py, 17 * s,
                 0.5 if k % 2 else 2.6, 6 * s, cols[(i + k) % 4])


def big_leaf(d, r, s, bloom=None):
    leaf(d, 64 * s, 128 * s, 104 * s, -1.85, 17 * s,
         (34, 128, 58, 255))
    leaf(d, 64 * s, 128 * s, 112 * s, -1.35, 18 * s,
         (44, 148, 66, 255))
    leaf(d, 64 * s, 128 * s, 92 * s, -0.95, 15 * s,
         (56, 164, 74, 255))
    if bloom:
        for i in range(5):
            a = i * math.pi * 2 / 5 - 1.57
            leaf(d, 64 * s, 46 * s, 24 * s, a, 9 * s, bloom)
        d.ellipse([56 * s, 38 * s, 72 * s, 54 * s],
                  fill=(252, 214, 92, 255))


def bamboo(d, r, s):
    for i, x0 in enumerate((34, 64, 94)):
        x = x0 * s
        d.rectangle([x - 6 * s, 4 * s, x + 6 * s, 128 * s],
                    fill=(96, 168, 74, 255))
        d.rectangle([x - 6 * s, 4 * s, x - 2 * s, 128 * s],
                    fill=(128, 196, 96, 255))
        for y in (28, 56, 84, 112):
            d.rectangle([x - 7 * s, y * s, x + 7 * s,
                         (y + 4) * s], fill=(70, 138, 56, 255))
        for y in (22, 50, 78):
            leaf(d, x, y * s, 26 * s, -0.5 if i % 2 else -2.65,
                 5 * s, (74, 156, 66, 255))


def coral(d, r, s, col, tip_col):
    def branch(x, y, angle, length, w):
        if length < 14 * s:
            d.ellipse([x - 4 * s, y - 4 * s, x + 4 * s,
                       y + 4 * s], fill=tip_col)
            return
        tip = (x + math.cos(angle) * length,
               y + math.sin(angle) * length)
        d.line([(x, y), tip], fill=col, width=max(2, int(w)))
        branch(tip[0], tip[1], angle - r.uniform(0.3, 0.65),
               length * 0.74, w * 0.72)
        branch(tip[0], tip[1], angle + r.uniform(0.3, 0.65),
               length * 0.74, w * 0.72)

    for a in (-1.85, -1.57, -1.3):
        branch(64 * s, 128 * s, a, 46 * s, 11 * s)


def stalactite(d, r, s):
    for x0, length, w in ((26, 74, 13), (52, 112, 16),
                          (80, 88, 14), (104, 58, 11)):
        x = x0 * s
        d.polygon([(x - w * s, 0), (x + w * s, 0),
                   (x + r.uniform(-4, 4) * s, length * s)],
                  fill=(148, 134, 112, 255))
        d.polygon([(x - w * s, 0), (x, 0),
                   (x, length * 0.82 * s)],
                  fill=(172, 158, 132, 255))


def mangrove_root(d, r, s):
    col = (96, 70, 48, 255)
    for x0 in (14, 40, 64, 88, 114):
        x = x0 * s
        pts = [(64 * s, 0), ((64 + x0) / 2 * s, 58 * s),
               (x, 128 * s)]
        d.line(pts, fill=col, width=int(9 * s))
    d.line([(64 * s, 0), (64 * s, 44 * s)], fill=col,
           width=int(13 * s))


PAINTERS = {
    27: lambda d, r, s: berry_bush(d, r, s, 18),
    35: grass,
    36: lambda d, r, s: berry_bush(d, r, s, 10),
    37: lambda d, r, s: wheat(d, r, s, False),
    38: lambda d, r, s: wheat(d, r, s, True),
    40: lambda d, r, s: mushroom(d, r, s, (206, 48, 42, 255), True),
    41: lambda d, r, s: mushroom(d, r, s, (146, 102, 62, 255), False),
    42: lambda d, r, s: flower(d, r, s, (250, 206, 52, 255),
                               (214, 132, 34, 255)),
    43: lambda d, r, s: flower(d, r, s, (92, 138, 246, 255),
                               (250, 226, 120, 255)),
    44: dead_bush,
    45: reed,
    64: vine,
    67: lambda d, r, s: big_leaf(d, r, s),
    68: lambda d, r, s: big_leaf(d, r, s, (248, 116, 164, 255)),
    70: bamboo,
    72: lambda d, r, s: coral(d, r, s, (244, 120, 150, 255),
                              (255, 190, 205, 255)),
    73: lambda d, r, s: coral(d, r, s, (246, 140, 64, 255),
                              (255, 205, 140, 255)),
    74: stalactite,
    76: mangrove_root,
}


def paint(path, pixel):
    atlas = Image.open(path).convert("RGBA")
    for tile, painter in PAINTERS.items():
        r = random.Random(4300 + tile)
        if pixel:
            img = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
            painter(ImageDraw.Draw(img), r, 0.25)
            img = img.resize((TILE, TILE), Image.NEAREST)
        else:
            img = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
            painter(ImageDraw.Draw(img), r, 4.0)
            img = img.resize((TILE, TILE), Image.LANCZOS)
        col, row = tile % 8, tile // 8
        atlas.paste(img, (col * TILE, row * TILE))
        alpha = [p[3] for p in img.getdata()]
        transparent = sum(1 for a in alpha if a < 128) / len(alpha)
        print(path, tile, round(transparent, 3))
    atlas.save(path)


if __name__ == "__main__":
    base = "app/src/main/assets/textures/"
    paint(base + "atlas.png", pixel=False)
    paint(base + "atlas_pixel.png", pixel=True)
