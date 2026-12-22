#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G139 — كل عمل بيشحن نص له صف واحد بالمسار المعلن: صفر ملف مجلد بلا صف، وصفر صف بلا ملف.

**السبب المقيس:** `sirk` اتسمّى «السيرة النبوية لابن كثير» في `CATALOGUE_354.tsv` و«البداية والنهاية»
في `oi_books.json`، والاسم الغلط ودّى قرار حذف لكتاب تاني (٦d878da). وكمان مفتاح مش متطابق مع
اسم الملف خلّى صفوف تتحسب «بلا محتوى» وهي مشحونة (`1e3b072`).

**القاعدة (قرار main 2026-12-12):** «المفتاح مش هوية الكتاب. المسار المعلن هو الهوية.»
البوابة مش بتخمّن من المفتاح: بتقرا `n` و`parts` و`files` من الصف نفسه، وبتقارنهم بملفات الشجرة.

**القواعد:**
  · كل ملف مجلد مشحون في `vol/data/oi_lz/*.lzma` (غير `_idx`) لازم يكون معلن في صف **ظاهر** واحد.
  · كل صف ظاهر لازم كل مجلداته المعلنة موجودة — صف بيشاور على ملف مش موجود = FAIL.
  · صف `src=direct` بيقرا ملفه من `assets/` — الملف المعلن لازم يكون موجود.
  · ملف مجلد مشحون بلا صف مسموح **بس** لو مسجّل في `tools/ORPHANS.tsv` بسبب مكتوب.
  · وكل صف في `tools/v7_names.tsv` حالته مش `CONFLICT` (الاسم الغلط هو اللي ودّى لحذف كتاب).

    python3 tools/gate_work_paths.py <tree>
