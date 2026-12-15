#!/usr/bin/env python3
"""Bake Beijing ring-2 template asset from OSM PBF.
Data (c) OpenStreetMap contributors, ODbL 1.0 (Geofabrik extract).
Pure-python PBF reader; output binary vector asset (gzip).
Pipeline follows the Arnis/VoxCity semantic-layer idea and
OSM2World Simple-3D-Buildings tags; code is original.
"""
import gzip, math, struct, sys, zlib, collections

PBF = '/home/hatch/workspace/tuxunworld-project/earth-templates/beijing/raw/beijing-latest.osm.pbf'
import os
RING = os.environ.get('BJ_RING', '2')
FOOTWAY = os.environ.get('BJ_FOOTWAY') == '1'  # v6.21.0 on-demand pack
OUT = os.environ.get('BJ_OUT') or ('/home/hatch/workspace/tuxunworld-project/repo/app/src/main/assets/earth/beijing_ring' + RING)
PREVIEW = '/home/hatch/workspace/tuxunworld-project/repo/app/src/main/assets/earth/beijing_preview' + ('_ring5' if RING == '5' else '') + '.png'

POLY2 = [(116.365,39.952),(116.418,39.952),(116.432,39.930),(116.432,39.890),
         (116.418,39.867),(116.365,39.867),(116.352,39.890),(116.352,39.930)]
POLY5 = [(116.270,40.018),(116.490,40.018),(116.545,39.970),(116.545,39.850),
         (116.490,39.782),(116.270,39.782),(116.215,39.850),(116.215,39.970)]
if RING == '5':
    POLY2 = POLY5
    LON0, LAT0 = 116.38, 39.90
    BBOX = (116.20, 39.77, 116.56, 40.03)
else:
    LON0, LAT0 = 116.392, 39.9095
    BBOX = (116.34, 39.855, 116.445, 39.965)
KX = 111320 * math.cos(math.radians(39.91)); KY = 110990

def inpoly(x, y, poly=POLY2):
    ins = False
    for i in range(len(poly)):
        x1, y1 = poly[i]; x2, y2 = poly[(i + 1) % len(poly)]
        if (y1 > y) != (y2 > y) and x < (x2 - x1) * (y - y1) / (y2 - y1) + x1:
            ins = not ins
    return ins

# ---------- protobuf primitives ----------
def varint(buf, pos):
    r = 0; s = 0
    while True:
        b = buf[pos]; pos += 1
        r |= (b & 0x7f) << s
        if not b & 0x80: return r, pos
        s += 7

def fields(buf):
    pos = 0; n = len(buf)
    while pos < n:
        tag, pos = varint(buf, pos)
        num, wt = tag >> 3, tag & 7
        if wt == 0:
            v, pos = varint(buf, pos); yield num, v
        elif wt == 2:
            ln, pos = varint(buf, pos)
            yield num, buf[pos:pos + ln]; pos += ln
        elif wt == 5:
            yield num, buf[pos:pos + 4]; pos += 4
        elif wt == 1:
            yield num, buf[pos:pos + 8]; pos += 8
        else:
            raise ValueError('wire type %d' % wt)

def packed_varints(buf):
    pos = 0; out = []
    while pos < len(buf):
        v, pos = varint(buf, pos); out.append(v)
    return out

def zig(v): return (v >> 1) ^ -(v & 1)

def blocks():
    data = open(PBF, 'rb').read()
    pos = 0
    while pos < len(data):
        hlen = struct.unpack_from('>I', data, pos)[0]; pos += 4
        header = dict()
        for num, v in fields(data[pos:pos + hlen]):
            header[num] = v
        pos += hlen
        typ = header[1].decode(); dsize = header[3]
        blob = data[pos:pos + dsize]; pos += dsize
        if typ != 'OSMData': continue
        raw = None
        for num, v in fields(blob):
            if num == 1: raw = v
            elif num == 3: raw = zlib.decompress(v)
        yield raw

