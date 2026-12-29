#!/usr/bin/env python3
import os, base64, tarfile, io, subprocess, sys, time, re
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
b64 = open(os.path.join(HERE, "update_v2026_4.b64"), "r").read()
raw = base64.b64decode(b64)
with tarfile.open(fileobj=io.BytesIO(raw), mode="r:gz") as tf:
    tf.extractall(ROOT)
print("extracted update bundle")

# Bump to 2026.5 (bundle ships 2026.4 build.gradle)
bg = os.path.join(ROOT, "app", "build.gradle.kts")
g = open(bg, encoding="utf-8").read()
g = g.replace("versionCode = 4", "versionCode = 5")
g = g.replace('versionName = "2026.4"', 'versionName = "2026.5"')
open(bg, "w", encoding="utf-8").write(g)
print("version bumped to 2026.5")

bs = os.path.join(HERE, "build_squads.py")
s = open(bs, encoding="utf-8").read()
if "fetch retry" not in s:
    s = s.replace("import os, sys, re, json, urllib.request, urllib.parse, gzip, base64", "import os, sys, re, json, urllib.request, urllib.parse, gzip, base64, time")
    s = s.replace("for i in range(0, len(uniq), 25):", "for i in range(0, len(uniq), 40):")
    s = s.replace("        d = fetch_batch(chunk)\n", "        d = None\n        for attempt in range(10):\n            try:\n                d = fetch_batch(chunk)\n                break\n            except Exception as e:\n                print('fetch retry', attempt, e)\n                time.sleep(15 + attempt * 15)\n        if d is None:\n            continue\n        time.sleep(6)\n")
    s = s.replace("    NOTE = \"", "    if len(pages) < 50:\n        print('TOO FEW WIKI PAGES - keeping old squads, writing Data.kt only')\n        gen_data_kt(L, os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'pally', 'playfootball', 'Data.kt'))\n        return\n    NOTE = \"", 1)
    open(bs, "w", encoding="utf-8").write(s)
print("build_squads patched")


# --- v2026.12: current 2026-27 season squads (club page = current squad first, then the 2026-27 season page, then 2025-26) ---
if "2026\u201327 %s season" not in s:
    s = s.replace('titles.append("2025\u201326 %s season" % w); titles.append(w)',
                  'titles.append("2026\u201327 %s season" % w); titles.append(w); titles.append("2025\u201326 %s season" % w)')
    old_build = """            w = getpage(pages, r2f, "2025\u201326 %s season" % wiki)
            if w: sq = WP.extract(w)
            if len(sq) < 16:
                w2 = getpage(pages, r2f, wiki)
                if w2:
                    sq2 = WP.extract(w2)
                    if len(sq2) > len(sq): sq = sq2"""
    new_build = """            w2 = getpage(pages, r2f, wiki)
            if w2: sq = WP.extract(w2)
            if len(sq) < 16:
                w = getpage(pages, r2f, "2026\u201327 %s season" % wiki)
                if w:
                    sq1 = WP.extract(w)
                    if len(sq1) > len(sq): sq = sq1
            if len(sq) < 16:
                w3 = getpage(pages, r2f, "2025\u201326 %s season" % wiki)
                if w3:
                    sq3 = WP.extract(w3)
                    if len(sq3) > len(sq): sq = sq3"""
    if old_build in s:
        s = s.replace(old_build, new_build)
    else:
        print("WARN: build() squad block not found for 2026-27")
    s = s.replace('NOTE = "ØªØ´ÙƒÙŠÙ„Ø§Øª Ù…ÙˆØ³Ù… 2025-26 Ù…Ø­Ø¯Ù‘Ø«Ø© 29 Ø¯ÙŠØ³Ù…Ø¨Ø± 2025 Ù…Ù† Ù…ØµØ§Ø¯Ø± ÙˆÙŠÙƒÙŠØ¨ÙŠØ¯ÙŠØ§. Ø£Ø³Ù…Ø§Ø¡ Ù„Ø§Ø¹Ø¨ÙŠ Ø§Ù„Ø£Ù†Ø¯ÙŠØ© Ø§Ù„Ø£ÙˆØ±ÙˆØ¨ÙŠØ© ÙˆØ§Ù„Ù…Ù†ØªØ®Ø¨Ø§Øª Ù…Ù†Ù‚ÙˆÙ„Ø© ØµÙˆØªÙŠÙ‹Ø§ Ø¥Ù„Ù‰ Ø§Ù„Ø¹Ø±Ø¨ÙŠØ©Ø› Ø¨Ø¹Ø¶ Ø§Ù„Ø£Ù†Ø¯ÙŠØ© Ø§Ù„ØµØºÙŠØ±Ø© Ù‚Ø¯ ØªÙƒÙˆÙ† ØªØ´ÙƒÙŠÙ„Ø§ØªÙ‡Ø§ Ù†Ø§Ù‚ØµØ©."',
                  'NOTE = "تشكيلات موسم 2026-27 محدّثة 29 ديسمبر 2026 من مصادر ويكيبيديا. أسماء لاعبي الأندية الأوروبية والمنتخبات منقولة صوتيًا إلى العربية؛ بعض الأندية الصغيرة قد تكون تشكيلاتها ناقصة."')
    s = s.replace('"season": "2025-26", "data_date": "2025-12-29"', '"season": "2026-27", "data_date": "2026-12-29"')
    open(bs, "w", encoding="utf-8").write(s)
    print("build_squads updated to season 2026-27")

