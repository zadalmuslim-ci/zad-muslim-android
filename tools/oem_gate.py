#!/usr/bin/env python3
"""بوابة «شاشة التشغيل التلقائي»: جدول الرومات + الكاشف + سلسلة الرجوع، كلهم مقيسين.

المشكلة اللي البوابة دي بتمنعها مش نظرية: الزر بيفتح شاشة مش موجودة على الروم، أو الزر
بيختفي بلا أي خطأ لأن الحزمة مش معلنة في `<queries>`، أو روم جديد يدخل الكاشف وما يدخلش
الجدول، فالمستخدم بيشوف خطوات روم تاني. أي واحدة من دول بتخلي المستخدم يفتكر إن الأذان
اتظبط وهو لسه بيتقفل.

كل مسار وأسماء الخطوات في `assets/oem_autostart.json`، والكود بيقرا نفس الملف. البوابة
بتقرا الملف اللي التطبيق بيقراه بالظبط، مش نسخة تانية.

usage:
  oem_gate.py <tree>          # يقيس الشجرة الحقيقية
  oem_gate.py --selftest      # يبني شجرة نظيفة، يزرع عطل لكل فحص، ويتأكد إنه اتمسك
"""
import json
import os
import re
import shutil
import sys
import tempfile

ASSET = "oem_autostart.json"


# ---------------------------------------------------------------- قراءة الشجرة

def find(root, name, prefer=None):
    """كل الملفات بالاسم ده، و`prefer` (جزء من المسار) الأول، و`/build/` مش محسوب."""
    hits = []
    for dp, dn, names in os.walk(root):
        if "/build/" in dp.replace("\\", "/") or "/.git/" in dp.replace("\\", "/"):
            continue
        if name in names:
            hits.append(os.path.join(dp, name))
    if prefer:
        hits.sort(key=lambda p: (0 if prefer in p.replace("\\", "/") else 1, len(p), p))
    else:
        hits.sort(key=lambda p: (len(p), p))
    return hits


def rd(p):
    with open(p, encoding="utf-8", errors="replace") as f:
        return f.read()


def code_only(t):
    """بلا تعليقات: تعليق فيه `resolveActivity` ما ينفعش يرضّي فحص بيتأكد إن التحقق في الكود."""
    t = re.sub(r"/\*.*?\*/", "", t, flags=re.S)
    return "\n".join(re.sub(r"//.*$", "", l) for l in t.splitlines())


def no_strings(t):
    """النصوص الحرفية بتتشال: `val s = "resolveActivity"` ما ينفعش يعدّي كإنه نداء."""
    return re.sub(r'"(?:[^"\\]|\\.)*"', '""', t)


BRAND_HINT = "brands"


# ---------------------------------------------------------------- الفحوص

def load_roms(root):
    """(roms, مسار الجدول, رسالة خطأ)"""
    js = find(root, ASSET, prefer="/assets/")
    if not js:
        return None, None, "مفيش %s في الشجرة" % ASSET
    try:
        with open(js[0], encoding="utf-8") as f:
            data = json.load(f)
    except Exception as e:
        return None, js[0], "الجدول مش JSON صالح: %s" % e
    roms = data.get("roms")
    if not isinstance(roms, list) or not roms:
        return None, js[0], "الجدول مفيهوش roms"
    return roms, js[0], None


def a1_table(roms):
    """الجدول نفسه سليم: معرّف فريد، براندات، مسار واحد على الأقل، خطوتين على الأقل."""
    if roms is None:
        return False, "الجدول مش مقروء"
    bad, ids, brands = [], set(), {}
    for r in roms:
        rid = str(r.get("id", "")).strip()
        if not rid:
            bad.append("صف بلا id")
            continue
        if rid in ids:
            bad.append("id مكرر: %s" % rid)
        ids.add(rid)
        bs = r.get("brands") or []
        if not bs:
            bad.append("%s بلا brands" % rid)
        for b in bs:
            if b != b.lower():
                bad.append("%s: براند بحروف كبيرة (%s)" % (rid, b))
            if b in brands and brands[b] != rid:
                bad.append("براند %s على رومين (%s و%s)" % (b, brands[b], rid))
            brands[b] = rid
        cands = r.get("candidates") or []
        if not cands:
            bad.append("%s بلا مسارات" % rid)
        steps = r.get("steps") or []
        if len(steps) < 2:
            bad.append("%s فيه %d خطوات (أقل من ٢)" % (rid, len(steps)))
    if bad:
        return False, " | ".join(bad[:4])[:300]
    return True, "رومات=%d · براندات=%d · مسارات=%d · خطوات=%d" % (
        len(roms), len(brands), sum(len(r.get("candidates") or []) for r in roms),
        sum(len(r.get("steps") or []) for r in roms))


