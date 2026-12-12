#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G111: كل شاشة مولّدة بتقرا من `screens_snap.json` لازم يكون لها مفتاح بنفس معرّفها بالحرف.

فضاء المفاتيح واحد، ومفيش تحويل في النص:
  * الكاتب: `tools/gen_screens_snap.py` بيكتب `{ "<screenId>": {"n","l","src"} }`،
    والمعرّفات بتتقرا من `Gen713.kt` نفسها (`GenEntry("id", ...)`).
  * القارئ: `SnapReader.lines(id)` بيدوّر على `Snaps.map[id]["l"]` بنفس المعرّف
    (ContentScreen.kt:44-51)، والـ`id` بيوصله من `ContentScreen(g.id)` (GenScreens.kt:26)
    أو من أرشيف المسار القديم (LegacyRoutes.kt:39).
  ⇒ لو المفتاح ناقص، الشاشة بتعرض `SnapReader.FALLBACK` بدل المحتوى.

اللي البوابة بتقيسه:
  * المعرّفات المولّدة = `GenEntry(...)` ناقص اللي مكتوبة بالإيد في `Screens.kt`
    (`ScreenDef(...)` + `SpecRegistry.of(...)`) — المكتوب بالإيد بيرسم كومبوزابل حقيقي
    ومش بيقرا الـsnap أبدًا، فمش محتاج مفتاح.
  * المباشرة = الشاشة بترسم `ContentScreen(id)` بنفسها ⇒ ناقص المفتاح = FALLBACK فورًا.
  * الأرشيف = ليها `LegacyRoutes.destinations[id]` ⇒ بتفتح قسم حقيقي، بس «عرض النص القديم» فاضي.
  * مفاتيح يتيمة = مفتاح في الـsnap مالوش شاشة مسجّلة ⇒ محتوى مبيتعرضش أبدًا.

