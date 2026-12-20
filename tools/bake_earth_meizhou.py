#!/usr/bin/env python3
"""Bake the Meizhou roads+buildings Earth pack.

Source: OpenStreetMap via Overpass API (ODbL 1.0,
https://www.openstreetmap.org/copyright). Query bbox
24.263..24.317, 116.090..116.150 (about 6x6 km around
the Earth spawn 116.12, 24.29), ways with highway /
railway / building plus building relations, out geom.

Output: gzipped TSV, local metres relative to spawn
(x east, z south, same unfolding as Earth1to1):
  # comment / attribution lines
  R <classCode> <lanes> <bridge0/1> <x,z;x,z;...>
  B <osmId> <heightX10|-1> <levels|-1> <typeCode> <pts>
classCode: 0 motorway 1 trunk 2 primary 3 secondary
  4 tertiary 5 unclassified 6 residential
  7 living_street 8 service 9 pedestrian
  10 footway/path/cycleway 11 steps/track 12 railway
  (+100 for *_link ramps)
typeCode: 0 yes 1 apartments/residential/dormitory
  2 house 3 school 4 hospital 5 office/commercial
  6 industrial 7 worship/landmark 8 other
Building relation outer rings become separate entries;
inner courtyard rings are dropped in phase 1.
"""
import gzip
import json
import math
import sys

SPAWN_LON, SPAWN_LAT = 116.12, 24.29
M_LON, M_LAT = 111319.49, 111132.92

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


def local(lon, lat):
    return (round((lon - SPAWN_LON) * M_LON),
            round((SPAWN_LAT - lat) * M_LAT))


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


def main(src, dst):
    data = json.load(open(src))
    stamp = data.get("osm3s", {}).get("timestamp_osm_base", "?")
    lines = [
        "# earth_meizhou_city v1: roads+buildings around "
        "Meizhou spawn, bbox 24.263..24.317 116.090..116.150",
        "# (c) OpenStreetMap contributors, ODbL 1.0 "
        "https://www.openstreetmap.org/copyright",
        "# OSM base timestamp " + stamp +
        "; baked by tools/bake_earth_meizhou.py",
        "# Heights: height tag if present, else "
        "building:levels x3m, else type estimate.",
    ]
    roads = buildings = skipped = 0
    for e in data["elements"]:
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
            pts = simplify(
                [local(g["lon"], g["lat"]) for g in e["geometry"]],
                2.0)
            if len(pts) < 2:
                skipped += 1
                continue
            bridge = 1 if tags.get("bridge") not in (
                None, "no") else 0
            lines.append("R\t%d\t%d\t%d\t%s" % (
                code, int(lanes), bridge,
                ";".join("%d,%d" % p for p in pts)))
            roads += 1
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
                # Keep the surveyed outline as-is (only
                # consecutive duplicates dropped): ring
                # simplification anchored at a repeated
                # first point collapses the whole ring.
                dedup = []
                for p in pts:
                    if not dedup or p != dedup[-1]:
                        dedup.append(p)
                pts = dedup
                if len(pts) < 3 or ring_area(pts) < 9:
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
    with gzip.open(dst, "wt", encoding="utf-8",
                   compresslevel=9) as f:
        f.write(text)
    print("roads", roads, "buildings", buildings,
          "skipped", skipped, "raw bytes", len(text))


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