def a2_unique(roms):
    """مكوّن واحد ما ينفعش يبقى في رومين، إلا لو الرومين معلنين إنهم عيلة واحدة.

    هونر القديمة بتستخدم حزمة هواوي نفسها، فالمشاركة حقيقية مش خطأ نسخ. الشرط إن المشاركة
    تكون مكتوبة (`family` مشترك) عشان البوابة تفرّق بين مشاركة مقصودة ونسخة اتلزقت بالغلط.
    """
    if roms is None:
        return False, "الجدول مش مقروء"
    fam = {r.get("id"): (r.get("family") or "") for r in roms}
    seen, dup, shared = {}, [], 0
    for r in roms:
        for c in r.get("candidates") or []:
            key = (c.get("pkg"), c.get("cls"), c.get("data"))
            prev = seen.get(key)
            if prev is not None and prev != r.get("id"):
                if fam.get(prev) and fam.get(prev) == fam.get(r.get("id")):
                    shared += 1
                else:
                    dup.append("%s في %s و%s" % (key[1], prev, r.get("id")))
            seen[key] = r.get("id")
    if dup:
        return False, "مكوّن مكرر بين رومين من غير عيلة معلنة: " + " · ".join(dup[:3])
    return True, "مكوّنات=%d · مشاركة معلنة=%d" % (len(seen), shared)


def a3_queries(root, roms):
    """كل حزمة في الجدول معلنة في <queries>، وإلا resolveActivity بيرجّع null والزر بيختفي."""
    if roms is None:
        return False, "الجدول مش مقروء"
    ms = find(root, "AndroidManifest.xml", prefer="/src/main/")
    if not ms:
        return False, "مفيش AndroidManifest.xml"
    man = rd(ms[0])
    declared = set(re.findall(r'<package[^>]*android:name\s*=\s*"([^"]+)"', man))
    need = sorted({c.get("pkg") for r in roms for c in (r.get("candidates") or []) if c.get("pkg")})
    missing = [p for p in need if p not in declared]
    if missing:
        return False, "حزم مش معلنة في <queries> (الزر بيختفي بلا خطأ): " + ", ".join(missing[:4]) + (
            " (+%d)" % (len(missing) - 4) if len(missing) > 4 else "")
    return True, "حزم معلنة=%d/%d" % (len(need), len(need))


def _kt(root):
    hits = find(root, "OemAutostart.kt", prefer="/src/main/")
    return (rd(hits[0]), hits[0]) if hits else (None, None)


def a4_no_brand_in_code(root, roms):
    """أسماء البراندات في الجدول بس. لو دخلت الكود، بقى عندنا مصدرين للحقيقة وبيفترقوا."""
    if roms is None:
        return False, "الجدول مش مقروء"
    kt, _ = _kt(root)
    if kt is None:
        return False, "OemAutostart.kt مش موجود"
    tokens = {b for r in roms for b in (r.get("brands") or [])}
    lits = {m.group(1).lower() for m in re.finditer(r'"([^"\\\n]{2,24})"', kt)}
    leaked = sorted(tokens & lits)
    if leaked:
        return False, "أسماء براندات مكتوبة في الكود (المصدر الوحيد لازم يكون الجدول): " + ", ".join(leaked[:5])
    return True, "صفر براند في الكود · براندات في الجدول=%d" % len(tokens)


