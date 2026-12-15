#!/usr/bin/env python3
"""Repaint the Iceland detail preview with the same real
cartographic palette as the in-game template map
(TemplateMap.kt): land cover, hillshade, contours,
coastline, place labels. v6.11.0."""
import gzip
import numpy as np
from PIL import Image, ImageDraw, ImageFont

W, H = 8000, 5543
OUT_W, OUT_H = 1600, 1108
biome = np.frombuffer(
    gzip.open('app/src/main/assets/earth/iceland_biome', 'rb').read(),
    dtype=np.uint8).reshape(H, W)
raw_h = np.frombuffer(
    gzip.open('app/src/main/assets/earth/iceland_height', 'rb').read(),
    dtype=np.uint8).reshape(H, W).astype(np.float32)
meters = raw_h / 255.0 * 2300.0 - 200.0

# Downsample by block majority code / mean meters.
sx, sy = W // OUT_W, H // OUT_H
b = biome[:OUT_H * sy, :OUT_W * sx].reshape(OUT_H, sy, OUT_W, sx)
m = meters[:OUT_H * sy, :OUT_W * sx].reshape(
    OUT_H, sy, OUT_W, sx).mean(axis=(1, 3))
# Majority land code per block (ocean only if all ocean).
codes = np.zeros((OUT_H, OUT_W), dtype=np.uint8)
for c in range(1, 13):
    frac = (b == c).mean(axis=(1, 3))
    codes[(frac > 0.18) & (codes == 0)] = c
codes[(b != 0).mean(axis=(1, 3)) > 0.5] = np.where(
    codes[(b != 0).mean(axis=(1, 3)) > 0.5] == 0, 2,
    codes[(b != 0).mean(axis=(1, 3)) > 0.5])

PALETTE = {
    1: (58, 56, 58), 2: (128, 164, 96), 3: (154, 158, 110),
    4: (150, 128, 102), 5: (238, 246, 252), 6: (244, 248, 250),
    7: (84, 70, 66), 8: (112, 78, 62), 9: (84, 156, 214),
    10: (84, 156, 214), 11: (74, 122, 78), 12: (110, 158, 128),
}
img = np.zeros((OUT_H, OUT_W, 3), dtype=np.float32)
t = np.clip(-m / 400.0, 0, 1)
img[..., 0] = 86 - 48 * t
img[..., 1] = 138 - 62 * t
img[..., 2] = 176 - 66 * t
for c, rgb in PALETTE.items():
    img[codes == c] = rgb
# Hillshade from elevation gradient.
gx = np.gradient(m, axis=1)
gz = np.gradient(m, axis=0)
shade = np.clip(1.0 + (gx + gz) * 0.004, 0.72, 1.28)
img *= shade[..., None]
# Contours every 200 m.
band = np.floor(m / 200.0)
contour = (band != np.roll(band, -1, axis=1)) & (m > 0) & (codes != 5)
img[contour] *= 0.78
# Coastline outline.
land = codes != 0
coast = land & (~np.roll(land, -1, axis=1) | ~np.roll(land, -1, axis=0))
img[coast] = (52, 74, 88)

im = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
d = ImageDraw.Draw(im)
try:
    font = ImageFont.truetype(
        '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc', 22)
    font_big = ImageFont.truetype(
        '/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc', 27)
except Exception:
    font = ImageFont.load_default()
    font_big = font
PLACES = [
    ('雷克雅未克', -2251, 1482, 1), ('阿克雷里', -50, -844, 1),
    ('瓦特纳冰川', 686, 1102, 1), ('埃伊尔斯塔济', 2064, -220, 2),
    ('伊萨菲厄泽', -2931, -1436, 2), ('赫本', 1595, 1330, 2),
    ('维克', -576, 2592, 2), ('朗格冰川', -1028, 569, 2),
]
for name, x, z, tier in PLACES:
    px = (x + W // 2) / W * OUT_W
    py = (z + H // 2) / H * OUT_H
    d.ellipse([px - 4, py - 4, px + 4, py + 4],
              fill=(255, 255, 255), outline=(34, 56, 74), width=2)
    f = font_big if tier == 1 else font
    d.text((px + 8, py - 12), name, font=f, fill=(255, 255, 255),
           stroke_width=3, stroke_fill=(24, 40, 54))
im.save('app/src/main/assets/earth/iceland_preview.png', optimize=True)
print('preview', im.size)
