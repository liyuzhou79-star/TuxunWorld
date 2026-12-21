#!/usr/bin/env python3
"""Extract one city bbox from an OSM .osm.pbf (Geofabrik).

Fallback for when the Overpass endpoints are unreachable /
at capacity: download a regional extract from
download.geofabrik.de (OpenStreetMap data, ODbL 1.0,
https://www.openstreetmap.org/copyright), then run this
with pyosmium (pip install osmium; the osmium CLI is not
required) to produce the same merged-JSON shape that
tools/bake_earth_city.py --json-out writes / --from-json
reads:

  {"osm3s": {"timestamp_osm_base": ...},
   "elements": [way/relation with geometry, ...]}

Selection matches the Overpass query in bake_earth_city.py:
ways tagged highway / railway / building plus relations
tagged building, restricted to geometry intersecting the
city bbox (origin +/- half_km, true geographic half-width,
plus a small margin; the baker clips roads to the bbox).
Building relation members get their way geometry attached;
inner rings are kept in the JSON and dropped by the baker,
same as the Overpass path.

Usage:
  extract_earth_city_pbf.py <pbf> <originLon> <originLat> \
      <half_km> <out_json> [--storage flex_mem]
For country-size extracts use a disk location index, e.g.
  --storage sparse_file_array,/tmp/node_index
"""
import argparse
import json
import math
import sys

try:
    import osmium
except ImportError:
    sys.exit("pyosmium not available: pip install osmium")

M_LON, M_LAT = 111319.49, 111132.92


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("pbf")
    ap.add_argument("origin_lon", type=float)
    ap.add_argument("origin_lat", type=float)
    ap.add_argument("half_km", type=float)
    ap.add_argument("out_json")
    ap.add_argument("--storage", default="flex_mem")
    args = ap.parse_args()

    cos_lat = math.cos(math.radians(args.origin_lat))
    dlat = args.half_km * 1000.0 / M_LAT + 0.002
    dlon = args.half_km * 1000.0 / (M_LON * cos_lat) + 0.002
    south, north = args.origin_lat - dlat, args.origin_lat + dlat
    west, east = args.origin_lon - dlon, args.origin_lon + dlon
    print("bbox %.6f..%.6f, %.6f..%.6f"
          % (south, north, west, east), flush=True)

    def in_bbox(geom):
        return any(west <= lon <= east
                   and south <= lat <= north
                   for lon, lat in geom)

    def way_geom(way):
        geom = []
        for nd in way.nodes:
            try:
                geom.append((nd.lon, nd.lat))
            except osmium.InvalidLocationError:
                return None
        return geom

    # Pass 1: building relations (member way ids + tags).
    relations = []
    member_ids = set()
    fp = (osmium.FileProcessor(args.pbf)
          .with_filter(osmium.filter.EntityFilter(
              osmium.osm.RELATION))
          .with_filter(osmium.filter.KeyFilter("building")))
    header = fp.header
    stamp = None
    for key in ("osmosis_replication_timestamp",
                "timestamp"):
        try:
            stamp = header.get(key)
        except Exception:
            stamp = None
        if stamp:
            break
    print("pbf header timestamp:", stamp, flush=True)
    for rel in fp:
        members = [(m.type, m.ref, m.role) for m in rel.members
                   if m.type == "w"]
        if not members:
            continue
        relations.append({
            "type": "relation", "id": rel.id,
            "tags": dict(rel.tags),
            "_members": members,
        })
        member_ids.update(ref for _, ref, _ in members)
    print("building relations in extract:", len(relations),
          "member ways:", len(member_ids), flush=True)

    # Pass 2: candidate ways with locations. Elements are
    # streamed to the output JSON (a dense city is 300k+
    # elements; holding them all OOMs next to the node index).
    out_f = open(args.out_json, "w", encoding="utf-8")
    out_f.write('{"version": 0.6, "generator": "Geofabrik '
                'extract + pyosmium '
                '(tools/extract_earth_city_pbf.py)", '
                '"osm3s": {"timestamp_osm_base": %s, '
                '"copyright": "The data included in this '
                'document is from www.openstreetmap.org. '
                'The data is made available under ODbL."}, '
                '"elements": ['
                % json.dumps(stamp or "?"))
    n_written = [0]

    def emit(el):
        if n_written[0]:
            out_f.write(",")
        json.dump(el, out_f, ensure_ascii=False)
        n_written[0] += 1

    member_geom = {}
    fp = (osmium.FileProcessor(args.pbf)
          .with_locations(args.storage)
          .with_filter(osmium.filter.EntityFilter(
              osmium.osm.WAY))
          .with_filter(osmium.filter.KeyFilter(
              "highway", "railway", "building")))
    n_seen = 0
    for way in fp:
        n_seen += 1
        if n_seen % 500000 == 0:
            print("  scanned", n_seen, "kept", n_written[0],
                  flush=True)
        nodes = way.nodes
        if len(nodes) < 2:
            continue
        # Quick reject without scanning every node: buildings
        # are small closed rings (first node decides, 0.02 deg
        # margin); roads/railways through the bbox have nodes
        # in or near it (first/middle/last, 0.03 deg margin).
        try:
            if "building" in way.tags and \
                    "highway" not in way.tags and \
                    "railway" not in way.tags:
                nd = nodes[0]
                if not (west - 0.02 <= nd.lon <= east + 0.02
                        and south - 0.02 <= nd.lat
                        <= north + 0.02):
                    continue
            else:
                near = False
                for nd in (nodes[0], nodes[len(nodes) // 2],
                           nodes[-1]):
                    if west - 0.03 <= nd.lon <= east + 0.03 \
                            and south - 0.03 <= nd.lat \
                            <= north + 0.03:
                        near = True
                        break
                if not near:
                    continue
        except osmium.InvalidLocationError:
            continue
        geom = way_geom(way)
        if geom is None or len(geom) < 2:
            continue
        if way.id in member_ids and in_bbox(geom):
            member_geom[way.id] = geom
        if in_bbox(geom):
            emit({
                "type": "way", "id": way.id,
                "tags": dict(way.tags),
                "geometry": [{"lat": lat, "lon": lon}
                             for lon, lat in geom],
            })
    print("candidate ways scanned:", n_seen,
          "kept in bbox:", n_written[0], flush=True)

    # Pass 3: relation member ways not already captured
    # (typically untagged outer rings).
    missing = member_ids - set(member_geom)
    if missing:
        fp = (osmium.FileProcessor(args.pbf)
              .with_locations(args.storage)
              .with_filter(osmium.filter.EntityFilter(
                  osmium.osm.WAY))
              .with_filter(osmium.filter.IdFilter(missing)))
        for way in fp:
            geom = way_geom(way)
            if geom and len(geom) >= 2 and in_bbox(geom):
                member_geom[way.id] = geom
        print("member ways resolved:", len(member_geom),
              "of", len(member_ids), flush=True)

    kept_rel = 0
    for rel in relations:
        members = []
        for _type, ref, role in rel.pop("_members"):
            geom = member_geom.get(ref)
            if geom is None:
                continue
            members.append({
                "type": "way", "ref": ref, "role": role,
                "geometry": [{"lat": lat, "lon": lon}
                             for lon, lat in geom],
            })
        if members:
            rel["members"] = members
            emit(rel)
            kept_rel += 1
    print("building relations kept in bbox:", kept_rel)
    out_f.write("]}")
    out_f.close()
    print("wrote", args.out_json, n_written[0], "elements")


if __name__ == "__main__":
    main()
