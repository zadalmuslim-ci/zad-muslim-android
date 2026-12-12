"""يحوّل جدول أسماء الكتب (TSV: مفتاح · اسم_العمل · …) لصيغة `--names` بتاعة باني الفهرس.

السبب: مفاتيح الأسماء بتيجي بصفر بادئ (`tabt01`) ومفاتيح الحزمة بتيجي من غيره (`tabt1`)،
فالمطابقة الحرفية بتربط ٦٦ من ٣١٠. بعد تطبيع الصفر البادئ بتربط ٢٣٥.

الاستخدام: `python3 tools/v7_names_to_json.py --names app/src/main/assets/v7_names.tsv \
            --keys app/src/main/assets/zsi_keys.tsv --out /tmp/names.json`
"""

import argparse
import io
import json
import os
import re
import sys


def norm_key(k):
    """`tabt01` → `tabt1`: يشيل الصفر البادئ من اللاحقة الرقمية بس."""
    m = re.match(r'^(.*?)(0*)(\d+)$', k)
    return (m.group(1) + m.group(3)) if m else k


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--names', required=True, help='جدول الأسماء TSV (مفتاح · اسم_العمل · …)')
    ap.add_argument('--keys', required=True, help='جدول مفاتيح الفهرس (zsi_keys.tsv)')
    ap.add_argument('--out', required=True, help='ملف JSON بصيغة {"books":[{"key","name"}]}')
    a = ap.parse_args()

    keys = []
    for line in io.open(a.keys, encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        keys.append(line.split('\t')[0].strip())
    keyset = set(keys)

    # المطابقة: الاسم الحرفي أولًا، وبعدين تطبيع الصفر البادئ — وبس لو الناتج مفتاح موجود فعلًا.
    # التطبيع الأعمى بيخرّب مفاتيح زي `x0851` (بيحوّلها `x851`).
    names = {}
    for line in io.open(a.names, encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        f = line.rstrip('\n').split('\t')
        if len(f) < 2 or not f[1].strip():
            continue
        k = f[0].strip()
        if k not in keyset:
            k2 = norm_key(k)
            if k2 not in keyset:
                continue
            k = k2
        names[k] = f[1].strip()

    books = [{'key': k, 'name': names[k]} for k in keys if k in names]
    missing = [k for k in keys if k not in names]
    os.makedirs(os.path.dirname(os.path.abspath(a.out)), exist_ok=True)
    io.open(a.out, 'w', encoding='utf-8').write(json.dumps({'books': books}, ensure_ascii=False))
    print('NAMES joined=%d of %d keys' % (len(books), len(keys)))
    if missing:
        print('NAMES missing=' + ' '.join(missing[:40]) + (' …' if len(missing) > 40 else ''))
    return 0 if books else 2


if __name__ == '__main__':
    sys.exit(main())
