#!/usr/bin/env python3
# © زاد المسلم · 2026
"""أنواع محتوى غلط في مكانه — رقم لكل نوع، من المكتبة نفسها.

النوع ٢ (متن إحالات صفحات): قسم عنوانه باب ومتنه إحالات `1/ 499`. القاعدة المعلنة:
  عدد الإحالات (نمط `رقم/رقم`) >= 5  و  الحروف اللي بتغطيها الإحالات / طول المتن >= 0.08.
النوع ٣ (عنوان مقطوع): عنوانه آخره حرف جر/عطف أو أداة (في من على إلى عن أن إن بأن ما لا
  بين عند بعد قبل حتى مع أو ثم و ب ل ف) — أو عنوانه واقف عند سقف ٧٠ حرفًا.

الاستخدام: zsi_content_types.py <assets_dir> [--tsv out.tsv]
"""
import json
import lzma
import os
import re
import sys

REF = re.compile(r'\d{1,4}\s*/\s*\d{1,4}')
PARTICLE = set('''في من على إلى عن أن إن بأن ما لا بين عند بعد قبل حتى مع أو ثم و ب ل ف
إلا غير سوى منذ خلال حسب ضد نحو دون سوف قد لقد وهو وهي بن ابن أبو أبي'''.split())
CAP = 70


def read_json(path, marker):
    d = lzma.open(path).read().decode('utf-8', errors='replace')
    m = re.search(marker + r'\["([^"]+)"\]\s*=', d)
    if not m:
        return None, []
    i = d.index('[', m.end())
    j = d.rindex(']')
    return m.group(1), json.loads(d[i:j + 1])


def cl(s):
    return ' '.join(str(s).split())


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    assets = sys.argv[1]
    out_tsv = sys.argv[3] if len(sys.argv) >= 4 and sys.argv[2] == '--tsv' else None
    bases = sorted(f[:-9] for f in os.listdir(assets) if f.endswith('_idx.lzma'))
    series = {b for b in bases if any(o != b and o.startswith(b) for o in bases)}
    rows = []
    for base in bases:
        if base in series:
            continue
        key, vols = read_json(os.path.join(assets, base + '_idx.lzma'), 'DB\\.oiIdx')
        n = toc = part = capped = capped_part = 0
        for vol in vols:
            vid = int(vol.get('id', 0))
            path = os.path.join(assets, '%s%02d.lzma' % (base, vid))
            if not os.path.isfile(path):
                continue
            bk, pairs = read_json(path, 'DB\\.oi')
            for pair in pairs:
                t = pair[0] if len(pair) > 0 else ''
                x = pair[1] if len(pair) > 1 else ''
                n += 1
                body = cl(x)
                refs = REF.findall(body)
                if len(refs) >= 5 and body and sum(len(r) for r in refs) / len(body) >= 0.08:
                    toc += 1
                tt = cl(t)
                last = tt.split()[-1] if tt.split() else ''
                is_part = last in PARTICLE
                if is_part:
                    part += 1
                if len(tt) >= CAP:
                    capped += 1
                    if is_part:
                        capped_part += 1
        rows.append((base, n, toc, part, capped, capped_part))
    rows.sort(key=lambda r: -r[2])
    T = [sum(r[i] for r in rows) for i in range(1, 6)]
    print('SECTIONS %d · BOOKS %d' % (T[0], len(rows)))
    print('TOC-BODY %d قسم متنه إحالات صفحات (%.2f%%) — إحالات>=5 وتغطيتها>=8%% من المتن'
          % (T[1], 100.0 * T[1] / T[0]))
    print('TITLE-PARTICLE %d عنوان آخره حرف جر/أداة (%.2f%%)'
          % (T[2], 100.0 * T[2] / T[0]))
    print('TITLE-CAPPED %d عنوان واقف عند %d حرفًا (%.2f%%) · منهم آخره حرف جر %d'
          % (T[3], CAP, 100.0 * T[3] / T[0], T[4]))
    print('أسوأ ١٠ كتب في نوع «متن إحالات»:')
    for b, n, toc, part, capped, capped_part in rows[:10]:
        print('   %-14s أقسام=%-6d إحالات=%-5d (%.0f%%) · عنوان-مقطوع=%-5d' %
              (b, n, toc, 100.0 * toc / n if n else 0, part))
    if out_tsv:
        with open(out_tsv, 'w', encoding='utf-8') as w:
            w.write('book\tsections\ttoc_body\ttitle_particle\ttitle_capped\ttitle_capped_particle\n')
            for r in rows:
                w.write('\t'.join(str(v) for v in r) + '\n')
    return 0


if __name__ == '__main__':
    sys.exit(main())
