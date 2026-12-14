#!/usr/bin/env python3
"""Paint building-X tile 126 into both shipped atlases (v1.51.0).

Original procedural drawing: display cabinet — dark wood frame,
two glass doors with pale shelves and coloured jars behind the
glass. Atlas stays 8x16 (slot 126 was empty); old tile numbers
unchanged. Re-quantized to 256-colour palette.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 16


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_display_cabinet(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(15100 + tile)
    frame = (122, 88, 52)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=frame)
    # Wood grain on the frame.
    for _ in range(220 if realistic else 110):
        x = rnd.randrange(TILE - 20)
        y = rnd.randrange(TILE)
        shade = rnd.randint(-16, 16)
        c = tuple(max(0, min(255, v + shade)) for v in frame)
        d.rectangle([ox + x, oy + y, ox + x + rnd.randint(8, 20),
                     oy + y + 1], fill=c)
    # Glass field.
    glass = (168, 216, 222)
    d.rectangle([ox + 12, oy + 12, ox + TILE - 13, oy + TILE - 13],
                fill=glass)
    for _ in range(160 if realistic else 70):
        x = rnd.randrange(12, TILE - 16)
        y = rnd.randrange(12, TILE - 14)
        c = (188, 230, 234) if rnd.random() < 0.5 else (150, 202, 212)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 1], fill=c)
    # Two pale shelves.
    for sy in (48, 84):
        d.rectangle([ox + 12, oy + sy, ox + TILE - 13, oy + sy + 5],
                    fill=(232, 222, 196))
        d.rectangle([ox + 12, oy + sy + 6, ox + TILE - 13, oy + sy + 8],
                    fill=(196, 182, 152))
    # Coloured jars on both shelves.
    jars = [(196, 84, 72), (84, 140, 196), (110, 176, 96),
            (232, 176, 72)]
    for i, c in enumerate(jars):
        jx = 24 + i * 24
        d.rectangle([ox + jx, oy + 28, ox + jx + 15, oy + 47], fill=c)
        d.rectangle([ox + jx + 3, oy + 24, ox + jx + 12, oy + 27],
                    fill=(96, 64, 34))
        d.rectangle([ox + jx + 2, oy + 31, ox + jx + 5, oy + 44],
                    fill=(245, 248, 248))
        c2 = jars[(i + 2) % len(jars)]
        d.rectangle([ox + jx + 6, oy + 64, ox + jx + 21, oy + 83],
                    fill=c2)
        d.rectangle([ox + jx + 9, oy + 60, ox + jx + 18, oy + 63],
                    fill=(96, 64, 34))
        d.rectangle([ox + jx + 8, oy + 67, ox + jx + 11, oy + 80],
                    fill=(245, 248, 248))
    # Centre stile and outer frame rails.
    dark = (96, 64, 34)
    d.rectangle([ox + 60, oy, ox + 67, oy + TILE - 1], fill=dark)
    for x0, y0, x1, y1 in [
            (0, 0, TILE - 1, 7), (0, TILE - 8, TILE - 1, TILE - 1),
            (0, 0, 7, TILE - 1), (TILE - 8, 0, TILE - 1, TILE - 1)]:
        d.rectangle([ox + x0, oy + y0, ox + x1, oy + y1], fill=(104, 70, 38))
    # Door knobs.
    d.rectangle([ox + 52, oy + 58, ox + 57, oy + 71], fill=(70, 46, 24))
    d.rectangle([ox + 70, oy + 58, ox + 75, oy + 71], fill=(70, 46, 24))
    # Glass shine streaks.
    for i in range(26):
        x = 18 + i * 2
        y = 96 - i * 2
        if 12 <= x < TILE - 14 and 12 <= y < TILE - 14:
            d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 2],
                        fill=(240, 250, 252))


PAINTERS = {126: paint_display_cabinet}


def process(path, realistic):
    img = Image.open(path).convert("RGBA")
    assert img.height == ROWS * TILE, (path, img.size)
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
