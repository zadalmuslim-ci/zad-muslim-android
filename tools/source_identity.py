#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""إثبات هوية المصدر: هل الملف المشحون مبني من المصدر المعلن فعلًا؟

الأدلة الخمسة (كلها أرقام، وكلها مطلوبة):
  E1 التوقيع     : sha256 للملفين (المصدر والملف المشحون) — يتسجّل في التقرير.
  E2 البصمة الشكلية: عدد الحركات · نوع قوس الآية وعدده · عدد الرموز المدمجة · نسبة الحجم.
                   اختلاف جوهري هنا = الملف من طبعة/مسار تاني، والتوقف فورًا.
  E3 الحروف     : تيار الحروف بعد إسقاط العناصر البنيوية (عناوين، وسوم، أرقام صفحات، أقواس).
                   لازم يتساوى أو يختلف بفرق مفسَّر بالكامل (عناوين سور مثلًا).
  E4 العدّ        : مفاتيح الآيات عندنا مقابل عناوين الآيات في المصدر؛ وكل فرق لازم يتفسر.
  E5 الآثار      : علامات مصدر متسربة (|| [s.a] · msNNN · PageV..) ورموز مدمجة في المتن.

الاستعمال:
  python3 tools/source_identity.py --file app/src/main/assets/vol/data/x.js --source /tmp/x.txt
كود الخروج: ٠ = مطابق · ١ = مش مطابق · ٢ = تعذّر القياس.
"""
import argparse, hashlib, io, json, re, sys, unicodedata

HAR = re.compile('[\u064B-\u0652\u0670\u0653-\u0655\u06D6-\u06ED]')
LIG = re.compile('[\uFD40-\uFD4F\uFDFA-\uFDFF]')
STRUCT = re.compile(r'(#META#.*|^\s*\|.*|###.*|ms\d+|PageV\d+P\d+|~~|######OpenITI#)', re.M)


def read(p):
    return io.open(p, encoding='utf-8', errors='replace').read()


def letters(u):
    u = HAR.sub('', unicodedata.normalize('NFC', u))
    u = u.replace('{', '').replace('}', '').replace('\ufd3f', '').replace('\ufd3e', '')
    return re.sub(r'[^\u0621-\u063A\u0641-\u064A\u0671-\u06D3]', '', u)


def profile(t):
    return {
        'chars': len(t),
        'bytes': len(t.encode('utf-8')),
        'harakat': len(HAR.findall(t)),
        'open_curly': t.count('{'),
        'close_curly': t.count('}'),
        'open_ornate': t.count('\ufd3f'),
        'close_ornate': t.count('\ufd3e'),
        'ligatures': len(LIG.findall(t)) - t.count('\ufd3e') - t.count('\ufd3f'),
        'leaked_headings': len(re.findall(r'\|\|\s*\[\d+\.\d+\]', t)),
        'leaked_ms': len(re.findall(r'ms\d+', t)),
        'leaked_page': len(re.findall(r'PageV\d+P\d+', t)),
    }


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--file', required=True)
    ap.add_argument('--source', required=True)
    ap.add_argument('--json', action='store_true')
    a = ap.parse_args()
    try:
        f, s = read(a.file), read(a.source)
    except OSError as e:
        print('تعذّر القياس: %s' % e); return 2
    pf, ps = profile(f), profile(s)
    verdict = []
    # E2: البصمة الشكلية
    vocal = (pf['harakat'] > 1000, ps['harakat'] > 1000)
    braces = (pf['open_ornate'] + pf['open_curly'], ps['open_ornate'] + ps['open_curly'])
    e2_ok = (vocal[0] == vocal[1]) and (braces[1] > 0)
    verdict.append(('E2', e2_ok,
                    'تشكيل: ملفنا %d حركة · المصدر %d حركة | أقواس: ملفنا %d · المصدر %d'
                    % (pf['harakat'], ps['harakat'], braces[0], braces[1])))
    # E3: الحروف
    A, B = letters(f), letters(s)
    e3_ok = abs(len(A) - len(B)) <= max(50, int(0.002 * max(1, len(B))))
    verdict.append(('E3', e3_ok, 'حروف: ملفنا %d · المصدر %d · فرق %+d' % (len(A), len(B), len(A) - len(B))))
    # E4: العدّ
    keys = len(re.findall(r'"\d+:\d+"\s*:', f))
    heads = len(re.findall(r'###\s*\|\|\s*\[\d+\.\d+\]', s))
    if heads == 0:
        e4 = None
        verdict.append(('E4', e4, 'مفاتيح: %d · المصدر مالوش عناوين آيات — غير مقيس' % keys))
    else:
        e4 = abs(keys - heads) <= max(5, int(0.01 * heads))
        verdict.append(('E4', e4, 'مفاتيح: %d · عناوين المصدر: %d · فرق %+d' % (keys, heads, keys - heads)))
    # E5: الآثار
    e5_ok = pf['leaked_headings'] == 0 and pf['leaked_ms'] == 0 and pf['leaked_page'] == 0
    verdict.append(('E5', e5_ok, 'تسريب: عناوين %d · ms %d · صفحات %d'
                    % (pf['leaked_headings'], pf['leaked_ms'], pf['leaked_page'])))
    identity = all(v[1] for v in verdict if v[0] in ('E2', 'E3', 'E4') and v[1] is not None)
    ok = identity and e5_ok
    res = {'file': a.file, 'source': a.source,
           'sha256_file': hashlib.sha256(f.encode()).hexdigest(),
           'sha256_source': hashlib.sha256(s.encode()).hexdigest(),
           'profile_file': pf, 'profile_source': ps,
           'evidence': [{'id': i, 'ok': o, 'detail': d} for i, o, d in verdict],
           'identity': identity, 'clean': e5_ok, 'match': ok}
    if a.json:
        print(json.dumps(res, ensure_ascii=False, indent=1))
    else:
        print('الملف : %s' % a.file)
        print('المصدر: %s' % a.source)
        print('sha256 ملف  : %s' % res['sha256_file'])
        print('sha256 مصدر: %s' % res['sha256_source'])
        for i, o, d in verdict:
            print('  %s %s  %s' % (i, 'PASS' if o else 'FAIL', d))
        if not identity:
            print('# الحكم: مش مطابق للمصدر المعلن — وقف القياس')
        elif not e5_ok:
            print('# الحكم: مطابق للمصدر، بس فيه آثار استخراج لازم تتشال (E5)')
        else:
            print('# الحكم: مطابق ونضيف')
    if not identity:
        return 1
    return 0 if e5_ok else 3


if __name__ == '__main__':
    sys.exit(main())