def a5_resolve_before_open(root, roms):
    """الكود بيتحقق من وجود الشاشة قبل ما يعرضها أو يفتحها."""
    kt, _ = _kt(root)
    if kt is None:
        return False, "OemAutostart.kt مش موجود"
    code = no_strings(code_only(kt))
    need = {
        "resolveActivity": "التحقق من وجود الشاشة",
        "firstOrNull": "اختيار أول مسار متحقق",
        "ActivityNotFoundException": "التقاط فشل الفتح",
        "SecurityException": "التقاط منع النظام",
    }
    missing = [k for k in need if k not in code]
    if missing:
        return False, "ناقص: " + " · ".join("%s (%s)" % (k, need[k]) for k in missing)
    # startActivity لازم يبقى جوّه try، مش قبله
    i = code.find("startActivity")
    j = code.rfind("try", 0, i) if i > 0 else -1
    if i < 0:
        return False, "مفيش startActivity خالص"
    if j < 0 or "}" in code[j:i].replace("try {", ""):
        return False, "startActivity مش محمي بـtry (فشل الفتح هيكسر الشاشة)"
    return True, "تحقق قبل الفتح + مسار واحد للفتح محمي"


def a6_fallback(root, roms):
    """سلسلة الرجوع: شاشة التطبيق، وبعدها شاشة البطارية. لازم الاتنين، بالترتيب ده."""
    kt, _ = _kt(root)
    if kt is None:
        return False, "OemAutostart.kt مش موجود"
    code = no_strings(code_only(kt))
    i_details = code.find("ACTION_APPLICATION_DETAILS_SETTINGS")
    i_battery = code.find("ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS")
    if i_details < 0:
        return False, "مفيش رجوع لشاشة التطبيق (ACTION_APPLICATION_DETAILS_SETTINGS)"
    if i_battery < 0:
        return False, "مفيش رجوع لشاشة البطارية (ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)"
    if i_battery < i_details:
        return False, "ترتيب الرجوع مقلوب: البطارية قبل شاشة التطبيق"
    return True, "رجوع: شاشة التطبيق ثم البطارية"


def a7_asset_name(root, roms):
    """الكود بيقرا نفس الملف اللي البوابة بتقيسه، ومكانه assets."""
    kt, _ = _kt(root)
    if kt is None:
        return False, "OemAutostart.kt مش موجود"
    code = code_only(kt)
    names = re.findall(r'ASSET\s*=\s*"([^"]+)"', code)
    if not names:
        return False, "مفيش ثابت ASSET في الكود"
    if names[0] != ASSET:
        return False, "الكود بيقرا %s والبوابة بتقيس %s" % (names[0], ASSET)
    js = find(root, ASSET, prefer="/assets/")
    if not js:
        return False, "الملف اللي الكود بيقراه مش موجود في assets"
    if "/assets/" not in js[0].replace("\\", "/"):
        return False, "الجدول مش في assets (المسار: %s)" % js[0]
    return True, "اسم الأصل مطابق ومكانه assets"


def a8_no_action_only(root, roms):
    """كل مسار له pkg و cls: مسار بالـaction لوحده مش قابل للتحقق، فمش بنسمح بيه."""
    if roms is None:
        return False, "الجدول مش مقروء"
    bad = []
    for r in roms:
        for c in r.get("candidates") or []:
            if not c.get("pkg") or not c.get("cls"):
                bad.append("%s: %s" % (r.get("id"), c.get("cls") or c.get("pkg") or c))
    if bad:
        return False, "مسار بلا pkg/cls: " + " · ".join(bad[:3])
    return True, "كل المسارات صريحة (pkg + cls)"


# المصانع اللي طلبها المالك بالاسم (2026-12-11). أي واحد فيهم بلا روم أو بلا خطوات = FAIL،
# لأن معناه إن صاحب الجهاز ده مش هلاقي في التطبيق خطوة واحدة يقولها له.
OWNER_BRANDS = ["xiaomi", "huawei", "oppo", "realme", "vivo", "samsung", "nokia"]


def a9_owner_brands(roms):
    by_brand = {}
    for r in roms:
        for b in (r.get("brands") or []):
            by_brand[b.lower()] = r
    missing = [b for b in OWNER_BRANDS if b not in by_brand]
    thin = [b for b in OWNER_BRANDS if b in by_brand and len(by_brand[b].get("steps") or []) < 2]
    if missing:
        return False, "مصانع مطلوبة بلا روم: " + ", ".join(missing)
    if thin:
        return False, "مصانع بخطوات أقل من ٢: " + ", ".join(thin)
    return True, "المصانع المطلوبة كلها معلنة: " + ", ".join(OWNER_BRANDS)


