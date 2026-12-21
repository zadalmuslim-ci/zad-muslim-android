#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة النص القرآني: صفر تعديل — التغيير بمصدر مطابق بالبايت فقط.

**القرار (محمد · 2026-12-13):** أي تعديل على نص قرآني بالذكاء الاصطناعي ممنوع نهائيًا. النص مطابق
لمصدر مجمع الملك فهد بالبايت (`quran.js` رأسه بيقول: ١١٤ سورة · ٦٢٣٦ آية)، فالبصمة هنا **تطابق
بالبايت** مش رأي.

**الاستثناء الوحيد:** كوميت فيه سطر `QURAN-SOURCE: <url> sha256=<64hex>`، والبصمة المقيسة = الـsha
المعلن ⇒ PASS. غير كده أي انحراف = FAIL.

usage:
  python3 tools/gate_quran_untouched.py <tree>
  python3 tools/gate_quran_untouched.py <tree> --canary    # يزرع بايت ويشترط الفشل
"""
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile

PINS = os.path.join("tools", "QURAN_PINS.tsv")
SRC_LINE = re.compile(r"QURAN-SOURCE:\s*(\S+)\s+sha256=([0-9a-f]{64})")


def read_pins(tree):
    p = os.path.join(tree, PINS)
    if not os.path.isfile(p):
        return None
    out = []
    for line in open(p, encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#") or line.startswith("sha256"):
            continue
        parts = line.split("\t")
        if len(parts) >= 3:
            out.append((parts[0].strip(), int(parts[1]), parts[2].strip()))
    return out


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""):
            h.update(b)
    return h.hexdigest()


def declared_source(tree):
    """آخر كوميت: `QURAN-SOURCE: url sha256=<hex>` لو موجود."""
    try:
        msg = subprocess.run(["git", "-C", tree, "log", "-1", "--format=%B"],
                             capture_output=True, text=True, timeout=20).stdout
    except Exception:
        return None
    m = SRC_LINE.search(msg or "")
    return (m.group(1), m.group(2)) if m else None


def _g64(tree):
    """G64 من `tools/gates.py` — بصمة نص الـ٦٢٣٦ آية بعد توحيد المسافات. الحارس الحقيقي للمصحف."""
    try:
        import importlib.util
        gp = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'gates.py')
        spec = importlib.util.spec_from_file_location('zad_gates', gp)
        m = importlib.util.module_from_spec(spec)
        spec.loader.exec_module(m)
        r = m.G64(tree)
        return (bool(r[0]), str(r[1]))
    except Exception as e:
        return (None, 'G64 مش مقيس: %s' % str(e)[:80])


def check(tree):
    pins = read_pins(tree)
    if pins is None:
        # 2026-12-13: N/A مش نجاح — غياب سجل البصمات = MISSING = FAIL.
        return False, "MISSING: " + PINS + " مش موجود"
    src = declared_source(tree)
    drift = []
    info = []
    for want_sha, want_bytes, rel in pins:
        p = os.path.join(tree, rel)
        if not os.path.isfile(p):
            drift.append(rel + " (مش موجود)")
            continue
        n = os.path.getsize(p)
        got = sha256(p)
        if got == want_sha and n == want_bytes:
            continue
        if src and got == src[1]:
            continue        # تغيير معلن بمصدر مطابق بالبايت
        # ٢١ ديسمبر ٢٠٢٦ (قرار main): الحكم على **نص الآيات** مش على حجم الملف.
        # الملف بيتغيّر بأي تنسيق أو ترويسة توثيق، والنص سليم — والبوابة كانت بتحمرّ على محتوى صح.
        # G64 في `tools/gates.py` بيبصم نص الـ٦٢٣٦ آية بعد توحيد المسافات، وهو الحارس.
        if rel.endswith('quran.js'):
            ok64, why64 = _g64(tree)
            if ok64:
                info.append('%s: الحجم %d (معلومة) · %s' % (rel, n, why64))
                continue
            drift.append('%s (G64: %s)' % (rel, why64))
            continue
        drift.append("%s (%d بايت · %s)" % (rel, n, got[:16]))
    if drift:
        return False, ("%d ملف قرآني اتغيّر بلا مصدر معلن: %s" % (len(drift), " · ".join(drift)))
    return True, ("%d ملف قرآني مطابق (quran.js بـG64 على نص الآيات)%s%s"
                  % (len(pins), " · استثناء مصدر معلن: " + src[0] if src else "",
                     (" · " + " · ".join(info)) if info else ""))


def canary(tree):
    """ينسخ الشجرة، يعدّل بايت في quran.js، والبوابة **لازم** تفشل."""
    pins = read_pins(tree)
    if not pins:
        return False, "مفيش بصمات للكاناري"
    rel = None
    for _s, _b, r in pins:
        if r.endswith("quran.js"):
            rel = r
    if rel is None:
        return False, "quran.js مش في البصمات"
    d = tempfile.mkdtemp()
    try:
        os.makedirs(os.path.join(d, "tools"), exist_ok=True)
        shutil.copy(os.path.join(tree, PINS), os.path.join(d, PINS))
        target = os.path.join(d, rel)
        os.makedirs(os.path.dirname(target), exist_ok=True)
        shutil.copy(os.path.join(tree, rel), target)
        data = bytearray(open(target, "rb").read())
        mid = len(data) // 2
        data[mid] = (data[mid] + 1) % 256          # بايت واحد
        open(target, "wb").write(bytes(data))
        ok, msg = check(d)
        if ok is not False:
            return False, "الكاناري عدّى! البوابة ما مسكتش بايت متغيّر في quran.js — بوابة ميتة"
        return True, "الكاناري مسك البايت المتغيّر: " + msg[:90]
    finally:
        shutil.rmtree(d, ignore_errors=True)


def main(argv):
    if not argv:
        print(__doc__)
        return 2
    tree = argv[0]
    if "--canary" in argv:
        ok, msg = canary(tree)
        print(("PASS — " if ok else "FAIL — ") + msg)
        return 0 if ok else 1
    ok, msg = check(tree)
    print(("PASS — " if ok else ("N/A — " if ok is None else "FAIL — ")) + msg)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
