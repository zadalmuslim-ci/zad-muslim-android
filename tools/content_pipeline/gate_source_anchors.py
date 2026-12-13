#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة مطابقة المصدر: السطر في `SOURCE_RATIOS.tsv` لازم يقسم على الملف اللي **النص طابقه**.

ليه: نسبة على ملف تاني = رقم بايظ (حصل: ojx بدا ناقص ١٠٫٥٪ على مقام فيه #META#، وكل كتاب
بدا ناقص ٣٫٤٪ بسبب اللاتيني، وola متقاس على إصدار تاني). القياس هنا مش حسبة — **وجود نص**:
بناخد ٥ مراسي (أول ٨ كلمات من متن ٥ أقسام موزّعة) وندوّر عليها في المصدر.

المرساة بتتحسب موجودة لو تسلسل كلماتها موجود في المصدر بعد شيل الأجهزة.
أقل من ٤ من ٥ ⇒ FAIL باسم الكتاب والمرساة الغايبة.

Usage: gate_source_match.py [ROOT] [--sources DIR]
"""
import argparse, csv, json, lzma, os, re, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
CODE = re.compile(r'#META#[^\n]*|######OpenITI#|@[A-Z]{2,8}\d+|ms\d+|PageV\d+P\d+|\[\s*ص\s*:\s*\d+\s*\]|ص\s*:\s*\d+|\[\d+\]')
AR = re.compile(r'[\u0621-\u064A\u0671-\u06D3]')
NEED = 4
ANCHORS = 5

def norm(s):
    return ' ' + ' '.join(AR.findall(CODE.sub(' ', s))) + ' '

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root', nargs='?', default='.')
    # 2026-12-13 (تدقيق AI · gate_no_outside_paths): الافتراضي كان /tmp/srcs — مسار بره الشجرة
    # مش موجود في البناء، فالبوابة كانت بترجع «مفيش مصدر» ومرحلة المطابقة ما كانتش بتقيس حاجة.
    # بقى إلزامي: runall.sh لازم يمرر مجلد المصادر الحقيقي، وإلا الخطوة تفشل بصوت عالي.
    ap.add_argument('--sources', required=True)
    a = ap.parse_args()
    D = os.path.join(a.root, 'app/src/main/assets/vol/data/oi_lz')
    rows = list(csv.DictReader(open(os.path.join(a.root, 'tools/SOURCE_RATIOS.tsv'), encoding='utf-8'), delimiter='\t'))
    bad, missing, checked = [], [], 0
    for r in rows:
        key = r['book']; sid = r['source']
        sp = os.path.join(a.sources, sid + '.txt')
        if not os.path.exists(sp):
            missing.append(key); continue
        src = norm(open(sp, 'rb').read().decode('utf-8-sig', 'replace'))
        bodies = []
        for f in sorted(os.listdir(D)):
            if not f.endswith('.lzma') or '_idx' in f or not f.startswith(key):
                continue
            b = f[len(key):-5]
            if b and not b.isdigit():
                continue
            raw = lzma.open(os.path.join(D, f), 'rt', encoding='utf-8').read()
            m = HEAD.match(raw)
            d, _ = json.JSONDecoder().raw_decode(raw[m.end():])
            bodies += [x[1] or '' for x in d]
        if not bodies:
            continue
        step = max(1, len(bodies) // ANCHORS)
        hits = tested = 0
        for i in range(0, len(bodies), step):
            w = AR.findall(bodies[i])
            if len(w) < 8:
                continue
            tested += 1
            if (' ' + ' '.join(w[:8]) + ' ') in src:
                hits += 1
            if tested >= ANCHORS:
                break
        checked += 1
        if tested and hits < min(NEED, tested):
            bad.append((key, sid, hits, tested))
    print(f'G_SOURCE_ANCHORS: مقارن {checked} كتاب · مطابق {checked - len(bad)} · غير مطابق {len(bad)} · مصدر غايب {len(missing)}')
    for k, s, h, t in bad:
        print(f'  FAIL: {k} — المصدر {s} · المراسي {h}/{t}')
    if missing:
        print('  مصدر غايب:', ' '.join(missing))
    if bad:
        print('  FAIL — سطر في SOURCE_RATIOS بيقسم على ملف مش بتاع الكتاب')
        return 1
    print('  PASS'); return 0

if __name__ == '__main__':
    sys.exit(main())
