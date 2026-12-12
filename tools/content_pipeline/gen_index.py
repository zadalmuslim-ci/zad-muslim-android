#!/usr/bin/env python3
"""توليد فهرس لكتاب فهرسه فاضي — من متنه، بنفس مصدر العناوين (`oi_lz`).

بيشتغل على الكتب اللي لسه `secs` بتاعها فاضي في `oi_index.js` **بعد** `merge_index.py`.
المفتاح بيتطابق مع ملف المتن عن طريق المفتاح المعلن جوه الملف: `DB.oi["z1501"]` ⇒ مفتاح الفهرس `z150`.
الشكل نفس شكل الفهرس الموجود: `[{"id": <مجلد>, "secs": [عنوان كل صف...]}]` — عنصر لكل قسم، بلا عنوان فاضي في الأول.
الكتب `unavailable` واللي مش في `oi_books.json` مبتتولّدش.
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes

D = 'app/src/main/assets/vol/data/oi_lz'
BUNDLE = 'app/src/main/assets/oi_index.js'
BOOKS = 'app/src/main/assets/oi_books.json'
DECL = re.compile(r'^.*?DB\.oi(?:Idx)?\["([^"]+)"\]\s*=\s*', re.S)
VOL = re.compile(r'^(.*?)(\d{1,2})$')

def nonempty(v):
    return bool(v) and any((x or '').strip() for sec in v for x in (sec.get('secs') or []))

def main():
    s = open(BUNDLE, encoding='utf-8').read()
    cut = s.index('DB.oiIdx=') + len('DB.oiIdx=')
    pre, rest = s[:cut], s[cut:]
    tail = rest[rest.rindex('}') + 1:]
    bundle = json.loads(rest[:rest.rindex('}') + 1])

    books = json.load(open(BOOKS, encoding='utf-8'))['books']
    skip = {b['key'] for b in books if b.get('unavailable') or b.get('alias')}

    # خريطة: مفتاح الفهرس ⇒ [(مجلد, ملف)]
    src = {}
    for f in sorted(os.listdir(D)):
        if not f.endswith('.lzma') or f.endswith('_idx.lzma'):
            continue
        head = lzma.decompress(open(os.path.join(D, f), 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
        m = DECL.match(head)
        if not m:
            continue
        mv = VOL.match(m.group(1))
        if not mv:
            continue
        src.setdefault(mv.group(1), []).append((int(mv.group(2)), f))

    todo = sorted(k for k, v in bundle.items() if not nonempty(v) and k not in skip)
    done, no_src, no_body = [], [], []
    for k in todo:
        vols = sorted(src.get(k, []))
        if not vols:
            no_src.append(k); continue
        entries = []
        for vol, f in vols:
            t = lzma.decompress(open(os.path.join(D, f), 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
            m = DECL.match(t)
            rows, _ = json.JSONDecoder().raw_decode(t[m.end():])
            secs = [(r[0] or '').strip() for r in rows]
            if not any(x for x in secs):
                continue
            entries.append({'id': vol, 'secs': secs})
        if not entries:
            no_body.append(k); continue
        bundle[k] = entries
        done.append(k)

    out = pre + json.dumps(bundle, ensure_ascii=False, separators=(', ', ': ')) + tail
    write_bytes(BUNDLE, out.encode('utf-8'))
    empty_after = sorted(k for k, v in bundle.items() if not nonempty(v))
    print(f'تولّد {len(done)} · بلا ملف متن {len(no_src)} · متن بلا عنوان {len(no_body)} · فاضي بعد {len(empty_after)}')
    print('اتولّد:', ' '.join(done) if done else '—')
    print('بلا متن:', ' '.join(no_src) if no_src else '—')
    print('لسه فاضي:', ' '.join(empty_after) if empty_after else '—')

if __name__ == '__main__':
    main()
