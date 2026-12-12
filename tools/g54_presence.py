#!/usr/bin/env python3
"""بديل قياس «ماركر الكتب جوّه الباك» اللي G54 محتاجاه: الحضور من مانيفست الشحن مش من الملفات السايبة.

الفرق الجوهري: الباكات v3 مقفولة AES-GCM بمفتاح الشهادة. أي بوابة بتحاول تفكّها من غير المفتاح
هتقرا صفر محتوى وتعلن آلاف الكتب «غير متاحة» وهي مشحونة فعلًا. القياس الصح: مانيفست الباكات
(ZPKMANIFEST2 / MANIFEST_ALL.tsv) + الملفات السايبة.

الاستخدام: g54_presence.py CATALOGUE.json MANIFEST.tsv [LOOSE_DIR]
يطبع: كتب · سليم · ميت · غير_متاح_بسبب · غير_متاح_بلا_سبب
ويفشل (exit 2) لو فيه صف واحد بلا سبب مكتوب.
"""
import json, os, re, sys, collections

def manifest_paths(p):
    allp = set(); packs = collections.defaultdict(set)
    for line in open(p, encoding='utf-8'):
        if line.startswith('#') or not line.strip(): continue
        c = line.rstrip('\n').split('\t')
        if len(c) >= 2: allp.add(c[1]); packs[c[0]].add(c[1])
    return allp, packs

def main():
    cat, man = sys.argv[1], sys.argv[2]
    loose_dir = sys.argv[3] if len(sys.argv) > 3 else ''
    dec_path = sys.argv[4] if len(sys.argv) > 4 else ''
    decisions = {}
    if dec_path and os.path.isfile(dec_path):
        import csv as _csv
        for r in _csv.DictReader(open(dec_path, encoding='utf-8'), delimiter='\t'):
            decisions[r['key']] = (r.get('reason') or '').strip()
    books = json.load(open(cat, encoding='utf-8'))
    books = books['books'] if isinstance(books, dict) else books
    allp, packs = manifest_paths(man)
    loose = set()
    if loose_dir and os.path.isdir(loose_dir):
        # 2026-12-12: الملفات السايبة كلها في `vol/data/oi_lz/`، والمسار اللي بيتبعت هو `vol/data`،
        # فـ`os.listdir` كان بيرجّع مجلد واحد ومايلاقيش ولا `.lzma` ⇒ مجموعة `loose` فاضية **دايمًا**،
        # وفرع «ملف سايب ⇒ سليم» (والكاناري ٣) كان مش بيتنفّذ. ١٤ كتاب في الشجرة اتقال عنهم «غير متاح».
        # بنبص جوّه `oi_lz` الأول؛ و`assets` بيفضل مشتق من نفس المسار الصح لصفوف `direct`.
        d = os.path.join(loose_dir, 'oi_lz')
        if not os.path.isdir(d):
            d = loose_dir
        loose = {f[:-5] for f in os.listdir(d) if f.endswith('.lzma')}
    # جذر الأصول: صفوف src=direct ملفاتها مشحونة سايبة في assets/ أو assets/vol/، مش في الباكات.
    # قبل كده البوابة كانت بتدوّر عليها في المانيفست بس، فكانت تعلنها ناقصة وهي موجودة على القرص.
    assets = os.path.dirname(os.path.dirname(loose_dir)) if loose_dir else ''
    ok, dead, miss, noreason = check(books, allp, loose, decisions, assets)
    print('كتب=%d سليم=%d ميت=%d غير_متاح_بسبب=%d غير_متاح_بلا_سبب=%d'
          % (len(books), ok, dead, miss, len(noreason)))
    if noreason:
        print('بلا_سبب:', '، '.join(noreason[:20]))
        return 2
    return 0

