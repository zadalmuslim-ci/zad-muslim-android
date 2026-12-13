#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G146 — أصل الشاشة: مفيش شاشة يدوية بره `ScreenDef`، والعدد ما ينقصش من غير سجل.

**ليه البوابة (قرار main 2026-12-12):** `G83` اتضيّقت على `ScreenDef` لأن مواصفة الشاشة المولّدة
هي **المولّد نفسه**. التضييق ده صح، بس بيفتح باب خلفي: لو حد يقدر يعمل شاشة **مكتوبة بالإيد** بره
`ScreenDef` (مثلاً `SpecRegistry.of("x")` جديد)، `G83` مش هتشوفها ومش هتطالبها بمواصفة — والشاشة
تبقى موجودة بلا قياس. البوابة دي بتقفل الباب ده من الناحية التانية.

**القواعد:**
  · **أرضية العدد**: عدد `ScreenDef` ما ينقصش عن `tools/SCREENDEF_BASELINE.txt`. نزول ⇒ FAIL بأسماء
    الناقص. زيادة ⇒ FAIL كمان («حدّث السجل») — عشان الرقم ما يتغيّرش بصمت في الاتجاهين.
  · **هوية فريدة**: مفيش `ScreenDef("x")` مكرر.
  · **`GenEntry` سليمة**: كل `GenEntry(id, argc, probe)` لها `probe` غير فاضي و`id` غير مكرر —
    الشاشة المولّدة محتواها من الـprobe، فـprobe فاضي = شاشة فاضية بتتولد بصمت.