def parse_block(raw):
    strings = []; groups = []
    gran = 100; latoff = 0; lonoff = 0
    for num, v in fields(raw):
        if num == 1:
            for n2, v2 in fields(v):
                if n2 == 1: strings.append(v2.decode('utf-8', 'replace'))
        elif num == 2: groups.append(v)
        elif num == 17: gran = v
        elif num == 19: latoff = zig(v) if isinstance(v, int) else 0
        elif num == 20: lonoff = zig(v) if isinstance(v, int) else 0
    return strings, groups, gran, latoff, lonoff

def tags_of(keys, vals, strings):
    return {strings[k]: strings[v] for k, v in zip(keys, vals)}

# pass 1: nodes in bbox
nodes = {}
for raw in blocks():
    strings, groups, gran, latoff, lonoff = parse_block(raw)
    for g in groups:
        for num, v in fields(g):
            if num == 2:  # dense nodes
                ids = []; lats = []; lons = []
                for n2, v2 in fields(v):
                    if n2 == 1: ids = packed_varints(v2)
                    elif n2 == 8: lats = packed_varints(v2)
                    elif n2 == 9: lons = packed_varints(v2)
                cid = clat = clon = 0
                for i in range(len(ids)):
                    cid += zig(ids[i]); clat += zig(lats[i]); clon += zig(lons[i])
                    lat = 1e-9 * (latoff + gran * clat)
                    lon = 1e-9 * (lonoff + gran * clon)
                    if BBOX[0] <= lon <= BBOX[2] and BBOX[1] <= lat <= BBOX[3]:
                        nodes[cid] = (lon, lat)
            elif num == 1:  # plain node (rare, may have tags -> poi later pass)
                pass
print('nodes in bbox', len(nodes))

# pass 2: ways + relations + tagged nodes (poi)
ways = {}   # id -> (tags, [(lon,lat)...])
rels = []
pois = []
for raw in blocks():
    strings, groups, gran, latoff, lonoff = parse_block(raw)
    for g in groups:
        for num, v in fields(g):
            if num == 2:
                ids = []; lats = []; lons = []; kv = []
                for n2, v2 in fields(v):
                    if n2 == 1: ids = packed_varints(v2)
                    elif n2 == 8: lats = packed_varints(v2)
                    elif n2 == 9: lons = packed_varints(v2)
                    elif n2 == 10: kv = packed_varints(v2)
                if kv:
                    cid = clat = clon = 0; ki = 0
                    for i in range(len(ids)):
                        cid += zig(ids[i]); clat += zig(lats[i]); clon += zig(lons[i])
                        t = {}
                        while ki < len(kv) and kv[ki] != 0:
                            t[strings[kv[ki]]] = strings[kv[ki + 1]]; ki += 2
                        ki += 1
                        if t.get('name') and any(k in t for k in
                                ('amenity','tourism','shop','historic','leisure','railway','public_transport')):
                            lat = 1e-9 * (latoff + gran * clat)
                            lon = 1e-9 * (lonoff + gran * clon)
                            if inpoly(lon, lat):
                                pois.append((t['name'], lon, lat))
            elif num == 3:  # way
                wid = 0; keys = []; vals = []; refs = []
                for n2, v2 in fields(v):
                    if n2 == 1: wid = v2
                    elif n2 == 2: keys = packed_varints(v2)
                    elif n2 == 3: vals = packed_varints(v2)
                    elif n2 == 8: refs = packed_varints(v2)
                if not keys: continue
                coords = []; cur = 0; ok = True
                for r in refs:
                    cur += zig(r)
                    c = nodes.get(cur)
                    if c is None: ok = False; break
                    coords.append(c)
                if ok and len(coords) >= 2:
                    ways[wid] = (tags_of(keys, vals, strings), coords)
            elif num == 4:  # relation
                keys = []; vals = []; roles = []; memids = []; types = []
                for n2, v2 in fields(v):
                    if n2 == 2: keys = packed_varints(v2)
                    elif n2 == 3: vals = packed_varints(v2)
                    elif n2 == 8: roles = packed_varints(v2)
                    elif n2 == 9: memids = packed_varints(v2)
                    elif n2 == 10: types = packed_varints(v2)
                if not keys: continue
                t = tags_of(keys, vals, strings)
                if not any(k in t for k in ('building','natural','landuse','leisure','amenity','tourism','waterway')):
                    continue
                members = []; cur = 0
                for i in range(len(memids)):
                    cur += zig(memids[i])
                    members.append((types[i], cur, strings[roles[i]] if i < len(roles) else ''))
                rels.append((t, members))
