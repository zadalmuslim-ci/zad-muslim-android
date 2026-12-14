#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G620: قياس كل نسخة تطبيع في الشجرة مقابل `SearchNorm` على بيانات حقيقية.

ليه
---
البوابة `tools/gate_single_norm.py` بتسأل: كل ملف فيه سطر شيل علامات، إيه نوعه؟
`delegate` مسموح لما الملف بينادي `SearchNorm.norm(`، و`other` مسموح لما فيه سبب **مكتوب**.
السبب لازم يبقى مقيس، مش انطباع: «مختلف شوية» مش سبب. الأداة دي بتحسب الفرق بالرقم على
الكوربس المشحون نفسه، فالسبب في `tools/NORM_INVENTORY.tsv` بيتكتب من مخرجها.

اللي بتقيسه
-----------
١. لكل نسخة تطبيع في `app/src/main` و`core/src/main`: على كل كلمة عربية مميّزة في
   `quran.js` + `oi_books.json` + `riyad.js` + `content3.js` + `data/had_bukhari.js` + `data/had_muslim.js`،
   كام كلمة مخرجها زي `SearchNorm.norm` بالحرف، وكام بتختلف، وسبب الاختلاف.
٢. وسم كلمات المصحف (`MaqamWords.norm` مقابل `SearchNorm`): كام كلمة من ٧٧٬٤٢٩ بتلاقي
   وسمها في نص المصحف — بالدالة الحالية وبالدالة الواحدة. الفرق هنا مش تفصيلة: كلمات
   مصحفية كتير مكتوبة في الملف بالإملاء الحديث (الرحمن · العلمين) والرسم العثماني فيه
   ألف خنجرية (ٱلرَّحۡمَٰنِ)، فشيلها هو اللي بيوصّلهم.
٣. عدد كلمات الآيات (`QTools.norm` مقابل `SearchNorm`): كام آية من ٦٢٣٦ بيتغيّر عدد كلماتها.

التشغيل
-------
    python3 tools/norm_parity_measure.py .            # الجدول
    python3 tools/norm_parity_measure.py . --tsv      # نفس الجدول TSV للجرد
