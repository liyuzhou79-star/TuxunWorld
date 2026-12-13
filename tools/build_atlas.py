#!/usr/bin/env python3
"""Build the v1.11.0 texture atlas from CC0 ambientCG color maps.

Source materials (all CC0 1.0, see CREDITS.md in the repo root):
Grass004, Ground103, Ground048, Ground054, Rock030, Bark014,
Planks037A, Bricks097, Bricks083, Gravel043, Snow013, Ice003,
Fabric019, ScatteredLeaves009. Tiles are cropped, colour-graded and
posterised lightly so they sit together as one voxel style.
"""
import os, random
from PIL import Image, ImageDraw, ImageEnhance, ImageOps

SRC = '/tmp/tw-assets'
OUT = os.path.expanduser(
    '~/workspace/tuxunworld-project/repo/app/src/main/assets/textures/atlas.png')
TILE = 128
COLS, ROWS = 8, 6  # row 6 added by extend_atlas_v115.py
rnd = random.Random(20261213)

def load(name):
    return Image.open(os.path.join(SRC, name + '_1K-JPG_Color.jpg')).convert('RGB')

def tile_from(name, crop=0.55, bright=1.0, color=1.0, contrast=1.0):
    im = load(name)
    w, h = im.size
    side = int(min(w, h) * crop)
    x = (w - side) // 2
    y = (h - side) // 2
    im = im.crop((x, y, x + side, y + side)).resize((TILE, TILE), Image.LANCZOS)
    if bright != 1.0:
        im = ImageEnhance.Brightness(im).enhance(bright)
    if color != 1.0:
        im = ImageEnhance.Color(im).enhance(color)
    if contrast != 1.0:
        im = ImageEnhance.Contrast(im).enhance(contrast)
    return im

def tint(im, rgb, amount):
    overlay = Image.new('RGB', im.size, rgb)
    return Image.blend(im, overlay, amount)

def posterize(im, bits=6):
    return ImageOps.posterize(im, bits)

tiles = {}
grass = tile_from('Grass004', crop=0.5, color=1.15, bright=1.05)
dirt = tile_from('Ground103', crop=0.6, bright=1.12, color=1.1)
stone = tile_from('Rock030', crop=0.7, bright=1.55, contrast=0.92)
planks = tile_from('Planks037A', crop=0.62, bright=1.28, color=1.05)
bark = tile_from('Bark014', crop=0.6, bright=1.1)
leaves_base = tile_from('ScatteredLeaves009', crop=0.5)
# Shift autumn leaves to green.
hsv = leaves_base.convert('HSV')
px = hsv.load()
for y in range(TILE):
    for x in range(TILE):
        h, s, v = px[x, y]
        px[x, y] = (int(h * 0.45 + 28), min(255, int(s * 1.15)), v)
leaves = hsv.convert('RGB')
leaves = ImageEnhance.Brightness(leaves).enhance(0.92)

tiles[0] = grass
# Grass side: dirt with a grass fringe.
side = dirt.copy()
fringe = grass.crop((0, 0, TILE, 34))
mask = Image.new('L', (TILE, 34), 0)
md = ImageDraw.Draw(mask)
for x in range(TILE):
    depth = 22 + int(10 * abs(((x * 37) % 13) / 13 - 0.5) * 2)
    md.line([(x, 0), (x, depth)], fill=255)
side.paste(fringe, (0, 0), mask)
tiles[1] = side
tiles[2] = dirt
tiles[3] = stone
tiles[4] = tile_from('Ground054', crop=0.6, bright=1.08, color=1.12)
tiles[5] = bark
# Log top: plank-toned rings with bark rim.
log_top = tint(planks, (196, 158, 104), 0.45)
d = ImageDraw.Draw(log_top)
for r in range(58, 6, -11):
    d.ellipse([64 - r, 64 - r, 64 + r, 64 + r], outline=(138, 102, 58), width=4)
d.rectangle([0, 0, TILE - 1, TILE - 1], outline=(92, 64, 36), width=10)
tiles[6] = log_top
tiles[7] = leaves
tiles[8] = planks
# Glass: mostly transparent with frame + shine.
glass = Image.new('RGBA', (TILE, TILE), (190, 230, 242, 42))
d = ImageDraw.Draw(glass)
d.rectangle([0, 0, TILE - 1, TILE - 1], outline=(228, 248, 252, 230), width=5)
d.line([(18, 104), (58, 24)], fill=(255, 255, 255, 150), width=7)
d.line([(52, 112), (86, 44)], fill=(255, 255, 255, 105), width=5)
tiles[9] = glass
tiles[10] = tile_from('Bricks097', crop=0.42, bright=1.06, color=1.08)
# Water: translucent blue with light ripples.
water = Image.new('RGBA', (TILE, TILE), (42, 108, 214, 178))
d = ImageDraw.Draw(water)
for i in range(46):
    x, y = rnd.randrange(TILE - 26), rnd.randrange(TILE)
    d.line([(x, y), (x + rnd.randrange(10, 26), y)], fill=(116, 182, 248, 190), width=3)