print('ways', len(ways), 'rels', len(rels), 'pois', len(pois))

# ---------- geometry helpers ----------
def proj(c):
    return ((c[0] - LON0) * KX, -(c[1] - LAT0) * KY)  # x east m, z south m

def q(pt):  # quantize to 0.5m units
    return (round(pt[0] * 2), round(pt[1] * 2))

def dp(pts, tol):
    if len(pts) <= 2: return pts
    keep = [False] * len(pts); keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        if b - a < 2: continue
        ax, ay = pts[a]; bx, by = pts[b]
        dx, dy = bx - ax, by - ay
        L = math.hypot(dx, dy) or 1e-9
        best = -1; bi = -1
        for i in range(a + 1, b):
            d = abs((pts[i][0] - ax) * dy - (pts[i][1] - ay) * dx) / L
            if d > best: best = d; bi = i
        if best > tol:
            keep[bi] = True; stack.append((a, bi)); stack.append((bi, b))
    return [p for p, k in zip(pts, keep) if k]

def ring(coords, tol=None):
    if tol is None: tol = 2.5 if RING == '5' else 0.5
    pts = [proj(c) for c in coords]
    if len(pts) > 1 and pts[0] == pts[-1]: pts = pts[:-1]
    if len(pts) > 4:
        # closed-ring simplify: split at farthest point
        # from pts[0] so neither chain is degenerate
        far = max(range(len(pts)),
                  key=lambda i: (pts[i][0]-pts[0][0])**2 +
                                (pts[i][1]-pts[0][1])**2)
        pts = dp(pts[:far+1], tol)[:-1] + \
            dp(pts[far:] + [pts[0]], tol)[:-1]
    out = []
    for p in pts:
        qq = q(p)
        if not out or out[-1] != qq: out.append(qq)
    if len(out) > 1 and out[0] == out[-1]: out = out[:-1]
    return out

def area_m2(coords):
    pts = [proj(c) for c in coords]; a = 0
    for i in range(len(pts)):
        x1, y1 = pts[i]; x2, y2 = pts[(i + 1) % len(pts)]
        a += x1 * y2 - x2 * y1
    return abs(a) / 2

def cent(coords):
    return (sum(c[0] for c in coords) / len(coords),
            sum(c[1] for c in coords) / len(coords))

def fnum(v):
    try: return float(str(v).split()[0].replace(',', '.'))
    except Exception: return None

LANDMARK_H = {
    '天安门': 34, '太和殿': 35, '午门': 38, '神武门': 31, '东华门': 31,
    '西华门': 31, '祈年殿': 38, '鼓楼': 47, '钟楼': 48, '正阳门': 42,
    '人民大会堂': 40, '毛主席纪念堂': 34, '中国国家博物馆': 40,
    '国家大剧院': 47, '北京站': 40, '北京西站': 50, '北京南站': 40,
    '北京北站': 30, '雍和宫': 25, '白塔': 51, '景山': 20,
    '天坛': 38, '地坛': 20, '月坛': 15, '日坛': 15,
    '中国尊': 480, '中央电视台总部大楼': 245, '国家体育场': 69,
    '国家游泳中心': 40, '国家速滑馆': 33, '望京SOHO': 200,
    '北京西站': 50, '北京南站': 40, '工人体育场': 40,
}
STYLE = {'residential':1,'apartments':1,'house':1,'detached':1,'dormitory':1,
         'commercial':2,'retail':2,'office':6,'hotel':6,'school':3,
         'university':3,'kindergarten':3,'hospital':4,'government':5,
         'public':5,'civic':5,'temple':7,'church':7,'mosque':7,
         'industrial':8,'warehouse':8,'train_station':5,'stadium':6,
         'museum':5,'library':5,'theatre':5}