CHECKS = [
    ("A1", "جدول الرومات سليم", lambda root, roms: a1_table(roms)),
    ("A2", "مكوّن واحد لروم واحد", lambda root, roms: a2_unique(roms)),
    ("A3", "كل حزمة معلنة في <queries>", a3_queries),
    ("A4", "أسماء البراندات في الجدول بس", a4_no_brand_in_code),
    ("A5", "تحقق قبل الفتح", a5_resolve_before_open),
    ("A6", "سلسلة رجوع بالترتيب", a6_fallback),
    ("A7", "الكود بيقرا نفس الأصل", a7_asset_name),
    ("A8", "كل مسار صريح pkg+cls", a8_no_action_only),
    ("A9", "كل مصنّع مطلوب ليه خطوات معلنة", lambda root, roms: a9_owner_brands(roms)),
]


def status(root):
    roms, path, err = load_roms(root)
    out = {}
    for cid, name, fn in CHECKS:
        if roms is None and cid != "A7":
            out[cid] = (False, err or "الجدول مش مقروء")
            continue
        try:
            ok, detail = fn(root, roms)
        except Exception as e:  # noqa: BLE001
            ok, detail = False, "الفحص وقع: %s" % e
        out[cid] = (ok, detail)
    return out


# ---------------------------------------------------------------- الاختبار الذاتي

FIXTURE_JSON = {
    "schema": 1,
    "roms": [
        {"id": "xiaomi", "label": "شاومي", "brands": ["xiaomi", "redmi"],
         "candidates": [{"pkg": "com.miui.securitycenter",
                         "cls": "com.miui.permcenter.autostart.AutoStartManagementActivity"}],
         "steps": ["خطوة أولى", "خطوة تانية"]},
        {"id": "samsung", "label": "سامسونج", "brands": ["samsung"],
         "candidates": [{"pkg": "com.samsung.android.lool",
                         "cls": "com.samsung.android.sm.ui.battery.BatteryActivity"}],
         "steps": ["خطوة أولى", "خطوة تانية"]},
    ],
}

FIXTURE_MANIFEST = """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <queries>
    <package android:name="com.miui.securitycenter"/>
    <package android:name="com.samsung.android.lool"/>
  </queries>
  <application/>
</manifest>
"""

SYNTH_KT = '''package com.zadmuslim.app2
import android.content.ActivityNotFoundException
import android.provider.Settings
object OemAutostart {
    private const val ASSET = "oem_autostart.json"
    fun deepLink(pm: Any, rom: Any?): Any? = null
    fun pick(list: List<Any>) = list.firstOrNull { false }
    fun open(ctx: Any) {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS))
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: ActivityNotFoundException) { } catch (e: SecurityException) { }
    }
    fun has(rom: Any?): Boolean = rom != null && resolveActivity(rom) != null
}
'''


def build(base, kt_text=None):
    """شجرة نظيفة مصنوعة: مانيفست + أصل + كود."""
    j = os.path.join(base, "app/src/main/assets", ASSET)
    os.makedirs(os.path.dirname(j), exist_ok=True)
    with open(j, "w", encoding="utf-8") as f:
        json.dump(FIXTURE_JSON, f, ensure_ascii=False, indent=1)
    m = os.path.join(base, "app/src/main/AndroidManifest.xml")
    with open(m, "w", encoding="utf-8") as f:
        f.write(FIXTURE_MANIFEST)
    k = os.path.join(base, "app/src/main/java/com/zadmuslim/app2/OemAutostart.kt")
    os.makedirs(os.path.dirname(k), exist_ok=True)
    with open(k, "w", encoding="utf-8") as f:
        f.write(kt_text if kt_text is not None else _real_or_synth_kt())
    return base


def _real_or_synth_kt():
    """الكود الحقيقي لو موجود جنب البوابة، عشان الاختبار الذاتي يقيس اللي بيتشحن فعلًا."""
    here = os.path.dirname(os.path.abspath(__file__))
    for cand in ("OemAutostart.kt",):
        p = os.path.join(here, cand)
        if os.path.isfile(p):
            return rd(p)
    return SYNTH_KT


