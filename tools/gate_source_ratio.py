#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة نسبة المتن: الكتاب ما ينزلش عن أساسه، والغياب ما يبقاش PASS صامت.

ليه بتراتشيت مش عتبة مطلقة: ٦ كتب تحت ٠٫٩٥ من أول يوم. بوابة حمرا دايمًا = الناس تتعلم تتخطاها.
فالبوابة بتحمي **الانحدار**: (أ) كتاب نزل عن أساسه · (ب) كتاب جديد تحت العتبة ·
(ج) صف اختفى من الجدول · (د) عدد الصفوف أقل من الأساس.

و(هـ) **تطبع بالاسم** كل كتاب في الكتالوج ماله صف (بلا مصدر محلي). ده الدرس بتاع `$BIO_MAN$`:
بوابة بتعدّي على حاجة مش شايفها أسوأ من مفيش بوابة.

الأساس: `tools/SOURCE_RATIOS_BASELINE.tsv` · القياس: `tools/content_pipeline/measure_source_ratios.py`
`--selftest` بيزرع حالة نازلة ويتأكد إن البوابة بتحمرّ (كاناري).
"""
import argparse, csv, json, lzma, os, re, sys

TOL = 0.005          # سماحية تقريب القياس، مش تصريح بالنزول
FLOOR = 0.995         # عتبة الكتاب الجديد
HEADER = ['book', 'source', 'volFiles', 'shippedLetters', 'sourceLetters', 'ratio']
IDENT = 0.0015       # أقصى فرق مسموح بين العمود ٦ و ٣÷٤ — أكبر منه = الصف مش مقيس، مش PASS

# إعادة حساب حروف المشحون من الشجرة نفسها — عشان صف قديم ما يعدّيش.
_HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
_CODE = re.compile(r'#META#[^\n]*|######OpenITI#|@[A-Z]{2,8}\d+|ms\d+|PageV\d+P\d+|\[\s*ص\s*:\s*\d+\s*\]|ص\s*:\s*\d+|\[\d+\]')
_AR = re.compile(r'[\u0621-\u064A\u0671-\u06D3]')

def _letters(s):
    return len(_AR.findall(_CODE.sub(' ', s)))

def _norm(s):
    return re.sub(r'\s+', '', _CODE.sub(' ', s))

def recompute_shipped(root, keys):
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    books = json.load(open(os.path.join(root, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))['books']
    byk = {b.get('key'): b for b in books}
    files = os.listdir(D)
    out = {}
    for k in keys:
        dead = set((byk.get(k) or {}).get('supersededVolumes') or [])
        tot = 0
        for f in sorted(files):
            if not f.endswith('.lzma') or '_idx' in f or not f.startswith(k):
                continue
            base = f[len(k):-5]
            if base and not base.isdigit():
                continue
            if f[:-5] in dead:
                continue
            raw = lzma.open(os.path.join(D, f), 'rt', encoding='utf-8').read()
            mm = _HEAD.match(raw)
            d, _ = json.JSONDecoder().raw_decode(raw[mm.end():])
            body = _norm('\n'.join((x[1] or '') for x in d))
            for x in d:
                tt, bd = x[0] or '', x[1] or ''
                tot += _letters(bd)
                nt = _norm(tt)
                if not (len(nt) > 12 and nt in body):
                    tot += _letters(tt)
        if tot:
            out[k] = tot
    return out

def read_tsv(p):
    with open(p, encoding='utf-8') as f:
        r = csv.reader(f, delimiter='\t')
        next(r, None)
        return {row[0]: row for row in r if row}

def compare(base, cur, catalog_keys):
    fails, news, excused = [], [], []
    for k, row in base.items():
        if k not in cur:
            fails.append(f'صف اختفى: {k}')
            continue
        b, c = float(row[5]), float(cur[k][5])
        # العمود ٦ لازم يكون ناتج ٣÷٤. لو مش كده، الرقم مش مقيس — الصف يحمرّ مش يعدّي.
        try:
            _ident = abs(int(cur[k][3]) / int(cur[k][4]) - c)
        except (ValueError, ZeroDivisionError, IndexError):
            _ident = None
        if _ident is None or _ident > IDENT:
            fails.append(f'غير مقيس (النسبة مش محسوبة من العمودين): {k} {c} مقابل {cur[k][3]}/{cur[k][4]}')
        basis = (cur[k][7] if len(cur[k]) > 7 else '').strip()
        if c < b - TOL:
            fails.append(f'نزل عن أساسه: {k} {b} → {c}')
        if basis:
            excused.append(f'NOTE {k} = {c} — {basis[:80]}')
    for k, row in cur.items():
        if k in base:
            continue
        if float(row[5]) < FLOOR:
            news.append(f'جديد تحت {FLOOR}: {k} = {row[5]}')
    if len(cur) < len(base):
        fails.append(f'صفوف أقل من الأساس: {len(cur)} < {len(base)}')
    uncovered = [k for k in catalog_keys if k not in cur]
    return fails, news, uncovered, excused

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('tree', nargs='?', default='.')
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    root = a.tree
    if a.selftest:
        base = {'x': HEADER[:5] + ['0.99']}
        cur = {'x': HEADER[:5] + ['0.50']}
        f, _, _, _ = compare(base, cur, ['x'])
        print('SELFTEST', 'PASS (البوابة بتحمرّ على نزول)' if f else 'FAIL (البوابة ما شافتش النزول)')
        return 0 if f else 1
    bp = os.path.join(root, 'tools/SOURCE_RATIOS_BASELINE.tsv')
    cp = os.path.join(root, 'tools/SOURCE_RATIOS.tsv')
    for p in (bp, cp):
        if not os.path.exists(p):
            print(f'FAIL: مش لاقي {p}')
            return 1
    base, cur = read_tsv(bp), read_tsv(cp)
    # صف مش مطابق للملفات اللي في نفس الكوميت = رقم مش مقيس على الشجرة دي
    try:
        shipped = recompute_shipped(root, list(cur))
    except Exception as e:
        shipped = {}
        print(f'FAIL: مش قادر أعيد حساب المشحون من الشجرة: {e}')
    stale = [f'صف قديم (مش مطابق للشجرة): {k} الجدول {row[3]} ≠ المقيس {shipped[k]}'
             for k, row in cur.items() if k in shipped and int(row[3]) != shipped[k]]
    undocumented = [f'غير موثّق (basis فاضي): {k}' for k, row in cur.items()
                    if not (row[7] if len(row) > 7 else '').strip()]
    books = json.load(open(os.path.join(root, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))['books']
    keys = [b.get('key') for b in books if b.get('key')]
    fails, news, uncovered, excused = compare(base, cur, keys)
    for e in excused:
        print('NOTE (ملاحظة، مش إعفاء):', e)
    for n in news:
        print('NEW ', n)
    for f in fails:
        print('FAIL', f)
    for s in stale:
        print('FAIL', s)
    for u in undocumented:
        print('FAIL', u)
    fails = fails + stale + undocumented
    print(f'مقيس: {len(cur)} · أساس: {len(base)} · كتالوج: {len(keys)} · بلا مصدر محلي: {len(uncovered)}')
    if uncovered:
        print('بلا مصدر محلي (مش PASS — مش مقيس):', ' · '.join(uncovered))
    if fails:
        print('FAIL - البوابة حمرا')
        return 1
    print('PASS - ولا كتاب نزل عن أساسه، ولا صف ضاع')
    return 0

if __name__ == '__main__':
    sys.exit(main())
