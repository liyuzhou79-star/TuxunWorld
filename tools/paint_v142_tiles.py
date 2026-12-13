#!/usr/bin/env python3
"""Paint building-V tiles 115..118 into both shipped atlases (v1.42.0).

Original procedural drawing: cabinet double doors with knobs, a
mossy stone wall, a brick wall, and log growth rings for log
stairs. The atlas stays 8x15 (1024x1920); these fill the last
empty slots, old tile numbers unchanged. Re-quantized to
256-colour palette. Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 15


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


def paint_cabinet(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14200 + tile)
    base = (150, 104, 58)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 520 if realistic else 190, 12, 2)
    # Outer frame.
    d.rectangle([ox + 2, oy + 2, ox + TILE - 3, oy + TILE - 3],
                outline=(112, 74, 38), width=6)
    d.rectangle([ox + 10, oy + 10, ox + TILE - 11, oy + TILE - 11],
                outline=(182, 134, 80), width=3)
    # Centre seam between the two doors.
    d.line([ox + 63, oy + 6, ox + 63, oy + TILE - 7],
           fill=(84, 54, 28), width=4)
    d.line([ox + 66, oy + 6, ox + 66, oy + TILE - 7],
           fill=(182, 134, 80), width=2)
    # Recessed door panels.
    for x0 in (18, 74):
        d.rectangle([ox + x0, oy + 18, ox + x0 + 36, oy + TILE - 19],
                    outline=(120, 80, 42), width=4)
        d.rectangle([ox + x0 + 6, oy + 24, ox + x0 + 30,
                     oy + TILE - 25], outline=(172, 122, 68), width=3)
    # Round knobs either side of the seam.
    for cx in (52, 76):
        d.ellipse([ox + cx - 7, oy + 57, ox + cx + 7, oy + 71],
                  fill=(70, 46, 24))
        d.ellipse([ox + cx - 4, oy + 59, ox + cx + 2, oy + 65],
                  fill=(140, 102, 58))


def stone_courses(d, ox, oy, rnd, base, mortar, realistic):
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=mortar)
    course = 32
    for row in range(TILE // course):
        off = 0 if row % 2 == 0 else 32
        for col in range(-1, 3):
            x0 = ox + col * 64 + off + 3
            y0 = oy + row * course + 3
            x1 = x0 + 58
            y1 = y0 + course - 6
            shade = rnd.randint(-10, 10)
            c = tuple(max(0, min(255, v + shade)) for v in base)
            rx0, rx1 = max(ox, x0), min(ox + TILE - 1, x1)
            if rx1 >= rx0:
                d.rectangle([rx0, y0, rx1, y1], fill=c)
    grain(d, ox, oy, rnd, base, 520 if realistic else 190, 12, 2)


def paint_mossy_wall(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14200 + tile)
    stone_courses(d, ox, oy, rnd, (128, 130, 124), (92, 94, 88),
                  realistic)
    # Moss patches creeping over the stones, heavier at the base.
    for _ in range(46 if realistic else 26):
        cx = rnd.randrange(TILE)
        cy = rnd.randrange(TILE // 3, TILE)
        r = rnd.randint(6, 18)
        green = rnd.choice([(86, 138, 66), (64, 116, 52),
                            (104, 156, 76)])
        d.ellipse([ox + cx - r, oy + cy - r // 2,
                   ox + cx + r, oy + cy + r // 2], fill=green)
    grain(d, ox, oy, rnd, (86, 138, 66), 160 if realistic else 60,
          14, 2)


def paint_brick_wall(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14200 + tile)
    stone_courses(d, ox, oy, rnd, (158, 76, 56), (196, 178, 160),
                  realistic)
    # Darker fired bricks scattered through the courses.
    for _ in range(10 if realistic else 6):
        cx = rnd.randrange(TILE)
        cy = rnd.randrange(TILE)
        d.rectangle([ox + cx, oy + cy, ox + cx + 22, oy + cy + 12],
                    fill=(128, 58, 44))
    grain(d, ox, oy, rnd, (158, 76, 56), 200 if realistic else 80,
          12, 2)


def paint_log_stairs(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(14200 + tile)
    # Bark rim around a pale cut face.
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1],
                fill=(107, 74, 38))
    grain(d, ox, oy, rnd, (107, 74, 38), 260 if realistic else 110,
          12, 2)
    d.rectangle([ox + 9, oy + 9, ox + TILE - 10, oy + TILE - 10],
                fill=(196, 158, 104))
    grain(d, ox + 9, oy + 9, rnd, (196, 158, 104),
          380 if realistic else 140, 10, 2)
    # Growth rings.
    cx, cy = ox + 64, oy + 64
    for r in (48, 38, 28, 18, 9):
        d.ellipse([cx - r, cy - r, cx + r, cy + r],
                  outline=(150, 112, 62), width=4)
    d.ellipse([cx - 4, cy - 4, cx + 4, cy + 4], fill=(122, 88, 50))
    # A couple of radial cracks.
    d.line([cx, cy, cx + 34, cy - 26], fill=(140, 102, 58), width=3)
    d.line([cx, cy, cx - 28, cy + 32], fill=(140, 102, 58), width=3)


PAINTERS = {115: paint_cabinet, 116: paint_mossy_wall,
            117: paint_brick_wall, 118: paint_log_stairs}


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
