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
import json
import lzma
import os
import re

NAME = "علامات البنية (ms### · $BIO_MAN$) ما تظهرش في العرض + الحروف العربية قبل = بعد"

# نفس قاعدة core/src/main/kotlin/zadcore/DisplayText.kt بالحرف. `\d` في بايثون بيشمل
# الأرقام العربية-الهندية، وفي كوتلن لأ — فالاتنين بيكتبوا [0-9] صريحة عشان ما يختلفوش.
MS = re.compile(r"ms[0-9]+")
BIO = re.compile(r"#{1,6}[ \t]*\$[ \t]*BIO_MAN\$[ \t]*")
BARE = re.compile(r"\$[ \t]*BIO_MAN\$[ \t]*")
EXTRA = (
    re.compile(r"PageV[0-9]+P[0-9]+"),
    re.compile(r"\ufeff?######OpenITI#"),
    re.compile(r"#*\bENDNOTES\b#*"),
    re.compile(r"-{2,}[ \t]*NO PAGE NO[ \t]*-{2,}"),
    re.compile(r"<\\n>"),
)
BRACES = re.compile(r"\{\{([^{}]{0,80})\}\}")
# محارف غير مرئية: نفس المجموعة اللي في DisplayText.INVISIBLE — بتتشال وقت العرض بس.
INVISIBLE = re.compile("[\u200b-\u200f\u00ad\u2060-\u2064\u202a-\u202e\u2066-\u2069\ufeff]")
RULES = (MS, EXTRA[0], BIO, BARE, *EXTRA[1:])
ASSIGN = re.compile(r'DB\.oi\["[^"\n]+"\]\s*=\s*')
AR = re.compile(r"[\x00-\x7F]")  # البقايا غير الـASCII: الحروف العربية والتشكيل والرموز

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
    if not any(token in text for token in ("ms", "PageV", "$", "OpenITI", "ENDNOTES", "NO PAGE NO", "<", "{{")) \
            and not INVISIBLE.search(text):
        return text
    if INVISIBLE.search(text):
        text = INVISIBLE.sub("", text)
    for rx in RULES:
        original = text
        text = rx.sub(lambda m: " " if m.start() and m.end() < len(original)
                      and original[m.start()-1].isalnum() and original[m.end()].isalnum() else "", original)
    return BRACES.sub(lambda m: m.group(1), text)


def markers(s):
    checks = ((MS, "ms"), (EXTRA[0], "PageV"), (BARE, "$"), (EXTRA[1], "OpenITI"),
              (EXTRA[2], "ENDNOTES"), (EXTRA[3], "NO PAGE NO"), (EXTRA[4], "<"), (BRACES, "{{"))
    return sum(len(rx.findall(s)) for rx, token in checks if token in s)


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

    files = sorted(p for folder in (CORPUS, "app/src/main/assets/data/oi_lz")
                   for p in glob.glob(os.path.join(root, folder, "*.lzma")) if not p.endswith("_idx.lzma"))
    if not files:
        # الشجرة المصنوعة للفحص الذاتي مالهاش كوربس: البنية بس اللي اتقاست.
        return True, "بنية: %d مسار عرض (%d في الجدول) · الكوربس مش في الشجرة" % (checked, len(rows))

    total = leftover = ar_before = ar_after = 0
    inv_before = inv_after = 0
    with_marks = 0
    dirty = []
    for p in files:
        try:
            t = lzma.open(p, "rt", encoding="utf-8", errors="replace").read()
        except Exception as e:
            return False, "ملف مش مقروء: %s (%s)" % (os.path.basename(p), e.__class__.__name__)
        match = ASSIGN.search(t)
        if not match:
            # Non-Oi assignments, for example a direct book, are not this reader's section array.
            continue
        try:
            sections, _ = json.JSONDecoder().raw_decode(t, match.end())
        except ValueError as exc:
            return False, "فشل فك أقسام: %s (%s)" % (os.path.basename(p), exc)
        file_hits = 0
        for i, section in enumerate(sections):
            for field, value in enumerate(section[:2]):
                m = markers(value)
                if not m:
                    continue
                file_hits += m
                d = display(value)
                l = markers(d)
                total += m
                leftover += l
                inv_before += len(INVISIBLE.findall(value))
                inv_after += len(INVISIBLE.findall(d))
                av = AR.sub("", INVISIBLE.sub("", value.replace("\ufeff", "")))
                ad = AR.sub("", INVISIBLE.sub("", d.replace("\ufeff", "")))
                ar_before += len(av)
                ar_after += len(ad)
                if l or av != ad:
                    dirty.append("%s#%d.%d(باقي=%d)" % (os.path.basename(p), i, field, l))
        with_marks += bool(file_hits)
    # 2026-12-13 (طلب main): النطاق مكتوب في السطر نفسه — «ملفات=511» بلا نطاق اتقتبس مرة
    # كـ«٣٤٦ ملف» من عدّ أوسع (assets كلها) لنفس الحاجة. المصدر والعدد في سطر واحد.
    head = ("المصدر=oi_lz · ملفات=%d · فيها_علامات=%d (تقرير) · علامات_في_المحتوى=%d (تقرير) · "
            "باقي_في_العرض=%d · محارف_غير_مرئية_في_المصدر=%d · باقي_منها_في_العرض=%d · "
            "غير_ASCII_قبل=%d بعد=%d" % (
                len(files), with_marks, total, leftover, inv_before, inv_after,
                ar_before, ar_after))
    if inv_after:
        return False, head + " || محارف غير مرئية فضلت في العرض: %d" % inv_after
    if leftover:
        return False, head + " || علامة باقية في العرض: " + " · ".join(dirty[:4])
    if dirty or ar_before != ar_after:
        return False, head + " || الفلتر غيّر حروف عربية: " + " · ".join(dirty[:4])
    if total == 0:
        # 2026-12-13 (قرار main): محتوى بلا أي علامة = الفلتر مش متقاس. على الشجرة المصنوعة
        # (fixture بمحتوى أدنى) ⇒ INCONCLUSIVE. على الشجرة الحقيقية ⇒ FAIL: العلامات اتشالت.
        return (None if os.environ.get("ZAD_SYNTHETIC") == "1" else False), \
            head + " || صفر علامة في المحتوى: الفلتر مش مقيس — العلامات اتشالت من المحتوى؟"
    return True, head


