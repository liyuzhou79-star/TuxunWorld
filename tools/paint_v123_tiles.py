#!/usr/bin/env python3
"""Paint star-glow signal tiles 56..63 into both shipped atlases.

Original procedural drawing (v1.23.0): signal wire off/on, lever
off/on, pressure plate loose/pressed, lamp off/on. Extends both
atlases from 8x7 to 8x8 (existing tiles keep their numbers), then
re-quantizes to a 256-colour palette PNG (v1.22.0 slimming).
Pixel atlas gets crisp shapes; realistic atlas gets the same layout
with grain. Run from repo root. Safe to re-run.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 8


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


def paint_wire(img, tile, lit, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12300 + tile)
    base = (52, 44, 66)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 500 if realistic else 180, 16)
    # Cross traces meeting in a centre node: reads as a wire from
    # any side, lit state glows warm gold.
    trace = (255, 196, 64) if lit else (110, 92, 140)
    core = (255, 236, 170) if lit else (140, 122, 168)
    w = 16
    d.rectangle([ox, oy + 64 - w // 2, ox + TILE - 1, oy + 64 + w // 2],
                fill=trace)
    d.rectangle([ox + 64 - w // 2, oy, ox + 64 + w // 2, oy + TILE - 1],
                fill=trace)
    d.ellipse([ox + 44, oy + 44, ox + 84, oy + 84], fill=core)
    d.ellipse([ox + 54, oy + 54, ox + 74, oy + 74], fill=trace)
    if lit:
        for _ in range(40):
            x = rnd.randrange(TILE)
            y = rnd.randrange(TILE)
            d.rectangle([ox + x, oy + y, ox + x + 2, oy + y + 2],
                        fill=(255, 220, 130))


def paint_lever(img, tile, on, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12300 + tile)
    base = (86, 80, 92)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 500 if realistic else 180, 18)
    # Stone base plate with corner rivets.
    d.rectangle([ox + 14, oy + 84, ox + 114, oy + 116],
                fill=(64, 60, 72), outline=(150, 144, 160), width=4)
    for cx, cy in ((24, 94), (104, 94), (24, 108), (104, 108)):
        d.ellipse([ox + cx - 4, oy + cy - 4, ox + cx + 4, oy + cy + 4],
                  fill=(190, 184, 200))
    # Lever arm: tilted left when off, right when on, gold knob.
    tip_x = ox + (92 if on else 36)
    tip_y = oy + 22
    d.line([ox + 64, oy + 92, tip_x, tip_y], fill=(120, 82, 44), width=13)
    d.line([ox + 64, oy + 92, tip_x, tip_y], fill=(160, 112, 62), width=6)
    knob = (255, 196, 64) if on else (150, 140, 160)
    d.ellipse([tip_x - 15, tip_y - 15, tip_x + 15, tip_y + 15], fill=knob)
    d.ellipse([tip_x - 6, tip_y - 8, tip_x + 4, tip_y + 2],
              fill=(255, 240, 200) if on else (200, 192, 210))


def paint_plate(img, tile, pressed, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12300 + tile)
    base = (70, 66, 80)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    grain(d, ox, oy, rnd, base, 500 if realistic else 180, 16)
    # Inset plate: raised light rim when loose, sunk gold when pressed.
    inset = 10 if pressed else 16
    face = (196, 148, 52) if pressed else (128, 122, 140)
    rim = (255, 214, 110) if pressed else (176, 170, 188)
    d.rectangle([ox + inset, oy + inset, ox + TILE - inset - 1,
                 oy + TILE - inset - 1], fill=face, outline=rim, width=6)
    d.rectangle([ox + 34, oy + 34, ox + 94, oy + 94],
                outline=rim, width=4)
    cx, cy = ox + 64, oy + 64
    d.ellipse([cx - 12, cy - 12, cx + 12, cy + 12], fill=rim)


def paint_lamp(img, tile, lit, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(12300 + tile)
    frame = (58, 50, 70)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=frame)
    grain(d, ox, oy, rnd, frame, 400 if realistic else 140, 14)
    # Glowing core behind a cross frame.
    core = (255, 204, 92) if lit else (92, 84, 104)
    d.rectangle([ox + 16, oy + 16, ox + 112, oy + 112], fill=core)
    if lit:
        grain(d, ox + 16, oy + 16, rnd, core, 260, 26, size=4)
        d.ellipse([ox + 40, oy + 40, ox + 88, oy + 88],
                  fill=(255, 240, 190))
    else:
        grain(d, ox + 16, oy + 16, rnd, core, 200, 16, size=4)
    d.rectangle([ox + 58, oy + 8, ox + 70, oy + 120], fill=frame)
    d.rectangle([ox + 8, oy + 58, ox + 120, oy + 70], fill=frame)
    d.rectangle([ox + 4, oy + 4, ox + 124, oy + 124],
                outline=(150, 138, 168), width=6)


PAINTERS = [
    (56, lambda img, r: paint_wire(img, 56, False, r)),
    (57, lambda img, r: paint_wire(img, 57, True, r)),
    (58, lambda img, r: paint_lever(img, 58, False, r)),
    (59, lambda img, r: paint_lever(img, 59, True, r)),
    (60, lambda img, r: paint_plate(img, 60, False, r)),
    (61, lambda img, r: paint_plate(img, 61, True, r)),
    (62, lambda img, r: paint_lamp(img, 62, False, r)),
    (63, lambda img, r: paint_lamp(img, 63, True, r)),
]


def process(path, realistic):
    img = Image.open(path).convert("RGB")
    if img.height < ROWS * TILE:
        grown = Image.new("RGB", (img.width, ROWS * TILE), (0, 0, 0))
        grown.paste(img, (0, 0))
        img = grown
    for _, painter in PAINTERS:
        painter(img, realistic)
    out = img.quantize(colors=256, method=Image.MEDIANCUT,
                       dither=Image.FLOYDSTEINBERG)
    out.save(path, optimize=True)
    print(path, img.size)


if __name__ == "__main__":
    process("app/src/main/assets/textures/atlas.png", realistic=True)
    process("app/src/main/assets/textures/atlas_pixel.png",
            realistic=False)
