#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# © زاد المسلم · 2026
"""بوابة الصنف: أي سطر PASS فيه عدّاد عيب **مش صفر** = فشل.

قرار main 2026-12-14: «بوابة بتطبع تحذير وبيكمّل = بوابة مش موجودة». الصنف اللي اتسبب في
بقاء D-01 يوم كامل: `gate_snap_keys` كان بيطبع «مفاتيح يتيمة=3» في سطر PASS، فمحدش سمع.
وG30 بيقول PASS وسطره `بلا_زجاج=136` من ١٣٨ شاشة، وG79 بيقول PASS و`مولّدة_بلا_مدخل=118`.

القاعدة واحدة، وفي مكان واحد: `gates.py run()` بيسأل الموديول ده على **كل** بوابة عدّت.
مفيش بوابة بتقدر تتصفّى بنفسها: العدّاد **يتصلّح بالشغل**، أو البوابة تفشل. الموديول ده
بيقرا النص بس — مبيعدّلش ولا بيصفّر ولا بيرجّع حاجة للبوابة.

الاستخدام:
  python3 tools/gate_pass_counters.py --log FILE   عدّ سطور PASS اللي فيها عدّاد عيب (exit 1 لو فيه)
  python3 tools/gate_pass_counters.py --selftest
"""
import re
import sys

# أسماء العدّادات اللي بتحمل عيبًا. الاسم هو الدليل: عدّاد اسمه «ناقص» أو «بلا_…» أو «مخفي»
# وهو مش صفر = الشجرة فيها النقص ده، حتى لو البوابة قالت PASS.
# 2026-12-21 (مقاس على d3ea4c1f): «مخفي» اتشال من القايمة — الاسم مش دليل.
# أربع بوابات بتطبع `مخفي=N` وهو **عدد مش عيب** فى الأربعة:
#   · gate_library_visibility (G184): قاعدتها «كل مخفي إما بلا نص أو ليه سبب» — ٥ مخفي،
#     كلهم بلا نص، و٠ بسبب ⇒ القاعدة متحققة، والشبكة كانت بتحمّرها على الاسم بس.
#   · gate_hidden (G135): سطرها فيه «صفر بلا سبب · صفر سطر بايت» — العيب عدّاده التانى.
#   · gate_snap_keys: `مخفي=` جزء من راس أعداد، والكاناري بيقيس «مخفي=1» كعلامة.
#   · gate_provenance: `(ظاهر=%d · مخفي=%d)` — تفصيل مجموع، مش نقص.
BAD = ("ناقص", "ناقصة", "يتيم", "يتامى", "يتيمة", "ميت", "ميتة", "فاضي", "فاضية",
       "غير_مقيس", "مش_مقيس", "مش_مسجّل", "مش_مسجل", "مش_مربوط", "مش_موجود", "معطّل", "معطل",
       "مكرر", "مكررة", "متأخر", "خارج_", "بلا_")

# اسم=قيمة رقمية. `ناقص=[]` (قائمة فاضية) مش عدّاد، ومش بيتقرا.
PAIR = re.compile(r'([\w\u0600-\u06FF]+)=(\d+)(?![\d.])')


def find(detail):
    """ياخد نص سطر البوابة ويرجّع [(اسم, قيمة)] للعدّادات اللي اسمها عيب وقيمتها > ٠."""
    out = []
    for name, val in PAIR.findall(detail or ""):
        v = int(val)
        if v <= 0:
            continue
        if any(tok in name for tok in BAD):
            out.append((name, v))
    return out


def check(gid, ok, detail):
    """يرجّع (ok, detail) بعد القاعدة. PASS + عدّاد عيب ⇒ FAIL برسالة فيها اسم البوابة والعدّاد."""
    if ok is not True:
        return ok, detail
    bad = find(detail)
    if not bad:
        return ok, detail
    return False, ((detail or "") + " · عدّاد عيب في سطر PASS (%s): " % gid
                   + " · ".join("%s=%d" % (n, v) for n, v in bad))


def scan_log(text):
    """سطور `G<n> PASS <اسم> — <رسالة>` اللي فيها عدّاد عيب. يرجّع [(id, [(اسم,قيمة)])]."""
    out = []
    for ln in (text or "").splitlines():
        m = re.match(r'^(G[\w-]+)\s+PASS\s', ln)
        if not m:
            continue
        bad = find(ln)
        if bad:
            out.append((m.group(1), bad))
    return out


def selftest():
    ok = 0
    cases = [
        ("G30 PASS الزجاج — بلا_زجاج=136 من 138", True),
        ("G79 PASS شاشات — تغطية_ناقصة=1 · مولّدة_بلا_مدخل=118", True),
        ("G111 PASS مفاتيح — مفاتيح يتيمة=0 · معروض=277", False),
        ("G4 PASS مسارات — ناقص=[] · مسارات_مقيسة=4", False),
        ("G19 PASS كاتش — catch_فاضى=0 · مقيس=259", False),
        ("G57 PASS مقيس=30 · محتاج=30 · صفوف_بايدة=0", False),
        ("G99 PASS كل موديول له نداء · موديولات=307 · بلا_مستهلك=0", False),
        ("G79 PASS سقف_بلا_مدخل=123", True),
    ]
    for line, want in cases:
        got = bool(scan_log(line))
        if got != want:
            print("selftest FAIL: %s ⇒ %s (متوقع %s)" % (line[:60], got, want))
            return 1
        ok += 1
    # القاعدة نفسها على (ok, detail): PASS + عدّاد ⇒ False ورسالة فيها اسم البوابة
    k, d = check("G30", True, "بلا_زجاج=136 من 138")
    if k is not False or "G30" not in d or "بلا_زجاج=136" not in d:
        print("selftest FAIL: القاعدة ما حوّلتش PASS لـFAIL: %s" % d[:80])
        return 1
    ok += 1
    k, d = check("G111", True, "مفاتيح يتيمة=0")
    if k is not True:
        print("selftest FAIL: صفر اتحسب عيب")
        return 1
    ok += 1
    k, d = check("G111", None, "غير مقيس=3")
    if k is not None:
        print("selftest FAIL: N/A اتحوّل")
        return 1
    ok += 1
    print("selftest: %d/%d" % (ok, ok))
    return 0


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(selftest())
    if "--log" in sys.argv:
        p = sys.argv[sys.argv.index("--log") + 1]
        rows = scan_log(open(p, encoding="utf-8", errors="replace").read())
        for gid, bad in rows:
            print("%s PASS بعدّاد عيب: %s" % (gid, " · ".join("%s=%d" % (n, v) for n, v in bad)))
        print("PASS_WITH_DEFECT_COUNTER=%d" % len(rows))
        sys.exit(1 if rows else 0)
    print(__doc__)
    sys.exit(2)
