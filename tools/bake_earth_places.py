#!/usr/bin/env python3
"""Bake the Earth place-name pack (assets/earth/earth_places).

Output format (unchanged): gzip-compressed UTF-8 TSV, one place per line,
sorted by population descending (so a reader-side cap truncates the
smallest places first):

    name<TAB>lonE5<TAB>latE5<TAB>population<TAB>capital(0/1)

Merge rule:
  * Every entry of the existing pack is kept verbatim (name, coords,
    population, capital flag) -- it was baked from GeoNames cities15000
    and already carries curated Chinese names (e.g. 巴黎 / 梅州).
  * GeoNames cities1000 entries that are not already in the pack are
    added.  A candidate counts as "already in the pack" only when it is
    clearly the same place:
      - identical lonE5/latE5 AND identical population, or
      - same 0.01-degree rounded cell AND the existing name equals
        the candidate name or its Chinese name.
    Coordinates+population alone must NOT dedupe: distinct neighbours
    exist within one 0.01-degree cell with similar populations (e.g.
    Suffolk Downs Station vs Orient Heights, Boston) and distinct
    suburbs share exact coordinates with a bigger place.  Matching
    against the candidate's alternate-names list is also too loose
    (it wrongly dropped East Newark, a separate borough, because
    neighbouring Harrison lists it as an alternate).  When in doubt,
    keep both labels.
  * New entries use their Chinese name from alternateNamesV2 when one
    exists (zh-CN / zh-Hans first, then zh, then zh-Hant / zh-TW /
    zh-HK; preferred and short names first; historic/colloquial names
    are ignored), otherwise the GeoNames `name`.
  * New entries get capital=1 for feature codes PPLC/PPLA, else 0.
    (Existing entries keep their original flag, which only marks
    PPLC, so a few small new PPLA seats are flagged while e.g.
    Shanghai is not -- kept as specified.)
  * Population is written as-is, including 0 for county seats /
    villages GeoNames has no figure for.
  * Names are truncated to 32 characters.
  * If the gzipped pack ever exceeds 3.5 MB, new overseas entries
    (country != CN) with population < 1000 and no Chinese name are
    dropped until it fits; existing entries are never dropped.

Data sources (GeoNames geographical database):
  * https://download.geonames.org/export/dump/cities1000.zip
  * https://download.geonames.org/export/dump/alternateNamesV2.zip
    (streamed; only isolanguage zh* rows for cities1000 ids are kept)

Licence: CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/).
Attribution required wherever the data is redistributed, e.g.:
"Place names (c) GeoNames contributors, CC BY 4.0 -- geonames.org".
Keep that credit in the app / release notes.

Usage:
  python3 tools/bake_earth_places.py [--cache-dir DIR] [--offline]
Downloads are cached (default ~/.cache/tuxunworld/earth-places) and
reused; alternateNamesV2.zip is ~205 MB.  The previous pack is backed
up to /tmp before being overwritten.

Compression: if the optional `zopfli` package is installed
(`pip install zopfli`) it is used -- still plain gzip format, ~6%
smaller (2.93 MB vs 3.11 MB for the 172k-entry pack, i.e. under
3 MB); otherwise stdlib gzip level 9 is used.
"""

import argparse
import collections
import gzip
import os
import re
import shutil
import sys
import time
import urllib.request
import zipfile
from pathlib import Path

CITIES_URL = "https://download.geonames.org/export/dump/cities1000.zip"
ALTERNATE_URL = (
    "https://download.geonames.org/export/dump/alternateNamesV2.zip"
)
MAX_NAME_LEN = 32
MAX_GZ_BYTES = 3_500_000
CJK = re.compile(r"[一-鿿]")
LANG_RANK = {
    "zh-cn": 0,
    "zh-hans": 0,
    "zh": 1,
    "zh-sg": 2,
    "zh-hant": 3,
    "zh-tw": 3,
    "zh-hk": 4,
    "zh-mo": 4,
}


def download(url, dest):
    if dest.exists() and zipfile.is_zipfile(dest):
        print(f"cache hit: {dest} ({dest.stat().st_size} bytes)")
        return
    dest.parent.mkdir(parents=True, exist_ok=True)
    part = dest.with_suffix(dest.suffix + ".part")
    print(f"downloading {url} -> {dest}")
    req = urllib.request.Request(
        url, headers={"User-Agent": "TuxunWorld bake_earth_places.py"}
    )
    with urllib.request.urlopen(req, timeout=120) as resp, \
            open(part, "wb") as fh:
        shutil.copyfileobj(resp, fh, length=1 << 20)
    if not zipfile.is_zipfile(part):
        raise SystemExit(f"downloaded file is not a zip: {part}")
    part.replace(dest)
    print(f"downloaded {dest.stat().st_size} bytes")


def compress_pack(data):
    try:
        import zopfli.gzip
    except ImportError:
        print("zopfli not installed, using stdlib gzip level 9")
        return gzip.compress(data, 9, mtime=0)
    print("compressing with zopfli (gzip format)")
    return zopfli.gzip.compress(data, numiterations=15)


