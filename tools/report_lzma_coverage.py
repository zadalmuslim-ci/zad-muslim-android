#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""قديم/جديد: قياس بوابة التغطية على ملفات `.lzma` بعد ما بقت بتتفك قبل القياس.

قبل ١٢ ديسمبر ٢٠٢٦ كانت `text_stats` بترجع None لأي ملف فيه بايت صفر في أول ٤ كيلو،
فكل ملفات `.lzma` (٥٥٥) كانت خارج البوابة. السكربت ده بيطبع لكل ملف: القديم (متخطّى) والجديد (كلمات).

  python3 tools/report_lzma_coverage.py [--tsv PATH]
"""
import glob, os, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.environ.get("ZAD_ROOT") or os.path.dirname(HERE)
sys.path.insert(0, HERE)
import pack_update as P

ASSETS = os.path.join(ROOT, "app/src/main/assets")


def old_text_stats(path):
    """السلوك قبل الإصلاح، بالحرف — عشان الجدول يقارن بالقديم الفعلي لا بتقدير."""
    try:
        raw = open(path, "rb").read()
    except OSError:
        return None
    if b"\x00" in raw[:4096]:
        return None
    s = raw.decode("utf-8", "replace")
    if s.count("\ufffd") > max(16, len(s) // 200):
        return None
    return len(s.split())


def main():
    tsv = sys.argv[sys.argv.index("--tsv") + 1] if "--tsv" in sys.argv else "/downloads/verify/lzma_coverage.tsv"
    files = sorted(glob.glob(os.path.join(ASSETS, "vol/data/oi_lz/*.lzma")))
    rows = []
    for f in files:
        o = old_text_stats(f)
        n = P.text_stats(f)
        nw = n[0] if n else None
        rows.append((os.path.basename(f), o, nw, (nw or 0) - (o or 0)))
    with open(tsv, "w", encoding="utf-8") as fh:
        fh.write("file\told_words\tnew_words\tdiff\n")
        for r in rows:
            fh.write("%s\t%s\t%s\t%d\n" % (r[0], "—" if r[1] is None else r[1], "—" if r[2] is None else r[2], r[3]))
    text = [r for r in rows if not r[0].endswith("_idx.lzma")]
    idx = [r for r in rows if r[0].endswith("_idx.lzma")]
    skipped_old = sum(1 for r in rows if r[1] is None)
    measured_new = sum(1 for r in rows if r[2] is not None)
    tot_old = sum(r[1] or 0 for r in rows)
    tot_new = sum(r[2] or 0 for r in rows)
    print("ملفات .lzma: %d (نص %d · فهرس %d)" % (len(rows), len(text), len(idx)))
    print("القديم: متخطّى %d · مقيس %d · مجموع الكلمات %d" % (skipped_old, len(rows) - skipped_old, tot_old))
    print("الجديد: مقيس %d · متخطّى %d · مجموع الكلمات %d" % (measured_new, len(rows) - measured_new, tot_new))
    print("فرق الكلمات المضافة للقياس: %d" % (tot_new - tot_old))
    print("نص فقط: كلمات %d · فهرس: كلمات %d" % (sum(r[2] or 0 for r in text), sum(r[2] or 0 for r in idx)))
    print("\nأول ١٢ صفًا:")
    for r in rows[:12]:
        print("  %-28s قديم=%-8s جديد=%-9s فرق=%d" % (r[0], "متخطّى" if r[1] is None else r[1],
                                                        "متخطّى" if r[2] is None else r[2], r[3]))
    # كاناري: ملف باينري حقيقي لازم يفضل متخطّى
    can = os.path.join(ASSETS, "keys.bin")
    print("\nكاناري (باينري %s): %s" % (os.path.basename(can), P.text_stats(can)))
    print("الجدول الكامل: " + tsv)


if __name__ == "__main__":
    main()
