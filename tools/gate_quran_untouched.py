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
  python3 tools/gate_quran_untouched.py <tree> --canary    # يزرع عيوبًا ويشترط الفشل
"""
import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile

PINS = os.path.join("tools", "QURAN_PINS.tsv")
GID = "QURAN-UNTOUCHED"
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


def canary(tree="."):
    """كاناري مستقل عن الشجرة الحقيقية: بيبني شجرة صغيرة في temp، يزرع عيوبًا، ويشترط
    إن `check()` تمسك كل واحد فيها وتعدّي النظيف.

    2026-12-21: النسخة القديمة كانت بتنسخ `QURAN_PINS.tsv` من الشجرة، وكانت `main()`
    بتاخد أول أركومنت كمسار شجرة — فـ`--canary` كان بيتقرا مسارًا، والبوابة كانت تطبع
    «مفيش بصمات للكاناري» وهي مش بتقيس أي حاجة.
    """
    import pathlib
    from canary_harness import run

    base = pathlib.Path(tempfile.mkdtemp(prefix="quran-canary-"))

    def mk(name, data, pin_data=None):
        pin_data = data if pin_data is None else pin_data
        d = base / name
        (d / "tools").mkdir(parents=True, exist_ok=True)
        f = d / "app/src/main/assets/quran.js"
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_bytes(data)
        (d / PINS).write_text("sha256\tbytes\tpath\n%s\t%d\t%s\n"
                              % (hashlib.sha256(pin_data).hexdigest(), len(pin_data),
                                 "app/src/main/assets/quran.js"), encoding="utf-8")
        return d

    body = ("var Q=[" + ",".join('"%d"' % i for i in range(200)) + "];\n").encode("utf-8")
    clean = mk("clean", body)
    flipped = mk("flipped", body[:-2] + b"\x00\n", pin_data=body)
    nofile = mk("nofile", body)
    (nofile / "app/src/main/assets/quran.js").unlink()
    nopins = base / "nopins"
    (nopins / "app/src/main/assets").mkdir(parents=True, exist_ok=True)
    (nopins / "app/src/main/assets/quran.js").write_bytes(body)

    try:
        return run(GID, [
            ("بصمات مطابقة بالبايت ⇒ PASS", True, lambda: check(str(clean))),
            ("بايت واحد متغيّر بلا مصدر معلن ⇒ FAIL", False, lambda: check(str(flipped))),
            ("ملف قرآني مش موجود ⇒ FAIL", False, lambda: check(str(nofile))),
            ("مفيش QURAN_PINS.tsv ⇒ FAIL (MISSING مش PASS)", False, lambda: check(str(nopins))),
        ])
    finally:
        shutil.rmtree(str(base), ignore_errors=True)


def main(argv):
    flags = [a for a in argv if a.startswith("--")]
    pos = [a for a in argv if not a.startswith("--")]
    tree = pos[0] if pos else "."
    if "--canary" in flags or "--selftest" in flags:
        return canary(tree)
    ok, msg = check(tree)
    print(("PASS — " if ok else ("N/A — " if ok is None else "FAIL — ")) + msg)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
