#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G620: **دالة تطبيع واحدة** للتطبيق كله — أي شيل تشكيل تاني في الشجرة ⇒ FAIL بالاسم.

ليه
---
البحث في القرآن كان بيستخدم تلات نسخ محلية من نفس الفكرة، كل واحدة ناقصة حاجة:
`zadNormAyah` (AyahCompleteScreen.kt:31) و`SnapReader.norm` (ContentScreen.kt:79) كانوا بيسيبوا
علامة السكون U+06E1 (٣٧٬١٤٨ موضع في ٥٩٨١ آية) والمدة U+0653 (٥٬٦٥٢) وU+08F0–08F2 (٦٬٦٤٣) جوّه الكلمة،
فالكلمة مش بتتطابق مع استعلام مكتوب عادي. المقاس على ١٤٬٦٣٧ كلمة قرآنية: **٧٬٨٧٠ كلمة (٥٣٫٨٪) مش بتتلاقى**،
ومثال الشاشة المكتوب في `Screens.kt:268` («قل هو الله») كان بيرجّع **صفر**. و`SearchNorm` الوحيد اللي
بيوصّل ١٤٬٦٣٧/١٤٬٦٣٧.

القاعدة
------
كل سطر في `app/src/main/java` أو `core/src/main/kotlin` فيه نطاق علامات عربية (تشكيل/ألف خنجرية/تطويل)
لازم يكون في `tools/NORM_INVENTORY.tsv` بالمسار وعدد السطور المتوقع ونوعه:
  single   — `core/src/main/kotlin/zadcore/SearchNorm.kt` نفسه، ومفيش غيره
  delegate — الملف بينادي `SearchNorm.norm(` (النسخة المحلية اتشالت وبقى النداء على الدالة الواحدة)
  other    — مش تطبيع بحث (فلتر عرض · حدود كلمة · مطابقة أسماء)، وليه `reason` مقيس في العمود الرابع
أي مسار جديد، أو عدد سطور اتغيّر، أو `delegate` بقى ما بيناديش الدالة ⇒ **FAIL**.
اختبارات `app/src/test` و`tools/*.kt` بره النطاق: مش بتتشحن ومش بتطبّع نص إنتاج.

    python3 tools/gate_single_norm.py .          # البوابة
    python3 tools/gate_single_norm.py --list .   # سطور التطبيع الفعلية (لبناء الجرد)
    python3 tools/gate_single_norm.py --selftest # عطل مزروع ⇒ لازم FAIL
