#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""v2026.14: complete 2026-27 squads + real 2026-27 Arab league club lists.

- Squads: every team in the bundled dataset (eu / extra / nations / arab) is replaced with its
  2026-27 squad built from Wikipedia 2026-27 season pages and current club pages.
- Arab leagues: the Syrian, Iraqi, Egyptian and Tunisian competition lists are rewritten to the
  real 2026-27 clubs (Syria 14, Iraq 20, Egypt 20, Tunisia 16) together with their squads.
- Bumps version to 2026.14 (versionCode 14).
"""
import os, re, json, gzip, base64, hashlib, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
DATA_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "data")
DK = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "Data.kt")
BG = os.path.join(ROOT, "app", "build.gradle.kts")

LEAGUES = {
    "tnl1": ["الترجي الرياضي التونسي", "النجم الساحلي", "النادي الإفريقي", "النادي الصفاقسي",
             "الاتحاد الرياضي المنستيري", "الملعب التونسي", "النادي البنزرتي", "الاتحاد الرياضي ببن قردان",
             "الأولمبي الباجي", "النادي الرياضي بحمام الأنف", "الأمل الرياضي بالمظيلة", "الأمل الرياضي بحمام سوسة",
             "الأمل الرياضي بجرجيس", "الشبيبة الرياضية بالعمران", "الأمل الرياضي بالمرسى",
             "المستقبل الرياضي بساقية الدائر"],
    "egypt": ["الأهلي", "الزمالك", "بيراميدز", "المصري البورسعيدي", "الاتحاد السكندري",
              "سيراميكا كليوباترا", "سموحة", "إنبي", "البنك الأهلي", "غزل المحلة",
              "الجونة", "مودرن سبورت", "المقاولون العرب", "طلائع الجيش", "وادي دجلة",
              "زد", "بتروجت", "القناة", "بترول أسيوط", "أبوقير للأسمدة"],
    "syria": ["الفتوة", "الجيش", "الكرامة", "تشرين", "الوحدة", "الاتحاد بحلب", "أهلي دمشق",
              "حطين", "الطليعة", "الشرطة", "الحرية", "حمص الفداء", "النواعير", "القامشلي"],
    "iraq": ["الزوراء", "القوة الجوية", "الشرطة العراقي", "الطلبة", "أربيل", "دهوك", "النفط",
             "كربلاء", "الميناء", "نفط ميسان", "الكرخ", "الكهرباء", "الغراف", "الكرمة",
             "نوروز", "زاخو", "ديالى", "الموصل", "الجولان", "غاز الشمال"],
}
BOUNDS = {"tnl1": (82, 62), "egypt": (86, 62), "syria": (74, 58), "iraq": (80, 58)}


def load_bundle():
    parts = []
    for i in range(40):
        p = os.path.join(HERE, "bf14_%02d.txt" % i)
        if not os.path.exists(p):
            break
        parts.append(open(p).read().strip())
    b64 = "".join(parts)
    h = hashlib.sha256(b64.encode()).hexdigest()
    if h != open(os.path.join(HERE, "bf14.sha256")).read().strip():
        raise RuntimeError("bundle14 sha mismatch: " + h)
    return json.loads(gzip.decompress(base64.b64decode(b64)).decode("utf-8"))


def patch_squads(bundle):
    # eu / extra / nations: replace the bundled teams
    for key in ("eu", "extra", "nations"):
        path = os.path.join(DATA_DIR, "squads_%s.json" % key)
        d = json.load(open(path, encoding="utf-8"))
        teams = d.setdefault("teams", {})
        n = 0
        for team, squad in bundle.get(key, {}).items():
            teams[team] = squad; n += 1
        d["season"] = "2026-27"; d["data_date"] = "2026-12-29"
        json.dump(d, open(path, "w", encoding="utf-8"), ensure_ascii=False)
        print("OK   squads_%s: %d teams replaced" % (key, n))
    # arab: full replacement with the 70 clubs of the four 2026-27 Arab leagues
    path = os.path.join(DATA_DIR, "squads_arab.json")
    d = json.load(open(path, encoding="utf-8"))
    d["teams"] = bundle["arab"]
    d["season"] = "2026-27"; d["data_date"] = "2026-12-29"
    d["note"] = ("تشكيلات موسم 2026-27 للأندية العربية حسب قوائم الفرق الرسمية لموسم 2026-27 "
                 "(سوريا 14، العراق 20، مصر 20، تونس 16).")
    json.dump(d, open(path, "w", encoding="utf-8"), ensure_ascii=False)
    print("OK   squads_arab: %d clubs" % len(d["teams"]))


def patch_data_kt():
    s = open(DK, encoding="utf-8").read()
    block_re = re.compile(
        r'(    val (\w+) = Competition\(\n        "(\w+)", "([^"]*)",\n        listOf\(\n)(.*?)(\n        \),\n        CompetitionType\.)', re.S)
    blocks = list(block_re.finditer(s))
    if not blocks:
        raise RuntimeError("Data.kt competition blocks not found")
    out = s
    for m in reversed(blocks):
        cid = m.group(3)
        if cid not in LEAGUES:
            continue
        names = LEAGUES[cid]
        top, bot = BOUNDS[cid]
        lines = ['                t("%s", %d)' % (n, top - int(round((top - bot) * i / max(1, len(names) - 1))))
                 for i, n in enumerate(names)]
        new_block = m.group(1) + ",\n".join(lines) + m.group(6)
        out = out[:m.start()] + new_block + out[m.end():]
    open(DK, "w", encoding="utf-8").write(out)
    print("OK   Data.kt arab league lists rewritten (syria 14, iraq 20, egypt 20, tunisia 16)")


def patch_version():
    g = open(BG, encoding="utf-8").read()
    g, n1 = re.subn(r"versionCode\s*=\s*\d+", "versionCode = 14", g)
    g, n2 = re.subn(r'versionName\s*=\s*"[^"]*"', 'versionName = "2026.14"', g)
    if n1 != 1 or n2 != 1:
        raise RuntimeError("version bump failed")
    open(BG, "w", encoding="utf-8").write(g)
    print("OK   version 2026.14 (14)")


def sanity():
    d = json.load(open(os.path.join(DATA_DIR, "squads_arab.json"), encoding="utf-8"))
    teams = d.get("teams", {})
    bad = []
    for cid, names in LEAGUES.items():
        for t in names:
            sq = teams.get(t)
            if not sq or len(sq) < 11 or not any(p[2] == "G" for p in sq):
                bad.append((cid, t, len(sq or [])))
    if bad:
        raise RuntimeError("arab league sanity failed: %s" % bad)
    print("OK   arab league sanity: all %d clubs have squads" % sum(len(v) for v in LEAGUES.values()))


def main():
    bundle = load_bundle()
    patch_squads(bundle)
    patch_data_kt()
    sanity()
    patch_version()


if __name__ == "__main__":
    main()
