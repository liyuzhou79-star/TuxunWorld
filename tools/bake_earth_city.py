#!/usr/bin/env python3
"""Bake a real-city Earth pack (format v2, TWEC2).

Source: OpenStreetMap via Overpass API (ODbL 1.0,
https://www.openstreetmap.org/copyright). Queries the bbox
around an origin for highway / railway / building ways plus
building relations, out geom, in tiles (default ~2 km) so a
dense 12x12 km city does not become one giant query.
Elements are de-duplicated by (type, id) across tiles.

Output: gzipped TSV.
  Line 1: #TWEC2<TAB><originLonE5><TAB><originLatE5><TAB><name>
  Then #-comment lines (ODbL attribution, OSM base time, bbox).
  Then R/B lines, byte-for-byte the v1 (Meizhou) format:
  R <classCode> <lanes> <bridge0/1> <x,z;x,z;...>
  B <osmId> <heightX10|-1> <levels|-1> <typeCode> <pts>
Coordinates are local metres relative to the origin, using
the Earth1to1 unfolding (no cos(lat) factor, same as v1):
  x = round((lon - originLon) * 111319.49)   (east)
  z = round((originLat - lat) * 111132.92)   (south)
The bbox itself is a true geographic half-width: the lon
half-span is half_km / (111.31949 * cos(originLat)) degrees,
so at Paris a 6 km half-width spans x ~= +/-9000 m.
All emitted coordinates must satisfy abs() < 200000.

classCode / typeCode tables and the simplify / ring rules
are reused unchanged from tools/bake_earth_meizhou.py.
Road polylines are clipped to the bbox (+500 m margin) so a
long motorway/railway way crossing the city does not drag
its whole out-of-city geometry into the pack; v1 did not
need this because its bbox ways were short.

Usage:
  bake_earth_city.py <name> <originLon> <originLat> \
      <half_km> <output_file> [options]
Options:
  --tile-km KM        tile edge for Overpass queries (2.0)
  --minor-radius-km KM
                      drop service/footway/path/cycleway/
                      steps/track roads whose closest point
                      is farther than KM from the origin
                      (size trim; default keep all)
  --deadline-sec S    overall fetch deadline (default 1500)
  --json-out PATH     also write merged Overpass JSON
                      (elements as fetched, de-duplicated)
No generated/fallback data: if Overpass cannot be reached
the script exits non-zero and writes no pack.
"""
import argparse
import concurrent.futures
import gzip
import hashlib
import json
import math
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

M_LON, M_LAT = 111319.49, 111132.92

ENDPOINTS = [
    "https://overpass-api.de/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
    "https://overpass.kumi.systems/api/interpreter",
    "https://overpass.nchc.org.tw/api/interpreter",
]
USER_AGENT = ("TuxunWorld data bake (Earth city pack; "
              "contact via github.com/liyuzhou79-star)")

ROAD_CLASS = {
    "motorway": 0, "trunk": 1, "primary": 2,
    "secondary": 3, "tertiary": 4, "unclassified": 5,
    "residential": 6, "living_street": 7, "service": 8,
    "pedestrian": 9, "footway": 10, "path": 10,
    "cycleway": 10, "steps": 11, "track": 11,
    "bridleway": 10, "corridor": 10,
}
BUILDING_TYPE = {
    "yes": 0, "apartments": 1, "residential": 1,
    "dormitory": 1, "house": 2, "detached": 2,
    "semidetached_house": 2, "terrace": 2, "bungalow": 2,
    "school": 3, "university": 3, "college": 3,
    "kindergarten": 3, "hospital": 4, "office": 5,
    "commercial": 5, "retail": 5, "hotel": 5,
    "government": 5, "industrial": 6, "warehouse": 6,
    "church": 7, "temple": 7, "mosque": 7, "chapel": 7,
    "cathedral": 7,
}
# Codes eligible for --minor-radius-km trimming.
MINOR_CODES = {8, 10, 11}


def simplify(pts, tol):
    if len(pts) <= 2:
        return pts
    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        ax, az = pts[a]
        bx, bz = pts[b]
        dx, dz = bx - ax, bz - az
        norm = math.hypot(dx, dz) or 1.0
        worst, wi = tol, -1
        for i in range(a + 1, b):
            px, pz = pts[i]
            d = abs((px - ax) * dz - (pz - az) * dx) / norm
            if d > worst:
                worst, wi = d, i
        if wi >= 0:
            keep[wi] = True
            stack.append((a, wi))
            stack.append((wi, b))
    out = [p for p, k in zip(pts, keep) if k]
    dedup = [out[0]]
    for p in out[1:]:
        if p != dedup[-1]:
            dedup.append(p)
    return dedup


