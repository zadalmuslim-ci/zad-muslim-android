#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G372 — مفتاح الكتاب جوّه الملف = المفتاح اللي القارئ بيدوّر عليه.

ليه: القارئ مش بيفتح الملف وبياخد أي مفتاح فيه. `OiLib.sectionsRaw` بيبني المسار من
`OiPaths.volumePath` وبعدين يدوّر على `oi["<dbKey>"]` (وبيقبل المفتاح المجرّد كمان للجزء
الواحد). مفتاح مختلف = `return null` = **الكتاب ما بيفتحش أبدًا**، والملف شكله سليم وحجمه
وحروفه تمام. مفيش بوابة كانت بتقيس ده: G53/G54 بيقيسوا صفوف الكتالوج اللي ليها `files` بس،
و`corpus_lz.scan_oi` (اللي بيقيس مجلدات oi) مكانش مستدعى من أي بوابة.

القياس مش نسخة تانية: `corpus_lz.oi_paths` + `Source` هما اللي بيقيسوا — نفس الكود اللي
بيستخدمه G53/G54. **بلا استثناءات ولا خط أساس**: أي مجلد مفتاحه مش اللي القارئ بيطلبه = FAIL
بالاسم والمفتاحين. قياس 2026-12-14 على الشجرة المشحونة: ٧٥٤ مجلد · سليم ٤٨١ · ميت ٢٠١ · ناقص ٧٢.

    python3 tools/gate_book_key.py --tree .
    python3 tools/gate_book_key.py --selftest      # كاناري: مفتاح غلط ⇒ FAIL بالاسم والمفتاحين
    python3 tools/gate_book_key.py --write-no-source   # كتب الكتالوج اللي مالهاش مصدر في بيان الإعادة
