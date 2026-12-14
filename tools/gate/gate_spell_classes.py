#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة الصيغ الإملائية القاطعة — تمنع رجوع أي صيغة اتصلحت في ١٤ ديسمبر ٢٠٢٦.

الخلفية: الكوربس كان بيكتب «فى» ٨٠٠٦ مرة مقابل «في» ١٬٠٤١٬٣٠٠، و«الذى» ٨٦٣٤ مقابل «الذي»
١١٤٬٠٤٤، و«إبن» ٣٠٦٣ مقابل «ابن» ١٧٠٬٩٦٩. دي مش إملاء المصدر، دي غلطات كتابة، فاتصلحت
بالأداة الحتمية (مش بالموديل) في ١٦٥ ملف.

قواعد البوابة (زي ما المستخدم أمر):
  ١. كل صيغة من الصيغ اللي اتصلحت لازم تكون **صفر** خارج الاقتباس.
  ٢. الاقتباس ما يتلمسش أبدًا: كل ما بين {} أو ﴿﴾ (قرآن) أو «» (حديث/نقل) يتخطى.
  ٣. كتب الحديث (cat=sunna في oi_books.json) نصّها متلقّى بالكامل ⇒ مستثناة من القاعدة.
  ٤. الصيغة الصحيحة لازم تكون موجودة (مش حذف).
لو الصيغة رجعت في ملف جديد أو بعد دمج، البوابة تحمرّ وتقول الملف والعدد.
"""
import glob
import json
import lzma
import os
import re

NAME = "الصيغ الإملائية القاطعة صفر خارج الاقتباس (١١ صيغة، ١٤ ديسمبر ٢٠٢٦)"
DIRS = ("app/src/main/assets/vol/data/oi_lz",)
BOOKS = "app/src/main/assets/oi_books.json"
RULES = [("فى", "في"), ("الذى", "الذي"), ("التى", "التي"), ("إبن", "ابن"), ("الى", "إلى"),
         ("شئ", "شيء"), ("الاخرة", "الآخرة"), ("الاشياء", "الأشياء"), ("هذة", "هذه"),
         ("مسئلة", "مسألة"), ("الصلوة", "الصلاة")]
PROT = re.compile(r"[{﴿][^}﴾]{0,2000}[}﴾]|«[^»]{0,2000}»")


def _cats(root):
    p = os.path.join(root, BOOKS)
    try:
        books = json.load(open(p, encoding="utf-8")).get("books", [])
    except Exception:
        return {}
    return {(b.get("key") or ""): (b.get("cat") or "") for b in books}


def _cat_of(name, cats):
    for k in sorted(cats, key=len, reverse=True):
        if k and (name == k or name.startswith(k)):
            return cats[k]
    return ""


def run(root):
    files = []
    for d in DIRS:
        files += sorted(glob.glob(os.path.join(root, d, "*.lzma")))
    if not files:
        return None, "مفيش ملفات كتب في الشجرة — مفيش حاجة تتقاس (N/A مش PASS)"
    cats = _cats(root)
    bad = []
    scanned = 0
    seen = set()
    for p in files:
        name = os.path.basename(p)[:-5]
        if _cat_of(name, cats) == "sunna":
            continue
        try:
            text = lzma.decompress(open(p, "rb").read()).decode("utf-8")
        except Exception as e:  # noqa: BLE001
            bad.append("%s غير مقروء: %s" % (name, e))
            continue
        scanned += 1
        seen.update(re.findall(r"[\u0621-\u064a]+", text))
        for w, r in RULES:
            pat = re.compile(r"(?<![\u0621-\u064a])%s(?![\u0621-\u064a])" % re.escape(w))
            hits = 0
            for m in pat.finditer(text):
                line = text[max(0, m.start() - 400):m.start()]
                opens = max(line.rfind("{"), line.rfind("«"), line.rfind("﴿"))
                closes = max(line.rfind("}"), line.rfind("»"), line.rfind("﴾"))
                if opens > closes:
                    continue  # داخل اقتباس — مسموح
                hits += 1
            if hits:
                bad.append("%s: «%s» ×%d" % (name, w, hits))
    missing = [r for w, r in RULES if r not in seen]
    if missing:
        bad.append("الصيغ الصحيحة دي مش موجودة في الشجرة خالص: %s" % "، ".join(missing))
    if bad:
        return False, "صيغ رجعت/ناقصة = %d — %s" % (len(bad), " · ".join(bad[:6]))
    return True, "ملفات مقروءة=%d · الصيغ الـ١١ صفر خارج الاقتباس · كتب الحديث مستثناة" % scanned


def gate_spell_classes(root):
    return run(root)


CANARY = {
    "G-SPELL": ("__files__", [
        ("app/src/main/assets/vol/data/oi_lz/canary_spell01.lzma", None),
    ]),
}