tiles[11] = water
def ore(color):
    im = stone.copy()
    d = ImageDraw.Draw(im)
    for _ in range(9):
        x, y = rnd.randrange(8, TILE - 20), rnd.randrange(8, TILE - 20)
        for dy in range(3):
            for dx in range(3):
                if dx == 0 and dy == 0:
                    continue
                d.rectangle([x + dx * 5, y + dy * 5, x + dx * 5 + 4, y + dy * 5 + 4], fill=color)
    return im
tiles[12] = ore((36, 36, 42))
tiles[13] = ore((64, 206, 238))
tiles[14] = ImageEnhance.Brightness(stone).enhance(0.42)
tiles[15] = tile_from('Gravel043', crop=0.55, bright=1.12)
tiles[16] = tile_from('Snow013', crop=0.6, bright=1.22, color=0.55)
stone_brick = tile_from('Bricks083', crop=0.5, bright=1.02)
stone_brick = ImageEnhance.Color(stone_brick).enhance(0.35)
tiles[17] = stone_brick
tiles[18] = ore((242, 196, 52))
# Workbench: planks + frame + grid.
bench = planks.copy()
d = ImageDraw.Draw(bench)
d.rectangle([2, 2, TILE - 3, TILE - 3], outline=(104, 72, 38), width=9)
d.line([(64, 14), (64, TILE - 14)], fill=(92, 62, 32), width=6)
d.line([(14, 64), (TILE - 14, 64)], fill=(92, 62, 32), width=6)
tiles[19] = bench
# Cactus: green ribs + spines over grass texture.
cactus = ImageEnhance.Brightness(grass).enhance(0.82)
d = ImageDraw.Draw(cactus)
for x in range(0, TILE, 24):
    d.line([(x, 0), (x, TILE)], fill=(30, 92, 44), width=6)
for x in range(12, TILE, 24):
    for y in range(6, TILE, 16):
        d.point((x, y), fill=(224, 244, 204))
        d.rectangle([x, y, x + 2, y + 2], fill=(224, 244, 204))
tiles[20] = cactus
tiles[21] = tint(tile_from('Bricks083', crop=0.5), (226, 198, 148), 0.35)
tiles[22] = tile_from('Ice003', crop=0.6, bright=1.5, color=0.8)
# Bed top/side from fabric.
fabric = tile_from('Fabric019', crop=0.6)
bed_top = tint(fabric, (190, 52, 52), 0.72)
d = ImageDraw.Draw(bed_top)
d.rectangle([0, 0, TILE, 36], fill=(244, 242, 234))
d.line([(0, 38), (TILE, 38)], fill=(138, 36, 36), width=5)
tiles[23] = bed_top
bed_side = tint(planks, (150, 108, 62), 0.3)
d = ImageDraw.Draw(bed_side)
d.rectangle([0, 0, TILE, 40], fill=(186, 52, 52))
d.line([(0, 42), (TILE, 42)], fill=(104, 72, 38), width=6)
tiles[24] = bed_side
jungle = ImageEnhance.Brightness(grass).enhance(0.78)
jungle = ImageEnhance.Color(jungle).enhance(1.25)
tiles[25] = jungle
jside = dirt.copy()
jside.paste(jungle.crop((0, 0, TILE, 34)), (0, 0), mask)
tiles[26] = jside
bush = leaves.copy()
d = ImageDraw.Draw(bush)
for _ in range(26):
    x, y = rnd.randrange(6, TILE - 12), rnd.randrange(6, TILE - 12)
    d.ellipse([x, y, x + 9, y + 9], fill=(202, 48, 68))
    d.ellipse([x + 2, y + 2, x + 5, y + 5], fill=(248, 160, 172))
tiles[27] = bush
tiles[28] = fabric
# Door: planks + brace + handle.
door = ImageEnhance.Brightness(planks).enhance(0.86)
d = ImageDraw.Draw(door)
for x in (30, 62, 94):
    d.line([(x, 0), (x, TILE)], fill=(96, 60, 30), width=5)
