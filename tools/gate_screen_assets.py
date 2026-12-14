#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G159 — شاشة معلنة في `Screens.kt` وملف أصلها مش موجود ⇒ FAIL بالاسم.

**السبب (حادثة 2026-12-12):** شاشة `bidaya` كانت معلنة باسم «البداية والنهاية» وبتقرا
`Assets.bid`، والتحميل `Assets.bid = txtG("bid_index.js")` — والملف مش في الأصول ولا في أي باك،
و`data/bid/` كان **صفر ملفات**. النتيجة: شاشة بتفتح فاضي، والتست كان بيعمل `?: ""` فبيمرّ على فراغ.

**القاعدتان:**
  ١) `Assets.<حقل>` مستعمل في `Screens.kt` ومفيش تحميل ليه في الكود ⇒ FAIL (شاشة بتقرا فراغ).
  ٢) التحميل موجود لكن الملف اللي بيقراه مش في الأصول ولا مسجّل في `tools/PACK_ONLY.tsv` ⇒ FAIL.
  ٣) وأي مسار أصل مكتوب حرفيًا في سطر `ScreenDef(...)` (بما فيه أنماط `%02d`) لازم يكون موجود.

    python3 tools/gate_screen_assets.py <tree>
"""
import glob
import os
import re
import sys
from gate_common import missing_artifact
from gate_scanned import scanned

GID = "G159"
NAME = "كل شاشة معلنة ملفها موجود — شاشة بلا أصل = FAIL"
A = os.path.join("app", "src", "main", "assets")
SRC = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")
SCREENS = os.path.join(SRC, "Screens.kt")
PACK_ONLY = os.path.join("tools", "PACK_ONLY.tsv")

REF = re.compile(r'"([A-Za-z0-9_][A-Za-z0-9_./%-]*\.(?:js|json|txt|tsv|pack|webp|db|lzma))"')
PRINTF = re.compile(r'"([A-Za-z0-9_][A-Za-z0-9_./%-]*%0?\d*d[A-Za-z0-9_./%-]*)"')
SCREEN = re.compile(r'ScreenDef\(\s*"([^"]+)"')
USED = re.compile(r'Assets\.([A-Za-z0-9_]+)(?![A-Za-z0-9_(])')
LOAD = re.compile(r'Assets\.([A-Za-z0-9_]+)\s*=\s*(?:[A-Za-z0-9_.]*?)\b(?:txtG|take|file|raw|assetText)\(\s*"([^"]+)"')


def _pack_only(root):
    out = set()
    p = os.path.join(root, PACK_ONLY)
    if not os.path.isfile(p):
        return out
    for line in open(p, encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        out.add(line.split("\t")[0].strip())
    return out


def gate_screen_assets(root):
    p = os.path.join(root, SCREENS)
    if not os.path.isfile(p):
        return missing_artifact("app/src/main/java/com/zadmuslim/app2/Screens.kt")
    text = open(p, encoding="utf-8").read()
    assets = os.path.join(root, A)
    registered = _pack_only(root)

    loads = {}
    for dirpath, _dirs, files in os.walk(os.path.join(root, SRC)):
        for fn in files:
            if not fn.endswith(".kt"):
                continue
            try:
                src = open(os.path.join(dirpath, fn), encoding="utf-8").read()
            except OSError:
                continue
            for field, target in LOAD.findall(src):
                loads.setdefault(field, target)

    members = set()
    bpath = os.path.join(root, SRC, "Books.kt")
    if os.path.isfile(bpath):
        bt = open(bpath, encoding="utf-8").read()
        members |= set(re.findall(r'\bfun\s+([A-Za-z0-9_]+)\s*\(', bt))
        members |= set(re.findall(r'\bval\s+([A-Za-z0-9_]+)', bt))

    screens = 0
    refs = 0
    missing = []
    used = set()
    for line in text.split("\n"):
        m = SCREEN.search(line)
        if not m:
            continue
        screens += 1
        key = m.group(1)
        for field in USED.findall(line):
            used.add(field)
            refs += 1
            if field in members:
                continue
            target = loads.get(field)
            if not target:
                missing.append("%s (شاشة بتقرا Assets.%s ومفيش تحميل ليه في الكود)" % (key, field))
            elif target not in registered and not os.path.isfile(os.path.join(assets, target)):
                missing.append("%s (Assets.%s → %s مش في الأصول)" % (key, field, target))
        for pat in PRINTF.findall(line):
            refs += 1
            rx = re.sub(r"%0?\d*d", "*", pat)
            if not glob.glob(os.path.join(assets, rx)):
                missing.append("%s (نمط بلا ملفات: %s)" % (key, pat))
        for ref in REF.findall(line):
            refs += 1
            if ref in registered or os.path.isfile(os.path.join(assets, ref)):
                continue
            missing.append("%s (%s مش في الأصول)" % (key, ref))

    if screens == 0:
        return False, "صفر شاشة مقروءة — البوابة مش قادرة تقيس"
    head = "شاشات=%d · مراجع أصول=%d · حقول Assets=%d · ناقص=%d" % (
        screens, refs, len(used), len(missing))
    if missing:
        return False, head + " || " + " · ".join(missing[:6])
    return True, head + " · " + scanned(screens, 'screens')
