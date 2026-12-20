#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G_APK_DUP — ممنوع ملف **مشتق** كبير يبقى جوّه الـAPK ومصدره جوّه نفس الـAPK.

العطل اللي ولّد البوابة (2026-12-12، مقاس من أرتفاكت `verify-debug-apk`):
  الـAPK ٣٠٠٬٣٢٠٬٢٥٠ بايت (٢٨٦٫٤١ ميجا) · ٤٦٠٫٤ ميجا مفكوك · **٩٢٪ منه محتوى**:
    assets/vol/data/*  140.9 ميجا (625 .lzma)   ← الكتب
    assets/data/*      133.2 ميجا                ← had_*.js
    assets/oi_search.idx 64.37 ميجا              ← فهرس مبني من نفس النص
    assets/oi_index.js   18.32 ميجا              ← فهرس تاني لنفس النص
    mushaf_pages.pack    42.43 ميجا
    classes*.dex         27.0 ميجا               ← الكود (٦٪)
  يعني التكرار مش في الحزمة (zad_corpus.pack **مش** جوّه الـAPK) — التكرار في **الفهارس**:
  نفس النص موجود مرتين، مرة كمصدر ومرة كفهرس مبني منه.

القاعدة: ملف مشتق حجمه ≥ الحد، ومصدره (vol/data أو data) موجود في نفس الـAPK ⇒ **فشل**،
والرسالة بتقول اسم الملف وحجمه وحجم المصدر. الحد مش سقف محتوى — ده حد «مشتق»،
وبيتطبع في كل تشغيل عشان الرقم ما يبقاش مخفي.

الاستخدام:
    python3 tools/gate_apk_duplication.py app/build/outputs/apk/debug/app-debug.apk
    python3 tools/gate_apk_duplication.py --selftest     # كاناري: يبني APKين ويتأكد إن الاتجاهين شغالين
"""
import argparse
import os
import re
import sys
import tempfile
import zipfile

# ملفات مشتقة من نص موجود في نفس الـAPK. الأسماء صريحة، مش نمط فضفاض.
DERIVED = re.compile(
    r"^assets/(oi_search\.idx|oi_index\.js|[a-z0-9]+_index\.js|[a-z0-9]+_idx\.js|topic_index\.js)$"
)
# المصادر: نص الكتب/الأحاديث المشحون.
SOURCE_PREFIXES = ("assets/vol/data/", "assets/data/")


def scan(apk):
    """يرجّع (كل الملفات [(name,size)], total_uncompressed)."""
    entries = []
    with zipfile.ZipFile(apk) as z:
        for i in z.infolist():
            if i.is_dir():
                continue
            entries.append((i.filename, i.file_size))
    return entries


def groups(entries):
    total = sum(s for _, s in entries)
    content = sum(s for n, s in entries if n.startswith("assets/"))
    code = sum(s for n, s in entries
               if n.startswith(("classes", "res/", "lib/")) or n == "resources.arsc")
    return total, content, code


def consumers(name, tree):
    """مستهلكو ملف مشتق: الملفات اللي بتسمّي اسم الأصل في الكود.

    2026-12-12 (قرار main): المشتق **الضروري** مسموح لو له مستهلك حيّ في الكود — `oi_search.idx`
    فهرس بحث، وبنيانه وقت التشغيل على ٢٩٢ ميجا محتوى = دقايق CPU على تليفون المستخدم في أول فتح.
    شحنه مع المصدر مش تكرار، هو اللي بيخلّي البحث يشتغل في ثانية.
    والقاعدة اللي تمنع الباب الخلفي: مشتق **بلا مستهلك** = وزن بلا فايدة ⇒ FAIL (وكاناري في --selftest).
    """
    base = os.path.basename(name)
    if not base:
        return []
    stem = base.rsplit(".", 1)[0]
    hits = []
    for root, dirs, files in os.walk(tree):
        dirs[:] = [d for d in dirs if d not in (".git", "build", ".gradle")]
        for f in files:
            if not f.endswith((".kt", ".java")):
                continue
            fp = os.path.join(root, f)
            try:
                t = open(fp, encoding="utf-8", errors="replace").read()
            except Exception:
                continue
            if base in t or ("\"" + stem + "\"") in t:
                hits.append(os.path.relpath(fp, tree).replace(os.sep, "/"))
    return hits


def check(apk, max_derived_mb, tree=None):
    entries = scan(apk)
    if not entries:
        return False, ["الـAPK فاضي — مفيش حاجة تتقاس"], {}
    total, content, code = groups(entries)
    src_bytes = sum(s for n, s in entries if n.startswith(SOURCE_PREFIXES))
    src_files = sum(1 for n, _ in entries if n.startswith(SOURCE_PREFIXES))
    limit = max_derived_mb * 1048576
    bad, allowed = [], []
    for n, s in sorted(entries, key=lambda x: -x[1]):
        if not DERIVED.match(n):
            continue
        if s < limit:
            continue
        if src_bytes <= 0:
            continue  # مفيش مصدر جوّه ⇒ مش تكرار، ده المحتوى الوحيد
        used = consumers(n, tree) if tree else []
        if used:
            allowed.append("%s = %.2f ميجا · مستهلكه: %s" % (n, s / 1048576.0, " · ".join(used[:2])))
            continue
        bad.append("%s = %.2f ميجا · المصدر جوّه الـAPK: %d ملف / %.2f ميجا · **بلا مستهلك في الكود**"
                   % (n, s / 1048576.0, src_files, src_bytes / 1048576.0))
    info = {
        "apk_bytes": os.path.getsize(apk),
        "total_mib": total / 1048576.0,
        "content_mib": content / 1048576.0,
        "content_pct": (100.0 * content / total) if total else 0.0,
        "code_mib": code / 1048576.0,
        "derived_limit_mib": max_derived_mb,
        "allowed_derived": allowed,
        "top": [(n, s / 1048576.0) for n, s in sorted(entries, key=lambda x: -x[1])[:8]],
    }
    return (len(bad) == 0), bad, info


def report(apk, max_derived_mb, tree=None):
    ok, bad, info = check(apk, max_derived_mb, tree)
    if not info:
        print("FAIL - " + (bad[0] if bad else "مفيش قياس"))
        return 1
    print("APK=%s" % apk)
    print("APK_BYTES=%d" % info["apk_bytes"])
    print("SIZE total=%.2f MiB · content=%.2f MiB (%.1f%%) · code+res=%.2f MiB"
          % (info["total_mib"], info["content_mib"], info["content_pct"], info["code_mib"]))
    print("DERIVED_LIMIT=%.1f MiB (حد الملف المشتق، مش سقف محتوى)" % info["derived_limit_mib"])
    for n, m in info["top"]:
        print("  %8.2f ميجا  %s" % (m, n))
    for a in info.get("allowed_derived") or []:
        print("ALLOWED_DERIVED %s" % a)
    if bad:
        print("FAIL - %d ملف مشتق بلا مستهلك ومصدره جوّه نفس الـAPK:" % len(bad))
        for b in bad:
            print("  - " + b)
        print("الرسالة: التكرار ده مش محتوى زايد، ده نفس المحتوى محسوب مرتين. "
              "يا الملف المشتق يتولّد وقت التشغيل، يا مصدره يتشال — القرار لصاحب المحتوى.")
        return 1
    print("PASS - مفيش ملف مشتق فوق الحد ومصدره جوّه الـAPK")
    return 0


def selftest():
    """كاناري: APK فيه مصدر + فهرس كبير ⇒ FAIL. وAPK فيه كود بس ⇒ PASS."""
    d = tempfile.mkdtemp()
    big = b"x" * (6 * 1048576)
    with zipfile.ZipFile(os.path.join(d, "dup.apk"), "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("assets/vol/data/oi_lz/a.lzma", big)
        z.writestr("assets/oi_search.idx", big)
        z.writestr("classes.dex", b"y" * 1024)
    with zipfile.ZipFile(os.path.join(d, "clean.apk"), "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("assets/vol/data/oi_lz/a.lzma", big)
        z.writestr("classes.dex", b"y" * 1024)
    # شجرة مصنوعة فيها مستهلك للفهرس
    with_consumer = os.path.join(d, "tree_ok")
    os.makedirs(os.path.join(with_consumer, "app/src/main/java/com/x"), exist_ok=True)
    open(os.path.join(with_consumer, "app/src/main/java/com/x/Idx.kt"), "w", encoding="utf-8").write(
        'package com.x\nobject Idx { val A = "oi_search.idx" }\n')
    # وشجرة بلا مستهلك
    without = os.path.join(d, "tree_bare")
    os.makedirs(os.path.join(without, "app/src/main/java/com/x"), exist_ok=True)
    open(os.path.join(without, "app/src/main/java/com/x/Other.kt"), "w", encoding="utf-8").write(
        'package com.x\nobject Other { val A = "nothing_here.js" }\n')
    rc_dup = report(os.path.join(d, "dup.apk"), 5, without)          # مشتق بلا مستهلك ⇒ FAIL
    rc_clean = report(os.path.join(d, "clean.apk"), 5, without)      # نضيف ⇒ PASS
    rc_used = report(os.path.join(d, "dup.apk"), 5, with_consumer)   # مشتق بمستهلك ⇒ PASS
    if rc_dup == 1 and rc_clean == 0 and rc_used == 0:
        print("SELFTEST OK — بلا مستهلك فشل، النضيف عدّى، وبمستهلك عدّى")
        return 0
    print("SELFTEST FAIL — (dup/no-consumer rc=%d · clean rc=%d · dup/consumer rc=%d)"
          % (rc_dup, rc_clean, rc_used))
    return 1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("apk", nargs="?")
    ap.add_argument("--max-derived-mb", type=float, default=5.0)
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--tree", default=os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    help="جذر الشجرة اللي بيتدوّر فيها على مستهلك الملف المشتق")
    a = ap.parse_args()
    if a.selftest:
        return selftest()
    if not a.apk:
        print("محتاج مسار APK أو --selftest", file=sys.stderr)
        return 2
    return report(a.apk, a.max_derived_mb, a.tree)


if __name__ == "__main__":
    sys.exit(main())
