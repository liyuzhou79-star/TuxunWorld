#!/usr/bin/env python3
"""Rebuild the realistic atlas in true colour (v4.1.0).

Same 14 ambientCG CC0 materials and tile layout as
build_atlas.py (see CREDITS.md), but without the 6-bit
posterise and 256-colour palette quantisation that banded
gradients. Tiles 40+ (original procedural painting) are
carried over from the previous atlas unchanged. Natural
tiles get wrap-blended edges so large flat areas tile
without a visible seam. Output keeps the exact same
1024x2304 size, so decode/GPU memory is unchanged.

Usage: build_atlas_v410.py <dir with *_1K-JPG_Color.jpg>
"""
import os, random, sys
import numpy as np
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

SRC = sys.argv[1] if len(sys.argv) > 1 else '/tmp/tw410/src'
REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ATLAS = os.path.join(
    REPO, 'app/src/main/assets/textures/atlas.png')
TILE, COLS, ROWS = 128, 8, 18
rnd = random.Random(20261215)

def load(name):
    return Image.open(os.path.join(
        SRC, name + '_1K-JPG_Color.jpg')).convert('RGB')

def seamless(im, wrap_x=True, wrap_y=True):
    """Offset crossfade: blend toward the half-tile-shifted
    copy near the edges, so opposite edges meet with only
    an adjacent-pixel step. Centre stays untouched."""
    a = np.asarray(im).astype(np.float32)
    h, w = a.shape[:2]
    if wrap_x:
        mx = (np.abs(np.arange(w) - w / 2) / (w / 2)) ** 2
        mx = mx.astype(np.float32)[None, :, None]
        a = a * (1 - mx) + np.roll(a, w // 2, axis=1) * mx
    if wrap_y:
        my = (np.abs(np.arange(h) - h / 2) / (h / 2)) ** 2
        my = my.astype(np.float32)[:, None, None]
        a = a * (1 - my) + np.roll(a, h // 2, axis=0) * my
    return Image.fromarray(
        np.clip(a, 0, 255).astype(np.uint8), 'RGB')

def tile_from(name, crop=0.55, bright=1.0, color=1.0,
              contrast=1.0, wrap=(True, True)):
    im = load(name)
    w, h = im.size
    side = int(min(w, h) * crop)
    x, y = (w - side) // 2, (h - side) // 2
    im = im.crop((x, y, x + side, y + side)).resize(
        (TILE, TILE), Image.LANCZOS)
    if bright != 1.0:
        im = ImageEnhance.Brightness(im).enhance(bright)
    if color != 1.0:
        im = ImageEnhance.Color(im).enhance(color)
    if contrast != 1.0:
        im = ImageEnhance.Contrast(im).enhance(contrast)
    im = im.filter(ImageFilter.UnsharpMask(
        radius=2, percent=55, threshold=2))
    return seamless(im, wrap[0], wrap[1])

def tint(im, rgb, amount):
    return Image.blend(
        im, Image.new('RGB', im.size, rgb), amount)

tiles = {}
grass = tile_from('Grass004', crop=0.5, color=1.15, bright=1.05)
dirt = tile_from('Ground103', crop=0.6, bright=1.12, color=1.1)
stone = tile_from('Rock030', crop=0.7, bright=1.55, contrast=0.92)
planks = tile_from('Planks037A', crop=0.62, bright=1.28,
                   color=1.05, wrap=(True, False))
bark = tile_from('Bark014', crop=0.6, bright=1.1,
                 wrap=(True, False))
leaves_base = tile_from('ScatteredLeaves009', crop=0.5)
hsv = leaves_base.convert('HSV')
px = hsv.load()
for yy in range(TILE):
    for xx in range(TILE):
        hh, ss, vv = px[xx, yy]
        px[xx, yy] = (int(hh * 0.45 + 28),
                      min(255, int(ss * 1.15)), vv)
leaves = ImageEnhance.Brightness(
    hsv.convert('RGB')).enhance(0.92)
leaves = seamless(leaves)

tiles[0] = grass
side = dirt.copy()
fringe = grass.crop((0, 0, TILE, 34))
mask = Image.new('L', (TILE, 34), 0)
md = ImageDraw.Draw(mask)
for xx in range(TILE):
    depth = 22 + int(10 * abs(((xx * 37) % 13) / 13 - 0.5) * 2)
    md.line([(xx, 0), (xx, depth)], fill=255)
side.paste(fringe, (0, 0), mask)
tiles[1] = seamless(side, True, False)
tiles[2] = dirt
tiles[3] = stone
tiles[4] = tile_from('Ground054', crop=0.6, bright=1.08, color=1.12)
tiles[5] = bark
log_top = tint(planks, (196, 158, 104), 0.45)
d = ImageDraw.Draw(log_top)
for r in range(58, 6, -11):
    d.ellipse([64 - r, 64 - r, 64 + r, 64 + r],
              outline=(138, 102, 58), width=4)
d.rectangle([0, 0, TILE - 1, TILE - 1],
            outline=(92, 64, 36), width=10)
tiles[6] = log_top
tiles[7] = leaves
tiles[8] = planks
glass = Image.new('RGBA', (TILE, TILE), (190, 230, 242, 42))
d = ImageDraw.Draw(glass)
d.rectangle([0, 0, TILE - 1, TILE - 1],
            outline=(228, 248, 252, 230), width=5)
d.line([(18, 104), (58, 24)], fill=(255, 255, 255, 150), width=7)
d.line([(52, 112), (86, 44)], fill=(255, 255, 255, 105), width=5)
tiles[9] = glass
tiles[10] = tile_from('Bricks097', crop=0.42, bright=1.06,
                      color=1.08, wrap=(True, False))
water = Image.new('RGBA', (TILE, TILE), (42, 108, 214, 178))
d = ImageDraw.Draw(water)
for _ in range(46):
    xx, yy = rnd.randrange(TILE - 26), rnd.randrange(TILE)
    d.line([(xx, yy), (xx + rnd.randrange(10, 26), yy)],
           fill=(116, 182, 248, 190), width=3)
tiles[11] = water

def ore(color):
    im = stone.copy()
    d = ImageDraw.Draw(im)
    for _ in range(9):
        xx, yy = rnd.randrange(8, TILE - 20), rnd.randrange(8, TILE - 20)
        for dy in range(3):
            for dx in range(3):
                if dx == 0 and dy == 0:
                    continue
                d.rectangle(
                    [xx + dx * 5, yy + dy * 5,
                     xx + dx * 5 + 4, yy + dy * 5 + 4], fill=color)
    return im

tiles[12] = ore((36, 36, 42))
tiles[13] = ore((64, 206, 238))
tiles[14] = ImageEnhance.Brightness(stone).enhance(0.42)
tiles[15] = tile_from('Gravel043', crop=0.55, bright=1.12)
tiles[16] = tile_from('Snow013', crop=0.6, bright=1.22, color=0.55)
stone_brick = tile_from('Bricks083', crop=0.5, bright=1.02,
                        wrap=(True, False))
tiles[17] = ImageEnhance.Color(stone_brick).enhance(0.35)
tiles[18] = ore((242, 196, 52))
bench = planks.copy()
d = ImageDraw.Draw(bench)
d.rectangle([2, 2, TILE - 3, TILE - 3], outline=(104, 72, 38), width=9)
d.line([(64, 14), (64, TILE - 14)], fill=(92, 62, 32), width=6)
d.line([(14, 64), (TILE - 14, 64)], fill=(92, 62, 32), width=6)
tiles[19] = bench
cactus = ImageEnhance.Brightness(grass).enhance(0.82)
d = ImageDraw.Draw(cactus)
for xx in range(0, TILE, 24):
    d.line([(xx, 0), (xx, TILE)], fill=(30, 92, 44), width=6)
for xx in range(12, TILE, 24):
    for yy in range(6, TILE, 16):
        d.rectangle([xx, yy, xx + 2, yy + 2], fill=(224, 244, 204))
tiles[20] = cactus
tiles[21] = tint(tile_from('Bricks083', crop=0.5,
                           wrap=(True, False)),
                 (226, 198, 148), 0.35)
tiles[22] = tile_from('Ice003', crop=0.6, bright=1.5, color=0.8)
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
jungle = ImageEnhance.Color(
    ImageEnhance.Brightness(grass).enhance(0.78)).enhance(1.25)
tiles[25] = jungle
jside = dirt.copy()
jside.paste(jungle.crop((0, 0, TILE, 34)), (0, 0), mask)
tiles[26] = seamless(jside, True, False)
bush = leaves.copy()
d = ImageDraw.Draw(bush)
for _ in range(26):
    xx, yy = rnd.randrange(6, TILE - 12), rnd.randrange(6, TILE - 12)
    d.ellipse([xx, yy, xx + 9, yy + 9], fill=(202, 48, 68))
    d.ellipse([xx + 2, yy + 2, xx + 5, yy + 5], fill=(248, 160, 172))
tiles[27] = bush
tiles[28] = fabric
door = ImageEnhance.Brightness(planks).enhance(0.86)
d = ImageDraw.Draw(door)
for xx in (30, 62, 94):
    d.line([(xx, 0), (xx, TILE)], fill=(96, 60, 30), width=5)
d.line([(0, 20), (TILE, 20)], fill=(96, 60, 30), width=7)
d.line([(0, TILE - 20), (TILE, TILE - 20)], fill=(96, 60, 30), width=7)
d.ellipse([100, 58, 116, 74], fill=(52, 40, 30))
tiles[29] = door
torch = Image.new('RGB', (TILE, TILE), (240, 150, 52))
d = ImageDraw.Draw(torch)
for _ in range(260):
    xx, yy = rnd.randrange(TILE), rnd.randrange(84)
    d.ellipse([xx, yy, xx + 7, yy + 7], fill=rnd.choice(
        [(255, 198, 86), (214, 96, 30), (255, 226, 140)]))
d.rectangle([50, 82, 78, TILE], fill=(96, 62, 32))
tiles[30] = torch
chest = tint(planks, (170, 116, 58), 0.25)
d = ImageDraw.Draw(chest)
d.rectangle([0, 0, TILE - 1, TILE - 1], outline=(84, 56, 30), width=8)
d.line([(0, 44), (TILE, 44)], fill=(74, 50, 28), width=8)
d.rectangle([54, 34, 74, 62], fill=(230, 182, 64))
d.rectangle([61, 46, 67, 56], fill=(70, 50, 20))
tiles[31] = chest
fire = tint(bark, (104, 70, 38), 0.35)
d = ImageDraw.Draw(fire)
for yy in range(10, 92, 4):
    half = int((92 - yy) * 0.42) + 8
    d.line([(64 - half, yy), (64 + half, yy)],
           fill=(244, 132 + (92 - yy), 44), width=4)
for _ in range(90):
    xx, yy = rnd.randrange(28, 100), rnd.randrange(8, 92)
    d.ellipse([xx, yy, xx + 5, yy + 5], fill=(255, 214, 116))
tiles[32] = fire
soil = tile_from('Ground048', crop=0.6, bright=1.25)
for idx, bright in ((33, 1.0), (34, 0.62)):
    im = ImageEnhance.Brightness(soil).enhance(bright)
    d = ImageDraw.Draw(im)
    for yy in range(0, TILE, 32):
        d.rectangle([0, yy + 20, TILE, yy + 31],
                    fill=(52, 34, 20) if idx == 34 else (84, 54, 30))
        d.line([(0, yy + 18), (TILE, yy + 18)],
               fill=(168, 118, 70) if idx == 33 else (112, 78, 48),
               width=3)
    tiles[idx] = im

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
        xx, yy = rnd.randrange(8, TILE - 24), rnd.randrange(6, 88)
        d.ellipse([xx, yy, xx + 20, yy + 16],
                  fill=(58 + rnd.randrange(30),
                        128 + rnd.randrange(42), 44, 255))
    for _ in range(18):
        xx, yy = rnd.randrange(10, TILE - 16), rnd.randrange(12, 92)
        d.ellipse([xx, yy, xx + 11, yy + 11], fill=(198, 46, 84, 255))
tiles[36] = crop_tile(berry_crop)

def wheat(d, mature):
    stem = (178, 138, 54, 255) if mature else (92, 156, 58, 255)
    ear = (238, 190, 78, 255) if mature else (126, 194, 76, 255)
    for xx in (24, 44, 64, 84, 104):
        d.line([(xx, TILE), (xx, 44)], fill=stem, width=6)
        for i in range(6):
            yy = 14 + i * 9
            d.ellipse([xx - 13, yy, xx - 2, yy + 10], fill=ear)
            d.ellipse([xx + 2, yy + 4, xx + 13, yy + 14], fill=ear)
tiles[37] = crop_tile(lambda d: wheat(d, False))
tiles[38] = crop_tile(lambda d: wheat(d, True))
tiles[39] = ore((216, 164, 124))

# Carry tiles 40+ over from the previous atlas unchanged.
atlas = Image.open(ATLAS).convert('RGBA')
assert atlas.size == (COLS * TILE, ROWS * TILE), atlas.size
for idx, im in tiles.items():
    if im.mode == 'RGB':
        im = im.convert('RGBA')
    atlas.paste(im, ((idx % COLS) * TILE, (idx // COLS) * TILE))
atlas.save(ATLAS, optimize=True)
print('wrote', ATLAS, atlas.size, os.path.getsize(ATLAS))