def ring_area(pts):
    s = 0
    for i in range(len(pts)):
        x1, z1 = pts[i]
        x2, z2 = pts[(i + 1) % len(pts)]
        s += x1 * z2 - x2 * z1
    return abs(s) / 2.0


def parse_num(v):
    try:
        return float(str(v).split()[0].replace(",", "."))
    except Exception:
        return None


def clip_segment(p, q, xmin, xmax, zmin, zmax):
    """Liang-Barsky; returns clipped (p, q) floats or None."""
    x1, z1 = p
    dx, dz = q[0] - x1, q[1] - z1
    t0, t1 = 0.0, 1.0
    for a, b in ((-dx, x1 - xmin), (dx, xmax - x1),
                 (-dz, z1 - zmin), (dz, zmax - z1)):
        if a == 0:
            if b < 0:
                return None
        else:
            t = b / a
            if a < 0:
                t0 = max(t0, t)
            else:
                t1 = min(t1, t)
            if t0 > t1:
                return None
    return ((x1 + dx * t0, z1 + dz * t0),
            (x1 + dx * t1, z1 + dz * t1))


def clip_polyline(pts, rect):
    """Split pts into sub-polylines inside rect."""
    xmin, xmax, zmin, zmax = rect
    out, cur = [], []
    for p, q in zip(pts, pts[1:]):
        seg = clip_segment(p, q, xmin, xmax, zmin, zmax)
        if seg is None:
            if len(cur) >= 2:
                out.append(cur)
            cur = []
            continue
        a = (round(seg[0][0]), round(seg[0][1]))
        b = (round(seg[1][0]), round(seg[1][1]))
        if cur and cur[-1] == a:
            if b != cur[-1]:
                cur.append(b)
        else:
            if len(cur) >= 2:
                out.append(cur)
            cur = [a] if a == b else [a, b]
    if len(cur) >= 2:
        out.append(cur)
    return out


def overpass_query(s, w, n, e):
    bbox = "%.7f,%.7f,%.7f,%.7f" % (s, w, n, e)
    return (
        "[out:json][timeout:180];\n(\n"
        '  way["highway"](%s);\n'
        '  way["railway"](%s);\n'
        '  way["building"](%s);\n'
        '  relation["building"](%s);\n'
        ");\nout geom;\n" % (bbox, bbox, bbox, bbox))


def fetch_tile(s, w, n, e, start_idx, deadline):
    """Try endpoints in rotation; return parsed JSON."""
    query = overpass_query(s, w, n, e)
    body = urllib.parse.urlencode({"data": query}).encode()
    last_err = None
    for attempt in range(2 * len(ENDPOINTS)):
        if time.time() > deadline:
            raise TimeoutError(
                "deadline exceeded; last error: %r" % last_err)
        url = ENDPOINTS[(start_idx + attempt) % len(ENDPOINTS)]
        req = urllib.request.Request(
            url, data=body, headers={
                "User-Agent": USER_AGENT,
                "Content-Type":
                    "application/x-www-form-urlencoded",
                "Accept": "application/json",
            })
        try:
            with urllib.request.urlopen(req, timeout=200) as r:
                raw = r.read()
            try:
                data = json.loads(raw.decode("utf-8"))
            except Exception:
                raise ValueError(
                    "non-JSON response %d bytes: %r"
                    % (len(raw), raw[:200]))
            if "elements" not in data:
                raise ValueError("no elements in response: %r"
                                 % str(data)[:200])
            print("  tile ok via %s: %d elements, %.1f MB"
                  % (url.split("/")[2], len(data["elements"]),
                     len(raw) / 1e6), flush=True)
            return data
        except Exception as ex:  # HTTPError, URLError, timeout
            last_err = ex
            print("  tile fail via %s: %r"
                  % (url.split("/")[2], ex), flush=True)
            time.sleep(min(2 + attempt * 2, 8))
    raise RuntimeError("all endpoints failed: %r" % last_err)

