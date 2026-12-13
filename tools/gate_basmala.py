#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""أداة مساعدة (مش بوابة مسجّلة) — بسملة صفحة المصحف: بيانات من الأصل المثبّت، مفيش تاج مستقل، و١١٢ فتحة مغطّاة.

**الرقم اتشال من الراس (قرار main 2026-12-12):** الراس كان بيعلن G136، وG136 مش مسجّلة في GATES —
يعني الملف جسم بوابة اتكتب ومحدش سجّلها، والرقم الميت بيوهم إن فيه بوابة شغالة. الجسم زي ما هو؛
لو حد قرر يسجّلها، التسجيل هو اللي بيدّي الرقم، مش الراس.

قرار المالك 2026-12-12 03:16: البسملة بتترسم من بيانات الصفحة، مش عنصر بتاج mbasmala.
البوابة بتقيس تلاتة:
  ١. ثابت BASMALA في MushafFlow.kt مطابق بايت-بايت لـ assets/basmala.txt المثبّت في Integrity.kt.
  ٢. صفر تاج `mbasmala` في شجرة app/src/main (مفيش عنصر مستقل).
  ٣. كل فتحة سورة (١١٤ − الفاتحة − التوبة = ١١٢) آيتها ١ موجودة في quran_pages.json،
     و`units()` بتضيف وحدة بسملة ليها (الشرط ayah==1 && surah!=1 && surah!=9).
"""
import os, re, json, sys

GID = "G136"
NAME = "بسملة صفحة المصحف"
FAIL = []

DIAC = re.compile(r"[\u0610-\u061A\u064B-\u065F\u0670\u06D6-\u06ED\u0640]")
FULL = "بسم الله الرحمن الرحيم"


def _norm(t):
    t = DIAC.sub("", t)
    for a, b in (("أ", "ا"), ("إ", "ا"), ("آ", "ا"), ("ٱ", "ا"), ("ى", "ي"), ("ة", "ه")):
        t = t.replace(a, b)
    return re.sub(r"\s+", " ", t)


def _full_basmala(t):
    """نص البسملة كامل (بأي رسم) مكتوب في الكود — مش كلمة واحدة كمجسّ."""
    return FULL in _norm(t)



def rd(p):
    with open(p, encoding="utf-8") as f:
        return f.read()


def main(root="."):
    flow = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/MushafFlow.kt")
    asset = os.path.join(root, "app/src/main/assets/basmala.txt")
    pages = os.path.join(root, "app/src/main/assets/quran_pages.json")
    integ = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/Integrity.kt")

    if not os.path.isfile(flow):
        return None, "MushafFlow.kt مش موجود — مش مقيس"
    src = rd(flow)

    # ١. مصدر واحد: مفيش نص بسملة مكتوب في الكود، والقراءة من الأصل المثبّت
    # 2026-12-13 (تدقيق AI): الاستثناء لازم يكون بس لملف **بيقتبس** نص مصدر (زي عنوان باب في
    # فتح الباري)، مش لنص بيتعرض للمستخدم. كل استثناء لازم سبب مكتوب، وإلا البوابة تفشل —
    # نفس قاعدة PATH_EXEMPT.tsv. ملف الاستثناء: tools/BASMALA_EXEMPT.tsv (<file>\t<reason>).
    exempt, exempt_bad = {}, []
    ex_p = os.path.join(root, "tools/BASMALA_EXEMPT.tsv")
    if os.path.isfile(ex_p):
        for line in open(ex_p, encoding="utf-8"):
            if not line.strip() or line.startswith("#"):
                continue
            f_, _, why = line.partition("\t")
            if not why.strip():
                exempt_bad.append(f_.strip())
            exempt[f_.strip()] = why.strip()
    literals = []
    for dp, _, fns in os.walk(os.path.join(root, "app/src/main/java")):
        for fn in fns:
            if fn.endswith(".kt"):
                q = os.path.join(dp, fn)
                rel = os.path.relpath(q, root)
                if rel in exempt:
                    continue
                if _full_basmala(rd(q)):
                    literals.append(rel)
    if exempt_bad:
        FAIL.append("استثناء بسملة بلا سبب: %s" % ", ".join(exempt_bad[:4]))
    if literals:
        FAIL.append("نص بسملة مكتوب في الكود: %s" % ", ".join(literals[:4]))

    m = re.search(r"internal val BASMALA: String\s+get\(\)\s*=\s*Basmala\.text", src)
    if not m:
        FAIL.append("BASMALA مش بيقرا من Basmala.text")

    act = os.path.join(root, "app/src/main/java/com/zadmuslim/app2/MainActivity.kt")
    loads = os.path.isfile(act) and re.search(r"Basmala\.text\s*=\s*txtG\(\"basmala\.txt\"\)", rd(act))
    if not loads:
        FAIL.append("Basmala.text مش بيتحمّل من basmala.txt")

    if not os.path.isfile(asset):
        return None, "assets/basmala.txt مش موجود — مش مقيس"
    a = rd(asset).strip()
    if not a:
        FAIL.append("assets/basmala.txt فاضي")

    # الأصل مثبّت في Integrity.kt
    pinned = os.path.isfile(integ) and '"basmala.txt"' in rd(integ)
    if not pinned:
        FAIL.append("basmala.txt مش مثبّت في Integrity.kt")

    # ٢. صفر تاج mbasmala
    tags = 0
    for dp, _, fns in os.walk(os.path.join(root, "app/src/main")):
        for fn in fns:
            if fn.endswith((".kt", ".xml", ".json", ".js")):
                q = os.path.join(dp, fn)
                try:
                    if "mbasmala" in rd(q):
                        tags += 1
                except Exception:
                    pass
    if tags:
        FAIL.append("تاج mbasmala في %d ملف" % tags)

    # ٣. تغطية ١١٢ فتحة
    if not os.path.isfile(pages):
        return None, "quran_pages.json مش موجود — مش مقيس"
    pg = json.loads(rd(pages))
    need = [s for s in range(2, 115) if s != 9]
    miss = [s for s in need if ("%d:1" % s) not in pg]
    if miss:
        FAIL.append("فتحات بلا آية ١: %d %s" % (len(miss), miss[:8]))

    # شرط الرسم نفسه: units() بتحقن البسملة على ayah==1 لكل سورة غير ١ و٩
    cond = re.search(r"if \(Basmala\.text\.isNotEmpty\(\) && v\.ayah == 1 && v\.surah != 1 && v\.surah != 9\) tokens\.add\(BASMALA\)", src)
    if not cond:
        FAIL.append("شرط حقن البسملة في units() مش موجود أو اتغيّر")

    head = "فتحات=%d · مغطّاة=%d · ناقصة=%d · نص_في_الكود=%d · تاج_مبسملا=%d" % (
        len(need), len(need) - len(miss), len(miss), len(literals), tags)
    if FAIL:
        return False, head + " · " + " · ".join(FAIL)
    return True, head


if __name__ == "__main__":
    ok, msg = main(sys.argv[1] if len(sys.argv) > 1 else ".")
    print("%s %s — %s" % (GID, NAME, msg))
    sys.exit(0 if ok else 1)