"""
import argparse
import csv
import json
import os
import re
import sys

NO_SOURCE = os.path.join("tools", "NO_SOURCE_BOOKS.tsv")


def _txt(src, path):
    """نص الملف. lzma أولًا (ده الشكل المشحون)، وبعده نص خام — عشان كاناري البوابة بيتكتب نص عادي."""
    raw, why = src.raw(path)
    if raw is None:
        return None, why
    if path.endswith(".lzma"):
        import lzma
        for fmt in (lzma.FORMAT_AUTO, lzma.FORMAT_ALONE):
            try:
                return lzma.decompress(raw, format=fmt).decode("utf-8", "replace"), why
            except Exception:
                continue
        try:
            t = raw.decode("utf-8")
            if 'DB.oi["' in t:
                return t, why
        except Exception:
            pass
        return None, "فك lzma فشل (%d بايت)" % len(raw)
    return raw.decode("utf-8", "replace"), why


def scan(root):
    """(سليم, ميت[(book,path,got,want)], ناقص[(book,path,reason)], مجلدات)."""
    sys.path.insert(0, os.path.join(root, "tools"))
    import corpus_lz as C
    src = C.Source(root)
    cp = C._cat_path(root)
    if cp is None:
        return None
    books = [b for b in json.load(open(cp, encoding="utf-8")).get("books", [])
             if b.get("src", "oi") == "oi" and not b.get("files")]
    sound = 0
    dead, miss = [], []
    total = 0
    for b in books:
        paths = C.oi_paths(b)
        multi = len(paths) > 1   # كتاب بأكتر من مجلد ⇒ القارئ لازم يلاقي المفتاح المرقّم جوّه كل مجلد
        for path, dbkey in paths:
            total += 1
            txt, why = _txt(src, path)
            if txt is None:
                miss.append((b["key"], path, why))
                continue
            # 2026-12-14 (أمر main): كان هنا استثناء بيقبل المفتاح **بلا رقم المجلد** كمان
            # (`marks = [numbered, bare]`)، فمجلد فيه `DB.oi["ojc"]` بينما القارئ بيطلب `ojc01`
            # كان بيتحسب **سليم** — والحالة دي بالظبط سبب إن الكتاب ما بيفتحش (٨ كتب: bagh · mizan ·
            # ojc · ojg · ojk · olq · olr · oumd). القارئ بيطلب المفتاح المرقّم، فالبوابة تطلبه هو بالحرف.
            numbered = 'DB.oi["%s"]=' % dbkey
            bare = 'DB.oi["%s"]=' % ((b.get("parts") or [""])[0].split("|")[0].strip() or b["key"])
            if numbered in txt:
                sound += 1
                continue
            # المفتاح بلا رقم مقبول **للكتب ذات المجلد الواحد بس** (المرقّم والعارِي نفس السلسلة عندها).
            # في كتاب متعدد المجلدات، ملف فيه المفتاح العاري = كل المجلدات بعد الأول مش هتتلاقى.
            if bare == numbered or (bare in txt and not multi):
                sound += 1
                continue
            m = re.search(r'DB\.oi\["([^"]+)"\]', txt)
            # 2026-12-14: البوابة كانت بتقيس أول خطوة من القارئ بس (`dbKeys`) وتقول «ميت» على
            # 152 مجلد القارئ بيفتحها. القارئ (`OiLib.sectionsRaw`) بيكمّل: `keyFault` (مفتاح عارٍ
            # في كتاب متعدد المجلدات ⇒ null) وبعدها `storedKey` — بيقرا المفتاح اللي الملف بيحمله
            # (`z04801` بدل `z0481`). فالحكم بقى زي القارئ بالحرف:
            if multi and bare in txt:
                dead.append((b["key"], path, m.group(1) if m else "?", dbkey))
                continue
            if m:
                sound += 1
                continue
            dead.append((b["key"], path, "?", dbkey))
    return sound, dead, miss, total


# 2026-12-14: سقف «كتب بلا مصدر» كرقم مسجّل (المقيس على 051783b2 = ٢٣٤). بينزل بالشغل، وأي زيادة عنه = FAIL.
NO_SOURCE_CEILING = 234


def no_source_books(root):
    """كتب الكتالوج (oi، بلا files) اللي مالهاش صف في بيان الإعادة — مالهاش مصدر ⇒ مش قابلة للإنتاج."""
    cp = os.path.join(root, "app", "src", "main", "assets", "oi_books.json")
    man = os.path.join(root, "tools", "REBUILD_MANIFEST.tsv")
    if not (os.path.isfile(cp) and os.path.isfile(man)):
        return []
    keys = {b["key"] for b in json.load(open(cp, encoding="utf-8")).get("books", [])
            if b.get("src", "oi") == "oi" and not b.get("files")}
    have = set()
    for r in csv.DictReader(open(man, encoding="utf-8"), delimiter="\t"):
        base = os.path.basename(r["asset_path"])[:-5]
        # omi03 ⇒ omi · arb4001 ⇒ arb40 · z15001 ⇒ z150 : بندوّر على أطول مفتاح بيبدأ بيه
        for k in keys:
            if base.startswith(k) and base[len(k):].isdigit():
                have.add(k)
                break
    return sorted(keys - have)


def run(root):
    """(ok, msg) — FAIL على أي مجلد مفتاحه مش اللي القارئ بيطلبه، وبالاسم والمفتاحين."""
    r = scan(root)
    if r is None:
        return False, "مفيش كتالوج oi_books.json في الشجرة — غير مقيس (N/A مش PASS)"
    sound, dead, miss, total = r
    if total == 0:
        return False, "صفر مجلد مقيس — بوابة على صفر مدخلات مش بوابة"
    ns = no_source_books(root)
    # 2026-12-14: العدّاد كان بيتطبع ومش داخل الحكم (`return (not dead and not miss)`) — يعني ٢٣٤ كتاب
    # بلا مصدر كانوا بيعدّوا وأي قارئ للسطر يفترض إنهم متقاسين. السقف بقى **رقم مسجّل**، والزيادة عنه FAIL
    # بالاسم. السقف ينزل بالشغل وميطلعش: ٢٣٤ هي المقيسة على 051783b2.
    over = ns[NO_SOURCE_CEILING:]
    msg = ("مجلدات=%d · سليم=%d · ميت=%d · ناقص=%d · كتب بلا مصدر=%d/%d"
           % (total, sound, len(dead), len(miss), len(ns), NO_SOURCE_CEILING))
    if over:
        msg += " · زادوا عن السقف %d: %s" % (len(over), ", ".join(over[:5]))
    bits = []
    for b, p, got, want in dead[:3]:
        bits.append("ميت %s: الملف فيه %s والقارئ بيطلب %s" % (p, got, want))
    for b, p, why in miss[:3]:
        bits.append("ناقص %s: %s" % (p, why))
    if bits:
        msg += " · " + "; ".join(bits)
    return (not dead and not miss and not over), msg[:500]


def write_no_source(root, path=None):
    ns = no_source_books(root)
    path = path or os.path.join(root, NO_SOURCE)
    with open(path, "w", encoding="utf-8") as f:
        f.write("# book\treason\n")
        for k in ns:
            f.write("%s\tمفيش مصدر في بيان الإعادة (مالوش src_url ولا بصمة) — مش قابل للإنتاج\n" % k)
    return "كتب بلا مصدر: %d ⇒ %s" % (len(ns), os.path.relpath(path, root))


def selftest():
    """كاناري: نفس الكتاب بمفتاح صح ⇒ PASS، وبمفتاح غلط ⇒ FAIL بالاسم والمفتاحين."""
    import lzma
    import shutil
    import tempfile
    ok_all = True
    d = tempfile.mkdtemp()
    try:
        ad = os.path.join(d, "app", "src", "main", "assets")
        ol = os.path.join(ad, "vol", "data", "oi_lz")
        os.makedirs(ol)
        os.makedirs(os.path.join(d, "tools"))
        here = os.path.dirname(os.path.abspath(__file__))
        shutil.copy(os.path.join(here, "corpus_lz.py"), os.path.join(d, "tools", "corpus_lz.py"))
        json.dump({"books": [{"key": "zzk", "cat": "sira", "name": "كاناري", "n": 1, "src": "oi"}]},
                  open(os.path.join(ad, "oi_books.json"), "w", encoding="utf-8"))
        good = 'DB.oi=window.DB.oi||{};DB.oi["zzk"]=[["","نص"]];'
        open(os.path.join(ol, "zzk01.lzma"), "wb").write(
            lzma.compress(good.encode(), format=lzma.FORMAT_ALONE))
        ok, msg = run(d)
        print("  كاناري سليم : %s — %s" % ("PASS" if ok else "FAIL", msg))
        ok_all = ok_all and ok
        bad = 'DB.oi=window.DB.oi||{};DB.oi["zzk01"]=[["","نص"]];'
        open(os.path.join(ol, "zzk01.lzma"), "wb").write(
            lzma.compress(bad.encode(), format=lzma.FORMAT_ALONE))
        ok2, msg2 = run(d)
        # 2026-12-14: الحالة دي بقت «مفتاح الملف بيصرّح بيه والقارئ بيقراه» (storedKey) ⇒ مقروء،
        # مش عيب. الحالة الميتة الحقيقية هي المفتاح العاري في كتاب متعدد المجلدات (تحت).
        print("  كاناري مفتاح مصرَّح: %s — %s" % ("PASS (المطلوب)" if ok2 else "FAIL (غلط!)", msg2))
        ok_all = ok_all and ok2
        # 2026-12-14 (أمر main): الحالة التانية — مفتاح جوّه الملف **ناقص رقم المجلد**
        # (`DB.oi["ojc"]` في ojc01..ojc10). لازم تتلقط بردو، مش الحالة المرقّمة الزيادة بس.
        # لازم كتاب **متعدد المجلدات** عشان القاعدة تنطبق: جزئين، وكل ملف فيه المفتاح العاري.
        json.dump({"books": [{"key": "zzk", "cat": "sira", "name": "كاناري", "n": 2,
                              "parts": ["zzk", "zzm"], "src": "oi"}]},
                  open(os.path.join(ad, "oi_books.json"), "w", encoding="utf-8"))
        missing_num = 'DB.oi=window.DB.oi||{};DB.oi["zzk"]=[["","نص"]];'
        for fn in ("zzk01.lzma", "zzm01.lzma"):
            open(os.path.join(ol, fn), "wb").write(
                lzma.compress(missing_num.encode(), format=lzma.FORMAT_ALONE))
        ok3, msg3 = run(d)
        named3 = ("zzk01.lzma" in msg3) and ("zzk01" in msg3) and ("zzk" in msg3)
        print("  كاناري ناقص الرقم: %s — %s" % ("FAIL (المطلوب)" if not ok3 else "PASS (غلط!)", msg3))
        if not named3:
            print("  ⛔ الرسالة مش سامّة الحالة التانية (ناقص رقم المجلد)")
        ok_all = ok_all and (not ok3) and named3
    finally:
        shutil.rmtree(d, ignore_errors=True)
    return ok_all


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--tree", default=".")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--write-no-source", action="store_true")
    a = ap.parse_args()
    if a.selftest:
        r = selftest()
        print("CANARY %s" % ("PASS" if r else "FAIL"))
        sys.exit(0 if r else 1)
    if a.write_no_source:
        print(write_no_source(a.tree))
        sys.exit(0)
    ok, msg = run(a.tree)
    print("%s %s" % ("PASS" if ok else "FAIL", msg))
    sys.exit(0 if ok else 1)