"""
import os
import re
import sys
import tempfile

ROOTS = ("app/src/main/java", "core/src/main/kotlin")
TOOLS = "tools"
INVENTORY = "tools/NORM_INVENTORY.tsv"
SINGLE = "core/src/main/kotlin/zadcore/SearchNorm.kt"
INFO = []

# نطاقات العلامات العربية زي ما بتتكتب في الكوتلن: 0x064B · '\u064B' · [\u064B-\u065F]
RANGE = re.compile(r"0[xX]0(?:64[BCD]|65[0-9A-Fa-f]|67[01]|6[Dd][0-9A-Fa-f]|8[Dd][0-9A-Fa-f]|610)"
                   r"|\\u0(?:64[BCD]|65[0-9A-Fa-f]|67[01]|6[Dd][0-9A-Fa-f]|8[Dd][0-9A-Fa-f]|610)",
                   re.I)


def _kt_files(root):
    for sub in ROOTS:
        base = os.path.join(root, sub)
        for dirpath, _dirs, files in os.walk(base):
            if os.sep + "build" + os.sep in dirpath + os.sep:
                continue
            for f in sorted(files):
                if f.endswith(".kt"):
                    yield os.path.relpath(os.path.join(dirpath, f), root)


def scan(root):
    """{path: [line numbers]} لكل ملف فيه نطاق علامات، + هل بينادي SearchNorm."""
    out = {}
    for rel in _kt_files(root):
        try:
            txt = open(os.path.join(root, rel), encoding="utf-8", errors="replace").read()
        except OSError:
            continue
        lines = txt.splitlines()
        hits = [i + 1 for i, l in enumerate(lines) if RANGE.search(l)]
        if hits:
            out[rel] = (hits, "SearchNorm.norm(" in txt)
    tdir = os.path.join(root, TOOLS)
    if os.path.isdir(tdir):
        for f in sorted(os.listdir(tdir)):
            if not f.endswith(".py"):
                continue
            rel = os.path.join(TOOLS, f)
            try:
                txt = open(os.path.join(tdir, f), encoding="utf-8", errors="replace").read()
            except OSError:
                continue
            hits = [i + 1 for i, l in enumerate(txt.splitlines()) if RANGE.search(l)]
            if hits:
                out[rel] = (hits, "from zadnorm import" in txt or "import zadnorm" in txt)
    return out


def read_inventory(root):
    p = os.path.join(root, INVENTORY)
    if not os.path.isfile(p):
        return None
    rows = {}
    for line in open(p, encoding="utf-8"):
        if line.startswith("#") or not line.strip():
            continue
        c = line.rstrip("\n").split("\t")
        if len(c) < 4:
            continue
        rows[c[0]] = (int(c[1]) if c[1].isdigit() else -1, c[2], c[3])
    return rows


def gate(root):
    found = scan(root)
    inv = read_inventory(root)
    if inv is None:
        return ["%s مش موجود: مفيش جرد ⇒ مفيش بوابة" % INVENTORY]
    bad = []
    for rel, (hits, delegates) in sorted(found.items()):
        row = inv.get(rel)
        if row is None:
            bad.append("%s: %d سطر شيل علامات مش في الجرد (أول سطر %d)" % (rel, len(hits), hits[0]))
            continue
        want, kind = row[0], row[2]
        if want >= 0 and want != len(hits):
            bad.append("%s: الجرد بيقول %d سطر، الشجرة فيها %d" % (rel, want, len(hits)))
        if kind == "canonical" and rel != "tools/zadnorm.py":
            bad.append("%s: نوعه canonical وده مش tools/zadnorm.py" % rel)
        if kind == "single" and rel != SINGLE:
            bad.append("%s: نوعه single وده مش %s" % (rel, SINGLE))
        if kind == "delegate" and not delegates:
            bad.append("%s: نوعه delegate ومش بينادي SearchNorm.norm(" % rel)
        if kind in ("other", "debt") and not row[1].strip():
            bad.append("%s: نوعه other وبلا سبب مكتوب" % rel)
    for rel, (want, kind, _reason) in sorted(inv.items()):
        if rel in found:
            continue
        fp = os.path.join(root, rel)
        if not os.path.isfile(fp):
            bad.append("%s: في الجرد ومش في الشجرة (جرد بايت)" % rel)
            continue
        txt = open(fp, encoding="utf-8", errors="replace").read()
        if kind == "delegate":
            if "SearchNorm.norm(" not in txt:
                bad.append("%s: نوعه delegate ومش بينادي SearchNorm.norm(" % rel)
        elif want != 0:
            bad.append("%s: الجرد بيقول %d سطر والشجرة فيها صفر" % (rel, want))
    debt = sum(1 for r in inv.values() if r[1] == "debt")
    n_single = sum(1 for r in inv.values() if r[1] == "single")
    if n_single != 1:
        bad.append("عدد سطور التطبيع الواحد = %d (المطلوب ١: %s)" % (n_single, SINGLE))
    if not found:
        bad.append("صفر ملف مفحوص — بوابة على صفر مدخلات مش بوابة")
    INFO.append("دالة واحدة في الكوتلن · دالة واحدة في بايثون · %d أداة على الدين (العدد مقفول)" % debt)
    return bad


def gate_std(root):
    """عقد gates.py: (ok, تفصيل). ok=False ⇒ FAIL، والتفصيل فيه أول المخالفات بالاسم."""
    bad = gate(root)
    if bad:
        return (False, "%d مشكلة: %s" % (len(bad), " · ".join(bad[:4])))
    debt = sum(1 for r in (read_inventory(root) or {}).values() if r[1] == "debt")
    return (True, "دالة واحدة في الكوتلن · دالة واحدة في بايثون · %d أداة على الدين" % debt)


def selftest():
    ok = True
    with tempfile.TemporaryDirectory() as d:
        os.makedirs(os.path.join(d, "app/src/main/java/x"), exist_ok=True)
        os.makedirs(os.path.join(d, "core/src/main/kotlin/zadcore"), exist_ok=True)
        open(os.path.join(d, "core/src/main/kotlin/zadcore/SearchNorm.kt"), "w").write(
            "fun norm(s: String): String { if (c in 0x064B..0x0652) continue; return s }\n")
        # (1) دالة تطبيع تانية بره الجرد ⇒ لازم FAIL
        open(os.path.join(d, "app/src/main/java/x/Foo.kt"), "w").write(
            "fun zadNormAyah(s: String): String {\n    if (ch in '\\u064B'..'\\u0652') {}\n    return s\n}\n")
        os.makedirs(os.path.join(d, "tools"), exist_ok=True)
        open(os.path.join(d, "tools/NORM_INVENTORY.tsv"), "w").write(
            "# path\tlines\tkind\treason\n"
            "core/src/main/kotlin/zadcore/SearchNorm.kt\t1\tsingle\t-\n")
        bad = gate(d)
        if not any("Foo.kt" in b for b in bad):
            print("FAIL selftest: عطل مزروع (دالة تطبيع تانية) ما اتمسكش"); ok = False
        else:
            print("PASS selftest: دالة تطبيع تانية ⇒ FAIL (%s)" % [b for b in bad if "Foo.kt" in b][0])
        # (2) نفس الدالة بقت بتنادي الدالة الواحدة ⇒ لازم PASS
        open(os.path.join(d, "app/src/main/java/x/Foo.kt"), "w").write(
            "fun zadNormAyah(s: String): String = zadcore.SearchNorm.norm(s)\n")
        open(os.path.join(d, "tools/NORM_INVENTORY.tsv"), "a").write(
            "app/src/main/java/x/Foo.kt\t0\tdelegate\t-\n")
        bad2 = [b for b in gate(d) if "Foo.kt" in b]
        if bad2:
            print("FAIL selftest: المندوب اتمسك غلط: %s" % bad2); ok = False
        else:
            print("PASS selftest: المندوب ماشي")
        # (3) مندوب بيرجّع نسخته المحلية تاني ⇒ لازم FAIL
        open(os.path.join(d, "app/src/main/java/x/Foo.kt"), "w").write(
            "fun zadNormAyah(s: String): String {\n    if (ch in 0x064B..0x0652) {}\n    return s\n}\n")
        bad3 = [b for b in gate(d) if "Foo.kt" in b]
        if not bad3:
            print("FAIL selftest: مندوب رجّع نسخته ما اتمسكش"); ok = False
        else:
            print("PASS selftest: مندوب رجع نسخته ⇒ FAIL")
    return 0 if ok else 1


def main(argv):
    args = [a for a in argv[1:] if not a.startswith("-")]
    root = args[0] if args else "."
    if "--selftest" in argv:
        return selftest()
    if "--list" in argv:
        for rel, (hits, delegates) in sorted(scan(root).items()):
            print("%s\t%d\t%s\t%s" % (rel, len(hits), "delegate" if delegates else "own",
                                      ",".join(str(h) for h in hits[:6])))
        return 0
    bad = gate(root)
    for i in INFO:
        print("INFO", i)
    for b in bad:
        print("FAIL", b)
    print("G620:", "FAIL %d" % len(bad) if bad else "PASS — دالة تطبيع واحدة")
    return 1 if bad else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
