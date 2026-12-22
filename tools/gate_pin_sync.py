#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G158 — مخازن البصمات الستة متسقة مع القرص، وكل مخالف بيتسمّى.

**السبب (حادثة 2026-12-12):** `zsi_keys.tsv` اتولّد من جديد، وبصمته في `content_manifest.txt`
وقعت في `Integrity.kt` و`assets_sha256.txt` و`TREE_MANIFEST.txt` — **كل مخزن اتصلّح لوحده**،
و`G143` مسكت واحد منهم بس بعد ما الشجرة كانت «خضرا». وكمان `oi_books.json` فضل متأخر في
`content_manifest.txt` بعد جرد الإخفاء.

**القاعدة:** نفس الملف لازم تكون بصمته واحدة في كل مخزن بيذكره، وهي نفس بصمة القرص:
  · `app/src/main/java/.../Integrity.kt`   `"name" to Pair("sha256", N L)`
  · `tools/assets_sha256.txt`               `name \t size \t sha256`
  · `tools/TREE_MANIFEST.txt`               `sha256  ./path`
  · `app/src/main/assets/content_manifest.txt`  `sha256 path`
الملفات اللي مش على القرص (جوّه باكات) بتتخطى — ومش بتتحسب ناقصة.

    python3 tools/gate_pin_sync.py <tree>
"""
import hashlib
import os
import re
import sys

GID = "G158"
NAME = "مخازن البصمات متسقة مع القرص — صفر بصمة متأخرة"
A = os.path.join("app", "src", "main", "assets")
INTEG = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2", "Integrity.kt")
SHA = os.path.join("tools", "assets_sha256.txt")
TREE = os.path.join("tools", "TREE_MANIFEST.txt")
CMAN = os.path.join(A, "content_manifest.txt")

INTEG_RX = re.compile(r'"([^"]+)"\s*to\s*Pair\(\s*"([0-9a-f]{64})"\s*,\s*(\d+)L?\s*\)')


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def _entries(root):
    """(اسم المخزن, مسار الملف على القرص, البصمة المسجّلة) لكل سطر مقروء."""
    out = []
    p = os.path.join(root, INTEG)
    if os.path.isfile(p):
        for name, h, _n in INTEG_RX.findall(open(p, encoding="utf-8").read()):
            out.append(("Integrity.kt", os.path.join(root, A, name), h, name))
    p = os.path.join(root, SHA)
    if os.path.isfile(p):
        for line in open(p, encoding="utf-8"):
            c = line.rstrip("\n").split("\t")
            if len(c) < 3 or not re.fullmatch(r"[0-9a-f]{64}", c[2].strip()):
                continue
            out.append(("assets_sha256.txt", os.path.join(root, A, c[0]), c[2].strip(), c[0]))
    p = os.path.join(root, TREE)
    if os.path.isfile(p):
        for line in open(p, encoding="utf-8"):
            m = re.match(r"^([0-9a-f]{64})\s+\./(.+)$", line.rstrip("\n"))
            if not m:
                continue
            out.append(("TREE_MANIFEST.txt", os.path.join(root, m.group(2)), m.group(1), m.group(2)))
    p = os.path.join(root, CMAN)
    if os.path.isfile(p):
        for line in open(p, encoding="utf-8"):
            c = line.rstrip("\n").split(None, 1)
            if len(c) != 2 or not re.fullmatch(r"[0-9a-f]{64}", c[0]):
                continue
            out.append(("content_manifest.txt", os.path.join(root, A, c[1].strip()), c[0], c[1].strip()))
    return out


def gate_pin_sync(root):
    entries = _entries(root)
    if not entries:
        return False, "مفيش مخزن بصمات مقروء — البوابة مش قادرة تقيس"
    checked = 0
    absent = 0
    cache = {}
    bad = []
    for store, path, recorded, name in entries:
        if not os.path.isfile(path):
            absent += 1
            continue
        checked += 1
        real = cache.get(path)
        if real is None:
            real = cache[path] = _sha256(path)
        if real != recorded:
            bad.append("%s: %s (مسجّل %s… · القرص %s…)" % (store, name, recorded[:12], real[:12]))
    head = "مدخلات=%d · مقيسة=%d · مش على القرص=%d · متأخرة=%d" % (
        len(entries), checked, absent, len(bad))
    if bad:
        return False, head + " || " + " · ".join(bad[:6])
    return True, head


if __name__ == "__main__":
    ok, msg = gate_pin_sync(sys.argv[1] if len(sys.argv) > 1 else ".")
    print(("PASS " if ok else "FAIL ") + msg)
    sys.exit(0 if ok else 1)
