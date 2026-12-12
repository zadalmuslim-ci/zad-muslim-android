#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_v7_names.py — المرجع الواحد لأسماء الكتب: `tools/WORK_NAMES.tsv`.

**ليه:** `sirk` كان «السيرة النبوية لابن كثير» في `CATALOGUE_354.tsv` و«البداية والنهاية» في
`oi_books.json` — والاسم الغلط ودّى قرار حذف لكتاب تاني. الجدول ده مرجع واحد:
`name` = الاسم اللي التطبيق بيعرضه (`oi_books.json`) و`name_source=verified`،
واللي ملوش صف في `oi_books` بيتاخد من الكتالوج ويتعلّم `name_source=derived`.
`status` = single (المصدرين متفقين) · variant (نفس الاسم بصيغة/طبعة أطول) · CONFLICT (اسمين مختلفين — لازم حد يقرر).

    python3 tools/gen_v7_names.py [--tree .] [--out tools/WORK_NAMES.tsv]
"""
import argparse
import glob
import json
import os
import re
import sys

STRIP = re.compile(r"[\u064B-\u0652]")
TAIL = re.compile(r"\s*[—–-]\s*(نسخة|طبعة).*$")


STOP = {"في", "من", "على", "عن", "الى", "إلى", "بن", "ابن", "ابنه", "صلى", "الله", "عليه", "وسلم", "ت", "هـ"}


def stems(text):
    """جذوع تقريبية: نشيل «ال» و«ب» و«ل» و«ك» من أول الكلمة ونرمي كلمات الربط."""
    out = set()
    for t in text.split():
        for _ in range(2):
            t = re.sub(r"^(?:وال|بال|كال|فال|ال|ب|ل|ك|و)", "", t)
        if len(t) >= 3 and t not in STOP:
            out.add(t)
    return out


def norm(s):
    s = STRIP.sub("", s or "")
    s = TAIL.sub("", s)
    s = re.sub(r"\(.*?\)", "", s)
    s = re.sub(r"[^\u0621-\u064A0-9A-Za-z]+", " ", s)
    return " ".join(s.split()).strip()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--out", default="tools/WORK_NAMES.tsv")
    a = ap.parse_args()
    tree = os.path.abspath(a.tree)

    books, cat = {}, {}
    bp = os.path.join(tree, "app/src/main/assets/oi_books.json")
    if os.path.isfile(bp):
        d = json.load(open(bp, encoding="utf-8"))

        def walk(o):
            if isinstance(o, dict):
                if "key" in o and "name" in o:
                    books.setdefault(o["key"], o["name"])
                for v in o.values():
                    walk(v)
            elif isinstance(o, list):
                for v in o:
                    walk(v)
        walk(d)
    cp = os.path.join(tree, "tools/CATALOGUE_354.tsv")
    if os.path.isfile(cp):
        for line in open(cp, encoding="utf-8"):
            if not line.strip() or line.startswith("#") or line.startswith("id\t"):
                continue
            p = line.split("\t")
            if len(p) >= 2:
                cat.setdefault(p[0].strip(), p[1].strip())

    # content map
    known = sorted(set(books) | set(cat), key=len, reverse=True)

    def key_of(base):
        stem = re.sub(r"\.(lzma|js|json)$", "", base)
        stem = re.sub(r"_idx$", "", stem)
        for k in known:
            if stem == k or stem.startswith(k):
                return k
        return None

    content = {}
    for p in glob.glob(os.path.join(tree, "app/src/main/assets/vol/data/**/*"), recursive=True):
        k = key_of(os.path.basename(p))
        if k:
            content[k] = "tree"
    sys.path.insert(0, os.path.join(tree, "tools"))
    try:
        from zpk_unpack import Zpk
        for p in sorted(glob.glob(os.path.join(tree, "app/src/main/assets/*.pack"))):
            try:
                for name in Zpk(p).files:
                    k = key_of(os.path.basename(name))
                    if k:
                        content.setdefault(k, "pack")
            except Exception:
                continue
    except Exception:
        pass

    # قرارات الأسماء (ملف بيانات مقروء، مش كود): بتغلب على المقارنة الميكانيكية
    decisions = {}
    dp = os.path.join(tree, "tools/name_decisions.tsv")
    if os.path.isfile(dp):
        for line in open(dp, encoding="utf-8"):
            if not line.strip() or line.startswith("#"):
                continue
            c = line.rstrip("\n").split("\t")
            if len(c) >= 3:
                decisions[c[0]] = (c[1], c[2])

    out = os.path.join(tree, a.out)
    stats = {"single": 0, "variant": 0, "CONFLICT": 0, "derived": 0}
    conflicts = []
    with open(out, "w", encoding="utf-8") as fh:
        fh.write("# key\tname\tname_source\tvariant_source\tvariant\tstatus\tcontent\n")
        fh.write("# مولَّد بـtools/gen_v7_names.py — المرجع الواحد للأسماء. متعدّلش بالإيد.\n")
        fh.write("# name = الاسم اللي التطبيق بيعرضه (oi_books.json = verified) · derived = من الكتالوج بس\n")
        fh.write("# status: single=المصدرين متفقين · variant=نفس الاسم بصيغة أطول · CONFLICT=اسمين مختلفين (لازم قرار)\n")
        for k in sorted(set(books) | set(cat)):
            # 2026-12-12 (قرار main): مفتاح `content = absent` ميتحطش في جدول الأسماء أصلًا.
            # مفتاح مالوش محتوى مشحون مالوش لاسم يبقى صح أو غلط — وجوده بيخلق «تعارض» وهمي
            # (x032: oi_books=الجواهر الحسان · الكتالوج=الكشف والبيان، والنص مش في الشجرة).
            # نفس صنف bk11001: مفتاح لكتاب مش في الشجرة بيتلخبط مع مفتاح موجود. الحذف هنا مش
            # تخفيف بوابة — دي قاعدة: الاسم بيتحاسب على نص مشحون. غياب المحتوى يخرجه من الجدول،
            # و`gate_names_cover.py` هي اللي بتحرس إن كل كتاب مشحون له اسم (٣٢٩/٣٢٩).
            if content.get(k, "absent") == "absent":
                stats["absent_skipped"] = stats.get("absent_skipped", 0) + 1
                continue
            n_b, n_c = books.get(k), cat.get(k)
            if n_b and n_c:
                name, src, other, osrc = n_b, "verified", n_c, "CATALOGUE_354.tsv"
                a1, b1 = norm(n_b), norm(n_c)
                ta, tb = stems(a1), stems(b1)
                if a1 == b1:
                    status = "single"
                elif a1 and b1 and (a1 in b1 or b1 in a1 or ta <= tb or tb <= ta):
                    status = "variant"
                else:
                    status = "CONFLICT"
            elif n_b:
                name, src, other, osrc, status = n_b, "verified", "", "", "single"
            else:
                name, src, other, osrc, status = n_c, "derived", "", "", "derived"
                stats["derived"] += 1
            if k in decisions:
                name, cls = decisions[k]
                status = "variant" if cls in ("same_text", "same_book_diff_edition") else "CONFLICT"
            if status == "CONFLICT":
                conflicts.append((k, name, other or ""))
            stats[status] = stats.get(status, 0) + 1
            fh.write("\t".join([k, name.replace("\t", " "), src, osrc, other.replace("\t", " "),
                                status, content.get(k, "absent")]) + "\n")
    print("WROTE %s · keys=%d · single=%d · variant=%d · CONFLICT=%d · derived=%d · absent_skipped=%d" % (
        out, len(set(books) | set(cat)) - stats.get("absent_skipped", 0), stats["single"], stats["variant"],
        stats["CONFLICT"], stats["derived"], stats.get("absent_skipped", 0)))
    for k, a, b in conflicts[:20]:
        print("  CONFLICT %-12s oi_books=%s | catalogue=%s" % (k, a[:40], b[:40]))


if __name__ == "__main__":
    main()
