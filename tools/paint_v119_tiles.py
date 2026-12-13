#!/usr/bin/env python3
"""Paint the enchanting-table tile 49 into both shipped atlases.

Original procedural drawing (v1.19.0): dark stone slab, purple
crystal diamond in the centre, gold corner studs and runes.
Pixel atlas gets crisp shapes; realistic atlas gets the same layout
with grain and soft shading. Existing tiles keep their numbers.
Run from repo root. Safe to re-run.
"""
import random
from PIL import Image, ImageDraw

TILE = 128


def paint_enchant_table(img, realistic):
    ox, oy = TILE, 6 * TILE  # tile 49
    d = ImageDraw.Draw(img)
    rnd = random.Random(11949)
    stone = (52, 48, 66)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=stone)
    # Stone grain / brick seams.
    for _ in range(900 if realistic else 260):
        x = rnd.randrange(TILE)
        y = rnd.randrange(TILE)
        shade = rnd.randint(-16, 18) if realistic else rnd.choice(
            (-12, 0, 12))
        c = tuple(max(0, min(255, v + shade)) for v in stone)
        d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 2], fill=c)
    seam = (34, 31, 44)
    for y in (31, 63, 95):
        d.line([ox, oy + y, ox + TILE - 1, oy + y], fill=seam, width=3)
    for x in (31, 63, 95):
        d.line([ox + x, oy, ox + x, oy + TILE - 1], fill=seam, width=3)
    # Purple cloth inset with gold border.
    d.rectangle([ox + 14, oy + 14, ox + TILE - 15, oy + TILE - 15],
                fill=(74, 44, 128))
    d.rectangle([ox + 14, oy + 14, ox + TILE - 15, oy + TILE - 15],
                outline=(227, 184, 74), width=5)
    d.rectangle([ox + 24, oy + 24, ox + TILE - 25, oy + TILE - 25],
                outline=(122, 82, 196), width=3)
    # Crystal diamond in the centre.
    cx, cy = ox + TILE // 2, oy + TILE // 2
    d.polygon([(cx, cy - 34), (cx + 24, cy), (cx, cy + 34),
               (cx - 24, cy)], fill=(150, 96, 240))
    d.polygon([(cx, cy - 34), (cx + 24, cy), (cx, cy)],
              fill=(196, 156, 255))
    d.polygon([(cx, cy), (cx - 24, cy), (cx, cy + 34)],
              fill=(104, 62, 196))
    d.ellipse([cx - 5, cy - 16, cx + 3, cy - 6], fill=(240, 228, 255))
    # Gold corner studs.
    for px, py in ((10, 10), (TILE - 18, 10), (10, TILE - 18),
                   (TILE - 18, TILE - 18)):
        d.ellipse([ox + px, oy + py, ox + px + 9, oy + py + 9],
                  fill=(242, 194, 48))
        d.ellipse([ox + px + 2, oy + py + 2, ox + px + 5, oy + py + 5],
                  fill=(255, 230, 150))
    # Sparkle flecks on the cloth.
    for _ in range(90 if realistic else 50):
        x = rnd.randrange(20, TILE - 20)
        y = rnd.randrange(20, TILE - 20)
        d.point((ox + x, oy + y), fill=(216, 192, 255))


for name, realistic in (("atlas.png", True), ("atlas_pixel.png", False)):
    path = f"app/src/main/assets/textures/{name}"
    img = Image.open(path).convert("RGB")
    assert img.size == (1024, 896), (name, img.size)
    paint_enchant_table(img, realistic)
    img.save(path, optimize=True)
    print(name, img.size)
