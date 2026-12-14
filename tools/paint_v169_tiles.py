#!/usr/bin/env python3
"""Paint building-XIX tile 135 into both shipped atlases (v1.69.0).

Original procedural drawing: wooden awning — red/cream
vertical canvas stripes with a wavy hem band and a wooden
batten line above it.
Atlas stays 8x17 (slot 135 was empty); old tile numbers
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


def paint_awning(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(16900 + tile)
    red = (196, 82, 66)
    cream = (240, 228, 202)
    # Vertical canvas stripes, 16px each.
    for i in range(8):
        c = red if i % 2 == 0 else cream
        d.rectangle([ox + i * 16, oy, ox + i * 16 + 15,
                     oy + TILE - 1], fill=c)
        # Seam shadow at each stripe edge.
        d.rectangle([ox + i * 16 + 14, oy, ox + i * 16 + 15,
                     oy + TILE - 1],
                    fill=tuple(max(0, v - 28) for v in c))
    # Canvas flecks.
    for _ in range(420 if realistic else 240):
        x = rnd.randrange(TILE - 4)
        y = rnd.randrange(TILE - 4)
        shade = rnd.randint(-10, 10)
        base = red if (x // 16) % 2 == 0 else cream
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.rectangle([ox + x, oy + y, ox + x + 3, oy + y + 2],
                    fill=c)
    # Wooden batten line above the hem.
    d.rectangle([ox, oy + 96, ox + TILE - 1, oy + 103],
                fill=(150, 104, 62))
    d.rectangle([ox, oy + 96, ox + TILE - 1, oy + 98],
                fill=(176, 128, 80))
    # Wavy hem band: scallops alternating depth per stripe.
    for i in range(8):
        depth = 14 if i % 2 == 0 else 20
        d.rectangle([ox + i * 16, oy + TILE - depth,
                     ox + i * 16 + 15, oy + TILE - 1],
                    fill=(168, 64, 52))
    d.rectangle([ox, oy + TILE - 6, ox + TILE - 1, oy + TILE - 1],
                fill=(140, 52, 44))


PAINTERS = {135: paint_awning}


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
