#!/usr/bin/env python3
# © زاد المسلم · 2026
"""بوابة: كل كتاب في الشجرة له اسم معروض.

العدّادات التلاتة اللي لازم يفضلوا متساويين:
  · ملفات `.lzma` في الشجرة (٣٩١)
  · مداخل الحزمة (`CorpusImport.ENTRIES` = ٣٩١) — بوابة `gate_corpus_pin.py --tree`
  · **أسماء الكتب (٣٢٩ كتاب + ٦٢ فهرس)** — البوابة دي

السبب: ١٩ كتابًا (البخاري ٦ · مسلم ٤ · النسائي ٨ · رياض الصالحين ١) دخلوا الشجرة بلا مفتاح في جدول
الأسماء، فكانوا هيظهروا للمستخدم بلا اسم. وأسماء تانية كانت شايلة «— نسخة الشاملة ١٦٨١» من المصدر.

    python3 tools/gate_names_cover.py <tree> [--names app/src/main/assets/v7_names.tsv]
"""
import glob
import os
import subprocess
import sys


def main() -> int:
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    names = 'app/src/main/assets/v7_names.tsv'
    if '--names' in sys.argv:
        names = sys.argv[sys.argv.index('--names') + 1]
    lz = sorted(glob.glob(os.path.join(root, 'app/src/main/assets/vol/data/oi_lz/*.lzma')))
    books = [os.path.basename(p)[:-5] for p in lz if not os.path.basename(p).endswith('_idx.lzma')]
    keys = [os.path.basename(p)[:-5] for p in lz]
    kp = '/tmp/gate_names_keys.txt'
    open(kp, 'w', encoding='utf-8').write('\n'.join(keys) + '\n')
    out = '/tmp/gate_names_out.json'
    r = subprocess.run([sys.executable, os.path.join(root, 'tools/v7_names_to_json.py'),
                        '--names', os.path.join(root, names), '--keys', kp, '--out', out],
                       capture_output=True, text=True)
    if r.returncode != 0:
        print("FAIL: v7_names_to_json.py رجع %d\n%s" % (r.returncode, r.stdout[-800:]))
        return 1
    import json
    got = {b['key'] for b in json.load(open(out, encoding='utf-8'))['books']}
    missing = [b for b in books if b not in got]
    print("BOOKS   %d كتاب في الشجرة · %d لهم اسم · %d بلا اسم" % (len(books), len(books) - len(missing), len(missing)))
    if missing:
        print("FAIL    كتب بلا اسم معروض: " + " · ".join(missing[:20]))
        return 1
    print("PASS    كل كتاب في الشجرة له اسم معروض")
    return 0


if __name__ == '__main__':
    sys.exit(main())
