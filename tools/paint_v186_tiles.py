#!/usr/bin/env python3
"""Paint obsidian tile 138 into both shipped atlases (v1.86.0).

Original procedural drawing: deep violet-black volcanic
glass with angular fracture facets and faint purple
glints. Atlas stays 8x18 (slot 138 is an existing empty
slot); old tile numbers unchanged and old tiles stay
pixel-identical. Run from repo root.
"""
import random
from PIL import Image, ImageDraw

TILE = 128
ROWS = 18


def origin(tile):
    return (tile % 8) * TILE, (tile // 8) * TILE


def paint_obsidian(img, tile, realistic):
    ox, oy = origin(tile)
    d = ImageDraw.Draw(img)
    rnd = random.Random(18600 + tile)
    base = (32, 22, 48) if realistic else (38, 26, 58)
    d.rectangle([ox, oy, ox + TILE - 1, oy + TILE - 1], fill=base)
    # Angular fracture facets: random dark/light polygons.
    for _ in range(90 if realistic else 46):
        cx = rnd.randrange(TILE)
        cy = rnd.randrange(TILE)
        r = rnd.randint(8, 30)
        pts = []
        for k in range(rnd.randint(3, 5)):
            pts.append((
                ox + max(0, min(TILE - 1, cx + rnd.randint(-r, r))),
                oy + max(0, min(TILE - 1, cy + rnd.randint(-r, r))),
            ))
        shade = rnd.randint(-14, 26)
        c = tuple(max(0, min(255, v + shade)) for v in base)
        d.polygon(pts, fill=c)
    # Bright fracture edges.
    for _ in range(70 if realistic else 34):
        x = rnd.randrange(TILE - 20)
        y = rnd.randrange(TILE)
        length = rnd.randint(10, 34)
        slope = rnd.choice([-1, 0, 1])
        c = (104, 78, 150) if rnd.random() < 0.7 else (150, 122, 196)
        d.line(
            [ox + x, oy + y, ox + x + length,
             oy + max(0, min(TILE - 1, y + slope * length // 3))],
            fill=c, width=2 if realistic else 3,
        )
    # Sparse violet glints.
    for _ in range(60 if realistic else 26):
        x = rnd.randrange(TILE - 3)
        y = rnd.randrange(TILE - 3)
        d.rectangle(
            [ox + x, oy + y, ox + x + 2, oy + y + 2],
            fill=(178, 150, 226),
        )
    # Dark rim so single blocks read against the band.
    d.rectangle(
        [ox, oy, ox + TILE - 1, oy + TILE - 1],
        outline=(16, 10, 28), width=3,
    )


PAINTERS = {138: paint_obsidian}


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
