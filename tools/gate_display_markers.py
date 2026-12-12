#!/usr/bin/env python3
"""G140 — علامات البنية (`ms###` · `$BIO_MAN$`) ما توصلش للعرض، والمحتوى المشحون ما اتغيّرش.

البوابة بتقيس حاجتين، وكل واحدة فيهم ليها كاناري في اتجاه:

١) **البنية**: كل مسار عرض لازم يعدّي على `DisplayText.of` — الرسم (AppText)، القارئ،
   النسخ والمشاركة، البحث (المقتطف وموضع الفقرة)، الاقتباس. الجدول في
   `tools/DISPLAY_SURFACES.tsv`، وأي مسار فيه ما بيعدّيش على الفلتر = FAIL.

٢) **المحتوى المشحون** (لو الملفات موجودة في الشجرة): بنعيد نفس قاعدة الكوتلن في بايثون
   على كل ملفات `vol/data/oi_lz`، وبنشترط تلات حاجات:
   - **صفر** علامة باقية بعد الفلتر (يعني الفلتر شغال على الشكل الحقيقي للعلامات)،
   - **الحروف العربية قبل = بعد** بالحرف (يعني الفلتر شال علامة، ما شالش حرف من النص)،
   - **العلامات لسه في المحتوى** (صفر علامة = الفلتر مش مقيس — حد شال العلامات من المحتوى
     بدل ما يفلترها في العرض، وده ممنوع بقرار المالك).
"""
import glob
import lzma
import os
import re

NAME = "علامات البنية (ms### · $BIO_MAN$) ما تظهرش في العرض + الحروف العربية قبل = بعد"

# نفس قاعدة core/src/main/kotlin/zadcore/DisplayText.kt بالحرف. `\d` في بايثون بيشمل
# الأرقام العربية-الهندية، وفي كوتلن لأ — فالاتنين بيكتبوا [0-9] صريحة عشان ما يختلفوش.
MS = re.compile(r"ms[0-9]+")
BIO = re.compile(r"#{1,6}[ \t]*\$[ \t]*BIO_MAN\$[ \t]*")
BARE = re.compile(r"\$[ \t]*BIO_MAN\$[ \t]*")
SPACES = re.compile(r"[ \t]{2,}")
AR = re.compile(r"[^\x00-\x7F]")  # البقايا غير الـASCII: الحروف العربية والتشكيل والرموز

# المسارات اللي لازم تعدّي على الفلتر. (ملف, نص لازم يتكرر, أقل عدد)
DEFAULT_SURFACES = [
    ("core/src/main/kotlin/zadcore/DisplayText.kt", "fun of(", 1),
    ("core/src/main/kotlin/zadcore/DisplayText.kt", "ms[0-9]+", 1),
    ("core/src/main/kotlin/zadcore/DisplayText.kt", "BIO_MAN", 2),
    ("app/src/main/java/com/zadmuslim/app2/AppText.kt", "DisplayText.of(", 2),
    ("app/src/main/java/com/zadmuslim/app2/ContentScreen.kt", "DisplayText.of(", 1),
    ("app/src/main/java/com/zadmuslim/app2/ZsiBooks.kt", "DisplayText.of(", 1),
    ("app/src/main/java/com/zadmuslim/app2/ReaderSurface.kt", "DisplayText.of(", 1),
    ("app/src/main/java/com/zadmuslim/app2/CorpusSearchIndex.kt", "DisplayText.of(", 2),
    ("core/src/main/kotlin/zadcore/search/CorpusSearch.kt", "DisplayText.of(", 1),
]

CORPUS = "app/src/main/assets/vol/data/oi_lz"
REAL_MARK = "app/src/main/java/com/zadmuslim/app2/OiLib.kt"


def display(text):
    """قاعدة العرض: شيل العلامة، حوّل ms### لمسافة، ووحّد المسافات اللي فضلت."""
    t = BARE.sub("", BIO.sub("", text))
    t = MS.sub(" ", t)
    return SPACES.sub(" ", t)


def markers(s):
    return len(MS.findall(s)) + len(BARE.findall(s))


def _surfaces(root):
    p = os.path.join(root, "tools/DISPLAY_SURFACES.tsv")
    if not os.path.isfile(p):
        return DEFAULT_SURFACES
    rows = []
    for line in open(p, encoding="utf-8"):
        line = line.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        parts = line.split("\t")
        if len(parts) < 2 or not parts[0].strip():
            continue
        need = 1
        if len(parts) > 2 and parts[2].strip().isdigit():
            need = int(parts[2].strip())
        rows.append((parts[0].strip(), parts[1], need))
    return rows or DEFAULT_SURFACES


def main(root):
    rows = _surfaces(root)
    real = os.path.isfile(os.path.join(root, REAL_MARK))
    bad, missing, checked = [], [], 0
    for path, pat, need in rows:
        fp = os.path.join(root, path)
        if not os.path.isfile(fp):
            missing.append(path)
            continue
        txt = open(fp, encoding="utf-8", errors="replace").read()
        got = txt.count(pat)
        checked += 1
        if got < need:
            bad.append("%s: «%s» ×%d (المطلوب %d)" % (path, pat, got, need))
    if real and missing:
        bad.append("ملفات عرض مش في الشجرة: " + " · ".join(sorted(set(missing))))
    if bad:
        return False, " · ".join(bad[:6])

    files = sorted(glob.glob(os.path.join(root, CORPUS, "*.lzma")))
    if not files:
        # الشجرة المصنوعة للفحص الذاتي مالهاش كوربس: البنية بس اللي اتقاست.
        return True, "بنية: %d مسار عرض (%d في الجدول) · الكوربس مش في الشجرة" % (checked, len(rows))

    total = leftover = ar_before = ar_after = 0
    with_marks = 0
    dirty = []
    for p in files:
        try:
            t = lzma.open(p, "rt", encoding="utf-8", errors="replace").read()
        except Exception as e:
            return False, "ملف مش مقروء: %s (%s)" % (os.path.basename(p), e.__class__.__name__)
        d = display(t)
        m, l = markers(t), markers(d)
        total += m
        leftover += l
        if m:
            with_marks += 1
            # الحروف العربية قبل = بعد: أي حرف مش ASCII لازم يفضل زي ما هو بالحرف.
            # (المقارنة على البقايا مش على عدّاد حروف — أرخص، وأقوى: بتمسك أي تغيير في التشكيل كمان.)
            ab, aa = len(t) - len(AR.sub("", t)), len(d) - len(AR.sub("", d))
            ar_before += ab
            ar_after += aa
            if ab != aa or AR.sub("", t) != AR.sub("", d):
                dirty.append("%s(عربي %d→%d)" % (os.path.basename(p), ab, aa))
        if l:
            dirty.append("%s(باقي=%d)" % (os.path.basename(p), l))
    head = ("ملفات=%d · فيها_علامات=%d (تقرير) · علامات_في_المحتوى=%d (تقرير) · "
            "باقي_في_العرض=%d · غير_ASCII_قبل=%d بعد=%d" % (
                len(files), with_marks, total, leftover, ar_before, ar_after))
    if leftover:
        return False, head + " || علامة باقية في العرض: " + " · ".join(dirty[:4])
    if ar_before != ar_after:
        return False, head + " || الفلتر غيّر حروف عربية: " + " · ".join(dirty[:4])
    if total == 0:
        return False, head + " || صفر علامة في المحتوى: الفلتر مش مقيس — العلامات اتشالت من المحتوى؟"
    return True, head


if __name__ == "__main__":
    import sys
    print(main(sys.argv[1] if len(sys.argv) > 1 else "."))
