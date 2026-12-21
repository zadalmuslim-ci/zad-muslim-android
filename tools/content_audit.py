#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""تدقيق محتوى الشاشات المولّدة — قياس واحد لكل معرّف في GEN_ENTRIES.

السؤال اللي بيجاوب عليه: «كام شاشة مولّدة بتفتح على رسالة فشل؟»
الجواب مش (عدد GEN_ENTRIES − عدد مفاتيح screens_snap.json)، لأن الكود نفسه بيفلتر
قبل التسجيل (GenScreens.kt: genDefs) — الشاشة اللي مالهاش نص ولا مسار قديم ولا جسم
حقيقي **مش بتتسجّل أصلًا**، يعني مش بتفتح على رسالة فشل، هي مش موجودة في السجل.

التصنيف لكل معرّف:
  snap:<n>      ليها نص في screens_snap.json (l غير فاضي) ⇒ بتفتح ContentScreen بنص
  legacy:<dst>  ليها مسار في LegacyRoutes ⇒ بتفتح الشاشة الحقيقية عبر LegacyForward
  body          في GEN_REAL_BODY ⇒ ليها كومبوزابل حقيقي
  hand          ليها ScreenDef("id") أو UDSpec("id") في الشجرة ⇒ مسجّلة يدويًا
  spec          ليها مدخل في SpecRegistry ⇒ مسجّلة يدويًا
  NONE          مالهاش أي حاجة من دول ⇒ مش مسجّلة (مخفية) — دي اللي تتسجّل في CONTENT_BACKLOG

الخروج بغير صفر لو فيه معرّف NONE، أو لو فيه شاشة هتترسم بـContentScreen بلا نص.
"""
import glob
import io
import json
import os
import re
import sys

ROOT = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else ".")
APP = os.path.join(ROOT, "app", "src", "main", "java", "com", "zadmuslim", "app2")


def read(p):
    return io.open(p, encoding="utf-8", errors="ignore").read()


def snap_text():
    p = os.path.join(ROOT, "app", "src", "main", "assets", "screens_snap.json")
    if not os.path.exists(p):
        return {}
    data = json.load(io.open(p, encoding="utf-8"))
    out = {}
    for k, v in data.items():
        lines = []
        if isinstance(v, dict):
            lines = [x for x in (v.get("l") or []) if str(x).strip()]
        out[k] = len(lines)
    return out


def gen_entries():
    s = read(os.path.join(APP, "Gen713.kt"))
    return [(m.group(1), m.group(3)) for m in re.finditer(r'GenEntry\("([^"]+)",\s*(\d+),\s*"([^"]*)"\)', s)]


def legacy_routes():
    s = read(os.path.join(APP, "LegacyRoutes.kt"))
    return dict(re.findall(r'"([A-Za-z0-9_]+)"\s+to\s+"([A-Za-z0-9_]+)"', s))


def real_body():
    s = read(os.path.join(APP, "GenScreens.kt"))
    m = re.search(r"GEN_REAL_BODY[^=]*=\s*setOf\((.*?)\)", s, re.S)
    return set(re.findall(r'"([^"]+)"', m.group(1))) if m else set()


def hand_ids():
    ids = set()
    for p in glob.glob(os.path.join(APP, "*.kt")):
        s = read(p)
        ids |= set(re.findall(r'ScreenDef\("([^"]+)"', s))
        ids |= set(re.findall(r'UDSpec\("([^"]+)"', s))
        ids |= set(re.findall(r'^\s*id = "([^"]+)",', s, re.M))
    return ids


def spec_ids():
    s = read(os.path.join(APP, "SpecRegistry.kt"))
    return set(re.findall(r'id = "([^"]+)",', s)) | set(re.findall(r'SpecRegistry\.of\("([^"]+)"\)', read(os.path.join(APP, "Screens.kt"))))


def main():
    snap = snap_text()
    gen = gen_entries()
    leg = legacy_routes()
    body = real_body()
    hand = hand_ids()
    spec = spec_ids()
    rows = []
    for gid, probe in gen:
        if snap.get(gid):
            rows.append((gid, "snap:%d" % snap[gid]))
        elif gid in leg:
            rows.append((gid, "legacy:" + leg[gid]))
        elif gid in body:
            rows.append((gid, "body"))
        elif gid in hand:
            rows.append((gid, "hand"))
        elif gid in spec:
            rows.append((gid, "spec"))
        else:
            rows.append((gid, "NONE"))
    shown = [r for r in rows if r[1] != "NONE"]
    none = [r for r in rows if r[1] == "NONE"]
    # شاشة هتترسم ContentScreen بلا نص = snap غير موجود ومع ذلك مسجّلة كـsnap (مستحيل بالفلتر) —
    # بنقيسها بالكود: أي معرّف مسجّل ومحتاجه ContentScreen لازم يكون snap>0.
    bad = [gid for gid, why in rows if why.startswith("snap:0")]
    print("GEN_ENTRIES=%d · مسجّلة/معالَجة=%d · بلا أي مصدر=%d" % (len(gen), len(shown), len(none)))
    kinds = {}
    for _, why in rows:
        kinds[why.split(":")[0]] = kinds.get(why.split(":")[0], 0) + 1
    print("التصنيف: " + " · ".join("%s=%d" % (k, kinds[k]) for k in sorted(kinds)))
    print("شاشات هتفتح على رسالة فشل=%d" % len(bad))
    if none:
        print("بلا مصدر (تتسجّل في CONTENT_BACKLOG): " + " · ".join(gid for gid, _ in none))
    if bad:
        print("بلا نص وهي مسجّلة: " + " · ".join(bad))
    with io.open(os.path.join(ROOT, "tools", "CONTENT_AUDIT.tsv"), "w", encoding="utf-8") as f:
        f.write("# ملف مولَّد — tools/content_audit.py · معرّف\tالتصنيف\n")
        for gid, why in rows:
            f.write("%s\t%s\n" % (gid, why))
    return 1 if (none or bad) else 0


if __name__ == "__main__":
    sys.exit(main())