def selftest():
    kt = _real_or_synth_kt()
    base = tempfile.mkdtemp(prefix="oem-clean-")
    build(base, kt)
    st = status(base)
    clean_bad = [k for k, v in st.items() if not v[0]]
    print("== شجرة نظيفة: PASS=%d FAIL=%d %s" % (len(st) - len(clean_bad), len(clean_bad),
                                                 ("· " + ", ".join(clean_bad)) if clean_bad else ""))
    for cid, name, _ in CHECKS:
        print("   %s %s %s — %s" % (cid, "PASS" if st[cid][0] else "FAIL", name, st[cid][1]))
    shutil.rmtree(base, ignore_errors=True)

    # كل عطل: (اسم، دالة بترجع (الملف, المحتوى) أو (الملف, None) للحذف, الفحص اللي لازم يمسكه)
    def json_mut(fn):
        d = json.loads(json.dumps(FIXTURE_JSON))
        fn(d)
        return json.dumps(d, ensure_ascii=False, indent=1)

    def kt_mut(a, b):
        if a not in kt:
            raise SystemExit("الاختبار الذاتي مش قادر يزرع العطل: النص %r مش في الكود" % a[:40])
        return kt.replace(a, b)

    cases = [
        ("خطوة واحدة لروم", lambda: (os.path.join("app/src/main/assets", ASSET),
                                     json_mut(lambda d: d["roms"][1].update(steps=["وحدة"]))), "A1"),
        ("مكوّن مشترك بين رومين",
         lambda: (os.path.join("app/src/main/assets", ASSET),
                  json_mut(lambda d: d["roms"][1]["candidates"].append(
                      {"pkg": "com.miui.securitycenter",
                       "cls": "com.miui.permcenter.autostart.AutoStartManagementActivity"}))), "A2"),
        ("حزمة مش معلنة في queries",
         lambda: ("app/src/main/AndroidManifest.xml",
                  FIXTURE_MANIFEST.replace('<package android:name="com.samsung.android.lool"/>', "")), "A3"),
        ("براند مكتوب في الكود", lambda: ("app/src/main/java/com/zadmuslim/app2/OemAutostart.kt",
                                         kt_mut("private const val ASSET",
                                                'private const val B = "xiaomi"\n    private const val ASSET')), "A4"),
        ("زر بلا تحقق", lambda: ("app/src/main/java/com/zadmuslim/app2/OemAutostart.kt",
                                 kt.replace("resolveActivity", "startActivity")), "A5"),
        ("رجوع ناقص للبطارية", lambda: ("app/src/main/java/com/zadmuslim/app2/OemAutostart.kt",
                                        kt.replace("ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS",
                                                   "ACTION_SETTINGS")), "A6"),
        ("اسم أصل مختلف", lambda: ("app/src/main/java/com/zadmuslim/app2/OemAutostart.kt",
                                   kt.replace('"oem_autostart.json"', '"oem.json"')), "A7"),
        ("مسار بلا cls", lambda: (os.path.join("app/src/main/assets", ASSET),
                                  json_mut(lambda d: d["roms"][0]["candidates"].append(
                                      {"pkg": "com.miui.securitycenter"}))), "A8"),
    ]
    caught, missed = 0, []
    for name, maker, want in cases:
        b = tempfile.mkdtemp(prefix="oem-bad-")
        build(b, kt)
        rel, text = maker()
        p = os.path.join(b, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        with open(p, "w", encoding="utf-8") as f:
            f.write(text)
        st = status(b)
        shutil.rmtree(b, ignore_errors=True)
        hit = not st[want][0]
        others = [k for k, v in st.items() if not v[0] and k != want]
        if hit:
            caught += 1
            print("   اتمسك %s ← %s%s" % (want, name, (" (أضرار جانبية: %s)" % ",".join(others)) if others else ""))
        else:
            missed.append("%s (%s)" % (want, name))
            print("   فات %s ← %s" % (want, name))
    print("== أعطال مزروعة: %d/%d اتمسك" % (caught, len(cases)))
    return 0 if (caught == len(cases) and not clean_bad) else 1


def main(argv):
    if "--selftest" in argv:
        return selftest()
    args = [a for a in argv[1:] if not a.startswith("-")]
    if not args:
        print(__doc__)
        return 2
    root = args[0]
    st = status(root)
    bad = 0
    for cid, name, _ in CHECKS:
        ok, detail = st[cid]
        if not ok:
            bad += 1
        print("%s %s %s — %s" % (cid, "PASS" if ok else "FAIL", name, detail))
    print("# PASS=%d FAIL=%d" % (len(CHECKS) - bad, bad))
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