def fetch_tile_cached(s, w, n, e, start_idx, deadline,
                      cache_dir):
    if cache_dir:
        key = hashlib.sha1(
            overpass_query(s, w, n, e).encode()).hexdigest()
        path = os.path.join(cache_dir, key + ".json.gz")
        if os.path.exists(path):
            with gzip.open(path, "rt", encoding="utf-8") as f:
                data = json.load(f)
            print("  tile cache hit: %d elements"
                  % len(data["elements"]), flush=True)
            return data
    data = fetch_tile(s, w, n, e, start_idx, deadline)
    if cache_dir:
        os.makedirs(cache_dir, exist_ok=True)
        tmp = path + ".tmp%d" % os.getpid()
        with gzip.open(tmp, "wt", encoding="utf-8") as f:
            json.dump(data, f)
        os.replace(tmp, path)
    return data


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("name")
    ap.add_argument("origin_lon", type=float)
    ap.add_argument("origin_lat", type=float)
    ap.add_argument("half_km", type=float)
    ap.add_argument("output")
    ap.add_argument("--tile-km", type=float, default=2.0)
    ap.add_argument("--workers", type=int, default=2,
                    help="parallel tile fetches, spread "
                         "across endpoints")
    ap.add_argument("--minor-radius-km", type=float,
                    default=None)
    ap.add_argument("--deadline-sec", type=float,
                    default=1500)
    ap.add_argument("--json-out", default=None)
    ap.add_argument("--from-json", default=None,
                    help="bake from a merged Overpass-shaped "
                         "JSON file instead of fetching "
                         "(e.g. tools/extract_earth_city_pbf.py "
                         "output from a Geofabrik extract)")
    ap.add_argument("--source-note", default=None,
                    help="extra #-comment provenance line")
    ap.add_argument("--cache-dir", default=None,
                    help="cache fetched tile JSON (gz) here; "
                         "re-runs reuse it")
    args = ap.parse_args()

    olon, olat, half = (args.origin_lon, args.origin_lat,
                        args.half_km)
    cos_lat = math.cos(math.radians(olat))
    dlat = half * 1000.0 / M_LAT
    dlon = half * 1000.0 / (M_LON * cos_lat)
    south, north = olat - dlat, olat + dlat
    west, east = olon - dlon, olon + dlon
    x_half = round(dlon * M_LON)
    z_half = round(dlat * M_LAT)
    print("%s origin %.5f,%.5f half %.2f km bbox "
          "%.6f..%.6f, %.6f..%.6f x +/-%d z +/-%d"
          % (args.name, olon, olat, half, south, north,
             west, east, x_half, z_half), flush=True)

    elements = {}
    stamps = []
    if args.from_json:
        with open(args.from_json, encoding="utf-8") as f:
            data = json.load(f)
        stamp0 = data.get("osm3s", {}).get(
            "timestamp_osm_base")
        if stamp0:
            stamps.append(stamp0)
        for e in data["elements"]:
            elements.setdefault((e["type"], e["id"]), e)
        print("loaded %d unique elements from %s"
              % (len(elements), args.from_json), flush=True)
    else:
        n_tiles = max(1, math.ceil(2 * half / args.tile_km))
        deadline = time.time() + args.deadline_sec
        tiles = []
        for iy in range(n_tiles):
            for ix in range(n_tiles):
                tiles.append((
                    south + (north - south) * iy / n_tiles,
                    west + (east - west) * ix / n_tiles,
                    south + (north - south) * (iy + 1) / n_tiles,
                    west + (east - west) * (ix + 1) / n_tiles))
        print("%d tiles, %d workers" % (len(tiles), args.workers),
              flush=True)
        done = 0
        failures = []
        counter = [0]

        def submit(pool, pending, tile):
            counter[0] += 1
            fut = pool.submit(fetch_tile_cached, tile[0], tile[1],
                              tile[2], tile[3], counter[0],
                              deadline, args.cache_dir)
            pending[fut] = tile

        with concurrent.futures.ThreadPoolExecutor(
                max_workers=max(1, args.workers)) as pool:
            pending = {}
            for t in tiles:
                submit(pool, pending, t)
            while pending:
                finished, _ = concurrent.futures.wait(
                    pending,
                    return_when=concurrent.futures.FIRST_COMPLETED)
                for fut in finished:
                    tile = pending.pop(fut)
                    try:
                        data = fut.result()
                    except Exception as ex:
                        ts, tw, tn, te = tile
                        # Subdivide heavy tiles (down to ~0.5 km)
                        # instead of giving up on the whole city.
                        if (tn - ts) * M_LAT > 500:
                            print("tile failed (%r); subdividing "
                                  "lat %.5f..%.5f lon %.5f..%.5f"
                                  % (ex, ts, tn, tw, te),
                                  flush=True)
                            ms, mw = (ts + tn) / 2, (tw + te) / 2
                            for sub in ((ts, tw, ms, mw),
                                        (ts, mw, ms, te),
                                        (ms, tw, tn, mw),
                                        (ms, mw, tn, te)):
                                submit(pool, pending, sub)
                        else:
                            failures.append((tile, repr(ex)))
                            print("tile FAILED permanently %r: %r"
                                  % (tile, ex), flush=True)
                        continue
                    stamp = data.get("osm3s", {}).get(
                        "timestamp_osm_base")
                    if stamp:
                        stamps.append(stamp)
                    for e in data["elements"]:
                        elements.setdefault((e["type"], e["id"]), e)
                    done += 1
                    print("tiles done %d (+%d pending), unique "
                          "elements %d"
                          % (done, len(pending), len(elements)),
                          flush=True)
        if failures:
            raise RuntimeError("%d tiles failed permanently: %r"
                               % (len(failures), failures[:3]))
    stamp = max(stamps) if stamps else "?"
    print("merged %d unique elements, OSM base %s"
          % (len(elements), stamp), flush=True)

    if args.json_out:
        merged = {
            "version": 0.6,
            "generator": "Overpass API (merged tiles by "
                         "tools/bake_earth_city.py)",
            "osm3s": {"timestamp_osm_base": stamp,
                      "copyright": "The data included in this "
                      "document is from www.openstreetmap.org. "
                      "The data is made available under ODbL."},
            "elements": list(elements.values()),
        }
        with open(args.json_out, "w", encoding="utf-8") as f:
            json.dump(merged, f, ensure_ascii=False)
        print("wrote merged JSON", args.json_out,
              os.path.getsize(args.json_out), "bytes")

    def local(lon, lat):
        return (round((lon - olon) * M_LON),
                round((olat - lat) * M_LAT))

    rect = (-x_half - 500, x_half + 500,
            -z_half - 500, z_half + 500)
    lines = [
        "#TWEC2\t%d\t%d\t%s" % (round(olon * 1e5),
                                round(olat * 1e5), args.name),
        "# earth_%s_city v2: roads+buildings, origin "
        "%.5f,%.5f half-width %.2f km, bbox %.6f..%.6f "
        "%.6f..%.6f" % (args.name, olon, olat, half,
                         south, north, west, east),
        "# (c) OpenStreetMap contributors, ODbL 1.0 "
        "https://www.openstreetmap.org/copyright",
        "# OSM base timestamp " + stamp +
        "; baked by tools/bake_earth_city.py",
        *(["# Source: " + args.source_note]
          if args.source_note else []),
        "# Heights: height tag if present, else "
        "building:levels x3m, else type estimate.",
    ]
    if args.minor_radius_km is not None:
        lines.append(
            "# Minor roads (service/footway/path/cycleway/"
            "steps/track) kept only within %.2f km of origin."
            % args.minor_radius_km)
    roads = buildings = skipped = minor_dropped = 0
    named_roads = []
    for e in elements.values():
        tags = e.get("tags", {})
        if "highway" in tags or "railway" in tags:
            if e["type"] != "way" or "geometry" not in e:
                continue
            if "railway" in tags:
                code = 12
                lanes = parse_num(tags.get("tracks")) or 0
            else:
                hw = tags["highway"]
                link = hw.endswith("_link")
                base = hw[:-5] if link else hw
                if base not in ROAD_CLASS:
                    skipped += 1
                    continue
                code = ROAD_CLASS[base] + (100 if link else 0)
                lanes = parse_num(tags.get("lanes")) or 0
            raw_pts = [local(g["lon"], g["lat"])
                       for g in e["geometry"]]
            if args.minor_radius_km is not None \
                    and code in MINOR_CODES:
                # geographic distance: undo the lon stretch
                r2 = (args.minor_radius_km * 1000) ** 2
                if all((x * cos_lat) ** 2 + z ** 2 > r2
                       for x, z in raw_pts):
                    minor_dropped += 1
                    continue
            bridge = 1 if tags.get("bridge") not in (
                None, "no") else 0
            emitted = False
            for part in clip_polyline(raw_pts, rect):
                pts = simplify(part, 2.0)
                if len(pts) < 2:
                    continue
                if any(abs(x) >= 200000 or abs(z) >= 200000
                       for x, z in pts):
                    skipped += 1
                    continue
                lines.append("R\t%d\t%d\t%d\t%s" % (
                    code, int(lanes), bridge,
                    ";".join("%d,%d" % p for p in pts)))
                roads += 1
                emitted = True
            if emitted and tags.get("name") \
                    and len(named_roads) < 8 \
                    and code <= 6:
                named_roads.append(
                    "%s (code %d, %d pts, first %s)"
                    % (tags["name"], code, len(raw_pts),
                       raw_pts[0]))
            if not emitted:
                skipped += 1
        elif "building" in tags:
            rings = []
            if e["type"] == "way" and "geometry" in e:
                rings.append(e["geometry"])
            elif e["type"] == "relation":
                for m in e.get("members", []):
                    if m.get("role") == "outer" and \
                            "geometry" in m:
                        rings.append(m["geometry"])
            height = parse_num(tags.get("height") or
                               tags.get("building:height"))
            levels = parse_num(tags.get("building:levels"))
            tcode = BUILDING_TYPE.get(tags["building"], 8)
            for ri, geom in enumerate(rings):
                pts = [local(g["lon"], g["lat"]) for g in geom]
                if len(pts) > 1 and pts[0] == pts[-1]:
                    pts = pts[:-1]
                dedup = []
                for p in pts:
                    if not dedup or p != dedup[-1]:
                        dedup.append(p)
                pts = dedup
                if len(pts) < 3 or ring_area(pts) < 9:
                    skipped += 1
                    continue
                if any(abs(x) >= 200000 or abs(z) >= 200000
                       for x, z in pts):
                    skipped += 1
                    continue
                lines.append("B\t%d\t%d\t%d\t%d\t%s" % (
                    e["id"] * 10 + ri,
                    round(height * 10) if height else -1,
                    int(levels) if levels else -1,
                    tcode,
                    ";".join("%d,%d" % p for p in pts)))
                buildings += 1
    text = "\n".join(lines) + "\n"
    with gzip.open(args.output, "wt", encoding="utf-8",
                   compresslevel=9) as f:
        f.write(text)
    size = os.path.getsize(args.output)
    sha = hashlib.sha256(
        open(args.output, "rb").read()).hexdigest()
    print("roads %d buildings %d skipped %d minor_dropped %d "
          "raw %d gz %d sha256 %s"
          % (roads, buildings, skipped, minor_dropped,
             len(text), size, sha))
    for nr in named_roads:
        print("named road sample:", nr)
    # Self-check the pack just written.
    raw = open(args.output, "rb").read()
    assert raw[:2] == b"\x1f\x8b", "not gzip"
    with gzip.open(args.output, "rt", encoding="utf-8") as f:
        head = f.readline().rstrip("\n")
        assert head.startswith("#TWEC2\t"), head
        rc = bc = 0
        xmin = zmin = 10 ** 9
        xmax = zmax = -10 ** 9
        for line in f:
            if line.startswith("R\t"):
                rc += 1
                pts = line.rstrip("\n").split("\t")[4]
            elif line.startswith("B\t"):
                bc += 1
                pts = line.rstrip("\n").split("\t")[5]
            else:
                continue
            for pair in pts.split(";"):
                x, z = pair.split(",")
                x, z = int(x), int(z)
                xmin, xmax = min(xmin, x), max(xmax, x)
                zmin, zmax = min(zmin, z), max(zmax, z)
    assert (rc, bc) == (roads, buildings), (rc, bc)
    assert max(abs(xmin), abs(xmax), abs(zmin),
               abs(zmax)) < 200000
    print("selfcheck ok head=%r R=%d B=%d x %d..%d z %d..%d"
          % (head, rc, bc, xmin, xmax, zmin, zmax))
    print(json.dumps({
        "name": args.name, "origin": [olon, olat],
        "half_km": half, "roads": roads,
        "buildings": buildings, "skipped": skipped,
        "minor_dropped": minor_dropped,
        "minor_radius_km": args.minor_radius_km,
        "gz_bytes": size, "sha256": sha,
        "osm_base": stamp, "output": args.output,
        "x_range": [xmin, xmax], "z_range": [zmin, zmax],
    }))


if __name__ == "__main__":
    main()