def canary() -> int:
    """كاناري في الاتجاهين: شجرة فيها كل مسارات العرض تعدّي، ومسار بيعدّي من غير الفلتر يحمر."""
    import tempfile
    dt = 'core/src/main/kotlin/zadcore/DisplayText.kt'
    app = 'app/src/main/java/com/zadmuslim/app2/'
    core = 'core/src/main/kotlin/zadcore/search/CorpusSearch.kt'
    base = {
        dt: 'fun of(t: String) = t.replace(Regex("ms[0-9]+"), " ").replace("$BIO_MAN$", "").replace("BIO_MAN", "")\n',
        app + 'AppText.kt': 'a = DisplayText.of(x); b = DisplayText.of(y)\n',
        app + 'ContentScreen.kt': 'a = DisplayText.of(x)\n',
        app + 'ZsiBooks.kt': 'a = DisplayText.of(x)\n',
        app + 'ReaderSurface.kt': 'a = DisplayText.of(x)\n',
        app + 'CorpusSearchIndex.kt': 'a = DisplayText.of(x); b = DisplayText.of(y)\n',
        core: 'a = DisplayText.of(x)\n',
        app + 'OiLib.kt': 'object OiLib {}\n',
    }
    ok = True
    with tempfile.TemporaryDirectory() as d:
        for rel, txt in base.items():
            fp = os.path.join(d, rel)
            os.makedirs(os.path.dirname(fp), exist_ok=True)
            open(fp, 'w', encoding='utf-8').write(txt)
        good, detail = main(d)
        ok = ok and good
        print("CANARY gate_display_markers شجرة نضيفة: %s %s" % ("OK" if good else "FAIL", detail[:90]))
        open(os.path.join(d, app + 'ReaderSurface.kt'), 'w', encoding='utf-8').write('a = rawText\n')
        bad, detail2 = main(d)
        good2 = (bad is False)
        ok = ok and good2
        print("CANARY gate_display_markers عيب مزروع: %s %s" % ("OK — مسك العيب" if good2 else "FAIL — العيب عدّى", detail2[:90]))
    print("CANARY gate_display_markers %s" % ("OK" if ok else "FAIL"))
    return 0 if ok else 1


if __name__ == "__main__":
    import sys
    if "--canary" in sys.argv:
        sys.exit(canary())
    ok, detail = main(sys.argv[1] if len(sys.argv) > 1 else ".")
    print(detail)
    sys.exit(0 if ok else 1)
