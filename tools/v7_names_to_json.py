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


def strip_tens_zero(k):
    """`bk1101` → `bk1101` · `bk11001` → `bk1101`: يشيل صفر العشرات في الآخر (المرحلة الوسطى)."""
    m = re.match(r'^(.*?\d)0(\d)$', k)
    return (m.group(1) + m.group(2)) if m else k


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

    # 2026-12-12: فضاءين مفاتيح مش واحد. الشجرة فيها `bk11001` والجدول فيه `bk1101` — يعني الفرق
    # **صفر جوّه الرقم**، مش صفر بادئ. فبنوسّع مفاتيح الشجرة بتلات أشكال (حرفي · بلا صفر العشرات ·
    # بلا أصفار اللاحقة) وبنطابق مفتاح الجدول عليهم بنفس الترتيب. الحرفي بيكسب دايمًا.
    index = {}
    for k in keys:
        for cand in (k, strip_tens_zero(k), norm_key(k)):
            if cand and cand not in index:
                index[cand] = k
    keyset = set(index)

    # الاسم المعروض هو العمود الرابع (`الاسم_المعروض`) لما يكون موجود — العمود التاني (`اسم_العمل`)
    # فيه اسم العمل من المصدر، وفيه شوائب زي «— نسخة الشاملة ١٦٨١» بتظهر للمستخدم.
    names = {}
    for line in io.open(a.names, encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        f = line.rstrip('\n').split('\t')
        if len(f) < 2:
            continue
        raw_key = f[0].strip()
        if raw_key == 'key':
            continue
        label = (f[3].strip() if len(f) > 3 and f[3].strip() else f[1].strip())
        if not label:
            continue
        k = None
        for cand in (raw_key, strip_tens_zero(raw_key), norm_key(raw_key)):
            if cand in index:
                k = index[cand]
                break
        if k is None:
            continue
        names[k] = label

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
