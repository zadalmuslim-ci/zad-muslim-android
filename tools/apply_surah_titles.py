#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""يوصّل عنوان السورة (tools/surah_titles.tsv) بحقل `axis` في الخرائط المشحونة.
التشغيل:  python3 tools/apply_surah_titles.py [--check]
بيقرا:    tools/surah_titles.tsv · app/src/main/assets/surah_maps/surah_map_*.json
بيعدّل:   `axis` بس — العنوان + نطاقه + مرجعه. مفيش أي حقل تاني بيتغيّر.
"""
import json, os, sys

ROOT = os.environ.get('ZAD_ROOT') or os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MAPS = os.path.join(ROOT, 'app/src/main/assets/surah_maps')
TSV = os.path.join(ROOT, 'tools/surah_titles.tsv')


def rows():
    out = {}
    with open(TSV, encoding='utf-8') as f:
        head = f.readline().rstrip('\n').split('\t')
        for line in f:
            if not line.strip():
                continue
            r = dict(zip(head, line.rstrip('\n').split('\t')))
            out[int(r['surah'])] = r
    return out


def main():
    check = '--check' in sys.argv
    t = rows()
    changed = same = missing = 0
    for n in range(1, 115):
        p = os.path.join(MAPS, 'surah_map_%03d.json' % n)
        if not os.path.isfile(p):
            print('MISSING map', p)
            missing += 1
            continue
        m = json.load(open(p, encoding='utf-8'))
        r = t.get(n)
        if not r:
            print('MISSING title for surah', n)
            missing += 1
            continue
        a = int(r['ayah'])
        topic = None
        for b in m.get('blocks', []):
            for tp in b.get('topics', []):
                lo, hi = tp['range']
                if lo <= a <= hi:
                    topic = tp
                    break
            if topic:
                break
        want = {
            'title': r['title'],
            'range': [a, a],
            'src_ayah': a,
            'book': ((topic or {}).get('tafsir') or {}).get('book'),
            'span': ((topic or {}).get('tafsir') or {}).get('span'),
            'source': 'tools/surah_titles.tsv',
        }
        if m.get('axis') == want:
            same += 1
            continue
        if check:
            print('STALE surah %d: axis=%r want=%r' % (n, m.get('axis'), want))
            changed += 1
            continue
        m['axis'] = want
        json.dump(m, open(p, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
        changed += 1
    print('surahs=114 changed=%d already=%d missing=%d mode=%s'
          % (changed, same, missing, 'check' if check else 'write'))
    sys.exit(1 if (missing or (check and changed)) else 0)


if __name__ == '__main__':
    main()