def clean_name(name):
    name = re.sub(r"\s+", " ", name.replace("\t", " ")).strip()
    return name[:MAX_NAME_LEN].rstrip()


def read_existing(path):
    raw = path.read_bytes()
    if raw[:2] != b"\x1f\x8b":
        raise SystemExit(f"existing pack is not gzip: {path}")
    entries = []
    for line in gzip.decompress(raw).decode("utf-8").splitlines():
        f = line.split("\t")
        if len(f) != 5 or not f[0]:
            raise SystemExit(f"bad existing line: {line!r}")
        entries.append(
            (f[0], int(f[1]), int(f[2]), int(f[3]), f[4])
        )
    return entries


def read_cities(zip_path):
    rows = []
    with zipfile.ZipFile(zip_path) as zf, \
            zf.open("cities1000.txt") as fh:
        for raw in fh:
            f = raw.decode("utf-8").rstrip("\n").split("\t")
            if len(f) != 19:
                continue
            rows.append({
                "id": f[0],
                "name": f[1],
                "alternates": f[3],
                "lat": float(f[4]),
                "lon": float(f[5]),
                "code": f[7],
                "country": f[8],
                "pop": int(f[14] or 0),
            })
    return rows


def zh_score(lang, preferred, short, name):
    return (
        LANG_RANK.get(lang, 5),
        0 if preferred else 1,
        0 if short else 1,
        len(name),
        name,
    )


def read_chinese_names(zip_path, wanted_ids):
    """Best zh* alternate name per geonameid, streamed from the zip."""
    best = {}  # id -> (score, name)
    seen = 0
    with zipfile.ZipFile(zip_path) as zf, \
            zf.open("alternateNamesV2.txt") as fh:
        for raw in fh:
            # alternateNameId, geonameid, isolanguage, name,
            # isPreferredName, isShortName, isColloquial, isHistoric, ...
            f = raw.decode("utf-8", "replace").rstrip("\n").split("\t")
            if len(f) < 4 or f[1] not in wanted_ids:
                continue
            lang = f[2].lower()
            if not lang.startswith("zh"):
                continue
            name = f[3].strip()
            # Drop trailing parenthetical qualifiers, e.g. 巴黎（法国）.
            name = re.sub(r"[（(][^）)]*[）)]\s*$", "", name).strip()
            if not name or len(name) > 20 or not CJK.search(name):
                continue
            if any(c in name for c in ",，/、;；"):
                continue
            preferred = len(f) > 4 and f[4] == "1"
            short = len(f) > 5 and f[5] == "1"
            colloquial = len(f) > 6 and f[6] == "1"
            historic = len(f) > 7 and f[7] == "1"
            if colloquial or historic:
                continue
            seen += 1
            score = zh_score(lang, preferred, short, name)
            cur = best.get(f[1])
            if cur is None or score < cur[0]:
                best[f[1]] = (score, name)
    print(f"alternateNamesV2: {seen} usable zh rows, "
          f"{len(best)} ids with a Chinese name")
    return {gid: name for gid, (_, name) in best.items()}


