#!/usr/bin/env python3
# © زاد المسلم · 2026
"""أداة مساعدة (مش بوابة مسجّلة) — رقم قياس مكتوب بالإيد في تست = رقم ميّت بيكدب بعد أول تغيير.

**الرقم اتشال من الراس (قرار main 2026-12-12):** الراس كان بيعلن G160، وG160 مش مسجّلة في GATES.
الفحص الحيّ موجود inline في `gates.py` (تعليق سطر 7900)، فالملف ده جسم قديم بره الرن.

السبب (مقيس ٢٠٢٦-١٢-١٢): `CorpusFastPathTest.kt:14` و`CorpusStampTest.kt:15` بيثبّتوا
`da2488b1…` و`339_132_509`، والكود بيثبّت `b512bbf7…` و`68_560_422`. الاتنين عدّوا،
لأن الرقم عند التست سترينج مش قياس. يعني رقم غلط عاش في الشجرة ومحدش شافه.

القاعدة: في مجلدات التست، أي بصمة sha256 (٦٤ حرف hex) أو عدد بايتات ≥ مليون
لازم تكون **متقرية من ثابت في الكود**، مش مكتوبة. الاستثناء الوحيد المسموح هو
اللي مسجّل بالاسم والدليل في `tools/HARDCODED_DIGEST_ALLOW.tsv` — والاستثناء
مكتوب في ملف متتبَّع، فبيتراجع، مش مستخبّي في تعليق.

الاستخدام:
    python3 tools/gate_no_hardcoded_digest.py --tree .
    python3 tools/gate_no_hardcoded_digest.py --selftest
"""
import argparse
import os
import re
import sys
import tempfile

SCAN = (
    "app/src/test",
    "core/src/test",
    "app/src/androidTest",
    "core/src/androidTest",
    "zpk/src/test",
)
SUFFIX = (".kt", ".java")
ALLOW_FILE = "tools/HARDCODED_DIGEST_ALLOW.tsv"

SHA = re.compile(r'(?<![0-9a-fA-F])[0-9a-fA-F]{64}(?![0-9a-fA-F])')
# بايتات: 1_000_000 وأكبر، بصيغة `339_132_509` أو `339132509` أو `339132509L`
BYTES = re.compile(r'(?<![\d_])((?:\d{1,3}(?:_\d{3})+)|\d{7,})L?(?![\d_])')


def _allow(path):
    """(path, value) المسموحين — ملف TSV: path<TAB>value<TAB>reason"""
    out = set()
    if not os.path.isfile(path):
        return out
    with open(path, encoding="utf-8") as f:
        for line in f:
            if line.startswith("#") or not line.strip():
                continue
            parts = line.rstrip("\n").split("\t")
            if len(parts) >= 3:
                out.add((parts[0].strip(), parts[1].strip()))
    return out


def _scan(root):
    """يرجّع قائمة (relpath, lineno, value, line)"""
    hits = []
    for sub in SCAN:
        base = os.path.join(root, sub)
        if not os.path.isdir(base):
            continue
        for dirpath, _dirs, files in os.walk(base):
            for name in sorted(files):
                if not name.endswith(SUFFIX):
                    continue
                full = os.path.join(dirpath, name)
                rel = os.path.relpath(full, root).replace(os.sep, "/")
                try:
                    text = open(full, encoding="utf-8", errors="replace").read()
                except OSError:
                    continue
                for i, line in enumerate(text.splitlines(), 1):
                    if line.lstrip().startswith("*") or line.lstrip().startswith("/*"):
                        continue
                    for m in SHA.finditer(line):
                        hits.append((rel, i, m.group(0), line.strip()[:120]))
                    # عدد بايتات = قياس بس لو السطر بيسمّيه كده. `60_000L` في تست مش قياس أصل.
                    if re.search(r'bytes|BYTES|Bytes|size|SIZE|حجم|EXPECTED', line) and \
                            re.search(r'\d{2}[_\d]{6,}', line):
                        for m in BYTES.finditer(line):
                            _v = m.group(0)[:-1] if m.group(0).endswith("L") else m.group(0)
                            hits.append((rel, i, _v, line.strip()[:120]))
    return hits


