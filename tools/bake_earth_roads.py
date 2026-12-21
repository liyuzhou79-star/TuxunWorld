#!/usr/bin/env python3
"""Bake global trunk-road / secondary-road / railroad skeleton asset.

Source (public domain, no permission or credit required):
  Natural Earth 1:10m cultural vectors
    ne_10m_roads     v5.0.0  https://naciscdn.org/naturalearth/10m/cultural/ne_10m_roads.zip
    ne_10m_railroads v4.1.0  https://naciscdn.org/naturalearth/10m/cultural/ne_10m_railroads.zip
  Terms of Use (https://www.naturalearthdata.com/about/terms-of-use/):
    "All versions of Natural Earth raster + vector map data found on this
     website are in the public domain. You may use the maps in any manner,
     including modifying the content and design, electronic dissemination,
     and offset printing. ... No permission is needed to use Natural Earth.
     Crediting the authors is unnecessary."

Output: app/src/main/assets/earth/earth_roads  (no suffix, gzip TSV)
  # comment lines (source + licence)
  K<TAB><kind><TAB><lonE5,latE5;lonE5,latE5;...>
  kind: 0 = trunk road, 1 = secondary road, 2 = railroad
  coordinates: integer degrees * 100000 (WGS84 lon/lat)

Kind mapping (roads): kind 0 when type is Major Highway / Beltway / Bypass,
  or expressway == 1, or level is Interstate / E (European route);
  every other road is kind 1. Ferry routes (featurecla Ferry, type
  Ferry Route / Ferry, seasonal) are excluded: they are water crossings,
  not road skeleton. Railroads are kind 2, excluding Railroad ferry.

Geometry: Douglas-Peucker simplification, tolerance 0.01 degrees
  (~1.1 km) for all kinds; lines whose simplified length is under
  0.02 degrees (~2.2 km) or that collapse to fewer than 2 distinct
  E5 points are dropped. Lines are split at any antimeridian jump
  (none in the current source data; kept as a guard).

Stdlib only: the shapefile (.shp PolyLine) and dBASE (.dbf) readers
below are hand-written, so no pyshp/geopandas install is needed.
Downloads are cached in /tmp/earth_roads (override with --cache).
Re-running with the same source zips reproduces the asset byte for
byte (gzip mtime pinned to 0).

Usage: python3 tools/bake_earth_roads.py [--cache DIR] [--out PATH]
"""
import argparse
import collections
import gzip
import math
import os
import struct
import sys
import urllib.request
import zipfile

SOURCES = [
    ("ne_10m_roads.zip",
     "https://naciscdn.org/naturalearth/10m/cultural/ne_10m_roads.zip",
     "5.0.0", False),
    ("ne_10m_railroads.zip",
     "https://naciscdn.org/naturalearth/10m/cultural/ne_10m_railroads.zip",
     "4.1.0", True),
]
DP_TOL_DEG = 0.01
MIN_LENGTH_DEG = 0.02
TRUNK_TYPES = {"Major Highway", "Beltway", "Bypass"}
TRUNK_LEVELS = {"Interstate", "E"}
FERRY_ROAD_TYPES = {"Ferry Route", "Ferry, seasonal"}


def fetch(cache_dir, filename, url):
    path = os.path.join(cache_dir, filename)
    if not os.path.exists(path):
        os.makedirs(cache_dir, exist_ok=True)
        print("downloading", url)
        urllib.request.urlretrieve(url, path)
    return path


def read_dbf(data):
    """Return list of dicts (all values stripped strings)."""
    nrec = struct.unpack("<I", data[4:8])[0]
    hlen = struct.unpack("<H", data[8:10])[0]
    rlen = struct.unpack("<H", data[10:12])[0]
    fields = []
    off = 32
    while data[off] != 0x0D:
        name = data[off:off + 11].split(b"\x00")[0].decode("ascii")
        fields.append((name, data[off + 16]))
        off += 32
    rows = []
    for i in range(nrec):
        rec = data[hlen + i * rlen: hlen + (i + 1) * rlen]
        row = {}
        pos = 1  # deletion flag
        for name, flen in fields:
            row[name] = rec[pos:pos + flen].decode("utf-8", "replace").strip()
            pos += flen
        rows.append(row)
    return rows


