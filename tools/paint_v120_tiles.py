#!/usr/bin/env python3
"""Paint star-sand dimension tiles 50..55 into both shipped atlases.

Original procedural drawing (v1.20.0): star gate portal sheet, star
sand, ember rock, ember ore, lava and ember block. Pixel atlas gets
crisp shapes; realistic atlas gets the same layout with grain and soft
shading. Existing tiles keep their numbers. Run from repo root.
Safe to re-run.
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


def flecks(d, ox, oy, rnd, color, count, size=2):
    for _ in range(count):
        x = rnd.randrange(TILE - size)
        y = rnd.randrange(TILE - size)
        d.rectangle([ox + x, oy + y, ox + x + size - 1, oy + y + size - 1],
                    fill=color)


def paint_star_gate(img, realistic):
    ox, oy = origin(50)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12050)
    base = (58, 36, 110)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 700 if realistic else 220, 26)
    # Swirling bands.
    for i in range(6):
        y = oy + 10 + i * 20
        d.arc([ox + 8, y - 26, ox + TILE - 8, y + 26], start=200, end=340,
              fill=(122, 90, 232), width=5 if realistic else 4)
    flecks(d, ox, oy, rnd, (230, 220, 255), 90 if realistic else 55, 2)
    flecks(d, ox, oy, rnd, (170, 140, 255), 60, 3)
    # Bright rim.
    d.rectangle([ox + 2, oy + 2, ox + TILE - 3, oy + TILE - 3],
                outline=(196, 156, 255), width=6)
    d.rectangle([ox + 10, oy + 10, ox + TILE - 11, oy + TILE - 11],
                outline=(140, 104, 232), width=3)


def paint_star_sand(img, realistic):
    ox, oy = origin(51)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12051)
    base = (196, 178, 226)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 1000 if realistic else 320, 18)
    flecks(d, ox, oy, rnd, (240, 232, 255), 110, 2)
    flecks(d, ox, oy, rnd, (150, 120, 196), 50, 3)
    flecks(d, ox, oy, rnd, (255, 214, 140), 24, 2)


def paint_ember_rock(img, realistic):
    ox, oy = origin(52)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12052)
    base = (66, 46, 50)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 900 if realistic else 300, 20)
    # Dark cracks with a few glowing seams.
    for _ in range(9):
        x = ox + rnd.randrange(TILE)
        y = oy + rnd.randrange(TILE)
        pts = [(x, y)]
        for _ in range(4):
            x += rnd.randint(-22, 22)
            y += rnd.randint(-8, 26)
            pts.append((x, y))
        d.line(pts, fill=(38, 26, 30), width=3)
    for _ in range(4):
        x = ox + rnd.randrange(TILE)
        y = oy + rnd.randrange(TILE)
        pts = [(x, y), (x + rnd.randint(-18, 18), y + rnd.randint(10, 30))]
        d.line(pts, fill=(255, 110, 40), width=2)


def paint_ember_ore(img, realistic):
    ox, oy = origin(53)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12053)
    base = (66, 46, 50)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 800 if realistic else 260, 20)
    for _ in range(9):
        cx = ox + 14 + rnd.randrange(TILE - 28)
        cy = oy + 14 + rnd.randrange(TILE - 28)
        r = rnd.randint(7, 11)
        d.polygon([(cx, cy - r), (cx + r, cy), (cx, cy + r), (cx - r, cy)],
                  fill=(255, 122, 46))
        d.polygon([(cx, cy - r), (cx + r, cy), (cx, cy)],
                  fill=(255, 166, 84))
        d.ellipse([cx - 3, cy - 5, cx + 2, cy], fill=(255, 226, 170))


def paint_lava(img, realistic):
    ox, oy = origin(54)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12054)
    base = (232, 84, 24)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 900 if realistic else 300, 24)
    # Bright currents.
    for i in range(5):
        y = oy + 12 + i * 26
        pts = [(ox + j * 16, y + rnd.randint(-6, 6)) for j in range(9)]
        d.line(pts, fill=(255, 170, 60), width=6 if realistic else 5)
    flecks(d, ox, oy, rnd, (255, 214, 110), 80, 3)
    flecks(d, ox, oy, rnd, (176, 50, 18), 50, 4)


def paint_ember_block(img, realistic):
    ox, oy = origin(55)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12055)
    base = (150, 62, 30)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 800 if realistic else 260, 22)
    for _ in range(8):
        cx = ox + 14 + rnd.randrange(TILE - 28)
        cy = oy + 14 + rnd.randrange(TILE - 28)
        r = rnd.randint(8, 13)
        d.polygon([(cx, cy - r), (cx + r, cy), (cx, cy + r), (cx - r, cy)],
                  fill=(255, 150, 52))
        d.polygon([(cx, cy - r), (cx + r, cy), (cx, cy)],
                  fill=(255, 190, 96))
        d.ellipse([cx - 3, cy - 6, cx + 3, cy + 1], fill=(255, 232, 180))
    d.rectangle([ox + 3, oy + 3, ox + TILE - 4, oy + TILE - 4],
                outline=(110, 44, 22), width=4)


PAINTERS = (paint_star_gate, paint_star_sand, paint_ember_rock,
            paint_ember_ore, paint_lava, paint_ember_block)

for name, realistic in (("atlas.png", True), ("atlas_pixel.png", False)):
    path = f"app/src/main/assets/textures/{name}"
    img = Image.open(path).convert("RGB")
    assert img.size == (1024, 896), (name, img.size)
    for paint in PAINTERS:
        paint(img, realistic)
    img.save(path, optimize=True)
    print(name, img.size)
