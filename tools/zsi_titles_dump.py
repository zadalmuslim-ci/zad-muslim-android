#!/usr/bin/env python3
"""titles.tsv — book / section_id / title من فهارس المكتبة (<key>_idx.lzma).

section_id = ترقيم القسم داخل مجلده، بنفس اللي محرك البحث بيرجعه:
مفتاح الكتاب في البحث هو مفتاح الpayload بتاع ملف المتن (DB.oi["..."])،
والرقم هو ترتيب القسم في ملفه (من صفر). لو مفيش ملف متن، المفتاح = أساس الفهرس + رقم المجلد.

الاستخدام: zsi_titles_dump.py <assets_dir> <out.tsv>
"""
import json
import lzma
import os
import re
import sys


def read_idx(path):
    d = lzma.open(path).read().decode('utf-8', errors='replace')
    m = re.search(r'DB\.oiIdx\["([^"]+)"\]\s*=\s*', d)
    if not m:
        return None, []
    i = d.index('[', m.end())
    j = d.rindex(']')
    return m.group(1), json.loads(d[i:j + 1])


def body_key(path):
    with lzma.open(path) as fh:
        head = fh.read(400).decode('utf-8', errors='replace')
    m = re.search(r'DB\.oi\["([^"]+)"\]', head)
    return m.group(1) if m else None


def clean(t):
    return ' '.join(str(t).split())


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    assets, out = sys.argv[1], sys.argv[2]
    bases = sorted(f[:-9] for f in os.listdir(assets) if f.endswith('_idx.lzma'))
    series = {b for b in bases if any(o != b and o.startswith(b) for o in bases)}
    rows = 0
    skipped = []
    with open(out, 'w', encoding='utf-8') as w:
        w.write('book\tsection_id\ttitle\n')
        for base in bases:
            if base in series:
                continue
            key, arr = read_idx(os.path.join(assets, base + '_idx.lzma'))
            if arr is None:
                skipped.append(base + ':no-payload')
                continue
            for vol in arr:
                vid = int(vol.get('id', 0))
                path = os.path.join(assets, '%s%02d.lzma' % (base, vid))
                bk = body_key(path) if os.path.isfile(path) else None
                if not bk:
                    bk = base + str(vid)
                for i, t in enumerate(vol.get('secs', [])):
                    w.write('%s\t%d\t%s\n' % (bk, i, clean(t)))
                    rows += 1
    print('TITLES rows=%d books=%d bytes=%d skipped=%s'
          % (rows, len([b for b in bases if b not in series]), os.path.getsize(out), skipped))
    return 0


if __name__ == '__main__':
    sys.exit(main())