def main():
    repo = Path(__file__).resolve().parent.parent
    default_pack = repo / "app/src/main/assets/earth/earth_places"
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--existing", type=Path, default=default_pack)
    ap.add_argument("--out", type=Path, default=default_pack)
    ap.add_argument(
        "--cache-dir", type=Path,
        default=Path(os.environ.get(
            "EARTH_PLACES_CACHE",
            Path.home() / ".cache/tuxunworld/earth-places")),
    )
    ap.add_argument("--offline", action="store_true",
                    help="fail instead of downloading missing zips")
    args = ap.parse_args()

    cities_zip = args.cache_dir / "cities1000.zip"
    alternate_zip = args.cache_dir / "alternateNamesV2.zip"
    for url, dest in ((CITIES_URL, cities_zip),
                      (ALTERNATE_URL, alternate_zip)):
        if args.offline and not (
                dest.exists() and zipfile.is_zipfile(dest)):
            raise SystemExit(f"--offline but missing/invalid: {dest}")
        download(url, dest)

    existing = read_existing(args.existing)
    print(f"existing pack: {len(existing)} entries")
    cities = read_cities(cities_zip)
    print(f"cities1000: {len(cities)} entries")
    zh = read_chinese_names(
        alternate_zip, {c["id"] for c in cities})

    by_exact_pop = collections.defaultdict(list)
    by_cell = collections.defaultdict(list)
    for e in existing:
        by_exact_pop[(e[1], e[2], e[3])].append(e)
        cell = (round(e[1] / 1e5, 2), round(e[2] / 1e5, 2))
        by_cell[cell].append(e)

    added = []          # (name, lonE5, latE5, pop, capital, country, zh?)
    dropped_exact = dropped_cell_name = 0
    for c in cities:
        lon_e5 = round(c["lon"] * 1e5)
        lat_e5 = round(c["lat"] * 1e5)
        if (lon_e5, lat_e5, c["pop"]) in by_exact_pop:
            dropped_exact += 1
            continue
        zh_name = zh.get(c["id"])
        cell = (round(c["lon"], 2), round(c["lat"], 2))
        neighbours = by_cell.get(cell, [])
        if neighbours:
            names = {c["name"], zh_name} - {None}
            if any(e[0] in names for e in neighbours):
                dropped_cell_name += 1
                print(f"  same-cell+same-name drop: {c['name']} "
                      f"({c['country']}, pop={c['pop']}, "
                      f"zh={zh_name}) vs existing {neighbours}")
                continue
        name = clean_name(zh_name or c["name"])
        if not name:
            continue
        capital = "1" if c["code"] in ("PPLC", "PPLA") else "0"
        added.append((name, lon_e5, lat_e5, c["pop"], capital,
                      c["country"], bool(zh_name), c["name"]))
    print(f"duplicates dropped: exact-coord+pop={dropped_exact}, "
          f"same-cell+same-name={dropped_cell_name}")
    print(f"new entries added: {len(added)} "
          f"(with Chinese name: {sum(1 for a in added if a[6])}, "
          f"capital=1: {sum(1 for a in added if a[4] == '1')}, "
          f"pop=0: {sum(1 for a in added if a[3] == 0)})")

    def pack_bytes(new_entries):
        merged = [(e[0], e[1], e[2], e[3], e[4]) for e in existing]
        merged += [(a[0], a[1], a[2], a[3], a[4])
                   for a in new_entries]
        merged.sort(key=lambda e: (-e[3], e[4] != "1", e[0],
                                   e[1], e[2]))
        text = "\n".join(
            f"{n}\t{lon}\t{lat}\t{pop}\t{cap}"
            for n, lon, lat, pop, cap in merged) + "\n"
        return merged, compress_pack(text.encode("utf-8"))

    merged, blob = pack_bytes(added)
    if len(blob) > MAX_GZ_BYTES:
        kept = [a for a in added
                if not (a[3] < 1000 and not a[6]
                        and a[5] != "CN")]
        print(f"gz {len(blob)} > {MAX_GZ_BYTES}: dropping "
              f"{len(added) - len(kept)} overseas pop<1000 "
              f"entries without a Chinese name")
        added = kept
        merged, blob = pack_bytes(added)
    print(f"merged: {len(merged)} entries, gz {len(blob)} bytes, "
          f"header {blob[:2].hex()}")

    # ---- self-checks -------------------------------------------------
    assert blob[:2] == b"\x1f\x8b"
    lines = gzip.decompress(blob).decode("utf-8").splitlines()
    assert len(lines) == len(merged)
    parsed = [tuple([f[0]] + [int(x) for x in f[1:4]] + [f[4]])
              for f in (ln.split("\t") for ln in lines)]
    assert all(len(ln.split("\t")) == 5 for ln in lines)
    assert all(-18_000_000 <= p[1] <= 18_000_000
               and -9_000_000 <= p[2] <= 9_000_000 for p in parsed)
    assert all(parsed[i][3] >= parsed[i + 1][3]
               for i in range(len(parsed) - 1)), "not pop-sorted"
    existing_set = set(existing)
    assert existing_set <= set(parsed), "existing entry lost!"
    zh_total = sum(1 for p in parsed if CJK.search(p[0]))
    print(f"Chinese-named entries: {zh_total} "
          f"({zh_total / len(parsed):.1%} of pack)")
    by_name = collections.defaultdict(list)
    for p in parsed:
        by_name[p[0]].append(p)
    for probe in ("巴黎", "梅州", "东京", "紐約", "纽约"):
        print(f"probe {probe}: {by_name.get(probe, [])[:3]}")
    near_meizhou = [p for p in parsed
                    if abs(p[1] / 1e5 - 116.11768) < 0.6
                    and abs(p[2] / 1e5 - 24.28859) < 0.6]
    print(f"near Meizhou (<0.6 deg): {len(near_meizhou)}")
    for p in near_meizhou:
        print(f"  {p}")
    for country in ("CN", "FR"):
        sub = [a for a in added if a[5] == country]
        print(f"new {country} entries: {len(sub)}, with Chinese "
              f"name: {sum(1 for a in sub if a[6])}")
    fr_small = sorted(
        (a for a in added if a[5] == "FR" and 1000 <= a[3] < 5000),
        key=lambda a: (-a[3], a[0]))[:8]
    print("sample small French towns added:")
    for a in fr_small:
        print(f"  {a[0]} ({a[7]}) pop={a[3]} "
              f"lon={a[1] / 1e5} lat={a[2] / 1e5}")

    # ---- write out (backup first) ------------------------------------
    if args.out.exists():
        backup = Path("/tmp") / (
            f"earth_places.bak-{time.strftime('%Y%m%d-%H%M%S')}")
        shutil.copy2(args.out, backup)
        print(f"backup of previous pack: {backup} "
              f"({backup.stat().st_size} bytes)")
    tmp = args.out.with_suffix(".tmp")
    tmp.write_bytes(blob)
    tmp.replace(args.out)
    print(f"wrote {args.out} ({len(blob)} bytes, "
          f"{len(merged)} entries)")
    print("Attribution: Place names (c) GeoNames contributors, "
          "CC BY 4.0 -- https://www.geonames.org/")
    return 0


if __name__ == "__main__":
    sys.exit(main())
