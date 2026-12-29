#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v2026.13: backfill squads missing/short from the v2026.12 Wikipedia rebuild.
v2026.12's build_squads fetch only 178 of 289 teams (65/48/39/26); this patch
merges a bundled fallback (the previous complete squad set + fresh squads
fetched from public club pages for newly promoted clubs) into any team that is
missing or has fewer than 11 players. Bumps version to 2026.13 (versionCode 13)."""
import os, re, json, gzip, base64, glob, hashlib

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
DATA_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "data")
BR = os.path.join(ROOT, "app", "build.gradle.kts")


def load_backfill():
    parts = []
    for i in range(18):
        p = os.path.join(HERE, "bf_%02d.txt" % i)
        if os.path.exists(p):
            parts.append(open(p).read().strip())
    b64 = "".join(parts)
    h = hashlib.sha256(b64.encode()).hexdigest()
    if h != "4380048d55be058743769848d667a18a4a3a1c7eec63c12bf93d3a3a86a29874":
        raise RuntimeError("backfill data sha mismatch: " + h)
    return json.loads(gzip.decompress(base64.b64decode(b64)).decode("utf-8"))


def main():
    back = load_backfill()
    filled = 0; replaced = 0; files = 0
    for key in ("eu", "extra", "arab", "nations"):
        path = os.path.join(DATA_DIR, "squads_%s.json" % key)
        if not os.path.exists(path):
            print("[v2026.13] missing", path)
            continue
        d = json.load(open(path, encoding="utf-8"))
        teams = d.setdefault("teams", {})
        for team, squad in back.get(key, {}).items():
            if team not in teams:
                teams[team] = squad; filled += 1
            elif len(teams[team]) < 11:
                teams[team] = squad; replaced += 1
        d["season"] = "2026-27"
        d["data_date"] = "2026-12-29"
        d["note"] = ("تشكيلات موسم 2026-27 محدّثة 29 ديسمبر 2026. الفرق التي لم تتوفر لها صفحة موسم 2026-27 على ويكيبيديا أُكملت من تشكيلات 2025-26 الكاملة ومن صفحات الأندية الرسمية.")
        json.dump(d, open(path, "w", encoding="utf-8"), ensure_ascii=False)
        files += 1
    total = 0; short = []
    for p in sorted(glob.glob(os.path.join(DATA_DIR, "squads_*.json"))):
        d = json.load(open(p, encoding="utf-8"))
        for t, sq in d.get("teams", {}).items():
            total += 1
            if len(sq) < 11:
                short.append((os.path.basename(p), t, len(sq)))
    g = open(BR, encoding="utf-8").read()
    g, n1 = re.subn(r"versionCode\s*=\s*\d+", "versionCode = 13", g)
    g, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "2026.13"', g)
    open(BR, "w", encoding="utf-8").write(g)
    if n1 != 1 or n2 != 1:
        raise RuntimeError("version bump failed %d %d" % (n1, n2))
    print("[v2026.13] backfilled %d missing teams, %d short teams across %d files; total %d teams; short(<11)=%d %s" % (
        filled, replaced, files, total, len(short), short[:5]))
    if total < 280:
        raise RuntimeError("expected >=280 teams, got %d" % total)


if __name__ == "__main__":
    main()
