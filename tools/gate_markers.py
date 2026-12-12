#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة ماركرات القالب: أي {{...}} في نص كتاب لازم يكون في خريطة العارض (Markers.MAP في Markers.kt).
ماركر معروف = PASS (العارض بيحوّله وقت العرض، والملف ما بيتغيّرش).
ماركر مجهول = FAIL، لأنه هيوصل للشاشة زي ما هو.
الاستخدام: python3 tools/gate_markers.py <root>
rc=0 نظيف · rc=1 ماركر مجهول · rc=2 مفيش نص (بوابة على الفاضي = مرفوضة)
"""
import glob, lzma, os, re, sys

KNOWN = {"{{صل}}", "{{بسملة}}", "{{نثر}}"}
ANY = re.compile(r"\{\{[^{}]{0,32}\}\}")

def texts(root):
    a = os.path.join(root, "app/src/main/assets")
    for pat in ("vol/data/**/*.js", "data/**/*.js"):
        for f in glob.glob(os.path.join(a, pat), recursive=True):
            yield f, open(f, encoding="utf-8", errors="replace").read()
    for f in glob.glob(os.path.join(a, "vol/data/oi_lz/*.lzma")):
        if f.endswith("_idx.lzma"): continue
        try: yield f, lzma.decompress(open(f, "rb").read(), format=lzma.FORMAT_AUTO).decode("utf-8", "replace")
        except Exception: continue

def scan(root):
    files = 0; counts = {}; unknown = []
    for f, s in texts(root):
        files += 1
        for m in ANY.findall(s):
            counts[m] = counts.get(m, 0) + 1
            if m not in KNOWN and len(unknown) < 20: unknown.append((os.path.basename(f), m))
    return files, counts, unknown

if __name__ == "__main__":
    root = sys.argv[1]
    files, counts, unknown = scan(root)
    if files == 0:
        print("NO INPUT: no book text under %s — a gate with nothing to read is a refusal, not a pass" % root); sys.exit(2)
    total = sum(counts.values())
    print("files=%d markers=%d distinct=%d" % (files, total, len(counts)))
    for m, n in sorted(counts.items(), key=lambda x: -x[1]):
        print("   %-12s %5d  %s" % (m, n, "known" if m in KNOWN else "UNKNOWN"))
    if unknown:
        print("FAIL: unknown markers would reach the screen:", unknown[:5]); sys.exit(1)
    print("PASS: every marker is in the declared map")
    sys.exit(0)