def gate(root, _allow_path=None):
    """(ok, msg) — الشكل اللي gates.py بيتوقعه."""
    allowed = _allow(_allow_path or os.path.join(root, ALLOW_FILE))
    bad = []
    for rel, lineno, value, line in _scan(root):
        if (rel, value) in allowed:
            continue
        bad.append("%s:%d  %s" % (rel, lineno, value))
    if bad:
        return False, ("%d رقم مكتوب بالإيد في تست (بصمة/بايتات) — لازم يتقرا من ثابت في الكود "
                       "أو يتشال. أول ١٠:\n  %s" % (len(bad), "\n  ".join(bad[:10])))
    return True, "صفر بصمة/بايتات مكتوبة بالإيد في مجلدات التست"


def selftest():
    ok = True
    # ١) شجرة نضيفة: تست بيقرا من ثابت ⇒ PASS
    d = tempfile.mkdtemp()
    os.makedirs(os.path.join(d, "app/src/test/java/pkg"))
    os.makedirs(os.path.join(d, "tools"), exist_ok=True)
    open(os.path.join(d, "app/src/test/java/pkg/Good.kt"), "w", encoding="utf-8").write(
        "package pkg\nimport x.CorpusImport\nval a = CorpusImport.EXPECTED_SHA\nval b = CorpusImport.BYTES\n")
    got, why = gate(d)
    print(("PASS" if got else "FAIL"), "نضيف ⇒", why.splitlines()[0][:60])
    ok = ok and got

    # ٢) بصمة مكتوبة بالإيد ⇒ FAIL
    open(os.path.join(d, "app/src/test/java/pkg/Bad.kt"), "w", encoding="utf-8").write(
        'package pkg\nval pin = "da2488b15b584ee48ae676dddbce383ee3b12ff5b10c7780c926529b3b4774e4"\n')
    got2, _why2 = gate(d)
    print(("PASS" if not got2 else "FAIL"), "بصمة مكتوبة ⇒ لازم FAIL")
    ok = ok and not got2

    # ٣) بايتات مكتوبة بالإيد ⇒ FAIL
    os.remove(os.path.join(d, "app/src/test/java/pkg/Bad.kt"))
    open(os.path.join(d, "app/src/test/java/pkg/Big.kt"), "w", encoding="utf-8").write(
        "package pkg\nval sizeBytes = 339_132_509L\n")
    got3, _why3 = gate(d)
    print(("PASS" if not got3 else "FAIL"), "بايتات مكتوبة ⇒ لازم FAIL")
    ok = ok and not got3

    # ٤) نفس القيمة مسجّلة في ملف الاستثناءات ⇒ PASS
    open(os.path.join(d, ALLOW_FILE), "w", encoding="utf-8").write(
        "# path\tvalue\treason\napp/src/test/java/pkg/Big.kt\t339_132_509\tvector\n")
    got4, _why4 = gate(d)
    print(("PASS" if got4 else "FAIL"), "مسجّل في ملف الاستثناءات ⇒ PASS")
    ok = ok and got4

    # ٥) متجه تشفير مسجّل ببصمته ⇒ PASS
    open(os.path.join(d, "app/src/test/java/pkg/Vec.kt"), "w", encoding="utf-8").write(
        'package pkg\nval v = "da2488b15b584ee48ae676dddbce383ee3b12ff5b10c7780c926529b3b4774e4"\n')
    open(os.path.join(d, ALLOW_FILE), "w", encoding="utf-8").write(
        "# path\tvalue\treason\n"
        "app/src/test/java/pkg/Big.kt\t339_132_509\tvector\n"
        "app/src/test/java/pkg/Vec.kt\tda2488b15b584ee48ae676dddbce383ee3b12ff5b10c7780c926529b3b4774e4\tvector\n")
    got5, _why5 = gate(d)
    print(("PASS" if got5 else "FAIL"), "متجه مسجّل ⇒ PASS")
    ok = ok and got5

    print("# selftest:", "PASS" if ok else "FAIL")
    return 0 if ok else 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--allow")
    ap.add_argument("--selftest", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    got, why = gate(a.tree, a.allow)
    print(("PASS " if got else "FAIL ") + why)
    return 0 if got else 1


if __name__ == "__main__":
    sys.exit(main())
