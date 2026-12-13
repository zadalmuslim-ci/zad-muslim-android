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
import argparse, csv, gc, json, lzma, os, re, resource, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
CODE = re.compile(r'#META#[^\n]*|######OpenITI#|@[A-Z]{2,8}\d+|ms\d+|PageV\d+P\d+|\[\s*ص\s*:\s*\d+\s*\]|ص\s*:\s*\d+|\[\d+\]')
AR = re.compile(r'[\u0621-\u064A\u0671-\u06D3]')
NONAR = re.compile(r'[^\u0621-\u064A\u0671-\u06D3]+')
NEED = 4
ANCHORS = 5

HAMZA = str.maketrans({'أ': 'ا', 'إ': 'ا', 'آ': 'ا', 'ء': '', 'ؤ': 'و', 'ئ': 'ي', 'ى': 'ي'})


def norm(s):
    # حروف فقط بلا مسافات — تطبيع يقارن النص بغض النظر عن تقطيع الكلمات
    return NONAR.sub('', CODE.sub('', s)).translate(HAMZA)

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('root', nargs='?', default='.')
    # 2026-12-13 (تدقيق AI · gate_no_outside_paths): الافتراضي كان /tmp/srcs — مسار بره الشجرة
    # مش موجود في البناء، فالبوابة كانت بترجع «مفيش مصدر» ومرحلة المطابقة ما كانتش بتقيس حاجة.
    # بقى إلزامي: runall.sh لازم يمرر مجلد المصادر الحقيقي، وإلا الخطوة تفشل بصوت عالي.
    ap.add_argument('--max-rss-mb', type=int, default=900,
                    help='سقف الذاكرة — البوابة تفشل لو تعدّاه بدل ما تتقتل بـOOM')
    ap.add_argument('--sources', required=True)
    a = ap.parse_args()
    # fail-closed: مجلد المصادر مش موجود أو فاضي ⇒ صفر حماية ⇒ FAIL (2026-12-13)
    if not os.path.isdir(a.sources):
        print(f'G_SOURCE_ANCHORS: FAIL — مجلد المصادر مش موجود: {a.sources}')
        return 1
    if not [f for f in os.listdir(a.sources) if os.path.isfile(os.path.join(a.sources, f))]:
        print(f'G_SOURCE_ANCHORS: FAIL — مجلد المصادر فاضي: {a.sources}')
        return 1
    D = os.path.join(a.root, 'app/src/main/assets/vol/data/oi_lz')
    rows = list(csv.DictReader(open(os.path.join(a.root, 'tools/SOURCE_RATIOS.tsv'), encoding='utf-8'), delimiter='\t'))
    bad, missing, checked = [], [], 0
    peak = 0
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
        # تخطّي الترويسة: المراسي من أقسام ليها متن حقيقي (٣٠ كلمة عربي على الأقل)
        bodies = [b for b in bodies if len(AR.findall(b)) >= 30] or bodies
        step = max(1, len(bodies) // ANCHORS)
        hits = tested = 0
        for i in range(0, len(bodies), step):
            w = NONAR.sub(' ', bodies[i]).split()[:8]
            if len(w) < 8:
                continue
            tested += 1
            if ''.join(w).translate(HAMZA) in src:
                hits += 1
            if tested >= ANCHORS:
                break
        checked += 1
        if tested and hits < min(NEED, tested):
            bad.append((key, sid, hits, tested))
        del src, bodies                      # امسح المصدر من الذاكرة بعد قياسه
        gc.collect()
        peak = max(peak, resource.getrusage(resource.RUSAGE_SELF).ru_maxrss // 1024)
        if peak > a.max_rss_mb:
            print(f'G_SOURCE_ANCHORS: FAIL — الذاكرة {peak}MB تعدّت السقف {a.max_rss_mb}MB')
            return 1
    peak = max(peak, resource.getrusage(resource.RUSAGE_SELF).ru_maxrss // 1024)
    if checked == 0:
        print('G_SOURCE_ANCHORS: FAIL — صفر كتاب اتقارن: صفر مقارنة مش PASS')
        return 1
    print(f'G_SOURCE_ANCHORS: peak_rss={peak}MB · مقارن {checked} كتاب · مطابق {checked - len(bad)} · غير مطابق {len(bad)} · مصدر غايب {len(missing)}')
    for k, s, h, t in bad:
        print(f'  FAIL: {k} — المصدر {s} · المراسي {h}/{t}')
    if missing:
        print('  مصدر غايب:', ' '.join(missing))
    if bad:
        print('  FAIL — سطر في SOURCE_RATIOS بيقسم على ملف مش بتاع الكتاب')
        return 1
    if missing:
        print('  FAIL — سطر في SOURCE_RATIOS مالوش ملف مصدر ⇒ قياس صفر')
        return 1
    print('  PASS'); return 0

if __name__ == '__main__':
    sys.exit(main())