def _on_disk(fs, assets):
    """ملف مشحون سايب: assets/<f> أو assets/vol/<f>. ملف مذكور ومش موجود ⇒ مش حاضر."""
    if not assets:
        return False
    def one(f):
        if os.path.isfile(os.path.join(assets, f)) or os.path.isfile(os.path.join(assets, 'vol', f)):
            return True
        if f.startswith('data/'):
            r = f[5:]
            return os.path.isfile(os.path.join(assets, r)) or os.path.isfile(os.path.join(assets, 'vol', r))
        return False
    return all(one(f) for f in fs)


def _present(b, allp, loose, assets=''):
    k = b.get('key', '?')
    if b.get('src') == 'direct':
        fs = b.get('files') or []
        return bool(fs) and (all(f in allp for f in fs) or _on_disk(fs, assets))
    # 2026-12-11: صف غير direct بس عنده files مشحونة على القرص (زي hisn → hisn106.js في جذر assets)
    # كان بيتحسب «مش موجود» لأن الفرع ده مكانش بيبص على files خالص. الحضور من القرص حضور.
    fs = b.get('files') or []
    if fs and _on_disk(fs, assets):
        return True
    return (k in loose
            or any(re.fullmatch(re.escape(k) + r'\d{2}', x) for x in loose)
            or any('/oi_lz/%s' % k in p for p in allp)
            or any(re.search(r'/oi_lz/%s\d{2}\.lzma$' % re.escape(k), p) for p in allp))


def check(books, allp, loose, decisions, assets=''):
    ok = dead = miss = 0; noreason = []
    by = {b.get('key'): b for b in books}
    for b in books:
        k = b.get('key', '?')
        al = b.get('alias')
        if al and int(b.get('n') or 0) <= 1 and al in by and _present(by[al], allp, loose, assets):
            ok += 1; continue
        if b.get('src') == 'direct':
            fs = b.get('files') or []
            present = bool(fs) and (all(f in allp for f in fs) or _on_disk(fs, assets))
        else:
            present = (k in loose
                       or any(re.fullmatch(re.escape(k) + r'\d{2}', x) for x in loose)
                       or any('/oi_lz/%s' % k in p for p in allp)
                       or any(re.search(r'/oi_lz/%s\d{2}\.lzma$' % re.escape(k), p) for p in allp))
        if present: ok += 1; continue
        if b.get('flag') == 'dead': dead += 1; continue
        if (b.get('reason') or '').strip() or decisions.get(k): miss += 1
        else: noreason.append(k)
    return ok, dead, miss, noreason


def selftest():
    """كاناري: صف غير متاح بلا سبب لازم يوقّع الفحص. وصف بسبب مكتوب لازم يعدّي."""
    books = [{'key': 'x_present', 'src': 'direct', 'files': ['data/a.js']},
             {'key': 'x_gone', 'src': 'oi', 'n': 1}]
    allp = {'data/a.js'}
    ok, dead, miss, nr = check(books, allp, set(), {})
    c1 = (ok == 1 and miss == 0 and nr == ['x_gone'])
    print('كاناري ١ (بلا سبب ⇒ فشل):', 'اتمسك' if c1 else 'ضاع', '|', ok, dead, miss, nr)
    ok, dead, miss, nr = check(books, allp, set(), {'x_gone': 'missing_file_no_record'})
    c2 = (ok == 1 and miss == 1 and not nr)
    print('كاناري ٢ (سبب مكتوب ⇒ يعدّي):', 'سليم' if c2 else 'غلط', '|', ok, dead, miss, nr)
    books3 = [{'key': 'x_loose', 'src': 'oi', 'n': 1}]
    ok, dead, miss, nr = check(books3, set(), {'x_loose'}, {})
    c3 = (ok == 1 and not nr)
    print('كاناري ٣ (ملف سايب ⇒ سليم):', 'سليم' if c3 else 'غلط', '|', ok, dead, miss, nr)
    print('النتيجة:', 'PASS' if (c1 and c2 and c3) else 'FAIL')
    return 0 if (c1 and c2 and c3) else 1


if __name__ == '__main__':
    if len(sys.argv) > 1 and sys.argv[1] == '--selftest':
        sys.exit(selftest())
    sys.exit(main())
