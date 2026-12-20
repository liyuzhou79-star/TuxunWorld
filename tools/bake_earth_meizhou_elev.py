#!/usr/bin/env python3
"""Bake Meizhou regional fine-elevation pack (v6.509.0).

Source: Mapzen/Tilezen Terrarium terrain tiles z12
(SRTM/GMTED/ETOPO public elevation composite, ~30 m
class; attribution:
https://github.com/tilezen/joerd/blob/master/docs/data-sources.md).

Resamples real elevation into Earth tile-pyramid
level 7 (38.2 m/px, 512 px tiles) covering local
+-39 km around spawn (Meizhou 116.12E 24.29N):
tiles tx,tz in -2..1 (16 tiles, ~78x78 km).
Output: single region-pack file, TWET1 container:
magic "TWET1\\n", int32 BE tile count, then per tile
int8 level, int32 BE tx, int32 BE tz, int32 BE len,
gzip of 512x512 big-endian int16 metres.
"""
import gzip
import io
import math
import struct
import sys
import urllib.request

from PIL import Image

SPAWN_LON = 116.12
SPAWN_LAT = 24.29
M_PER_DEG_LON = 111319.49
M_PER_DEG_LAT = 111132.92
WIDTH_M = 40075017
LEVEL = 7
TILE_PX = 512
MPP = WIDTH_M / (8192 << LEVEL)
SPAN = MPP * TILE_PX
ZOOM = 12
TILES = [(tx, tz) for tz in range(-2, 2)
         for tx in range(-2, 2)]


def merc_px(lon, lat):
    n = 256 * (2 ** ZOOM)
    x = (lon + 180.0) / 360.0 * n
    y = (1.0 - math.asinh(
        math.tan(math.radians(lat))) / math.pi) / 2.0 * n
    return x, y


_cache = {}


def terrarium_tile(tx, ty):
    if (tx, ty) not in _cache:
        url = ("https://s3.amazonaws.com/"
               "elevation-tiles-prod/terrarium/"
               f"{ZOOM}/{tx}/{ty}.png")
        req = urllib.request.Request(
            url, headers={"User-Agent": "TuxunWorld-bake"})
        data = urllib.request.urlopen(
            req, timeout=60).read()
        img = Image.open(io.BytesIO(data)).convert("RGB")
        _cache[(tx, ty)] = img.load()
        print("fetched", tx, ty, len(data))
    return _cache[(tx, ty)]


def elev_at(lon, lat):
    """Bilinear Terrarium elevation in metres."""
    gx, gy = merc_px(lon, lat)
    x0, y0 = int(math.floor(gx)), int(math.floor(gy))
    fx, fy = gx - x0, gy - y0

    def sample(px, py):
        pix = terrarium_tile(px // 256, py // 256)
        r, g, b = pix[px % 256, py % 256]
        return (r * 256 + g + b / 256.0) - 32768.0

    a = sample(x0, y0)
    b = sample(x0 + 1, y0)
    c = sample(x0, y0 + 1)
    d = sample(x0 + 1, y0 + 1)
    return (a + (b - a) * fx + (c - a) * fy +
            (a - b - c + d) * fx * fy)


def bake_tile(tx, tz):
    out = bytearray(TILE_PX * TILE_PX * 2)
    lo, hi = 10 ** 9, -10 ** 9
    for py in range(TILE_PX):
        wz = tz * SPAN + (py + 0.5) * MPP
        lat = SPAWN_LAT - wz / M_PER_DEG_LAT
        for px in range(TILE_PX):
            wx = tx * SPAN + (px + 0.5) * MPP
            lon = SPAWN_LON + wx / M_PER_DEG_LON
            e = int(round(elev_at(lon, lat)))
            e = max(-11000, min(9000, e))
            lo, hi = min(lo, e), max(hi, e)
            struct.pack_into(">h", out,
                             (py * TILE_PX + px) * 2, e)
    # Terrarium has rare void spikes (negative inland
    # cells, 26 of 4.2M in this region): fill from
    # positive neighbours so no fake sea pits appear.
    vals = list(struct.unpack(
        ">" + "h" * (TILE_PX * TILE_PX), bytes(out)))
    for idx, v in enumerate(vals):
        if v < 0:
            x, y = idx % TILE_PX, idx // TILE_PX
            nb = []
            for dx, dy in ((1,0),(-1,0),(0,1),(0,-1),
                           (2,0),(-2,0),(0,2),(0,-2)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < TILE_PX and \
                        0 <= ny < TILE_PX and \
                        vals[ny * TILE_PX + nx] >= 0:
                    nb.append(vals[ny * TILE_PX + nx])
            vals[idx] = round(sum(nb) / len(nb)) \
                if nb else 1
    out = struct.pack(
        ">" + "h" * len(vals), *vals)
    gz = gzip.compress(bytes(out), 9)
    print(f"tile t{LEVEL}_{tx}_{tz} elev {lo}..{hi} "
          f"gz {len(gz)}")
    return gz


def main():
    dest = sys.argv[1] if len(sys.argv) > 1 \
        else "earth_meizhou_elev"
    parts = [b"TWET1\n",
             struct.pack(">i", len(TILES))]
    for tx, tz in TILES:
        gz = bake_tile(tx, tz)
        parts.append(struct.pack(">biii", LEVEL,
                                 tx, tz, len(gz)))
        parts.append(gz)
    blob = b"".join(parts)
    with open(dest, "wb") as f:
        f.write(blob)
    import hashlib
    print("pack bytes", len(blob))
    print("sha256", hashlib.sha256(blob).hexdigest())
    # Spot checks: spawn + a known hill direction.
    print("spawn elev", elev_at(SPAWN_LON, SPAWN_LAT))


if __name__ == "__main__":
    main()