السجل بيتولّد بـ: `python3 tools/gate_screen_origin.py <tree> --write-baseline` — ممنوع يتعدّل بالإيد.
العدّاد صفر على شجرة فاضية = FAIL، مش PASS.
"""
import glob
import os
import re
import sys
from gate_common import missing_artifact

GID = "G146"
NAME = "أصل الشاشة: كل شاشة يدوية ScreenDef · العدد مسقوف · GenEntry سليمة"
BASELINE = "tools/SCREENDEF_BASELINE.txt"
GEN = "app/src/main/java/com/zadmuslim/app2/Gen713.kt"


def _code(path):
    try:
        t = open(path, encoding="utf-8", errors="ignore").read()
    except OSError:
        return ""
    t = re.sub(r"/\*.*?\*/", " ", t, flags=re.S)
    return re.sub(r"//[^\n]*", "", t)


def screendefs(root):
    out = []
    for p in glob.glob(os.path.join(root, "app", "src", "main", "**", "*.kt"), recursive=True):
        rp = p.replace("\\", "/")
        if "/build/" in rp or "/src/test/" in rp:
            continue
        for m in re.finditer(r'ScreenDef\(\s*"([A-Za-z0-9_]+)"', _code(p)):
            out.append((m.group(1), os.path.relpath(p, root).replace(os.sep, "/")))
    return out


def gen_entries(root):
    p = os.path.join(root, GEN)
    if not os.path.isfile(p):
        return None
    return [(m.group(1), m.group(2), m.group(3))
            for m in re.finditer(r'GenEntry\(\s*"([A-Za-z0-9_]+)"\s*,\s*(\d+)\s*,\s*"((?:[^"\\]|\\.)*)"', _code(p))]


def _baseline(root):
    p = os.path.join(root, BASELINE)
    if not os.path.isfile(p):
        return None
    for line in open(p, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        try:
            return int(line.strip())
        except ValueError:
            return None
    return None


def write_baseline(root):
    sd = screendefs(root)
    n = len(sd)
    p = os.path.join(root, BASELINE)
    with open(p, "w", encoding="utf-8") as f:
        f.write("# أرضية عدد ScreenDef — بيتولّد بـ gate_screen_origin.py --write-baseline\n")
        f.write("# النزول عن الرقم = FAIL · الزيادة = FAIL لحد ما السجل يتحدّث\n")
        # 2026-12-14 (قرار main): بعد الرقم أسماء الشاشات وقت التوليد — الرقم لوحده بيقول
        # «فيه شاشة ناقصة» وما يقدرش يسمّيها، والبوابة اللي بتسمّي أنفع من اللي بتعدّ.
        f.write("# بعد الرقم: أسماء الشاشات وقت التوليد (سطر لكل شاشة) — النقص والزيادة بيتسمّوا بالاسم\n")
        f.write("%d\n" % n)
        for name in sorted(nm for nm, _ in sd):
            f.write(name + "\n")
    return n


def baseline_names(root):
    """أسماء الشاشات المسجّلة في الأرضية. مجموعة فاضية = السجل قديم (رقم بلا أسماء)."""
    p = os.path.join(root, BASELINE)
    if not os.path.isfile(p):
        return set()
    out = set()
    seen_num = False
    for line in open(p, encoding="utf-8"):
        s = line.strip()
        if not s or s.startswith("#"):
            continue
        if not seen_num:
            try:
                int(s)
            except ValueError:
                return set()
            seen_num = True
            continue
        out.add(s)
    return out


def gate(root):
    sd = screendefs(root)
    if not sd:
        return False, "صفر ScreenDef في الشجرة — البوابة مش بتقيس حاجة (صفر مش PASS)"
    names = [n for n, _ in sd]
    dups = sorted({n for n in names if names.count(n) > 1})
    base = _baseline(root)
    errs = []
    if base is None:
        _m = missing_artifact(BASELINE)
        if _m[0] is None:
            return _m
        errs.append(_m[1])
    elif len(sd) < base:
        # 2026-12-14: كان `set(names) ^ set(names)` — فرق مجموعة مع نفسها = فاضي دايمًا،
        # فالبوابة كانت بتوعد بأسماء الشاشة الناقصة وما تجيبهاش أبدًا. الأسماء بقت في السجل.
        bnames = baseline_names(root)
        missing = sorted(bnames - set(names))
        errs.append("عدد ScreenDef نزل من %d لـ%d — شاشة يدوية اختفت بلا سجل%s" % (
            base, len(sd),
            (" · الناقص: " + " · ".join(missing[:8])) if missing
            else " (السجل بلا أسماء — أعد توليده بـ--write-baseline عشان الناقص يتسمّى)"))
    elif len(sd) > base:
        bnames = baseline_names(root)
        added = sorted(set(names) - bnames) if bnames else []
        errs.append("عدد ScreenDef زاد من %d لـ%d — حدّث %s%s" % (
            base, len(sd), BASELINE,
            (" · الزيادة: " + " · ".join(added[:8])) if added else ""))
    if dups:
        errs.append("ScreenDef مكرر=%d: %s" % (len(dups), " · ".join(dups[:5])))
    gen = gen_entries(root)
    if gen is None:
        errs.append("%s مش موجود — الشاشات المولّدة مش مقيسة" % GEN)
    else:
        if not gen:
            errs.append("صفر GenEntry — المولّد مش مقيس")
        empty = [i for i, _a, p in gen if not p.strip()]
        if empty:
            errs.append("GenEntry بلا probe=%d: %s" % (len(empty), " · ".join(empty[:5])))
        gids = [i for i, _a, _p in gen]
        gdup = sorted({i for i in gids if gids.count(i) > 1})
        if gdup:
            errs.append("GenEntry مكرر=%d: %s" % (len(gdup), " · ".join(gdup[:5])))
    head = ("ScreenDef=%d · سقف=%s · مكرر=%d · GenEntry=%d"
            % (len(sd), base if base is not None else "غير مقيس", len(dups), len(gen or [])))
    return (not errs), (head + ("" if not errs else " || " + " || ".join(errs)))


def main(argv):
    args = [a for a in argv[1:] if not a.startswith("-")]
    root = os.path.abspath(args[0] if args else ".")
    if "--write-baseline" in argv:
        print("wrote %s (%d)" % (BASELINE, write_baseline(root)))
        return 0
    ok, msg = gate(root)
    print(("PASS " if ok else "FAIL ") + msg)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