HERITAGE_ZONES = [  # tight palace/temple precincts
    (116.3905, 39.9100, 116.4005, 39.9200),  # 故宫城墙内
    (116.4080, 39.8790, 116.4140, 39.8850),  # 天坛祈年殿
    (116.4150, 39.9450, 116.4190, 39.9490),  # 雍和宫
    (116.3860, 39.9220, 116.3920, 39.9270),  # 北海白塔
    (116.3920, 39.9390, 116.3960, 39.9430),  # 鼓楼钟楼
    (116.2720, 39.9970, 116.2780, 40.0030),  # 颐和园佛香阁
]
def style_of(t, coords=None):
    if coords and t.get('building', 'yes') in (
            'yes', 'public', 'civic', 'government', 'temple',
            'church', 'mosque', 'museum', 'gatehouse'):
        c = cent(coords)
        for x0, y0, x1, y1 in HERITAGE_ZONES:
            if x0 <= c[0] <= x1 and y0 <= c[1] <= y1:
                return 7
    b = t.get('building', 'yes')
    if b in STYLE: return STYLE[b]
    if t.get('amenity') in ('school','university','kindergarten'): return 3
    if t.get('amenity') == 'hospital': return 4
    if t.get('amenity') in ('place_of_worship',): return 7
    if t.get('shop') or t.get('amenity') in ('restaurant','cafe','marketplace'): return 2
    if t.get('office'): return 6
    return 0

def height_of(t, area):
    name = t.get('name', '')
    if name in LANDMARK_H: return LANDMARK_H[name]
    h = fnum(t.get('height'))
    if h and 2 <= h <= 300: return int(round(h))
    lv = fnum(t.get('building:levels'))
    if lv and lv >= 2: return int(round(lv * 3.1))
    b = t.get('building', 'yes')
    # inference tiers (reliable height only 12.7% in ring 2)
    if b in ('house','detached','bungalow','hut','shed','garage','roof'):
        return 4
    if b in ('apartments','residential','dormitory'):
        return 18 if area > 900 else 15 if area > 350 else 9
    if b in ('office','hotel'):
        return 45 if area > 2500 else 30 if area > 900 else 18
    if b in ('commercial','retail'):
        return 18 if area > 3000 else 12 if area > 800 else 7
    if b in ('school','university','kindergarten'): return 15
    if b in ('hospital',): return 24
    if b in ('industrial','warehouse'): return 10
    if b in ('government','public','civic','museum','library','theatre'): return 18
    if b in ('temple','church','mosque'): return 14
    if area > 6000: return 22
    if area > 2000: return 16
    if area > 700: return 12
    if area > 250: return 8
    return 5

ROAD_W = {  # width metres by class
    'motorway': 26, 'motorway_link': 10, 'trunk': 30, 'trunk_link': 10,
    'primary': 26, 'primary_link': 9, 'secondary': 20, 'secondary_link': 8,
    'tertiary': 15, 'tertiary_link': 7, 'unclassified': 10, 'residential': 8,
    'living_street': 6, 'service': 5, 'pedestrian': 10, 'footway': 3,
    'path': 2.5, 'cycleway': 3, 'steps': 3, 'track': 3, 'road': 8,
}
ROAD_CLASS = {k: i for i, k in enumerate(
    ['motorway','trunk','primary','secondary','tertiary','unclassified',
     'residential','service','pedestrian','footway','path','cycleway'])}

names = ['']; name_id = {'': 0}
def nid(n):
    if not n: return 0
    if n not in name_id:
        name_id[n] = len(names); names.append(n)
    return name_id[n]

buildings = []; roads = []; areas = []
member_ways = set()
rel_feats = []
for t, members in ([] if FOOTWAY else rels):
    for typ, ref, role in members:
        if typ == 1 and role in ('outer', ''):
            member_ways.add(ref)
            if ref in ways:
                rel_feats.append((t, ways[ref][1]))

def add_building(t, coords):
    if len(coords) < 3: return
    c = cent(coords)
    if not inpoly(c[0], c[1]): return
    r = ring(coords)
    if len(r) < 3 or len(r) > 600: return
    a = area_m2(coords)
    if a < (25 if RING == '5' else 12): return
    buildings.append((style_of(t, coords), min(255, height_of(t, a)),
                      nid(t.get('name', '')), r))