# fix the v2026.4 code patch before it runs: create the scorers list with (),
# and guard the nullable scorer from pickScorer() before adding to List<String>
pc = os.path.join(HERE, "patch_code.py")
if os.path.exists(pc):
    s = open(pc, encoding="utf-8").read()
    s = s.replace("val userScorers = mutableListOf<String>", "val userScorers = mutableListOf<String>()")
    s = s.replace("val userScorers = mutableListOf<String>()()", "val userScorers = mutableListOf<String>()")
    s = s.replace("userScorers.add(scorer)", "if (scorer != null) userScorers.add(scorer)")
    open(pc, "w", encoding="utf-8").write(s)
    print("patch_code patched")

# Do NOT run generate_sounds.py: res/raw now ships real CC0/CC-BY recordings.
for script in ["patch_code.py", "build_squads.py", "gen_music.py"]:
    p = os.path.join(HERE, script)
    r = subprocess.run([sys.executable, p])
    if r.returncode != 0:
        print("FAILED", script)
        sys.exit(r.returncode)

# --- v2026.5: full refereeing crew incl. VAR and AVAR ---
dk = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "Data.kt")
d = open(dk, encoding="utf-8").read()
if "varReferee" not in d:
    d = d.replace('''data class RefereeCrew(
    val referee: String,
    val assistant1: String,
    val assistant2: String,
    val fourth: String
)''', '''data class RefereeCrew(
    val referee: String,
    val assistant1: String,
    val assistant2: String,
    val fourth: String,
    val varReferee: String = "",
    val avarReferee: String = ""
)''')
    pairs = [
        ("دارين إنجلاند", "كريس كافانا"),
        ("خوان مارتينيز مونويرا", "أليخاندرو هيرنانديز هيرنانديز"),
        ("دانيلو فابري", "باولو فالديري"),
        ("فليكس تسفاير", "ماركو فريتز"),
        ("كليمان توربان", "جيروم بريسار"),
        ("هيثم قيراط", "ياسين بوعجيلة"),
        ("محمود عاشور", "محمد سلامة"),
        ("محمد عيسى", "خالد العلي"),
        ("يوسف سعيد", "علي كاظم"),
        ("ماريك بوكو", "توماش موسيال"),
        ("باستيان دانكرت", "كريستيان دينغرت"),
        ("أليكس فيرغيل", "جيروم بريسار"),
        ("ماتيو لاهوز", "خوسيه ماريا سانشيز"),
    ]
    counter = [0]
    def add_crew(m):
        i = counter[0]
        counter[0] += 1
        vr, av = pairs[i] if i < len(pairs) else ("حكم الفار", "مساعد الفار")
        names = [m.group(1), m.group(2), m.group(3), m.group(4)]
        if vr in names: vr = "حكم الفار"
        if av in names or av == vr: av = "مساعد الفار"
        return 'RefereeCrew("%s", "%s", "%s", "%s", "%s", "%s")' % (
            m.group(1), m.group(2), m.group(3), m.group(4), vr, av)
    d = re.sub(r'RefereeCrew\("([^"]*)",\s*"([^"]*)",\s*"([^"]*)",\s*"([^"]*)"\)', add_crew, d)
    open(dk, "w", encoding="utf-8").write(d)
    print("Data.kt crews expanded to 6 with VAR/AVAR")