def read_shp_polylines(data):
    """Return list of records; each record is a list of parts,
    each part a list of (lon, lat) float tuples. PolyLine (type 3)."""
    if struct.unpack(">i", data[0:4])[0] != 9994:
        raise ValueError("not a shapefile (bad file code)")
    if struct.unpack("<i", data[32:36])[0] != 3:
        raise ValueError("expected PolyLine shape type 3")
    records = []
    pos = 100
    while pos + 8 <= len(data):
        _recno, clen_words = struct.unpack(">2i", data[pos:pos + 8])
        content = data[pos + 8: pos + 8 + clen_words * 2]
        shape_type = struct.unpack("<i", content[0:4])[0]
        if shape_type == 0:  # null shape
            records.append([])
        elif shape_type == 3:
            nparts, npts = struct.unpack("<2i", content[36:44])
            parts = struct.unpack("<%di" % nparts,
                                  content[44:44 + 4 * nparts])
            flat = struct.unpack("<%dd" % (2 * npts),
                                 content[44 + 4 * nparts:
                                         44 + 4 * nparts + 16 * npts])
            lines = []
            for pi in range(nparts):
                start = parts[pi]
                end = parts[pi + 1] if pi + 1 < nparts else npts
                lines.append([(flat[2 * i], flat[2 * i + 1])
                              for i in range(start, end)])
            records.append(lines)
        else:
            raise ValueError("unexpected shape type %d" % shape_type)
        pos += 8 + clen_words * 2
    return records


def douglas_peucker(pts, tol):
    n = len(pts)
    if n <= 2:
        return list(pts)
    keep = bytearray(n)
    keep[0] = keep[-1] = 1
    stack = [(0, n - 1)]
    while stack:
        i, j = stack.pop()
        if j <= i + 1:
            continue
        ax, ay = pts[i]
        bx, by = pts[j]
        dx, dy = bx - ax, by - ay
        seg_len = math.hypot(dx, dy)
        best = tol
        best_k = -1
        if seg_len < 1e-12:
            for k in range(i + 1, j):
                dist = math.hypot(pts[k][0] - ax, pts[k][1] - ay)
                if dist > best:
                    best, best_k = dist, k
        else:
            inv = 1.0 / seg_len
            c = bx * ay - by * ax
            for k in range(i + 1, j):
                px, py = pts[k]
                dist = abs(dy * px - dx * py + c) * inv
                if dist > best:
                    best, best_k = dist, k
        if best_k > 0:
            keep[best_k] = 1
            stack.append((i, best_k))
            stack.append((best_k, j))
    return [p for p, k in zip(pts, keep) if k]


def road_kind(row):
    """0 trunk / 1 secondary / None = exclude (ferry)."""
    if row.get("featurecla") == "Ferry" or row.get("type") in FERRY_ROAD_TYPES:
        return None
    if (row.get("type") in TRUNK_TYPES
            or row.get("expressway") == "1"
            or row.get("level") in TRUNK_LEVELS):
        return 0
    return 1


def rail_kind(row):
    if row.get("featurecla") == "Railroad ferry":
        return None
    return 2


def bake_lines(cache_dir):
    """Return list of (kind, [(lonE5, latE5), ...]) in source order."""
    out = []
    for filename, url, _version, is_rail in SOURCES:
        path = fetch(cache_dir, filename, url)
        base = filename[:-4]
        with zipfile.ZipFile(path) as zf:
            rows = read_dbf(zf.read(base + ".dbf"))
            geoms = read_shp_polylines(zf.read(base + ".shp"))
        if len(rows) != len(geoms):
            raise ValueError("%s: dbf/shp record count mismatch %d != %d"
                             % (filename, len(rows), len(geoms)))
        kept = dropped_kind = dropped_short = 0
        for row, parts in zip(rows, geoms):
            kind = rail_kind(row) if is_rail else road_kind(row)
            if kind is None:
                dropped_kind += 1
                continue
            for part in parts:
                simplified = douglas_peucker(part, DP_TOL_DEG)
                # Split at antimeridian jumps before quantising.
                segments = [[simplified[0]]] if simplified else []
                for pt in simplified[1:]:
                    if abs(pt[0] - segments[-1][-1][0]) > 180.0:
                        segments.append([pt])
                    else:
                        segments[-1].append(pt)
                for seg in segments:
                    e5 = []
                    for lon, lat in seg:
                        p = (round(lon * 100000), round(lat * 100000))
                        if not e5 or e5[-1] != p:
                            e5.append(p)
                    if len(e5) < 2:
                        dropped_short += 1
                        continue
                    length = sum(
                        math.hypot(e5[i + 1][0] - e5[i][0],
                                   e5[i + 1][1] - e5[i][1])
                        for i in range(len(e5) - 1)) / 100000.0
                    if length < MIN_LENGTH_DEG:
                        dropped_short += 1
                        continue
                    out.append((kind, e5))
                    kept += 1
        print("%s: records=%d kept_lines=%d excluded_ferry=%d "
              "dropped_short=%d" % (filename, len(rows), kept,
                                    dropped_kind, dropped_short))
    return out