def add_area(kind, coords, tol=None):
    if tol is None: tol = 4.0 if RING == '5' else 1.0
    if len(coords) < 3: return
    c = cent(coords)
    if not inpoly(c[0], c[1]): return
    r = ring(coords, tol)
    if len(r) < 3 or len(r) > 1200: return
    if area_m2(coords) < (500 if RING == '5' else 60): return
    areas.append((kind, r))

for t, coords in rel_feats:
    if 'building' in t or 'building:part' in t: add_building(t, coords)
    elif t.get('natural') == 'water': add_area(1, coords)
    elif t.get('leisure') in ('park','garden','common'): add_area(2, coords)
    elif t.get('landuse') in ('forest','grass','meadow','recreation_ground','cemetery'): add_area(2, coords)

for wid, (t, coords) in ways.items():
    if FOOTWAY and 'highway' not in t:
        continue
    if not FOOTWAY and ('building' in t or 'building:part' in t):
        if wid not in member_ways: add_building(t, coords)
    elif 'highway' in t:
        hw = t['highway']
        if hw not in ROAD_W: continue
        if FOOTWAY and hw not in ('footway','path','cycleway',
                'steps','track','service'):
            continue
        if RING == '5' and not FOOTWAY and hw in ('footway','path','cycleway',
                'steps','track','service'):
            continue
        if t.get('tunnel') in ('yes','building_passage'): continue
        if t.get('covered') == 'yes': continue
        cls = ROAD_CLASS.get(hw.replace('_link', ''), 6)
        if t.get('bridge') in ('yes','viaduct'): cls += 128
        w = fnum(t.get('width')) or ROAD_W[hw]
        lanes = fnum(t.get('lanes'))
        if lanes and hw in ('primary','secondary','tertiary','trunk','motorway'):
            w = max(w, lanes * 3.5 + 4)
        wq = max(2, min(90, round(w * 2)))
        nm = 0 if FOOTWAY else nid(t.get('name', ''))
        pts = dp([proj(c) for c in coords], 2.5 if RING == '5' else 0.5)
        for i in range(len(pts) - 1):
            mid = ((coords[i][0] + coords[i+1][0]) / 2 if i + 1 < len(coords) else coords[i][0],
                   (coords[i][1] + coords[i+1][1]) / 2 if i + 1 < len(coords) else coords[i][1])
            if not inpoly(mid[0], mid[1]): continue
            a, b = q(pts[i]), q(pts[i + 1])
            if a != b: roads.append((a, b, wq, cls, nm))
    elif t.get('natural') == 'water':
        if wid not in member_ways: add_area(1, coords)
    elif 'waterway' in t:
        if t['waterway'] in ('river','canal','stream') and t.get('tunnel') != 'yes' \
                and t.get('covered') != 'yes':
            wq = {'river': 36, 'canal': 24, 'stream': 8}[t['waterway']]
            nm = nid(t.get('name', ''))
            pts = dp([proj(c) for c in coords], 1.0)
            for i in range(len(pts) - 1):
                a, b = q(pts[i]), q(pts[i + 1])
                if a != b: roads.append((a, b, wq, 200, nm))  # class 200 = water line
    elif t.get('leisure') in ('park','garden','common','pitch','stadium','track'):
        kind = 5 if t['leisure'] in ('pitch','stadium','track') else 2
        if wid not in member_ways: add_area(kind, coords)
    elif t.get('landuse') in ('forest','grass','meadow','recreation_ground','cemetery','farmland','orchard'):
        kind = 4 if t['landuse'] in ('farmland','orchard') else 2
        if wid not in member_ways: add_area(kind, coords)
    elif t.get('amenity') in ('parking',):
        if wid not in member_ways: add_area(3, coords)