# Commentary: full crew announcement before kickoff
ck = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "Commentary.kt")
c = open(ck, encoding="utf-8").read()
if "fun crewAnnouncement" not in c:
    marker = "    fun lineupLine(teamName: String, players: List<Player>): String {"
    func = '''    fun crewAnnouncement(crew: RefereeCrew): String {
        val r = personLabel(crew.referee)
        val a1 = personLabel(crew.assistant1)
        val a2 = personLabel(crew.assistant2)
        val f4 = personLabel(crew.fourth)
        val vr = personLabel(crew.varReferee)
        val av = personLabel(crew.avarReferee)
        return when (language) {
            "en" -> "The refereeing team for this match: referee $r, first assistant $a1, second assistant $a2, fourth official $f4, VAR referee $vr, and assistant VAR $av."
            "fr" -> "Le corps arbitral de ce match : arbitre principal $r, premier assistant $a1, deuxieme assistant $a2, quatrieme arbitre $f4, arbitre VAR $vr et arbitre adjoint VAR $av."
            "es" -> "El equipo arbitral de este partido: arbitro principal $r, primer asistente $a1, segundo asistente $a2, cuarto arbitro $f4, arbitro VAR $vr y arbitro asistente VAR $av."
            else -> "طاقم التحكيم لهذه المباراة: حكم الساحة $r، مساعد أول $a1، مساعد ثاني $a2، الحكم الرابع $f4، حكم الفار $vr، ومساعد الفار $av."
        }
    }

'''
    if marker in c:
        c = c.replace(marker, func + marker, 1)
        print("Commentary.kt crewAnnouncement added")
    else:
        print("WARN Commentary marker not found")
    open(ck, "w", encoding="utf-8").write(c)

# MatchEngine: announce full crew, guard nullable scorer, fix scorer list
me = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "MatchEngine.kt")
m = open(me, encoding="utf-8").read()
m = m.replace("val userScorers = mutableListOf<String>\n", "val userScorers = mutableListOf<String>()\n")
m = m.replace("userScorers.add(scorer)", "if (scorer != null) userScorers.add(scorer)")
open_line = "out.add(MatchEvent(Commentary.opening(homeTeam.name, awayTeam.name, competitionName, crew.referee)))"
if "Commentary.crewAnnouncement" not in m and open_line in m:
    m = m.replace(open_line, open_line + "\n        out.add(MatchEvent(Commentary.crewAnnouncement(crew)))", 1)
    print("MatchEngine crew event added")
open(me, "w", encoding="utf-8").write(m)
print("post-fixed MatchEngine")

ma = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "MainActivity.kt")
t = open(ma, encoding="utf-8").read()
if "confirmExitGame()\n    \n" in t:
    t = t.replace("confirmExitGame()\n    \n", "confirmExitGame()\n    }\n", 1)
for _ in range(3):
    t2 = re.sub(r'(@Deprecated\("Deprecated in Java"\)\s*\n)\s*@Deprecated\("Deprecated in Java"\)\s*\n', r'\1', t)
    if t2 == t:
        break
    t = t2
open(ma, "w", encoding="utf-8").write(t)
print("post-fixed MainActivity")
print("update applied")
