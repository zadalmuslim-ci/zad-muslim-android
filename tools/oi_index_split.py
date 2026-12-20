#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""oi_index_split.py — يقسّم `oi_index.js` (ملف واحد بسطر واحد، ~٦٠ ميجا) لأجزاء كتاب-كتاب،
ويولّد مولّدًا يعيد تجميعه **بايتًا ببايت**.

ليه: الملف الواحد على سطر واحد بيخلّي GitHub يرفض الدفع (GH001) لأن أي تعديل بيدفع blob جديد
٦٠ ميجا، والريبو بيكبر للأبد.

العقد: كل جزء هو **البايتات الأصلية بالحرف** لمقطع واحد (`"key": value`)، والمجمّع بيلزقها بنفس
الفاصل الأصلي بين prefix وsuffix. يعني التجميع عملية نسخ، مش إعادة تسلسل — فمستحيل يغيّر بايتًا
حتى لو الشكل الداخلي مش JSON قياسي.

الاستخدام:
  python3 tools/oi_index_split.py --src app/src/main/assets/oi_index.js --out corpus/index
  python3 tools/oi_index_split.py --src ... --out ... --dry-run     # قياس بس
  python3 tools/oi_index_build.py --parts corpus/index --out app/src/main/assets/oi_index.js [--check SHA256]
"""
import argparse
import hashlib
import json
import os
import sys

MARK = b'DB.oiIdx='


def scan(data):
    """يرجّع (prefix, [(key, chunk)], sep, suffix) حيث chunk = بايتات `"key": value` بالحرف."""
    i = data.find(MARK)
    if i < 0:
        raise SystemExit('DB.oiIdx= مش موجود')
    j = i + len(MARK)
    if data[j:j + 1] != b'{':
        raise SystemExit('مفيش { بعد DB.oiIdx=')
    prefix = data[:j + 1]                       # ...DB.oiIdx={
    k = j + 1
    n = len(data)
    parts = []
    while k < n:
        if data[k:k + 1] == b'}':               # نهاية الأوبجكت
            suffix = data[k:]                    # }  ;  إلخ
            return prefix, parts, suffix
        # مفتاح
        if data[k:k + 1] != b'"':
            raise SystemExit('متوقع مفتاح عند %d: %r' % (k, data[k:k + 40]))
        e = k + 1
        while data[e:e + 1] != b'"':
            e += 1 if data[e:e + 1] != b'\\' else 2
        key = data[k + 1:e].decode('utf-8')
        # ":" ثم مسافة (كما هي)
        c = e + 1
        while data[c:c + 1] == b' ':
            c += 1
        if data[c:c + 1] != b':':
            raise SystemExit('متوقع : عند %d' % c)
        c += 1
        while data[c:c + 1] == b' ':
            c += 1
        # قيمة: نمشي بعمق حتى الفاصلة العلوية أو }
        start = k
        d = 0
        s = False
        p = c
        while p < n:
            ch = data[p:p + 1]
            if s:
                if ch == b'\\':
                    p += 2
                    continue
                if ch == b'"':
                    s = False
            else:
                if ch == b'"':
                    s = True
                elif ch in b'[{(':
                    d += 1
                elif ch in b']})':
                    if d == 0:
                        # نهاية القيمة عند } الأوبجكت العلوي
                        parts.append((key, data[start:p]))
                        return prefix, parts, data[p:]
                    d -= 1
                elif ch == b',' and d == 0:
                    break
            p += 1
        parts.append((key, data[start:p]))
        # الفاصل: نمرّ على ", " ونسجّله مرة واحدة
        q = p
        while data[q:q + 1] in (b',', b' '):
            q += 1
        k = q
    raise SystemExit('الملف خلص قبل } — مش مفهوم')


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--src', required=True)
    ap.add_argument('--out', required=True)
    ap.add_argument('--dry-run', action='store_true')
    a = ap.parse_args()

    data = open(a.src, 'rb').read()
    prefix, parts, suffix = scan(data)

    # الفاصل الفعلي بين الأجزاء = كل ما بين نهاية قيمة وأول مفتاح تالي
    seps = set()
    pos = len(prefix)
    for key, chunk in parts:
        pos += len(chunk)
        nxt = data[pos:pos + 2]
        if nxt.startswith(b','):
            seps.add(b',' + (b' ' if nxt[1:2] == b' ' else b''))
    if len(seps) > 1:
        raise SystemExit('فواصل مختلفة: %r' % seps)
    sep = seps.pop() if seps else b','

    total = sum(len(c) for _, c in parts)
    print('keys=%d  prefix=%d  suffix=%r  sep=%r  parts_bytes=%d  file=%d' %
          (len(parts), len(prefix), suffix[:8], sep, total, len(data)))

    rebuilt = prefix + sep.join(c for _, c in parts) + suffix
    ok = hashlib.sha256(rebuilt).hexdigest() == hashlib.sha256(data).hexdigest()
    print('roundtrip_sha256=%s (%s)' % (hashlib.sha256(rebuilt).hexdigest(),
                                        'MATCH' if ok else 'MISMATCH'))
    if not ok:
        print('⛔ التقسيم غيّر بايتًا — مفيش كتابة.')
        return 1
    if a.dry_run:
        sizes = sorted((len(c), k) for k, c in parts)
        print('أكبر ٥:', [(k, s) for s, k in sizes[-5:]])
        print('أصغر ٥:', [(k, s) for s, k in sizes[:5]])
        return 0

    pdir = os.path.join(a.out, 'parts')
    os.makedirs(pdir, exist_ok=True)
    for key, chunk in parts:
        with open(os.path.join(pdir, key + '.part'), 'wb') as f:
            f.write(chunk)
    meta = {'prefix': prefix.decode('utf-8'), 'suffix': suffix.decode('utf-8'),
            'sep': sep.decode('utf-8'), 'keys': [k for k, _ in parts],
            'src_sha256': hashlib.sha256(data).hexdigest(), 'src_bytes': len(data)}
    with open(os.path.join(a.out, 'meta.json'), 'w', encoding='utf-8') as f:
        json.dump(meta, f, ensure_ascii=False, indent=1)
    pin = 'tools/oi_index.sha256'
    with open(pin, 'w', encoding='utf-8') as f:
        f.write(hashlib.sha256(data).hexdigest() + '\n')
    print('written: %s (%d parts + meta.json)' % (pdir, len(parts)))
    print('pin: %s = %s' % (pin, hashlib.sha256(data).hexdigest()))
    print('pin: %s = %s' % (pin, hashlib.sha256(data).hexdigest()))
    return 0


if __name__ == '__main__':
    sys.exit(main())
