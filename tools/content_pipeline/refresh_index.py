#!/usr/bin/env python3
"""يولّد `_idx.lzma` من جديد لأي كتاب اتغيّر عدد أقسامه.

ليه: `merge_index` بيملّي الفهارس الفاضية بس. لو متن كتاب اتغيّر (عناوين رجعت مثلًا)،
الفهرس القديم بيفضل بعدد أقسام قديم — الفهرس يقول ٩٨٤٩ والكتاب ١١٩٥٩.

الطريقة: عدد الأقسام في المتن مقابل عدد `secs` في الفهرس. الفرق ⇒ يتولّد الفهرس من عناوين المتن.
صفر حذف: الفهرس بيتولّد من المتن نفسه، ونفس شكل الفهرس الموجود `[{"id": <مجلد>, "secs": [...]}]`.
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes

D = 'app/src/main/assets/vol/data/oi_lz'
HEAD = re.compile(r'^(.*?DB\.oi(Idx)?\["[^"]+"\]=)', re.S)
DECL = re.compile(r'^.*?DB\.oiIdx\["([^"]+)"\]\s*=\s*', re.S)
VOL = re.compile(r'^(.*?)(\d{1,2})$')

def rows_of(path):
    t = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = HEAD.match(t)
    obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
    return obj

def main():
    books = {}
    for f in sorted(os.listdir(D)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        mv = VOL.match(f[:-5])
        if mv:
            books.setdefault(mv.group(1), []).append((int(mv.group(2)), f))
    refreshed, ok, noidx = [], 0, []
    for key, vols in sorted(books.items()):
        idxf = os.path.join(D, key + '_idx.lzma')
        if not os.path.exists(idxf):
            noidx.append(key); continue
        t = lzma.decompress(open(idxf, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = DECL.match(t)
        if not m:
            continue
        cur, _ = json.JSONDecoder().raw_decode(t[m.end():])
        cur_n = sum(len(x.get('secs') or []) for x in cur)
        entries = []
        for vol, f in sorted(vols):
            rs = rows_of(os.path.join(D, f))
            entries.append({'id': vol, 'secs': [''] + [(r[0] or '').strip() for r in rs]})
        new_n = sum(len(x['secs']) for x in entries)
        cur_secs = [ (x.get('secs') or []) for x in cur ]
        same_text = cur_n == new_n and all(
            [ (a or '').strip() for a in (cur_secs[k] or []) ][1:] == [b for b in entries[k]['secs'][1:]]
            for k in range(min(len(cur_secs), len(entries))))
        if same_text:
            ok += 1; continue
        payload = m.group(1) and t[:m.end()] or ''
        out = t[:m.end()] + json.dumps(entries, ensure_ascii=False, separators=(', ', ': ')) + t[t.rindex(']') + 1:]
        write_bytes(idxf, lzma.compress(out.encode('utf-8'), format=lzma.FORMAT_ALONE))
        refreshed.append((key, cur_n, new_n))
    print(f'فهارس مطابقة {ok} · اتولّدت من جديد {len(refreshed)} · بلا _idx {len(noidx)}')
    for k, a, b in refreshed[:10]:
        print(f'  {k}: {a} ← {b}')
    if noidx:
        print('  بلا _idx:', ' '.join(noidx))

if __name__ == '__main__':
    main()
