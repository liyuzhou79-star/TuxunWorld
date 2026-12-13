#!/usr/bin/env python3
"""Repaint door + two-block bed tiles in both shipped atlases.

Original procedural drawing (v1.17.0): the door becomes unmistakable
(deep brown panel, pale frame, recessed panels, window slit, brass
handle) and tiles 46/47 become bed head (pillow) / bed foot
(blanket fold). Pixel atlas gets crisp blocks; realistic atlas gets
the same layout with grain and soft shading. Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
COLS = 8


def tile_box(tile):
    return (tile % COLS) * TILE, (tile // COLS) * TILE


def paint_door(img, realistic):
    ox, oy = tile_box(29)
    d = ImageDraw.Draw(img)
    rnd = random.Random(11729)
    base = (104, 62, 30)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Vertical plank grain.
    for x in range(TILE):
        shade = rnd.randint(-10, 10) if realistic else (6 if x % 16 < 8 else -6)
        d.line([ox + x, oy, ox + x, oy + TILE - 1],
               fill=tuple(max(0, min(255, c + shade)) for c in base))
    for x in (31, 63, 95):
        d.line([ox + x, oy, ox + x, oy + TILE - 1], fill=(64, 38, 18), width=3)
    # Pale frame.
    frame = (196, 150, 92)
    d.rectangle([ox, oy, ox + TILE - 1, oy + 7], fill=frame)
    d.rectangle([ox, oy + TILE - 8, ox + TILE - 1, oy + TILE - 1], fill=frame)
    d.rectangle([ox, oy, ox + 7, oy + TILE - 1], fill=frame)
    d.rectangle([ox + TILE - 8, oy, ox + TILE - 1, oy + TILE - 1], fill=frame)
    # Recessed panels.
    for py0, py1 in ((18, 54), (74, 110)):
        d.rectangle([ox + 20, oy + py0, ox + TILE - 21, oy + py1],
                    outline=(150, 100, 56), width=4)
        d.line([ox + 20, oy + py1, ox + TILE - 21, oy + py1],
               fill=(52, 30, 14), width=4)
    # Window slit.
    d.rectangle([ox + 52, oy + 24, ox + 75, oy + 44], fill=(168, 214, 232))
    d.rectangle([ox + 52, oy + 24, ox + 75, oy + 44],
                outline=(70, 42, 20), width=3)
    d.line([ox + 63, oy + 24, ox + 63, oy + 44], fill=(70, 42, 20), width=3)
    # Brass handle plate + knob.
    d.rectangle([ox + 100, oy + 52, ox + 111, oy + 76], fill=(120, 92, 40))
    d.ellipse([ox + 96, oy + 56, ox + 111, oy + 71], fill=(240, 196, 84))
    d.ellipse([ox + 99, oy + 58, ox + 105, oy + 64], fill=(255, 236, 160))
    if realistic:
        for _ in range(900):
            x, y = rnd.randrange(TILE), rnd.randrange(TILE)
            c = img.getpixel((ox + x, oy + y))
            d.point((ox + x, oy + y),
                    fill=tuple(max(0, min(255, v + rnd.randint(-14, 14)))
                               for v in c[:3]))


def paint_bed(img, tile, head, realistic):
    ox, oy = tile_box(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(11746 if head else 11747)
    blanket = (186, 52, 52)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=blanket)
    for y in range(0, TILE, 24):
        d.line([ox, oy + y, ox + TILE - 1, oy + y], fill=(164, 44, 44), width=5)
    if head:
        # White pillow with soft edge.
        d.rounded_rectangle([ox + 12, oy + 8, ox + TILE - 13, oy + 52],
                            radius=10, fill=(246, 244, 236))
        d.line([ox, oy + 56, ox + TILE - 1, oy + 56], fill=(140, 36, 36), width=5)
    else:
        # Folded pale band at the foot.
        d.rectangle([ox, oy + TILE - 26, ox + TILE - 1, oy + TILE - 1],
                    fill=(232, 210, 170))
        d.line([ox, oy + TILE - 26, ox + TILE - 1, oy + TILE - 26],
               fill=(190, 160, 116), width=4)
    if realistic:
        for _ in range(1100):
            x, y = rnd.randrange(TILE), rnd.randrange(TILE)
            c = img.getpixel((ox + x, oy + y))
            d.point((ox + x, oy + y),
                    fill=tuple(max(0, min(255, v + rnd.randint(-12, 12)))
                               for v in c[:3]))


def main():
    for path, realistic in (
        ("app/src/main/assets/textures/atlas_pixel.png", False),
        ("app/src/main/assets/textures/atlas.png", True),
    ):
        img = Image.open(path).convert("RGB")
        assert img.size == (1024, 768), (path, img.size)
        paint_door(img, realistic)
        paint_bed(img, 46, head=True, realistic=realistic)
        paint_bed(img, 47, head=False, realistic=realistic)
        img.save(path)
        print("painted", path)


if __name__ == "__main__":
    main()
