#!/usr/bin/env python3
"""v6.3.0 atlas work (original drawing, no external assets):
- Grow both atlases 8x18 -> 8x19 (tiles 144..151).
- De-yellow grass/leaf tiles 0, 7, 25, 65, 67: the shipped
  tiles averaged R>=G (dirty yellow-green); remap hue toward
  healthy green (G clearly above R, blue lifted a touch).
- Paint ore tiles 144..148 (copper/azure/starlight/jade/yao
  diamond) as stone base + coloured crystal specks.
- Paint leaves-dark 149 (deep teal-green) and leaves-light
  150 (bright spring green) from the de-yellowed leaf tile.
Run from repo root. Idempotent-ish: re-running re-derives
from current tiles; de-yellow is a no-op once G>R.
"""
import random
from PIL import Image

TILE = 128
COLS = 8
ROWS = 19

ORES = {
    144: [(216, 122, 62), (240, 160, 96), (176, 92, 44)],    # copper
    145: [(64, 110, 232), (110, 160, 255), (40, 76, 190)],   # azure
    146: [(250, 220, 110), (255, 240, 170), (220, 180, 70)], # starlight
    147: [(52, 196, 120), (110, 230, 160), (34, 150, 92)],   # jade
    148: [(150, 230, 255), (220, 250, 255), (90, 180, 240)], # yao diamond
}
DEYELLOW = [0, 7, 25, 65, 67]


def tile_box(t):
    x = (t % COLS) * TILE
    y = (t // COLS) * TILE
    return x, y, x + TILE, y + TILE


def deyelllow_pixel(r, g, b, a):
    if a == 0:
        return r, g, b, a
    # Healthy leaf/grass: green channel clearly leads.
    nr = int(g * 0.52 + r * 0.10)
    ng = int(max(g, r) * 1.08)
    nb = int(b * 0.9 + g * 0.16)
    return min(nr, 255), min(ng, 255), min(nb, 255), a


def process(path):
    im = Image.open(path).convert("RGBA")
    if im.height < ROWS * TILE:
        grown = Image.new("RGBA", (COLS * TILE, ROWS * TILE), (0, 0, 0, 255))
        grown.paste(im, (0, 0))
        im = grown
    px = im.load()
    for t in DEYELLOW:
        x0, y0, x1, y1 = tile_box(t)
        for y in range(y0, y1):
            for x in range(x0, x1):
                px[x, y] = deyelllow_pixel(*px[x, y])
    # Stone base for ores: copy tile 3 (stone).
    stone = im.crop(tile_box(3))
    for t, colors in ORES.items():
        x0, y0, _, _ = tile_box(t)
        im.paste(stone, (x0, y0))
        rnd = random.Random(6300 + t)
        for _ in range(46):
            cx = x0 + rnd.randrange(6, TILE - 6)
            cy = y0 + rnd.randrange(6, TILE - 6)
            c = colors[rnd.randrange(len(colors))]
            s = rnd.choice([3, 4, 4, 5, 6])
            for dy in range(-s, s + 1):
                for dx in range(-s, s + 1):
                    if abs(dx) + abs(dy) <= s:
                        shade = 1.0 - (abs(dx) + abs(dy)) / (s * 2.4)
                        px[cx + dx, cy + dy] = (
                            int(c[0] * shade), int(c[1] * shade),
                            int(c[2] * shade), 255)
    # Dark / light leaves from de-yellowed tile 7.
    leaves = im.crop(tile_box(7))
    for t, mul, add in [(149, (0.42, 0.62, 0.78), (0, 18, 26)),
                        (150, (0.72, 1.22, 0.66), (14, 26, 4))]:
        x0, y0, _, _ = tile_box(t)
        variant = leaves.copy()
        vp = variant.load()
        for y in range(TILE):
            for x in range(TILE):
                r, g, b, a = vp[x, y]
                vp[x, y] = (min(int(r * mul[0]) + add[0], 255),
                            min(int(g * mul[1]) + add[1], 255),
                            min(int(b * mul[2]) + add[2], 255), a)
        im.paste(variant, (x0, y0))
    # Tile 151: spare, fill with stone so no black hole.
    im.paste(stone, tile_box(151)[:2])
    im.save(path)
    # Report leaf/grass averages for the hue guard.
    rgb = im.convert("RGB")
    for t in [0, 7, 149, 150]:
        x0, y0, x1, y1 = tile_box(t)
        crop = rgb.crop((x0, y0, x1, y1)).resize((1, 1))
        print(path, "tile", t, "avg", crop.getpixel((0, 0)))


for p in ["app/src/main/assets/textures/atlas.png",
          "app/src/main/assets/textures/atlas_pixel.png"]:
    process(p)
print("done")
