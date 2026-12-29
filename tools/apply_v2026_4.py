#!/usr/bin/env python3
import os, base64, tarfile, io, subprocess, sys, time
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
b64 = open(os.path.join(HERE, "update_v2026_4.b64"), "r").read()
raw = base64.b64decode(b64)
with tarfile.open(fileobj=io.BytesIO(raw), mode="r:gz") as tf:
    tf.extractall(ROOT)
print("extracted update bundle")

# make the Wikipedia fetch resilient to 429 rate limits
bs = os.path.join(HERE, "build_squads.py")
s = open(bs, encoding="utf-8").read()
if "fetch retry" not in s:
    s = s.replace("import os, sys, re, json, urllib.request, urllib.parse, gzip, base64", "import os, sys, re, json, urllib.request, urllib.parse, gzip, base64, time")
    s = s.replace("for i in range(0, len(uniq), 25):", "for i in range(0, len(uniq), 40):")
    s = s.replace("        d = fetch_batch(chunk)\n", "        d = None\n        for attempt in range(10):\n            try:\n                d = fetch_batch(chunk)\n                break\n            except Exception as e:\n                print('fetch retry', attempt, e)\n                time.sleep(15 + attempt * 15)\n        if d is None:\n            continue\n        time.sleep(6)\n")
    s = s.replace("    NOTE = \"", "    if len(pages) < 50:\n        print('TOO FEW WIKI PAGES - keeping old squads, writing Data.kt only')\n        gen_data_kt(L, os.path.join(ROOT, 'app', 'src', 'main', 'java', 'com', 'pally', 'playfootball', 'Data.kt'))\n        return\n    NOTE = \"", 1)
    s = s.replace("def fetch_batch(titles):", "def fetch_batch(titles):\n    import time as _t\n    _t.sleep(2)")
    open(bs, "w", encoding="utf-8").write(s)
print("build_squads patched")

raw_dir = os.path.join(ROOT, "app", "src", "main", "res", "raw")
os.makedirs(raw_dir, exist_ok=True)
# regenerate the base synthesized sounds (kick, whistle, roar, ooh, boo, crowd), then overwrite music with the new track
subprocess.run([sys.executable, os.path.join(HERE, "generate_sounds.py")])

for script in ["patch_code.py", "build_squads.py", "gen_music.py"]:
    p = os.path.join(HERE, script)
    r = subprocess.run([sys.executable, p])
    if r.returncode != 0:
        print("FAILED", script)
        sys.exit(r.returncode)
print("update applied")