# Handmade landmark name points (relations whose name
# does not land on a single building outline).
for _name, _lon, _lat in [
        ('天安门', 116.3977, 39.9087),
        ('天安门广场', 116.3975, 39.9055),
        ('人民大会堂', 116.3940, 39.9035),
        ('故宫', 116.3972, 39.9163),
        ('景山公园', 116.3960, 39.9250),
        ('北海公园', 116.3890, 39.9240),
        ('什刹海', 116.3880, 39.9380),
        ('天坛公园', 116.4100, 39.8820),
        ('王府井', 116.4100, 39.9130),
        ('西单', 116.3740, 39.9070),
        ('南锣鼓巷', 116.4030, 39.9370),
        ('雍和宫', 116.4170, 39.9470),
        ('国家体育场', 116.3960, 40.0000),
        ('鸟巢', 116.3960, 40.0000),
        ('国家游泳中心', 116.3890, 39.9990),
        ('中国尊', 116.4610, 39.9130),
        ('中央电视台总部大楼', 116.4570, 39.9150),
        ('望京SOHO', 116.4800, 39.9960),
        ('颐和园', 116.2730, 39.9990),
        ('圆明园', 116.2980, 40.0080),
        ('清华大学', 116.3260, 40.0030),
        ('北京大学', 116.3100, 39.9920),
        ('三里屯', 116.4550, 39.9330),
        ('国贸', 116.4600, 39.9090)]:
    pois.append((_name, _lon, _lat))

if RING == '5' and len(pois) > 6000:
    pois = pois[:5800] + pois[-200:]
poi_out = []
seen = set()
for name, lon, lat in ([] if FOOTWAY else pois):
    key = (name, round(lon, 4), round(lat, 4))
    if key in seen: continue
    seen.add(key)
    poi_out.append((q(proj((lon, lat))), nid(name)))

print('buildings', len(buildings), 'named', sum(1 for b in buildings if b[2]),
      'roads', len(roads), 'areas', len(areas), 'pois', len(poi_out),
      'names', len(names))
print('height max', max([b[1] for b in buildings] or [0]),
      'styles', collections.Counter(b[0] for b in buildings))

buf = bytearray()
buf += b'TWBJ'; buf.append(1)
buf += struct.pack('<I', len(names))
for n in names:
    e = n.encode('utf-8'); buf += struct.pack('<H', len(e)); buf += e
buf += struct.pack('<I', len(buildings))
for style, h, nm, r in buildings:
    buf += struct.pack('<BBHH', style, h, nm, len(r))
    for x, z in r: buf += struct.pack('<hh', x, z)
buf += struct.pack('<I', len(roads))
for a, b, w, cls, nm in roads:
    buf += struct.pack('<hhhhBBH', a[0], a[1], b[0], b[1], w, cls, nm)
buf += struct.pack('<I', len(areas))
for kind, r in areas:
    buf += struct.pack('<BH', kind, len(r))
    for x, z in r: buf += struct.pack('<hh', x, z)
buf += struct.pack('<I', len(poi_out))
for (x, z), nm in poi_out:
    buf += struct.pack('<hhH', x, z, nm)
raw = bytes(buf)
gz = gzip.compress(raw, 9)
open(OUT, 'wb').write(gz)
print('raw', len(raw), 'gzip', len(gz), '->', OUT)

if FOOTWAY:
    raise SystemExit(0)
# preview: real city look, no labels/legend
from PIL import Image, ImageDraw
W, H = (1100, 1024) if RING == '5' else (1100, 1520)
img = Image.new('RGB', (W, H), (168, 198, 140))
dr = ImageDraw.Draw(img)
EX, EZ = (29000, 27000) if RING == '5' else (7200, 9900)
def px(x, z):  # 0.5m units -> px
    return ((x + EX) / (2 * EX) * W, (z + EZ) / (2 * EZ) * H)
for kind, r in areas:
    col = {1:(110,170,215),2:(140,190,120),3:(200,200,195),4:(220,205,140),5:(170,205,160)}[kind]
    dr.polygon([px(x, z) for x, z in r], fill=col)
for a, b, w, cls, nm in roads:
    if cls == 200:
        dr.line([px(*a), px(*b)], fill=(110,170,215), width=max(1, int(w / 26)))
    else:
        col = (250,240,200) if cls < 3 else (245,245,240) if cls < 7 else (235,235,228)
        dr.line([px(*a), px(*b)], fill=col, width=max(1, int(w / 16)))
for style, h, nm, r in buildings:
    v = max(120, 235 - h * 2)
    col = (v, v - 18, v - 42) if style != 7 else (190, 150, 70)
    dr.polygon([px(x, z) for x, z in r], fill=col)
img = img.quantize(colors=128)
img.save(PREVIEW, optimize=True)
import os
print('preview', os.path.getsize(PREVIEW), PREVIEW)
