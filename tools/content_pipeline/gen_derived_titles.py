#!/usr/bin/env python3
"""يسجّل العناوين المولّدة من المتن — `tools/DERIVED_TITLES.tsv`.

ليه: العناوين اللي مش من المؤلف (أرقام صفحات زي «ص: 163]»، أو خانات فاضية) بتتولّد من نص المتن.
الملف ده بيقول للعرض إن العنوان **مولّد** مش مؤلف — فيظهر في الفهرس والتنقّل، ومش يظهر كعنوان
في صفحة القراءة (المستخدم هيفتكره كلام المؤلف).

المصدر: سجل `filltitles` (كل عنوان اتولّد). بيتولّد من الشجرة، مش بيتكتب بالإيد.
"""
import csv, os, sys

STATE = '.pipeline_state'
OUT = 'tools/DERIVED_TITLES.tsv'

def main():
    src = os.path.join(STATE, 'filltitles_log.tsv')
    rows = []
    if os.path.exists(src):
        for ln in open(src, encoding='utf-8'):
            p = ln.rstrip('\n').split('\t')
            if len(p) >= 3:
                rows.append((p[0], p[1], p[2]))
    seen = set(); uniq = []
    for r in rows:
        if r in seen:
            continue
        seen.add(r); uniq.append(r)
    with open(OUT, 'w', encoding='utf-8', newline='') as f:
        w = csv.writer(f, delimiter='\t')
        w.writerow(['book', 'row', 'derivedTitle'])
        w.writerows(uniq)
    print(f'DERIVED_TITLES: {len(uniq)} عنوان مولّد في {len({r[0] for r in uniq})} كتاب')

if __name__ == '__main__':
    main()
