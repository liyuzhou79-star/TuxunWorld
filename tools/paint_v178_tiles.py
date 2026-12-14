#!/usr/bin/env python3
"""Paint building-XXI tile 137 into both shipped atlases (v1.78.0).

Original procedural drawing: wooden arch bridge deck — warm
deck planks with cross battens, pegs and dark edge beams.
Atlas stays 8x18 (slot 137 is an existing empty slot); old
tile numbers unchanged. Mapped into the existing 256-colour
palette; old tiles stay pixel-identical.
Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 18


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_arch_deck(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(17800 + tile)
    base = (176, 127, 69)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Plank grain streaks along x.
    for _ in range(240 if realistic else 130):
        x = rnd.randrange(TILE - 24)
        y = rnd.randrange(TILE - 3)
        shade = rnd.randint(-16, 16)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + rnd.randint(10, 26),
                     oy + y + 2], fill=c)
    # Plank seams.
    for sy in (31, 63, 95):
        d.rectangle([ox, oy + sy, ox + TILE - 1, oy + sy + 2],
                    fill=(116, 78, 40))
    # Cross battens with worn highlight edges and pegs.
    for by in (12, 44, 76, 108):
        d.rectangle([ox, oy + by, ox + TILE - 1, oy + by + 11],
                    fill=(140, 96, 50))
        d.rectangle([ox, oy + by, ox + TILE - 1, oy + by + 2],
                    fill=(214, 168, 104))
        d.rectangle([ox, oy + by + 9, ox + TILE - 1, oy + by + 11],
                    fill=(96, 62, 32))
        for px in (18, 64, 110):
            d.ellipse([ox + px - 4, oy + by + 2,
                       ox + px + 4, oy + by + 9],
                      fill=(84, 56, 30))
    # Dark edge beams.
    for px in (0, TILE - 9):
        d.rectangle([ox + px, oy, ox + px + 8, oy + TILE - 1],
                    fill=(104, 70, 36))
        d.rectangle([ox + px + (6 if px == 0 else 0), oy,
                     ox + px + (8 if px == 0 else 2), oy + TILE - 1],
                    fill=(150, 104, 56))


PAINTERS = {137: paint_arch_deck}


def process(path, realistic):
    # Map only the new tile into the atlas's existing palette,
    # so every old tile stays pixel-identical (no whole-atlas
    # re-quantize dither drift).
    img = Image.open(path)
    assert img.mode == "P", (path, img.mode)
    assert img.height == ROWS * TILE, (path, img.size)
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
