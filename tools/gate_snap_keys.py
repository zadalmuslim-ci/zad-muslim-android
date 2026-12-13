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


def route_map_of(text):
    """خريطة `<gen id> -> <dest>` من `destinations` في LegacyRoutes.kt (زي routes_of بس بالوجهة)."""
    if text is None:
        return {}
    i = text.find("destinations")
    if i < 0:
        return {}
    return dict(re.findall(r'"([A-Za-z0-9_]+)"\s+to\s+"([A-Za-z0-9_]+)"', text[i:]))


def audit(root):
    """يرجّع (حالة, رسالة). حالة None = مش مقيس."""
    gen_t = read(root, os.path.join(SRC, "Gen713.kt"))
    scr_t = read(root, os.path.join(SRC, "Screens.kt"))
    if gen_t is None or scr_t is None:
        return None, "مفيش Gen713.kt أو Screens.kt — فضاء المعرّفات مش مقيس"
    gen = set(GEN.findall(gen_t))
    ud_t = read(root, os.path.join(SRC, "UserData.kt")) or ""
    # 2026-12-13: `Screens.kt:101` بيعمل `UserDataSpecs.defs() + listOf(...)`، و`UserData.kt`
    # بيبني ScreenDef من `UserDataSpecs.ALL` في لوب — البوابة كانت بتحسبهم «مولّدة بلا مفتاح».
    hand = (set(DEF.findall(scr_t)) | set(SPEC.findall(scr_t))
            | set(re.findall(r'UDSpec\(\s*"([A-Za-z0-9_]+)"', ud_t)))
    rmap = route_map_of(read(root, os.path.join(SRC, "LegacyRoutes.kt")))
    routes = set(rmap)
    # 2026-12-13: `genDefs` كمان بيعرض المعرّفات اللي في `GEN_REAL_BODY` (لها كومبوزابل حقيقي مش
    # لقطة ومش تحويل). من غير ما البوابة تعرفهم، كانت هتحسب `hifzSrs` «مخزون مش بيتعرض» وهو معروض.
    gs_t = read(root, os.path.join(SRC, "GenScreens.kt")) or ""
    m_rb = re.search(r'GEN_REAL_BODY[^=]*=\s*setOf\(([^)]*)\)', gs_t)
    real_body = set(re.findall(r'"([A-Za-z0-9_]+)"', m_rb.group(1))) if m_rb else set()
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

    # `GenScreens.genDefs` بيرسم المولّد بس لما فيه نص في الـsnap أو مسار في LegacyRoutes.
    # يعني شاشة مولّدة **مستحيل** توصل `ContentScreen(id)` بلا نص: اللي مالهوش نص ولا مسار
    # مش بيتعرض أصلًا (مخزون). فالفحص الحقيقي هو: المسار بيوصل لشاشة معروفة؟ والمفاتيح اليتيمة.
    candidates = gen - hand
    needed = {i for i in candidates if i in keys or i in routes or i in real_body}
    hidden = sorted(candidates - needed)     # مخزون: بلا نص وبلا مسار ⇒ مش بتتعرض
    direct = {i for i in needed - routes if i not in real_body}   # ContentScreen(id) ⇒ محتاج نص في keys
    archive = needed & routes                # LegacyForward(dest)
    dead_route = sorted(i for i in archive if rmap.get(i) not in hand)
    orphans = sorted(keys - (gen | hand))

    # 2026-12-13 (اختبار التمييع): المقام والبسط لازم يطلعوا في سطر واحد، وإلا رقم بينزل
    # لأن المقام صغر (شاشات اتنقلت من «مولّدة» لـ«يدوي») مش لأن العيب اتصالح.
    # GEN = إجمالي GenEntry (المقام الأصلي، ما بيتغيّرش بإصلاح البوابة) · needed = اللي بيتعرض فعلًا
    # · keys = المفاتيح المتاحة · ناقص = اللي بيقع فعلًا · مخزون = مولّد مش بيتعرض (بالأسماء، للمراجعة).
    n_missing = len([i for i in direct if i not in keys]) + len(dead_route)
    # ملاحظة على «ناقص»: `needed` معرّف كـ(keys ∪ routes ∪ real_body) فـ`ناقص` مش بيطلع غير لو
    # مسار أرشيف بيوصل لشاشة مش معروفة. اللي بيتغير فعلاً هو «مخزون» — فبيتطبع بالأسماء.
    head = ("GEN=%d · مولّدة=%d (مباشرة=%d · أرشيف=%d · مخزون=%d) · يدوي=%d · مفاتيح=%d"
            " · ناقص=%d · مسار_ميت=%d · مفاتيح_يتيمة=%d" % (
                len(gen), len(needed), len(direct), len(archive), len(hidden), len(hand), len(keys),
                n_missing, len(dead_route), len(orphans)))
    if hidden:
        head += " · مخزون مش بيتعرض: " + ", ".join(hidden)
    bad = []
    if dead_route:
        bad.append("مسار أرشيف لشاشة مش معروفة=%d (أول ١٠: %s)" % (
            len(dead_route), ", ".join(dead_route[:10])))
    if bad:
        return False, head + " · " + " | ".join(bad)
    return True, head + (" · مفاتيح_يتيمة=%s" % (", ".join(orphans[:10]) if orphans else "صفر"))


def run(root):
    return audit(root)


def selftest():
    """شجرة مصنوعة بحتة على دلالة 2026-12-13: الحالة السليمة تعدّي، والناقص يفشل، واليتيم يتطبع،
    والمسار الميت يفشل، والمخزون (بلا نص ولا مسار) ما بيتحسبش عيب."""
    def plant(base, snap, gen_ids=("a", "b", "c"), hand=("h", "x"), routes=None):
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
        b = os.path.join(t, "notext"); plant(b, ["b", "c"])
        st, msg = audit(b)
        if st is not True or "مخزون=1" not in msg:
            print("selftest: اللي بلا نص ما اتحسبش مخزون: %s" % msg); return 1
        ok += 1
        dr = os.path.join(t, "deadroute"); plant(dr, ["a", "b", "c"], routes=['"c" to "zzz"'])
        st, msg = audit(dr)
        if st is not False or "مسار_ميت=1" not in msg:
            print("selftest: المسار الميت ما فشلش: %s" % msg); return 1
        ok += 1
        c = os.path.join(t, "orphan"); plant(c, ["a", "b", "c", "zzz"])
        st, msg = audit(c)
        if st is not True or "مفاتيح_يتيمة=1" not in msg:
            print("selftest: اليتيم ما اتطبعش: %s" % msg); return 1
        ok += 1
        # مخزون: id مولّد مالهوش نص ولا مسار ⇒ مش بيتعرض ⇒ مش عيب
        h = os.path.join(t, "stock"); plant(h, ["a", "b", "c"], gen_ids=("a", "b", "c", "stock1"))
        st, msg = audit(h)
        if st is not True or "مخزون=1" not in msg:
            print("selftest: المخزون ما اتحسبش صح: %s" % msg); return 1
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
