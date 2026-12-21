#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G70 — قايمة سماح **بالكلمات** للحروف غير العربية اللي أصلها من المصدر.

قرار الأب 2026-12-22: «أى بوابة حمرا بسبب محتوى منقول أو اسم علم → البوابة تتعلم الكلمة،
المحتوى ما يتغيّرش.» النص الشرعي ما يتلمسش بالتخمين، والرسم الفارسي/الأردي في
`گورکانی` و`اورنگزیب` و`پادشاه` جاي من المصدر نفسه.

القاعدة:
  · كل كلمة فيها حرف من الحروف غير العربية المسموحة في G70، وموجودة في القايمة ⇒ مقبولة.
  · أى كلمة **جديدة** فيها واحد من الحروف دي ومش في القايمة ⇒ FAIL باسم الكلمة وعدّها وموضعها.
  · الكلمة اللي في القايمة وبقت مش موجودة ⇒ تتطبع كـ«متقادمة» في الرسالة (مش FAIL) لحد ما تتجدّد.

القايمة مولّدة من الأصل نفسه، مش مكتوبة بالإيد:
    python3 tools/gate/g70_words.py --write <tree>     # يجدّد tools/G70_WORDS.tsv من الأصل
    python3 tools/gate/g70_words.py --check <tree>     # يقيس بس (نفس اللي G70 بتعمله)
    python3 tools/gate/g70_words.py --selftest         # كاناري: كلمة جديدة لازم تترفض
