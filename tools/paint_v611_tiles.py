#!/usr/bin/env python3
"""Original tiles 186..189: arcade column/beam, roof house, water tank (v6.11.0)."""
from PIL import Image, ImageDraw
import random

def paint(kind, rng):
    if kind == 'column':
        base, acc = (238, 230, 214), (178, 168, 150)
    elif kind == 'beam':
        base, acc = (214, 196, 168), (150, 120, 92)
    elif kind == 'roofhouse':
        base, acc = (226, 216, 198), (96, 116, 140)
    else:
        base, acc = (196, 206, 214), (110, 130, 148)
    im = Image.new('RGBA', (128, 128), base + (255,))
    d = ImageDraw.Draw(im)
    for _ in range(500):
        x, y = rng.randrange(128), rng.randrange(128)
        c = tuple(max(0, min(255, v + rng.randint(-12, 12))) for v in base)
        d.point((x, y), fill=c + (255,))
    if kind == 'column':
        d.rectangle([44, 0, 84, 128], fill=(248, 243, 230, 255))
        d.rectangle([44, 0, 84, 128], outline=acc + (255,), width=4)
        d.rectangle([36, 0, 92, 14], fill=acc + (255,))
        d.rectangle([36, 112, 92, 128], fill=acc + (255,))
        d.line([64, 14, 64, 112], fill=acc + (255,), width=3)
    elif kind == 'beam':
        d.rectangle([0, 18, 128, 110], fill=base + (255,))
        d.rectangle([0, 18, 128, 30], fill=acc + (255,))
        d.rectangle([0, 98, 128, 110], fill=acc + (255,))
        for x in range(10, 128, 28):
            d.rectangle([x, 44, x + 16, 84], outline=acc + (255,), width=3)
    elif kind == 'roofhouse':
        d.rectangle([0, 0, 128, 16], fill=(150, 150, 155, 255))
        d.rectangle([46, 34, 82, 112], fill=acc + (255,))
        d.rectangle([46, 34, 82, 112], outline=(240, 240, 240, 255), width=3)
        d.ellipse([74, 72, 80, 78], fill=(245, 220, 150, 255))
        d.rectangle([10, 40, 34, 64], fill=(70, 95, 120, 255))
    else:
        for y in range(8, 128, 24):
            d.line([0, y, 128, y], fill=acc + (255,), width=5)
        d.line([64, 0, 64, 128], fill=acc + (255,), width=4)
        d.ellipse([48, 48, 80, 80], outline=acc + (255,), width=4)
    return im

KINDS = ['column', 'beam', 'roofhouse', 'tank']
for path in ('app/src/main/assets/textures/atlas.png',
             'app/src/main/assets/textures/atlas_pixel.png'):
    im = Image.open(path).convert('RGBA')
    assert im.size == (1024, 3072), (path, im.size)
    rng = random.Random(611)
    for i, kind in enumerate(KINDS):
        tile = 186 + i
        x, y = (tile % 8) * 128, (tile // 8) * 128
        im.paste(paint(kind, rng), (x, y))
    im.save(path, optimize=True)
    print(path, im.size)
