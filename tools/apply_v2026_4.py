#!/usr/bin/env python3
import os, base64, tarfile, io, subprocess, sys, time, re
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
b64 = open(os.path.join(HERE, "update_v2026_4.b64"), "r").read()
raw = base64.b64decode(b64)
with tarfile.open(fileobj=io.BytesIO(raw), mode="r:gz") as tf:
    tf.extractall(ROOT)
print("extracted update bundle")

bs = os.path.join(HERE, "build_squads.py")
s = open(bs, encoding="utf-8").read()
if "fetch retry" not in s:
    s = s.replace("import os, sys, re, json, urllib.request, urllib.parse, gzip, base64", "import os, sys, re, json, urllib.request, urllib.parse, gzip, base64, time")
    s = s.replace("for i in range(0, len(uniq), 25):", "for i in range(0, len(uniq), 40):")
    s = s.replace("        d = fetch_batch(chunk)\n", "        d = None\n        for attempt in range(10):\n            try:\n                d = fetch_batch(chunk)\n                break\n            except Exception as e:\n                print('fetch retry', attempt, e)\n                time.sleep(15 + attempt * 15)\n        if d is None:\n            continue\n        time.sleep(6)\n")
    s = s.replace("    NOTE = \"", "    if len(pages) < 50:\n        print('TOO FEW WIKI PAGES - keeping old squads, writing Data.kt only')\n        gen_data_kt(L, os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'pally', 'playfootball', 'Data.kt'))\n        return\n    NOTE = \"", 1)
    open(bs, "w", encoding="utf-8").write(s)
print("build_squads patched")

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

raw_dir = os.path.join(ROOT, "app", "src", "main", "res", "raw")
os.makedirs(raw_dir, exist_ok=True)
subprocess.run([sys.executable, os.path.join(HERE, "generate_sounds.py")])

for script in ["patch_code.py", "build_squads.py", "gen_music.py"]:
    p = os.path.join(HERE, script)
    r = subprocess.run([sys.executable, p])
    if r.returncode != 0:
        print("FAILED", script)
        sys.exit(r.returncode)

# post-fix MatchEngine in case an older patch already created a bad line
me = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "MatchEngine.kt")
m = open(me, encoding="utf-8").read()
m = m.replace("val userScorers = mutableListOf<String>\n", "val userScorers = mutableListOf<String>()\n")
m = m.replace("userScorers.add(scorer)", "if (scorer != null) userScorers.add(scorer)")
open(me, "w", encoding="utf-8").write(m)
print("post-fixed MatchEngine")

ma = os.path.join(ROOT, "app", "src", "main", "java", "com", "pally", "playfootball", "MainActivity.kt")
t = open(ma, encoding="utf-8").read()
# close the onBackPressed function that the patch left unclosed
if "confirmExitGame()\n    \n" in t:
    t = t.replace("confirmExitGame()\n    \n", "confirmExitGame()\n    }\n", 1)
# dedupe @Deprecated annotation
for _ in range(3):
    t2 = re.sub(r'(@Deprecated\("Deprecated in Java"\)\s*\n)\s*@Deprecated\("Deprecated in Java"\)\s*\n', r'\1', t)
    if t2 == t:
        break
    t = t2
open(ma, "w", encoding="utf-8").write(t)
print("post-fixed MainActivity")
print("update applied")
