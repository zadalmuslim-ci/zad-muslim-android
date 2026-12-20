#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""oi_index_build.py — يعيد تجميع `oi_index.js` من أجزاء `corpus/index/` بايتًا ببايت.
G503 — OI-INDEX-REASSEMBLED

العقد: التجميع = prefix + sep.join(parts) + suffix. مفيش إعادة تسلسل ولا تحليل JSON، فالنتيجة
مطابقة للأصل بالحرف — وأي فرق في البصمة معناه إن جزءًا اتغيّر، والبوابة بتفشل.

الاستخدام:
  python3 tools/oi_index_build.py --parts corpus/index --out app/src/main/assets/oi_index.js
  python3 tools/oi_index_build.py --parts corpus/index --out ... --check <sha256 متوقع>
  python3 tools/oi_index_build.py --parts corpus/index --list     # بصمات الأجزاء
"""
import argparse
import hashlib
import json
import os
import sys


def load(parts_dir):
    meta = json.load(open(os.path.join(parts_dir, 'meta.json'), encoding='utf-8'))
    chunks = []
    for k in meta['keys']:
        p = os.path.join(parts_dir, 'parts', k + '.part')
        if not os.path.isfile(p):
            raise SystemExit('جزء ناقص: %s' % p)
        chunks.append(open(p, 'rb').read())
    return meta, chunks


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--parts', required=True)
    ap.add_argument('--out')
    ap.add_argument('--check')
    ap.add_argument('--list', action='store_true')
    a = ap.parse_args()

    meta, chunks = load(a.parts)
    sep = meta['sep'].encode('utf-8')
    data = meta['prefix'].encode('utf-8') + sep.join(chunks) + meta['suffix'].encode('utf-8')
    sha = hashlib.sha256(data).hexdigest()

    if a.list:
        for k, c in zip(meta['keys'], chunks):
            print('%s\t%d\t%s' % (k, len(c), hashlib.sha256(c).hexdigest()[:16]))
        print('parts=%d bytes=%d sha256=%s' % (len(chunks), len(data), sha))
        return 0

    if not a.out:
        raise SystemExit('--out مطلوب (أو --list)')
    os.makedirs(os.path.dirname(os.path.abspath(a.out)) or '.', exist_ok=True)
    with open(a.out, 'wb') as f:
        f.write(data)
    print('built %s: %d bytes sha256=%s' % (a.out, len(data), sha))

    want = a.check or meta.get('src_sha256')
    if want and sha != want:
        print('⛔ البصمة مش مطابقة: متوقع %s' % want)
        return 1
    print('GATE OK — sha256 مطابق (%s)' % want)
    return 0


if __name__ == '__main__':
    sys.exit(main())
