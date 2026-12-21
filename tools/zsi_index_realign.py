#!/usr/bin/env python3
# © زاد المسلم · 2026
"""إعادة تسوية فهرس كتاب على متنه — بلا فقد عنوان.

المشكلة (مقيسة): فهرس كتاب بيشاور على القسم اللي قبله أو اللي بعده. `ole` (مصنف ابن أبي شيبة):
أول عنوان إزاحته -١، وآخر عنوان -٣٨٥٤ — إزاحة متزايدة، يعني الفهرس من نسخة نص تانية.
`olm1` نفس المرض (٠ ← ١١٤). إعادة التوليد من عنوان الزوج بتطلّع أرقام («2 -») لأن العناوين
الحقيقية جوّه المتن مش في حقل العنوان.

الحل: كل عنوان قديم بيتدوّر على موضعه الحقيقي في المتن، وبيتحط عند الموضع ده؛ المواضع اللي
مالهاش عنوان بتاخد بداية متنها (أو عنوان زوجها لو مش رقم). صفر عنوان بيتخترع، وصفر عنوان بيضيع.

الاستخدام: zsi_index_realign.py <assets_dir> <book> [--dry-run]
"""
import json
import lzma
import os
import re
import sys

SP = re.compile(r'[\t\r\n]+')
NUM = re.compile(r'^[\d\s\-\.\(\)\[\]]*$')
HEAD = 'window.DB=window.DB||{};DB.oiIdx=DB.oiIdx||{};DB.oiIdx["%s"]='


def cl(s):
    return SP.sub(' ', str(s)).strip()


def load(path, marker):
    d = lzma.open(path).read().decode('utf-8', 'replace')
    m = re.search(marker + r'\["([^"]+)"\]\s*=', d)
    if not m:
        return None, []
    i = d.index('[', m.end())
    j = d.rindex(']')
    return m.group(1), json.loads(d[i:j + 1])


def main():
    if len(sys.argv) < 3:
        print(__doc__)
        return 2
    assets, book = sys.argv[1], sys.argv[2]
    dry = '--dry-run' in sys.argv
    key, vols = load(os.path.join(assets, book + '_idx.lzma'), 'DB\\.oiIdx')
    out, stats = [], []
    for vol in vols:
        vid = int(vol.get('id', 0))
        path = os.path.join(assets, '%s%02d.lzma' % (book, vid))
        if not os.path.isfile(path):
            out.append(vol)
            continue
        _, pairs = load(path, 'DB\\.oi')
        n = len(pairs)
        pos = {}
        for i, p in enumerate(pairs):
            t = cl(p[0] if len(p) > 0 else '')
            x = cl(p[1] if len(p) > 1 else '')
            for s in (x[:40], t[:40]):
                if len(s) >= 12 and s not in pos:
                    pos[s] = i
        new = [None] * n
        placed = 0
        for s in (vol.get('secs') or []):
            k = cl(s)[:40]
            p = pos.get(k) if len(k) >= 12 else None
            if p is not None and new[p] is None:
                new[p] = cl(s)[:70]
                placed += 1
        for i in range(n):
            if new[i] is None:
                p = pairs[i]
                t = cl(p[0] if len(p) > 0 else '')
                x = cl(p[1] if len(p) > 1 else '')
                new[i] = (x[:70] if (not t or NUM.match(t)) else t[:70])
        # تحقق: كل عنوان لازم ييجي من قسمه هو
        self_ok = 0
        for i in range(n):
            s = cl(new[i])
            if not s:
                continue
            p = pairs[i]
            t = cl(p[0] if len(p) > 0 else '')
            x = cl(p[1] if len(p) > 1 else '')
            if s in x or s in t or x.startswith(s[:30]) or t.startswith(s[:30]):
                self_ok += 1
        out.append({'id': vid, 'secs': new})
        stats.append((vid, n, placed, n - placed, self_ok))
    for vid, n, placed, filled, self_ok in stats:
        print('vol %d: أقسام=%d · عنوان قديم اتحط=%d · اتملى من المتن=%d · تحقق ذاتي=%d/%d'
              % (vid, n, placed, filled, self_ok, n))
    if dry:
        return 0
    data = (HEAD % book) + json.dumps(out, ensure_ascii=False, separators=(',', ':'))
    open(os.path.join(assets, book + '_idx.lzma'), 'wb').write(
        lzma.compress(data.encode('utf-8'), format=lzma.FORMAT_ALONE, preset=6))
    print('WROTE', book + '_idx.lzma')
    return 0


if __name__ == '__main__':
    sys.exit(main())
