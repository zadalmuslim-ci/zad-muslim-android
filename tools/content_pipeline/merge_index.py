#!/usr/bin/env python3
"""دمج فهارس الكتب في الباندل — بلا توليد وبلا تخمين.

كل كتاب له `oi_lz/<key>_idx.lzma` فيه `DB.oiIdx["<key>"]=[{"id":1,"secs":[...]}]`.
`oi_index.js` باندل بيجمعهم، وفيه مفاتيح ناقصة أو فاضية رغم إن أصلها موجود.
السكربت بياخد المفتاح **زي ما هو معلن جوه الملف** (مش بيشتقّه من اسم الملف)
وبيحطّه في الباندل: يضيفه لو مش موجود، ويملاه لو موجود وفاضي.
صفر حذف: مفتاح موجود بمحتوى مش بيتلمس.
"""
import json, lzma, os, re, sys
sys.path.insert(0, 'tools')
from atomic_write import write_bytes

D = 'app/src/main/assets/vol/data/oi_lz'
BUNDLE = 'app/src/main/assets/oi_index.js'
DECL = re.compile(r'^.*?DB\.oiIdx\["([^"]+)"\]\s*=\s*', re.S)

def nonempty(v):
    return bool(v) and any((x or '').strip() for sec in v for x in (sec.get('secs') or []))

def parse_idx(path):
    t = lzma.decompress(open(path, 'rb').read(), format=lzma.FORMAT_ALONE).decode('utf-8')
    m = DECL.match(t)
    if not m:
        return None, None
    obj, _ = json.JSONDecoder().raw_decode(t[m.end():])
    return m.group(1), obj

def main():
    s = open(BUNDLE, encoding='utf-8').read()
    cut = s.index('DB.oiIdx=') + len('DB.oiIdx=')
    pre = s[:cut]
    rest = s[cut:]
    tail = rest[rest.rindex('}') + 1:]          # ';' أو ';\n'
    bundle = json.loads(rest[:rest.rindex('}') + 1])
    keys_before = len(bundle)
    empty_before = sum(1 for v in bundle.values() if not nonempty(v))

    added, filled, skipped_empty_src = [], [], []
    for f in sorted(os.listdir(D)):
        if not f.endswith('_idx.lzma'):
            continue
        k, obj = parse_idx(os.path.join(D, f))
        if not k:
            continue
        if not nonempty(obj):
            skipped_empty_src.append(k)
            continue
        if k not in bundle:
            bundle[k] = obj; added.append(k)
        elif not nonempty(bundle[k]):
            bundle[k] = obj; filled.append(k)

    out = pre + json.dumps(bundle, ensure_ascii=False, separators=(', ', ': ')) + tail
    write_bytes(BUNDLE, out.encode('utf-8'))

    empty_after = sum(1 for v in bundle.values() if not nonempty(v))
    print(f'مفاتيح قبل {keys_before} · بعد {len(bundle)} · مضافة {len(added)} · مملّية {len(filled)} · '
          f'فاضية قبل {empty_before} · فاضية بعد {empty_after}')
    print('مضافة:', ' '.join(added) if added else '—')
    print('مملّية:', ' '.join(filled) if filled else '—')
    print('أصلها فاضي فمتلمستش:', ' '.join(skipped_empty_src) if skipped_empty_src else '—')

if __name__ == '__main__':
    main()
