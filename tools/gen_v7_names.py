#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gen_v7_names.py — المرجع الواحد لأسماء الكتب: `tools/v7_names.tsv`.

**ليه:** `sirk` كان «السيرة النبوية لابن كثير» في `CATALOGUE_354.tsv` و«البداية والنهاية» في
`oi_books.json` — والاسم الغلط ودّى قرار حذف لكتاب تاني. الجدول ده مرجع واحد:
`name` = الاسم اللي التطبيق بيعرضه (`oi_books.json`) و`name_source=verified`،
واللي ملوش صف في `oi_books` بيتاخد من الكتالوج ويتعلّم `name_source=derived`.
`status` = single (المصدرين متفقين) · variant (نفس الاسم بصيغة/طبعة أطول) · CONFLICT (اسمين مختلفين — لازم حد يقرر).

    python3 tools/gen_v7_names.py [--tree .] [--out tools/v7_names.tsv]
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
    ap.add_argument("--out", default="tools/v7_names.tsv")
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

    # content map — **المسار المعلن هو الهوية، مش المفتاح** (قرار main 2026-12-12).
    # السبب المقيس: المطابقة القديمة (بادئة المفتاح لاسم الملف) ما قدرت تربط مفاتيح
    # زي `data/jazariyya` و`data:تفسير الجلالين…` بملفاتها (`jazariyya.js` · `tafsir_jalalayn.js`)،
    # فطلّعت ٢٩٨ مفتاح `absent` وهي مشحونة. دلوقتي كل صف بيفتح ملفاته المعلنة (n · parts · files)
    # ونفس الحساب اللي في `OiPaths.volumePath` في التطبيق.
    rows = []
    if os.path.isfile(bp):
        rows = [r for r in d.get("books", []) if isinstance(r, dict) and r.get("key")]
    assets = os.path.join(tree, "app/src/main/assets")
    lz_dir = os.path.join(assets, "vol", "data", "oi_lz")
    shipped = ({os.path.basename(p) for p in glob.glob(os.path.join(lz_dir, "*.lzma"))}
               if os.path.isdir(lz_dir) else set())

    def vol_name(k, i):
        return "%s%s.lzma" % (k, "0%d" % i if i < 10 else str(i))

    def declared_files(r):
        """الملفات اللي الصف بيفتحها فعلًا — زي OiPaths.volumePath في التطبيق."""
        k = r["key"]
        n = int(r.get("n") or 0)
        parts = r.get("parts") or []
        if parts:
            return ["%s01.lzma" % p.split("|")[0].strip() for p in parts]
        return [vol_name(k, i) for i in range(1, max(n, 1) + 1)]

    content = {}
    for r in rows:
        k = r["key"]
        if any(v in shipped for v in declared_files(r)):
            content[k] = "tree"
            continue
        for f in (r.get("files") or []):
            f = str(f)
            cands = [f, os.path.join("vol", "data", f)]
            if f.startswith("data/"):
                cands.append(os.path.join("vol", "data", f[5:]))
            if any(os.path.isfile(os.path.join(assets, c)) for c in cands):
                content[k] = "tree"
                break
    # مدخلات الباكات: بنفس المسار المعلن (`data/oi_lz/<key>.lzma`)، مش بتخمين اسم الملف
    sys.path.insert(0, os.path.join(tree, "tools"))
    try:
        from zpk_unpack import Zpk
        entries = set()
        for p in sorted(glob.glob(os.path.join(assets, "*.pack"))):
            try:
                entries |= set(Zpk(p).files)
            except Exception:
                continue
        for r in rows:
            k = r["key"]
            if k in content:
                continue
            for v in declared_files(r):
                if ("data/oi_lz/" + v) in entries or ("data/oi_lz/" + k + ".lzma") in entries:
                    content[k] = "pack"
                    break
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
            if status == "CONFLICT" and c != "absent":
                conflicts.append((k, name, other or ""))
            c = content.get(k, "absent")
            if c == "absent":
                # قاعدة main 2026-12-12: مفتاح مالوش محتوى مشحون مالوش لاسم —
                # جدول الأسماء بيوصف اللي المستخدم هيشوفه.
                stats["absent_dropped"] = stats.get("absent_dropped", 0) + 1
                continue
            stats[status] = stats.get(status, 0) + 1
            fh.write("\t".join([k, name.replace("\t", " "), src, osrc, other.replace("\t", " "),
                                status, c]) + "\n")
    vis = sum(1 for r in rows
              if r["key"] in content and not r.get("alias")
              and not (r.get("hidden") is True or str(r.get("hidden")) == "true"))
    print("WROTE %s · keys_in_sources=%d · بمحتوى=%d (منهم ظاهر في المكتبة=%d) · single=%d · variant=%d · CONFLICT=%d · derived=%d · بلا_محتوى=%d" % (
        out, len(set(books) | set(cat)), len(set(books) | set(cat)) - stats.get("absent_dropped", 0), vis,
        stats["single"], stats["variant"], stats["CONFLICT"], stats["derived"],
        stats.get("absent_dropped", 0)))
    for k, a, b in conflicts[:20]:
        print("  CONFLICT %-12s oi_books=%s | catalogue=%s" % (k, a[:40], b[:40]))


if __name__ == "__main__":
    main()
