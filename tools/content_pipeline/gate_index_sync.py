#!/usr/bin/env python3
"""بوابة تزامن الفهرس: عدد أقسام الفهرس == عدد أقسام المتن، لكل كتاب — **بالمساواة**.

ليه: الفهرس ملف متولّد من المتن. لو المتن اتغيّر والفهرس لأ، المكتبة بتعرض فهرس قديم
(٩٬٨٤٩ قسم لفهرس كتاب فيه ١١٬٩٥٩). القياس رخيص: قراءة عددين لكل كتاب.

Usage: gate_index_sync.py [ROOT]   Exit: 0 PASS · 1 FAIL · 2 مش مقروء
"""
import json, lzma, os, re, sys

HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
DECL = re.compile(r'^.*?DB\.oiIdx\["([^"]+)"\]\s*=\s*', re.S)
VOL = re.compile(r'^(.*?)(\d{1,2})$')

def count(path, idx=False):
    t = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = (DECL if idx else HEAD).match(t)
    obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
    if idx:
        n = 0
        for x in obj:
            sc = x.get('secs') or []
            # مساواة صارمة: عنصر لكل قسم. أي تسامح هنا بيخلّي الإزاحة تعدّي (عيب اتكشف 2026-12-12)
            n += len(sc)
        return n
    return len(obj)

def main():
    root = sys.argv[1] if len(sys.argv) > 1 else '.'
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    if not os.path.isdir(D):
        print('G_INDEX_SYNC: المجلد مش موجود'); return 2
    books = {}
    for f in sorted(os.listdir(D)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        mv = VOL.match(f[:-5])
        if mv:
            books.setdefault(mv.group(1), []).append(f)
    bad, checked, noidx = [], 0, []
    for key, vols in sorted(books.items()):
        idxf = os.path.join(D, key + '_idx.lzma')
        if not os.path.exists(idxf):
            noidx.append(key); continue
        body = sum(count(os.path.join(D, f)) for f in vols)
        ind = count(idxf, idx=True)
        checked += 1
        if body != ind:
            bad.append((key, body, ind))
    print(f'G_INDEX_SYNC: مقارن {checked} كتاب · متزامن {checked - len(bad)} · مختلف {len(bad)} · بلا فهرس {len(noidx)}')
    for k, b, i in bad[:15]:
        print(f'  FAIL: {k} — متن {b} · فهرس {i}')
    if noidx:
        print('  بلا فهرس:', ' '.join(noidx))
    if bad:
        return 1
    if checked == 0:
        print('  FAIL — صفر كتاب اتقارن (%d بلا فهرس): صفر مقارنة مش PASS' % len(noidx))
        return 1
    print('  PASS'); return 0

if __name__ == '__main__':
    sys.exit(main())
