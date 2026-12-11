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
        loose = {f[:-5] for f in os.listdir(loose_dir) if f.endswith('.lzma')}
    ok = dead = miss = 0; noreason = []
    for b in books:
        k = b.get('key', '?')
        if b.get('src') == 'direct':
            fs = b.get('files') or []
            present = bool(fs) and all(f in allp for f in fs)
        else:
            present = (k in loose
                       or any(re.fullmatch(re.escape(k) + r'\d{2}', x) for x in loose)
                       or any('/oi_lz/%s' % k in p for p in allp)
                       or any(re.search(r'/oi_lz/%s\d{2}\.lzma$' % re.escape(k), p) for p in allp))
        if present: ok += 1; continue
        if b.get('flag') == 'dead': dead += 1; continue
        if (b.get('reason') or '').strip() or decisions.get(k): miss += 1
        else: noreason.append(k)
    print('كتب=%d سليم=%d ميت=%d غير_متاح_بسبب=%d غير_متاح_بلا_سبب=%d'
          % (len(books), ok, dead, miss, len(noreason)))
    if noreason:
        print('بلا_سبب:', '، '.join(noreason[:20]))
        return 2
    return 0

if __name__ == '__main__':
    sys.exit(main())