"""
import json
import os
import re
import sys
import unicodedata

ARABIC = re.compile(r"[\u0600-\u06FF\u0750-\u077F\u08A0-\u08FF]+")
LETTER = range(0x0621, 0x064B)
CORPUS = ("app/src/main/assets/quran.js", "app/src/main/assets/oi_books.json",
          "app/src/main/assets/riyad.js", "app/src/main/assets/content3.js",
          "app/src/main/assets/data/had_bukhari.js", "app/src/main/assets/data/had_muslim.js")
WS = re.compile("[\\t\\n\\x0b\\x0c\\r \u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000\ufeff]+")

# ---------------------------------------------------------------- نسخة البحث الواحدة
UNIFY = {0x0623: "ا", 0x0625: "ا", 0x0622: "ا", 0x0671: "ا", 0x0649: "ي", 0x0626: "ي",
         0x0624: "و", 0x0629: "ه", 0x06A9: "ك", 0x06AA: "ك", 0x06AB: "ك", 0x06AC: "ك",
         0x06AD: "ك", 0x06AE: "ك", 0x06B0: "ك", 0x06B1: "ك", 0x06B2: "ك", 0x06B3: "ك",
         0x06B4: "ك", 0x06B7: "ك", 0x06B8: "ك", 0x06B9: "ك", 0x06BA: "ن", 0x06BB: "ن",
         0x06BE: "ه", 0x06C1: "ه", 0x06C2: "ه", 0x06C3: "ه", 0x06D0: "ي", 0x06D2: "ي",
         0x06D3: "ي", 0x067E: "ب", 0x0686: "ج", 0x0679: "ت", 0x0688: "د", 0x0691: "ر",
         0x06A4: "ف", 0x06A6: "ف", 0x06A7: "ق", 0x06A8: "ق", 0x06C5: "و", 0x06C6: "و",
         0x06C7: "و", 0x06C8: "و", 0x06C9: "و", 0x06CB: "و"}
LIGATURES = {"\ufefb": "لا", "\ufefc": "لا", "\ufef7": "لا", "\ufef8": "لا",
             "\ufef9": "لا", "\ufefa": "لا", "\ufef5": "لا", "\ufef6": "لا"}


def _mark(t):
    return (0x0610 <= t <= 0x061A or 0x064B <= t <= 0x065F or t == 0x0670
            or 0x06D6 <= t <= 0x06ED or t == 0x0640 or 0x08D3 <= t <= 0x08FF)


def search_norm(s):
    """`SearchNorm.norm` — النسخة الواحدة: NFKC · علامات وتطويل بره · ألف خنجرية ⇒ ألف · توحيد الحروف · حروف 0621..064A."""
    sb = []
    for c in unicodedata.normalize("NFKC", s):
        if c in LIGATURES:
            sb.append(LIGATURES[c])
            continue
        t = ord(c)
        if t == 0x0670:
            sb.append("ا")
            continue
        if _mark(t) or 0x200B <= t <= 0x200F or t == 0x061C or t in (0x00AD, 0xFEFF, 0x034F, 0x180E) \
                or 0x2060 <= t <= 0x2064 or 0xFE00 <= t <= 0xFE0F or 0x202A <= t <= 0x202E \
                or 0x2066 <= t <= 0x2069 or t < 0x20:
            continue
        u = UNIFY.get(t)
        if u:
            sb.append(u)
            continue
        if 0x0621 <= t <= 0x064A or 0x066E <= t <= 0x06D3 or 0x06FA <= t <= 0x06FC or 0x0750 <= t <= 0x077F \
                or 0x08A0 <= t <= 0x08C9:
            sb.append(c)
        else:
            sb.append(" ")
    return " ".join("".join(sb).split())


# ---------------------------------------------------------------- النسخ المحلية (زي ما هي في الشجرة)
def arabic_norm(s):
    """`ArabicNorm.normalize` — زي `SearchNorm` في الحروف والعلامات (بعد توحيد 0670 ⇒ ألف 2026-12-14)،
    وزيادة مقصودة: الأرقام الهندية والفارسية ⇒ لاتينية (عقد الفهرس)."""
    sb = []
    for c in unicodedata.normalize("NFKC", s):
        t = ord(c)
        if t == 0x0670:
            sb.append("ا")
            continue
        if _mark(t) or 0x200B <= t <= 0x200F or t in (0x00AD, 0xFEFF, 0x034F, 0x180E):
            continue
        if 0x0660 <= t <= 0x0669 or 0x06F0 <= t <= 0x06F9:
            sb.append(chr(ord("0") + (t - 0x0660 if t <= 0x0669 else t - 0x06F0)))
            continue
        u = UNIFY.get(t)
        if u:
            sb.append(u)
            continue
        if 0x0621 <= t <= 0x064A or 0x066E <= t <= 0x06D3 or 0x0750 <= t <= 0x077F or 0x08A0 <= t <= 0x08C9:
            sb.append(c)
        else:
            sb.append(" ")
    return " ".join("".join(sb).split())


def gharib(s):
    """`Gharib.norm` — 064B..0652 · 0670 · 0640 · 06D6..06ED · 08D3..08FF بره، وتوحيد بدون NFKC."""
    sb = []
    for c in s:
        t = ord(c)
        if 0x064B <= t <= 0x0652 or t == 0x0670 or t == 0x0640 or 0x06D6 <= t <= 0x06ED or 0x08D3 <= t <= 0x08FF:
            continue
        sb.append(UNIFY.get(t, c))
    return "".join(sb).strip()


def maqam(s):
    """`MaqamWords.norm` = `Gharib.norm` + 0653..065F."""
    return "".join(c for c in gharib(s) if not 0x0653 <= ord(c) <= 0x065F)


def source_book(s):
    """`SourceBook.norm` — 064B..0652 · 0670 · 0640 بره، وحروف/أرقام/مسافة بس."""
    sb = []
    for c in s:
        if "\u064b" <= c <= "\u0652" or c in "\u0670\u0640":
            continue
        if c in "أإآٱ":
            sb.append("ا")
        elif c == "ى":
            sb.append("ي")
        elif c == "ة":
            sb.append("ه")
        elif c.isalnum() or c == " ":
            sb.append(c)
    return " ".join("".join(sb).split())


def q_tools(s):
    """`QTools.norm` — توحيد ٤ حروف وشيل 064B..065F+0670+0640+06D6..06ED، من غير NFKC ولا فلتر حروف."""
    s = s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ٱ", "ا")
    s = s.replace("ة", "ه").replace("ى", "ي")
    return "".join(c for c in s if not (0x064B <= ord(c) <= 0x065F or ord(c) in (0x0670, 0x0640)
                                        or 0x06D6 <= ord(c) <= 0x06ED))


def rijal(s):
    """`Rijal.stripTashkeel` — شيل علامات بس، من غير توحيد حروف (مطابقة أسماء بنمط)."""
    return "".join(c for c in s if not (0x064B <= ord(c) <= 0x065F or ord(c) in (0x0670, 0x0640)
                                        or 0x06D6 <= ord(c) <= 0x06ED))


def asma_key(s):
    """`AsmaOrder.key` — شيل علامات + شيل «ال» (مش «الله»)."""
    k = "".join(c for c in s if not ("\u064b" <= c <= "\u0655" or c in "\u0670\u0640")).strip()
    if len(k) > 2 and k.startswith("ال") and not k.startswith("الله"):
        k = k[2:]
    return k


FOLDS = [
    ("core/src/main/kotlin/zadcore/search/ArabicNorm.kt", "ArabicNorm.normalize", arabic_norm),
    ("app/src/main/java/com/zadmuslim/app2/Gharib.kt", "Gharib.norm", gharib),
    ("app/src/main/java/com/zadmuslim/app2/MaqamWords.kt", "MaqamWords.norm", maqam),
    ("app/src/main/java/com/zadmuslim/app2/SourceBook.kt", "SourceBook.norm", source_book),
    ("core/src/main/kotlin/zadcore/QTools.kt", "QTools.norm", q_tools),
    ("app/src/main/java/com/zadmuslim/app2/Rijal.kt", "Rijal.stripTashkeel", rijal),
    ("core/src/main/kotlin/zadcore/AsmaOrder.kt", "AsmaOrder.key", asma_key),
]


def corpus_words(root):
    seen = set()
    for rel in CORPUS:
        p = os.path.join(root, rel)
        if not os.path.isfile(p):
            continue
        with open(p, encoding="utf-8", errors="ignore") as f:
            for m in ARABIC.finditer(f.read()):
                w = m.group(0)
                if any(ord(c) in LETTER for c in w):
                    seen.add(w)
    return sorted(seen)


def cause(w):
    if "\u0670" in w:
        return "ألف خنجرية 0670"
    if any(0x0653 <= ord(c) <= 0x065F for c in w):
        return "علامات 0653..065F"
    if any(c in w for c in "ؤئ"):
        return "همزة على واو/ياء"
    if any(c in w for c in "أإآٱ"):
        return "أشكال الألف"
    if any(c in w for c in "ىة"):
        return "ى/ة"
    return "تاني"


def main(argv):
    root = argv[1] if len(argv) > 1 else "."
    tsv = "--tsv" in argv
    words = corpus_words(root)
    if not words:
        print("صفر كلمة — الكوربس مش موجود تحت %s" % root)
        return 2
    rows = []
    for path, name, fn in FOLDS:
        same = 0
        causes = {}
        for w in words:
            a, b = fn(w), search_norm(w)
            if a == b:
                same += 1
            else:
                c = cause(w)
                causes[c] = causes.get(c, 0) + 1
        rows.append((path, name, same, len(words) - same, causes))
    if tsv:
        print("path\tfunction\tidentical\tof\tdiffer\tcauses")
        for path, name, same, diff, causes in rows:
            print("%s\t%s\t%d\t%d\t%d\t%s" % (path, name, same, len(words), diff,
                                              " · ".join("%s %d" % (k, v) for k, v in sorted(causes.items(), key=lambda x: -x[1]))))
    else:
        print("كلمات الكوربس المميّزة: %d" % len(words))
        for path, name, same, diff, causes in rows:
            print("%-58s %-22s مطابق %6d/%d · مختلف %5d  %s" % (
                name, path.split("/")[-1], same, len(words), diff,
                " · ".join("%s %d" % (k, v) for k, v in sorted(causes.items(), key=lambda x: -x[1]))))

    # وسم كلمات المصحف: الدالة الحالية مقابل الدالة الواحدة
    qp = os.path.join(root, "app/src/main/assets/quran.js")
    mp = os.path.join(root, "tools/maqam/maqam_words.tsv")
    if os.path.isfile(qp) and os.path.isfile(mp):
        with open(qp, encoding="utf-8", errors="ignore") as f:
            txt = f.read()
        data = json.loads(txt[txt.find("["):txt.rfind("]") + 1])
        verses = {}
        for si, s in enumerate(data, 1):
            for vi, v in enumerate(s["v"], 1):
                verses[(si, vi)] = v
        n = hit_m = hit_s = 0
        for line in open(mp, encoding="utf-8"):
            if line.startswith("#") or not line.strip():
                continue
            c = line.rstrip("\n").split("\t")
            if len(c) < 2:
                continue
            k = c[1].split(":")
            if len(k) < 3:
                continue
            v = verses.get((int(k[0]), int(k[1])))
            if v is None:
                continue
            ws = [x for x in v.split() if x]
            i = int(k[2]) - 1
            if i < 0 or i >= len(ws):
                continue
            n += 1
            hit_m += maqam(ws[i]) == maqam(c[0])
            hit_s += search_norm(ws[i]) == search_norm(c[0])
        print("\nوسم كلمات المصحف على %d صف: MaqamWords.norm %d (%.2f%%) · SearchNorm %d (%.2f%%)" % (
            n, hit_m, 100.0 * hit_m / max(n, 1), hit_s, 100.0 * hit_s / max(n, 1)))

    # عدد كلمات الآيات
    qp = os.path.join(root, "app/src/main/assets/quran.js")
    if os.path.isfile(qp):
        with open(qp, encoding="utf-8", errors="ignore") as f:
            txt = f.read()
        data = json.loads(txt[txt.find("["):txt.rfind("]") + 1])
        vs = [v for s in data for v in s["v"]]
        diff = 0
        for v in vs:
            a = [x for x in WS.split(q_tools(v)) if x]
            b = [x for x in WS.split(search_norm(v)) if x]
            if len(a) != len(b):
                diff += 1
        print("عدد كلمات الآيات: %d آية من %d بيتغيّر عدد كلماتها لو اتحوّلت لـSearchNorm" % (diff, len(vs)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
