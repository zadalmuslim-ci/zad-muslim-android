#!/usr/bin/env python3
# © زاد المسلم · 2026
"""مولّد «حديث اليوم» — يختار أحاديث من الحزمة المشحونة نفسها ويكتبها **حرفيًا** في أصل واحد.

القاعدة الحاكمة: **صفر تعديل في النص الشرعي.** المولّد ده مش بيكتب نص حديث ولا بيصلّح حرف؛
بيقرا `app/src/main/assets/data/had_bukhari.js` و`had_muslim.js`، بينسخ `h[3]` كما هو، وبيكتب
جنبه مرجعه (الكتاب، رقم الكتاب، رقم الباب، رقم الحديث). أي نص في المخرج لازم يتلاقى حرفيًا في
الأصل، وده اللي بيقيسه `DailyHadithContentTest` على الشجرة نفسها.

الدرجة: الحزمة المشحونة **ما بتحملش أحكام المحققين** (انظر `assets/data/HADITH_LICENSE.txt` البند ٣)،
فالمولّد مش بيختلق درجة:
  · «متفق عليه» = النص نفسه موجود حرفيًا في الكتابين المشحونين (البخاري ومسلم) — ده واقع مقيس من الملفين.
  · «صحيح» = الكتاب اللي أخرجه مصنَّف في الصحيح (صحيح البخاري / صحيح مسلم) — تصنيف المصنف للكتاب.
مفيش حالة تالتة في الملف ده، ومفيش درجة من عندنا.

التشغيل:
  python3 tools/gen_daily_hadith.py            # يكتب الأصل ويطبع ملخّص
  python3 tools/gen_daily_hadith.py --check    # يقارن الموجود بالمولَّد ويرجّع ١ لو اختلف
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)
DATA = os.path.join(ROOT, "app", "src", "main", "assets", "data")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "daily_hadith.json")

MIN_CHARS = 70
MAX_CHARS = 240
PER_BOOK = 90


def load(fname):
    """(اسم المتغير، الكائن) من ملف حزمة الحديث: `window.HAD_X={...}`."""
    with open(os.path.join(DATA, fname), encoding="utf-8") as f:
        text = f.read()
    k = text.index("window.HAD_")
    eq = text.index("=", k)
    var = text[k + len("window."):eq]
    obj, _ = json.JSONDecoder().raw_decode(text[eq + 1:])
    return var, obj


def norm(text):
    """تطبيع للمقارنة بس (مش للتخزين): مسافات وتشكيل وعلامات ترقيم."""
    out = []
    for ch in text:
        o = ord(ch)
        if 0x064B <= o <= 0x0652 or o == 0x0670:      # تشكيل
            continue
        if ch in "«»\"'…،؛:.,;!?()[]{}<>-–—":
            continue
        if ch.isspace():
            continue
        out.append(ch)
    return "".join(out)


TERMINATORS = ".»!؟"


def eligible(row):
    """نص كامل، مش مقطوع: الحزمة فيها صفوف بتنتهي بحرف («ح» = تحويل لسند تانٍ)، ودي مش تصلح كارت."""
    if len(row) < 4:
        return False
    text = row[3].strip()
    if not MIN_CHARS <= len(text) <= MAX_CHARS:
        return False
    if text[-1] not in TERMINATORS:
        return False
    if text.startswith("وحدث") or "بهذا الإسناد" in text or "بمثله" in text or "بنحوه" in text:
        return False          # سند تانٍ أو إحالة على حديث قبله — مش حديث كامل يتقرا لوحده
    q1, q2 = text.find("«"), text.rfind("»")
    if q1 < 0 or q2 <= q1:
        return False
    return len(text[q1 + 1:q2]) >= 40


def pick(book, want):
    """اختيار موزّع: أول حديث مقبول في كل باب، وبنمشي على الأبواب بخطوة تساوي كل الأبواب ÷ العدد المطلوب."""
    rows = book["h"]
    by_bab = {}
    for r in rows:
        if not eligible(r):
            continue
        key = (r[1], r[2])
        if key not in by_bab:
            by_bab[key] = r
    keys = sorted(by_bab)
    if not keys:
        return []
    step = max(1, len(keys) // want)
    out = []
    for i in range(0, len(keys), step):
        out.append(by_bab[keys[i]])
        if len(out) >= want:
            break
    return out


def main():
    check = "--check" in sys.argv
    var_b, bukhari = load("had_bukhari.js")
    var_m, muslim = load("had_muslim.js")

    entries = []
    for book, book_title, kit_name in (
        (bukhari, "صحيح البخاري", "البخاري"),
        (muslim, "صحيح مسلم", "مسلم"),
    ):
        kits, babs = book["kits"], book["babs"]
        for r in pick(book, PER_BOOK):
            num, kit, bab, text = r[0], r[1], r[2], r[3]
            grade, kind = "صحيح", "sahih"
            basis = "من «%s» — تصنيف المصنف للكتاب" % book_title
            entries.append({
                "book": kit_name,
                "bookTitle": book_title,
                "kit": kits[kit] if 0 <= kit < len(kits) else "",
                "bab": babs[bab] if 0 <= bab < len(babs) else "",
                "num": num,
                "text": text,
                "grade": grade,
                "gradeKind": kind,
                "gradeBasis": basis,
                "source": "%s · %s · حديث %d" % (book_title,
                                                 kits[kit] if 0 <= kit < len(kits) else "—", num),
            })

    entries.sort(key=lambda e: (e["bookTitle"], e["num"], e["bab"]))
    for i, e in enumerate(entries, 1):
        e["id"] = i
    out = {
        "schema": 1,
        "note": ("حديث اليوم — نصوص منسوخة حرفيًا من حزمة الحديث المشحونة. "
                 "لا حرف مكتوب بالإيد ولا تعديل. الدرجة من تصنيف الكتاب أو من تطابق النص في الصحيحين؛ "
                 "الحزمة المشحونة لا تحمل أحكام المحققين (assets/data/HADITH_LICENSE.txt · البند ٣)."),
        "license": ("المتون: ملك عام. بيانات المشروع: open-hadith-data v0.1.0 — CC BY 4.0 — "
                    "github.com/samt-qa/open-hadith-data. أحكام المحققين غير مشحونة وغير مستخدمة."),
        "entries": entries,
    }
    text = json.dumps(out, ensure_ascii=False, indent=1) + "\n"
    if check:
        cur = open(OUT, encoding="utf-8").read() if os.path.isfile(OUT) else ""
        if cur != text:
            print("DAILY-HADITH: الأصل مختلف عن المولَّد — أعِد التوليد")
            return 1
        print("DAILY-HADITH: مطابق (%d حديثًا)" % len(entries))
        return 0
    with open(OUT, "w", encoding="utf-8") as f:
        f.write(text)
    kinds = {}
    for e in entries:
        kinds[e["gradeKind"]] = kinds.get(e["gradeKind"], 0) + 1
    print("DAILY-HADITH: %d حديثًا · %s · %d بايت" % (len(entries), kinds, len(text.encode("utf-8"))))
    return 0


if __name__ == "__main__":
    sys.exit(main())