الاستخدام: python3 tools/gate_snap_keys.py <tree> | --selftest
الخروج: 0 PASS · 1 FAIL · 2 N/A
"""
import json
import os
import re
import sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import tempfile

SRC = os.path.join("app", "src", "main", "java", "com", "zadmuslim", "app2")
SNAP = os.path.join("app", "src", "main", "assets", "screens_snap.json")

GEN = re.compile(r'GenEntry\(\s*"([A-Za-z0-9_]+)"')
DEF = re.compile(r'ScreenDef\(\s*"([A-Za-z0-9_]+)"')
SPEC = re.compile(r'SpecRegistry\.of\(\s*"([A-Za-z0-9_]+)"\s*\)')


def read(root, rel):
    p = os.path.join(root, rel)
    if not os.path.isfile(p):
        return None
    # 2026-12-12: ملفات .kt بتتقرا بلا تعليقات — `ScreenDef("azkar")` جوّه تعليق في Screens.kt:215
    # خلّى عدّاد ساذج يقرا ١٠٦ شاشة بدل ١٠٥.
    if rel.endswith('.kt'):
        import ktsrc
        return ktsrc.read(p)
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def routes_of(text):
    """مفاتيح `destinations` في LegacyRoutes.kt: `"<gen id>" to "<dest>"`."""
    if text is None:
        return set()
    i = text.find("destinations")
    if i < 0:
        return set()
    return set(re.findall(r'"([A-Za-z0-9_]+)"\s+to\s+"[A-Za-z0-9_]+"', text[i:]))


def audit(root):
    """يرجّع (حالة, رسالة). حالة None = مش مقيس."""
    gen_t = read(root, os.path.join(SRC, "Gen713.kt"))
    scr_t = read(root, os.path.join(SRC, "Screens.kt"))
    if gen_t is None or scr_t is None:
        return None, "مفيش Gen713.kt أو Screens.kt — فضاء المعرّفات مش مقيس"
    gen = set(GEN.findall(gen_t))
    hand = set(DEF.findall(scr_t)) | set(SPEC.findall(scr_t))
    routes = routes_of(read(root, os.path.join(SRC, "LegacyRoutes.kt")))
    if not gen:
        return None, "مفيش GenEntry في الشجرة — البوابة مش مقاسة"

    snap_p = os.path.join(root, SNAP)
    if not os.path.isfile(snap_p):
        return None, "مفيش %s — المفاتيح مش مقاسة (المولّد ماشي؟)" % SNAP.replace(os.sep, "/")
    try:
        with open(snap_p, encoding="utf-8") as f:
            keys = set(json.load(f).keys())
    except Exception as e:
        return False, "screens_snap.json مش JSON صالح: %s" % e

    needed = gen - hand                      # اللي فعلاً بيقرا الـsnap
    direct = needed - routes
    archive = needed & routes
    miss_direct = sorted(direct - keys)
    miss_arch = sorted(archive - keys)
    orphans = sorted(keys - (gen | hand))

    head = ("مولّدة=%d (مباشرة=%d · أرشيف=%d) · يدوي=%d · مفاتيح=%d"
            " · ناقص_مباشر=%d · ناقص_أرشيف=%d · مفاتيح_يتيمة=%d" % (
                len(needed), len(direct), len(archive), len(hand), len(keys),
                len(miss_direct), len(miss_arch), len(orphans)))
    bad = []
    if miss_direct:
        bad.append("شاشة مولّدة بتقع على FALLBACK=%d (أول ١٠: %s)" % (
            len(miss_direct), ", ".join(miss_direct[:10])))
    if miss_arch:
        bad.append("أرشيف فارغ=%d (أول ١٠: %s)" % (len(miss_arch), ", ".join(miss_arch[:10])))
    if bad:
        return False, head + " · " + " | ".join(bad)
    return True, head + (" · مفاتيح_يتيمة=%s" % (", ".join(orphans[:10]) if orphans else "صفر"))


def run(root):
    return audit(root)


def selftest():
    """شجرة مصنوعة بحتة: الحالة السليمة تعدّي، والناقصة تفشل، واليتيمة تتطبع."""
    def plant(base, snap, gen_ids=("a", "b", "c"), hand=("h",), routes=None):
        routes = routes if routes is not None else ['"c" to "x"']
        os.makedirs(os.path.join(base, SRC), exist_ok=True)
        os.makedirs(os.path.join(base, os.path.dirname(SNAP)), exist_ok=True)
        with open(os.path.join(base, SRC, "Gen713.kt"), "w", encoding="utf-8") as f:
            f.write("val GEN_ENTRIES = listOf(\n" + "".join(
                '    GenEntry("%s", 0, "p"),\n' % i for i in gen_ids) + ")\n")
        with open(os.path.join(base, SRC, "Screens.kt"), "w", encoding="utf-8") as f:
            f.write("val hand = listOf(\n" + "".join(
                '    ScreenDef("%s", "t", { "p" }) { },\n' % i for i in hand) + ")\n")
        with open(os.path.join(base, SRC, "LegacyRoutes.kt"), "w", encoding="utf-8") as f:
            f.write("object LegacyRoutes { val destinations = mapOf(%s) }\n" % ", ".join(routes))
        with open(os.path.join(base, os.path.dirname(SNAP), "screens_snap.json"), "w", encoding="utf-8") as f:
            json.dump({k: {"n": 1, "l": ["سطر"], "src": [{"file": "f", "rec": "r", "line": 1}]} for k in snap}, f)

    ok = 0
    with tempfile.TemporaryDirectory() as t:
        a = os.path.join(t, "ok"); plant(a, ["a", "b", "c"])
        st, msg = audit(a)
        if st is not True:
            print("selftest: الشجرة السليمة ما عدّتش: %s" % msg); return 1
        ok += 1
        b = os.path.join(t, "missing"); plant(b, ["a"])
        st, msg = audit(b)
        if st is not False or "ناقص_مباشر=1" not in msg or "ناقص_أرشيف=1" not in msg:
            print("selftest: الناقص ما فشلش صح: %s" % msg); return 1
        ok += 1
        c = os.path.join(t, "orphan"); plant(c, ["a", "b", "c", "zzz"])
        st, msg = audit(c)
        if st is not True or "مفاتيح_يتيمة=1" not in msg:
            print("selftest: اليتيم ما اتطبعش: %s" % msg); return 1
        ok += 1
        d = os.path.join(t, "nosnap"); plant(d, [])
        os.remove(os.path.join(d, SNAP))
        st, msg = audit(d)
        if st is not None:
            print("selftest: غياب الـsnap ما بقاش N/A: %s" % msg); return 1
        ok += 1
    print("selftest: %d/%d" % (ok, ok))
    return 0


if __name__ == "__main__":
    if len(sys.argv) != 2:
        print(__doc__); sys.exit(2)
    if sys.argv[1] == "--selftest":
        sys.exit(selftest())
    st, msg = audit(sys.argv[1])
    print(("PASS " if st else ("N/A " if st is None else "FAIL ")) + msg)
    sys.exit(0 if st else (2 if st is None else 1))
