#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يقارن بصمات الشجرة ببصمات الباك — البصمة هي الدليل، مش الحجم.

السبب المقيس (2026-12-12): MANIFEST_ALL.tsv اتستخدم كمرجع للباك وطلع مش هو:
shifa01 · dalayl01 · ola01 بصمتهم في الباك نفس بصمة الشجرة (SAME) والمانيفست كان
بيقول فيهم فرق 25-40%. فرق الحجم مش دليل على أي نسخة أصح.

الاستخدام:
    python3 tools/defects/compare_pack_hashes.py MAN_TXT [--root TREE]

MAN_TXT: سطر لكل مدخل، في أي عمود: sha256 (64 hex) واسم الملف.
النتيجة: SAME | DIFF | NOT-IN-PACK لكل مجلد.
Exit: 0 = مفيش DIFF · 1 = فيه DIFF · 2 = مانيفست مش موجود أو مش متقرأ (غير مقيس)
"""
import hashlib
import os
import sys

TREE = os.path.join("app", "src", "main", "assets", "vol", "data", "oi_lz")


def sha256(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def load_man(path):
    out = {}
    for line in open(path, encoding="utf-8", errors="replace"):
        if not line.strip() or line.startswith("#"):
            continue
        c = [x.strip() for x in line.replace("\t", " ").split(" ") if x.strip()]
        h = next((x for x in c if len(x) == 64 and all(ch in "0123456789abcdefABCDEF" for ch in x)), None)
        name = next((os.path.basename(x) for x in c if x.endswith((".lzma", ".js"))), None)
        if h and name:
            out[name] = h.lower()
    return out


def main(argv):
    if not argv or not os.path.isfile(argv[0]):
        print("N/A - مانيفست الباك مش موجود: %s" % (argv[0] if argv else "-"))
        return 2
    root = TREE
    if "--root" in argv:
        root = os.path.join(argv[argv.index("--root") + 1], TREE)
    man = load_man(argv[0])
    if not man:
        print("N/A - مفيش مدخل ببصمة في %s" % argv[0])
        return 2
    same = diff = miss = 0
    diffs = []
    for f in sorted(os.listdir(root)) if os.path.isdir(root) else []:
        if not f.endswith(".lzma") or f.endswith("_idx.lzma"):
            continue
        want = man.get(f)
        got = sha256(os.path.join(root, f))
        if want is None:
            miss += 1
        elif want == got:
            same += 1
        else:
            diff += 1
            diffs.append((f, got[:16], want[:16]))
    print("SAME=%d DIFF=%d NOT-IN-PACK=%d" % (same, diff, miss))
    for d in diffs:
        print("  DIFF %-24s tree=%s pack=%s" % d)
    return 1 if diff else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