d.line([(0, 20), (TILE, 20)], fill=(96, 60, 30), width=7)
d.line([(0, TILE - 20), (TILE, TILE - 20)], fill=(96, 60, 30), width=7)
d.ellipse([100, 58, 116, 74], fill=(52, 40, 30))
tiles[29] = door
# Torch flame.
torch = Image.new('RGB', (TILE, TILE), (240, 150, 52))
d = ImageDraw.Draw(torch)
for _ in range(260):
    x, y = rnd.randrange(TILE), rnd.randrange(84)
    d.ellipse([x, y, x + 7, y + 7], fill=rnd.choice([(255, 198, 86), (214, 96, 30), (255, 226, 140)]))
d.rectangle([50, 82, 78, TILE], fill=(96, 62, 32))
tiles[30] = torch
# Chest: planks + bands + latch.
chest = tint(planks, (170, 116, 58), 0.25)
d = ImageDraw.Draw(chest)
d.rectangle([0, 0, TILE - 1, TILE - 1], outline=(84, 56, 30), width=8)
d.line([(0, 44), (TILE, 44)], fill=(74, 50, 28), width=8)
d.rectangle([54, 34, 74, 62], fill=(230, 182, 64))
d.rectangle([61, 46, 67, 56], fill=(70, 50, 20))
tiles[31] = chest
# Campfire: logs + flame.
fire = tint(bark, (104, 70, 38), 0.35)
d = ImageDraw.Draw(fire)
for y in range(10, 92, 4):
    half = int((92 - y) * 0.42) + 8
    d.line([(64 - half, y), (64 + half, y)], fill=(244, 132 + (92 - y), 44), width=4)
for _ in range(90):
    x, y = rnd.randrange(28, 100), rnd.randrange(8, 92)
    d.ellipse([x, y, x + 5, y + 5], fill=(255, 214, 116))
tiles[32] = fire
# Farmland rows over dark soil.
soil = tile_from('Ground048', crop=0.6, bright=1.25)
for idx, bright in ((33, 1.0), (34, 0.62)):
    im = ImageEnhance.Brightness(soil).enhance(bright)
    d = ImageDraw.Draw(im)
    for y in range(0, TILE, 32):
        d.rectangle([0, y + 20, TILE, y + 31], fill=(52, 34, 20) if idx == 34 else (84, 54, 30))
        d.line([(0, y + 18), (TILE, y + 18)], fill=(168, 118, 70) if idx == 33 else (112, 78, 48), width=3)
    tiles[idx] = im
# Crops on transparent background.
def crop_tile(draw_fn):
    im = Image.new('RGBA', (TILE, TILE), (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(im))
    return im
def sprout(d):
    d.line([(64, TILE), (64, 58)], fill=(62, 128, 44, 255), width=7)
    d.ellipse([22, 34, 64, 66], fill=(84, 168, 58, 255))
    d.ellipse([64, 24, 108, 58], fill=(96, 184, 64, 255))
tiles[35] = crop_tile(sprout)
def berry_crop(d):
    d.line([(64, TILE), (64, 52)], fill=(54, 104, 38, 255), width=8)
    for _ in range(46):
        x, y = rnd.randrange(8, TILE - 24), rnd.randrange(6, 88)
        d.ellipse([x, y, x + 20, y + 16], fill=(58 + rnd.randrange(30), 128 + rnd.randrange(42), 44, 255))
    for _ in range(18):
        x, y = rnd.randrange(10, TILE - 16), rnd.randrange(12, 92)
        d.ellipse([x, y, x + 11, y + 11], fill=(198, 46, 84, 255))
tiles[36] = crop_tile(berry_crop)
def wheat(d, mature):
    stem = (178, 138, 54, 255) if mature else (92, 156, 58, 255)
    ear = (238, 190, 78, 255) if mature else (126, 194, 76, 255)
    for x in (24, 44, 64, 84, 104):
        d.line([(x, TILE), (x, 44)], fill=stem, width=6)
        for i in range(6):
            y = 14 + i * 9
            d.ellipse([x - 13, y, x - 2, y + 10], fill=ear)
            d.ellipse([x + 2, y + 4, x + 13, y + 14], fill=ear)
tiles[37] = crop_tile(lambda d: wheat(d, False))
tiles[38] = crop_tile(lambda d: wheat(d, True))
tiles[39] = ore((216, 164, 124))  # iron ore

atlas = Image.new('RGBA', (COLS * TILE, ROWS * TILE), (0, 0, 0, 0))
for idx, im in tiles.items():
    if im.mode == 'RGB':
        im = posterize(im, 6).convert('RGBA')
    atlas.paste(im, ((idx % COLS) * TILE, (idx // COLS) * TILE))
os.makedirs(os.path.dirname(OUT), exist_ok=True)
atlas.save(OUT, optimize=True)
print('wrote', OUT, atlas.size, os.path.getsize(OUT))
