#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة وسوم OpenITI في العناوين: أي عنوان معروض فيه `AUTO`/`CHECK`/`MISS`/`msNNN`/`PageV..`/`###` = فشل.

الرقم (١٢ ديسمبر ٢٠٢٦، الشجرة قبل التنظيف): **١٢٬٣١٨ عنوانًا** في **٥٧ كتابًا** — `olf` لوحده ٨٬٠٧٠.
`CHECK` معناه «محتاج مراجعة» في ترميز OpenITI، وبيظهر للمستخدم كأنه كلام الكتاب. ده عيب عرض مش محتوى.

**العلاج مش هنا:** `tools/strip_title_tokens.py` بيشيل الوسم من العنوان والنص كله يفضل (فرق الحروف
العربية = صفر، مقيس). البوابة بتمنع رجوعه.

  python3 tools/gate_title_tokens.py
  python3 tools/gate_title_tokens.py --canary
"""
import json, lzma, os, re, shutil, sys, tempfile

ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
VOL = os.path.join(ROOT, "app/src/main/assets/vol/data/oi_lz")

TOK = re.compile(r"\b(AUTO|CHECK|MISS)\b")
MS = re.compile(r"\bms\d+\b")
PAGE = re.compile(r"PageV\d+P\d+")
HASH = re.compile(r"###")
CARET_PAIR = re.compile(r"\^([^^]*)\^")   # مزدوجة = ترميز اقتباس آية · المفردة نص عادي


def scan(vol_dir):
    """يرجع (عدد العناوين الموسومة, {كتاب: عدد}, {نوع: عدد}, إجمالي العناوين)."""
    bad, per, kinds, total = 0, {}, {}, 0
    for f in sorted(os.listdir(vol_dir)):
        if not f.endswith(".lzma") or "_idx" in f:
            continue
        key = re.sub(r"\d{2}\.lzma$", "", f)
        raw = lzma.open(os.path.join(vol_dir, f), "rb").read().decode("utf-8", "ignore")
        m = re.search(r'DB\.oi\["[^"]+"\]=', raw)
        try:
            arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
        except Exception:
            continue
        for it in arr:
            if not isinstance(it, list) or not it:
                continue
            t = it[0] or ""
            total += 1
            hit = False
            if CARET_PAIR.search(t):
                kinds["^ مزدوجة"] = kinds.get("^ مزدوجة", 0) + 1
                hit = True
            for rx, name in ((TOK, "AUTO/CHECK/MISS"), (MS, "msNNN"), (PAGE, "Page"), (HASH, "###")):
                if rx.search(t):
                    kinds[name] = kinds.get(name, 0) + 1
                    hit = True
            if hit:
                bad += 1
                per[key] = per.get(key, 0) + 1
    return bad, per, kinds, total


def report(vol_dir, label):
    bad, per, kinds, total = scan(vol_dir)
    print("بوابة وسوم العناوين — %s" % label)
    print("  عناوين: %s · فيها وسم ظاهر: %s · كتب: %d" % (f"{total:,}", f"{bad:,}", len(per)))
    if kinds:
        print("  بالنوع:", dict(kinds))
    for k, n in sorted(per.items(), key=lambda x: -x[1])[:12]:
        print("  OVER %-12s %6d عنوانًا موسومًا" % (k, n))
    if bad:
        print("FAIL: %d عنوانًا بيوصل للمستخدم وفيه وسم OpenITI." % bad)
        return 1
    print("PASS: صفر عنوان موسوم.")
    return 0


def canary():
    bad, per, _k, _t = scan(VOL)
    clean = [f for f in sorted(os.listdir(VOL))
             if f.endswith(".lzma") and "_idx" not in f
             and re.sub(r"\d{2}\.lzma$", "", f) not in per]
    if not clean:
        print("CANARY: مفيش كتاب نضيف — غير مقيس")
        return 2
    src = clean[0]
    tmp = tempfile.mkdtemp(prefix="canary_tok_")
    try:
        dst = os.path.join(tmp, src)
        shutil.copy2(os.path.join(VOL, src), dst)
        raw = lzma.open(dst, "rb").read().decode("utf-8")
        m = re.search(r'DB\.oi\["([^"]+)"\]=', raw)
        arr = json.loads(raw[m.end():].rstrip().rstrip(";"))
        i = next(j for j, it in enumerate(arr) if isinstance(it, list) and (it[0] or "").strip())
        original = arr[i][0]
        arr[i][0] = "CHECK " + original          # الزرع
        with lzma.open(dst, "wb") as fh:
            fh.write((raw[:m.end()] + json.dumps(arr, ensure_ascii=False)).encode("utf-8"))
        rc = report(tmp, "كاناري: وسم مزروع في %s" % src)
        if rc == 0:
            print("CANARY FAIL: البوابة ما شافتش الوسم المزروع")
            return 1
        print("CANARY OK: البوابة فشلت على الوسم المزروع (المطلوب)")
        arr[i][0] = original
        with lzma.open(dst, "wb") as fh:
            fh.write((raw[:m.end()] + json.dumps(arr, ensure_ascii=False)).encode("utf-8"))
        rc2 = report(tmp, "كاناري بعد الإرجاع")
        if rc2 != 0:
            print("CANARY FAIL: البوابة لسه فاشلة بعد الإرجاع")
            return 1
        print("CANARY OK: رجع PASS بعد الإرجاع")
        return 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    if not os.path.isdir(VOL):
        print("NOT MEASURED: مفيش مجلدات")
        return 2
    if "--canary" in sys.argv:
        return canary()
    return report(VOL, "الشجرة")


if __name__ == "__main__":
    sys.exit(main())