"""
import os
import sys

OUT = "tools/G70_WORDS.tsv"
ASSETS = "app/src/main/assets"
EXTS = (".js", ".json", ".txt", ".html", ".css", ".xml", ".tsv", ".md")
# نفس مجموعة G70 بالحرف — مصدر واحد للحقيقة: gates.py بيستورد BAD من هنا.
BAD = "\u067e\u0686\u0698\u06af\u06a9\u06cb\u06d0\u06c0"
REASON = "اسم علم / نقل حرفى بالأردية أو الفارسية داخل نص عربى — الرسم من المصدر"


def _is_word_char(ch):
    # حروف عربية + علامات التشكيل + ZWNJ (نفس مدى الكتلة العربية الموحّدة)
    return ("\u0600" <= ch <= "\u06ff") or ch == "\u200c"


def words_with_bad(text):
    """كل كلمة فيها حرف غير عربي مسموح، مع موضع أول ظهور وعدّها."""
    out = {}
    i, n = 0, len(text)
    while i < n:
        if not _is_word_char(text[i]):
            i += 1
            continue
        a = i
        while i < n and _is_word_char(text[i]):
            i += 1
        w = text[a:i]
        if any(ch in BAD for ch in w):
            if w in out:
                out[w][1] += 1
            else:
                out[w] = [a, 1]
    return out


def scan_tree(root):
    """(كلمة → (عدّد كلي، أول موضع، أول ملف)) على كل الأصول النصية."""
    agg = {}
    adir = os.path.join(root, ASSETS)
    for dp, _dn, names in os.walk(adir):
        for nm in sorted(names):
            if not nm.endswith(EXTS):
                continue
            fp = os.path.join(dp, nm)
            rel = os.path.relpath(fp, root).replace(os.sep, "/")
            try:
                t = open(fp, "rb").read().decode("utf-8")
            except UnicodeDecodeError:
                continue
            for w, (pos, cnt) in words_with_bad(t).items():
                if w in agg:
                    agg[w][0] += cnt
                else:
                    agg[w] = [cnt, pos, rel]
    return agg


def load(root):
    p = os.path.join(root, OUT)
    d = {}
    if not os.path.isfile(p):
        return d
    for line in open(p, encoding="utf-8").read().split("\n"):
        if not line.strip() or line.startswith("#") or line.startswith("word\t"):
            continue
        parts = line.split("\t")
        if len(parts) >= 2:
            d[parts[0]] = parts[2] if len(parts) > 2 else REASON
    return d


def write(root):
    agg = scan_tree(root)
    p = os.path.join(root, OUT)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    lines = ["# G70 — قايمة سماح بالكلمات. **مولّدة**: python3 tools/gate/g70_words.py --write <tree>",
             "# الحروف المقصودة: پ چ ژ گ ک ۋ ې ۀ — الرسم من المصدر، مش تحريف ترميز.",
             "word\tcount\treason"]
    for w in sorted(agg):
        lines.append("%s\t%d\t%s" % (w, agg[w][0], REASON))
    open(p, "w", encoding="utf-8").write("\n".join(lines) + "\n")
    return len(agg)


def check(root):
    """(عدد الكلمات الجديدة، رسالة) — الجديد = FAIL بالاسم."""
    allow = load(root)
    if not allow:
        return None, "مفيش %s — مفيش قايمة سماح تتقارن (N/A مش PASS)" % OUT
    agg = scan_tree(root)
    new = sorted(w for w in agg if w not in allow)
    stale = sorted(w for w in allow if w not in agg)
    if new:
        show = " · ".join("%s×%d@%s" % (w, agg[w][0], agg[w][2]) for w in new[:6])
        return False, ("كلمات_جديدة=%d · قايمة=%d · أولها: %s%s"
                       % (len(new), len(allow), show, " …" if len(new) > 6 else ""))
    msg = "كلمات_مقبولة=%d · كلمات_جديدة=0" % len(allow)
    if stale:
        msg += " · متقادمة=%d (%s)" % (len(stale), " · ".join(stale[:4]))
    return True, msg


def selftest():
    """كاناري: القايمة تتولّد من نص أساس، وبعدها نص فيه كلمة جديدة لازم يترفض بالاسم."""
    import tempfile
    base = tempfile.mkdtemp()
    adir = os.path.join(base, ASSETS)
    os.makedirs(adir)
    f = os.path.join(adir, "x.js")

    def put(t):
        open(f, "w", encoding="utf-8").write(t)

    ok = 0
    # ١) نص أساس ⇒ القايمة تتولّد منه
    put("گورکانی اورنگزیب پادشاه")
    n = write(base)
    got, msg = check(base)
    print("  %-22s expect=PASS got=%s words=%d %s" % ("أساس ⇒ قايمة", "PASS" if got else "FAIL", n, "ok" if got else msg))
    ok += 1 if got else 0
    # ٢) كلمة جديدة بـپ مش في القايمة ⇒ FAIL
    put("گورکانی اورنگزیب پادشاه وپکچین")
    got, msg = check(base)
    print("  %-22s expect=FAIL got=%s %s" % ("كلمة جديدة بـپ", "FAIL" if got is False else "PASS", "ok" if got is False else msg))
    ok += 1 if got is False else 0
    # ٣) كلمة جديدة بـچ ⇒ FAIL
    put("گورکانی اورنگزیب پادشاه چچ")
    got, msg = check(base)
    print("  %-22s expect=FAIL got=%s %s" % ("كلمة جديدة بـچ", "FAIL" if got is False else "PASS", "ok" if got is False else msg))
    ok += 1 if got is False else 0
    # ٤) الرجوع للأساس ⇒ PASS تاني (البوابة مش عالقة)
    put("گورکانی اورنگزیب پادشاه")
    got, msg = check(base)
    print("  %-22s expect=PASS got=%s %s" % ("رجوع للأساس", "PASS" if got else "FAIL", "ok" if got else msg))
    ok += 1 if got else 0
    # ٥) قايمة غايبة ⇒ N/A مش PASS
    os.remove(os.path.join(base, OUT))
    got, _m = check(base)
    print("  %-22s expect=N/A  got=%s %s" % ("قايمة غايبة", "N/A" if got is None else "PASS", "ok" if got is None else "WRONG"))
    ok += 1 if got is None else 0
    print("SELFTEST: cases=%d · correct=%d · verdict=%s" % (5, ok, "PASS" if ok == 5 else "FAIL"))
    return 0 if ok == 5 else 1


if __name__ == "__main__":
    a = sys.argv[1:]
    if a and a[0] == "--selftest":
        sys.exit(selftest())
    if not a or a[0] not in ("--write", "--check"):
        print(__doc__)
        sys.exit(2)
    root = a[1] if len(a) > 1 else "."
    if a[0] == "--write":
        print("كلمات=%d · كتبت %s" % (write(root), OUT))
        sys.exit(0)
    ok, msg = check(root)
    print(("PASS" if ok else ("FAIL" if ok is False else "N/A")) + " " + msg)
    sys.exit(0 if ok else 1)