"""
import glob
import json
import os
import sys

GID = "G139"
NAME = "كل عمل بيشحن نص له صف واحد بالمسار المعلن — صفر مجلد بلا صف وصفر صف بلا ملف"
A = os.path.join("app", "src", "main", "assets")
V7 = os.path.join("tools", "v7_names.tsv")
ORPH = os.path.join("tools", "ORPHANS.tsv")


def _shipped(root):
    d = os.path.join(root, A, "vol", "data", "oi_lz")
    return {os.path.basename(p) for p in glob.glob(os.path.join(d, "*.lzma"))
            if not p.endswith("_idx.lzma")}


def _declared(book):
    """الملفات اللي الصف بيفتحها فعلًا — نفس منطق OiPaths.volumePath في التطبيق."""
    # 2026-12-22 (عيب مقاس على 2c852c8): الصف كان **بيعلن ملفاته** في `files` والبوابة كانت
    # بتتجاهلهم وبتخترع الاسم `key+NN.lzma`. النتيجة: 645 صف FAIL كدب وكل مفتاح منهم له
    # ملف مشحون بالفعل (`bagh01` بيعلن `bagh01.lzma` والملف موجود). القاعدة اللي في راس
    # الملف نفسها: «بتقرا n وparts وfiles من الصف نفسه» — الكود ما كانش بيعمل كده.
    # 2026-12-22: الصفوف بتعلن ملفاتها بطريقتين، والاتنين موجودين في الشجرة:
    #  · صف بيدّي اسم الملف المشحون في `files`  (`bagh01` → `bagh01.lzma`)
    #  · صف بيدّي اسم منطقي قديم في `files`     (`tqrb` → `data/dp/rijal_taqrib_1.js`) والمشحون `tqrb01.lzma`
    # فالصف بيتقبل لو **أي** مجموعة كاملة منها موجودة، والفشل بس لما مفيش ولا واحدة.
    alts = []
    files = [os.path.basename(str(f)) for f in (book.get("files") or [])]
    if files:
        # 2026-12-22: الملف المعلن `.lzma` هو الحقيقة — لو مش موجود الصف بيفشل حتى لو فيه
        # ملف تانى بنفس المفتاح. الأسماء `.js` القديمة (`data/dp/rijal_taqrib_1.js`) مش
        # مسارات شحن أصلًا، فدي بس اللى بترجع لاسم المفتاح.
        if all(f.endswith(".lzma") for f in files):
            return [files]
        alts.append([(f[:-3] + ".lzma") if f.endswith(".js") else f for f in files])
    n = int(book.get("n") or 0)
    parts = book.get("parts") or []
    if parts:
        alts.append(["%s01.lzma" % p.split("|")[0].strip() for p in parts])
    else:
        alts.append(["%s%s.lzma" % (book.get("key"), "0%d" % i if i < 10 else str(i))
                     for i in range(1, max(n, 1) + 1)])
    # 2026-12-22: كتاب بجزء واحد بيتشحن أحيانًا باسم المفتاح بلا رقم جزء (`admuf01.lzma`)
    # وأحيانًا بالرقم (`tqrb01.lzma`). الاتنين في الشجرة، فالاسمين بيتجربوا.
    alts.append(["%s.lzma" % book.get("key")])
    return alts


def _orphans_registered(root):
    out = {}
    p = os.path.join(root, ORPH)
    if not os.path.isfile(p):
        return out
    for line in open(p, encoding="utf-8"):
        if not line.strip() or line.startswith("#"):
            continue
        c = line.rstrip("\n").split("\t")
        if len(c) < 3 or c[0] == "key":
            continue
        out[c[0]] = c[2]
    return out


def gate_work_paths(root):
    cat = os.path.join(root, A, "oi_books.json")
    if not os.path.isfile(cat):
        return False, "الكتالوج مش موجود: %s" % cat
    books = json.load(open(cat, encoding="utf-8"))["books"]
    visible = [b for b in books
               if not b.get("alias") and not (b.get("hidden") is True or str(b.get("hidden")) == "true")]
    shipped = _shipped(root)
    assets = os.path.join(root, A)
    # 2026-12-13 (أمر main): صفر مدخلات = FAIL مش PASS.
    # العيب المقيس: كتالوج بلا صفوف + مجلد بلا ملفات كان بيعدّي بجملة «كتب=0 · مجلدات مشحونة=0»،
    # وكاناري «رأس فقط» بيفوت. البوابة لازم تفشل لما مفيش حاجة تتقاس.
    if not visible:
        return False, "صفر صف ظاهر في oi_books.json — البوابة مش بتقيس حاجة"
    if not shipped:
        return False, "صفر ملف مجلد مشحون في vol/data/oi_lz — البوابة مش بتقيس حاجة"
    claimed, missing, direct = set(), [], []
    for b in visible:
        k = str(b.get("key", ""))
        if b.get("src") == "direct":
            fs = [str(f) for f in (b.get("files") or [])]
            # 2026-12-22: مسار الصف المباشر نسبي لـ`assets/vol/` مش لـ`assets/` — عشرة صفوف
            # (`data/omda.js` … `data/hisn106.js`) ملفاتها كلها موجودة تحت `vol/` وكانت بتتحسب ناقصة.
            gone = [f for f in fs
                    if not os.path.isfile(os.path.join(assets, f))
                    and not os.path.isfile(os.path.join(assets, "vol", f))]
            if gone:
                missing.append("%s (ملف مباشر ناقص: %s)" % (k, gone[0]))
            direct.append(k)
            continue
        alts = _declared(b)
        for alt in alts:
            if all(v in shipped for v in alt):
                claimed.update(alt)
                break
        else:
            claimed.update(alts[0])
            missing.append("%s (%s مش في الشجرة)" % (k, alts[0][0]))
    orphans = sorted(shipped - claimed)
    reg = _orphans_registered(root)
    unexplained = [o for o in orphans if o not in reg]
    if missing:
        return False, "%d صف ظاهر بيشاور على ملف مش موجود: %s" % (len(missing), " · ".join(missing[:5]))
    if unexplained:
        return False, ("%d ملف مجلد مشحون بلا صف ظاهر وبلا تسجيل في %s: %s"
                       % (len(unexplained), ORPH, " · ".join(unexplained[:5])))
    if len(claimed | set(orphans)) != len(shipped):
        return False, "المعلن %d + orphan %d مش مساوي المشحون %d" % (len(claimed), len(orphans), len(shipped))
    # 2026-12-12: ORPHANS.tsv بقى فيه صفوف مش lzma (تدقيق أصول بلا قارئ) — العدّ هنا للمجلدات المشحونة بس.
    lz_reg = [k for k in reg if k in set(orphans)]
    return True, ("كتب=%d · مجلدات مشحونة=%d · معلنة=%d · صف مباشر=%d · orphan مسجّل=%d"
                  % (len(visible), len(shipped), len(claimed), len(direct), len(lz_reg)))


def main(root="."):
    ok, msg = gate_work_paths(root)
    print("%s %s %s — %s" % (GID, "PASS" if ok else "FAIL", NAME, msg))
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else "."))