HEADER = [
    "# earth_roads: global trunk-road / secondary-road / railroad skeleton",
    "# Source: Natural Earth 1:10m cultural vectors, ne_10m_roads v5.0.0",
    "#   and ne_10m_railroads v4.1.0 (naturalearthdata.com).",
    "# Licence: public domain. \"All versions of Natural Earth raster +",
    "#   vector map data found on this website are in the public domain.",
    "#   You may use the maps in any manner... No permission is needed to",
    "#   use Natural Earth. Crediting the authors is unnecessary.\"",
    "#   (https://www.naturalearthdata.com/about/terms-of-use/)",
    "# Baked by tools/bake_earth_roads.py: Douglas-Peucker tol 0.01 deg,",
    "#   lines shorter than 0.02 deg dropped, ferry routes excluded.",
    "# Format: K<TAB>kind<TAB>lonE5,latE5;lonE5,latE5;...",
    "#   kind 0=trunk road 1=secondary road 2=railroad; coords deg*100000.",
]


def main():
    repo_root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    ap = argparse.ArgumentParser()
    ap.add_argument("--cache", default="/tmp/earth_roads")
    ap.add_argument("--out", default=os.path.join(
        repo_root, "app/src/main/assets/earth/earth_roads"))
    args = ap.parse_args()

    lines = bake_lines(args.cache)
    text_lines = list(HEADER)
    for kind, e5 in lines:
        text_lines.append("K\t%d\t%s" % (
            kind, ";".join("%d,%d" % p for p in e5)))
    raw = ("\n".join(text_lines) + "\n").encode("utf-8")
    blob = gzip.compress(raw, compresslevel=9, mtime=0)
    os.makedirs(os.path.dirname(args.out), exist_ok=True)
    with open(args.out, "wb") as fh:
        fh.write(blob)

    counts = collections.Counter(kind for kind, _ in lines)
    total_pts = sum(len(e5) for _, e5 in lines)
    lons = [p[0] / 1e5 for _, e5 in lines for p in e5]
    lats = [p[1] / 1e5 for _, e5 in lines for p in e5]
    print("lines=%d (kind0=%d kind1=%d kind2=%d) points=%d"
          % (len(lines), counts[0], counts[1], counts[2], total_pts))
    print("lon range %.5f..%.5f  lat range %.5f..%.5f"
          % (min(lons), max(lons), min(lats), max(lats)))
    print("raw=%d bytes  gz=%d bytes  -> %s" % (len(raw), len(blob), args.out))

    # Self-checks -----------------------------------------------------
    def in_box(e5, lon0, lon1, lat0, lat1):
        return any(lon0 * 100000 <= x <= lon1 * 100000
                   and lat0 * 100000 <= y <= lat1 * 100000 for x, y in e5)

    paris_lyon = [(k, e5) for k, e5 in lines
                  if k == 0 and in_box(e5, 2, 6, 45.5, 49)]
    ns = [e5 for _, e5 in paris_lyon
          if max(y for _, y in e5) - min(y for _, y in e5)
          > max(x for x, _ in e5) - min(x for x, _ in e5)]
    print("check Paris-Lyon box (lon2-6,lat45.5-49): kind0 lines=%d, "
          "north-south extent lines=%d" % (len(paris_lyon), len(ns)))

    meizhou = collections.Counter(
        k for k, e5 in lines if in_box(e5, 115.5, 116.8, 23.8, 24.8))
    print("check Meizhou box (lon115.5-116.8,lat23.8-24.8): lines by "
          "kind=%s total=%d" % (dict(sorted(meizhou.items())),
                                sum(meizhou.values())))

    ok = (len(blob) < 2_500_000 and len(lines) > 3000
          and counts[0] >= 300 and counts[2] >= 300
          and len(ns) > 0 and sum(meizhou.values()) > 0)
    print("self-check:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
