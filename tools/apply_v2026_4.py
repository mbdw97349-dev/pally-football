#!/usr/bin/env python3
import os, base64, tarfile, io, subprocess, sys
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
b64 = open(os.path.join(HERE, "update_v2026_4.b64"), "r").read()
raw = base64.b64decode(b64)
with tarfile.open(fileobj=io.BytesIO(raw), mode="r:gz") as tf:
    tf.extractall(ROOT)
print("extracted update bundle")
for script in ["patch_code.py", "build_squads.py", "gen_music.py"]:
    p = os.path.join(HERE, script)
    r = subprocess.run([sys.executable, p])
    if r.returncode != 0:
        print("FAILED", script)
        sys.exit(r.returncode)
print("update applied")
