#!/usr/bin/env python3
# © زاد المسلم · 2026
"""BOOKS-ALIGNED — كام كتاب كل عنوان في فهرسه جاي من **قسمه هو**.

المقياس: لكل قسم، عنوان الفهرس لازم يكون موجود في نص القسم أو عنوان زوجه، أو يكون نص القسم
بيبدأ بنفس أول ٣٠ حرف. مش «الإزاحة» — لأن البحث في المتن بيتضلّل بالنص المكرر: في `ole`
١٢٬٧٠٧ عنوان سليم طلعوا «مش في موضعهم» بسبب تكرار المتن.

اللي بيمسك العيب: `olm1` (إزاحة ١١٤) و`ole` (إزاحة ١ ← ٣٨٥٤) — عناوينهم كانت من أقسام تانية،
فالتحقق الذاتي بيفشل. و`zsi_index_sync.py` (عدد الأقسام) ما شافهمش خالص: العدد كان صح والعناوين غلط.

الاستخدام: zsi_index_align.py <assets_dir> [--tsv out.tsv]
"""
import json
import lzma
import os
import re
import sys

SP = re.compile(r'[\t\r\n]+')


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


def own_ok(sec, t, x):
    s = cl(sec)
    if not s:
        return True
    if s in x or s in t:
        return True
    return (bool(x) and x.startswith(s[:30])) or (bool(t) and t.startswith(s[:30]))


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
        key, vols = load(os.path.join(assets, base + '_idx.lzma'), 'DB\\.oiIdx')
        total = bad = 0
        have_body = False
        first_bad = -1
        for vol in vols:
            vid = int(vol.get('id', 0))
            path = os.path.join(assets, '%s%02d.lzma' % (base, vid))
            if not os.path.isfile(path):
                continue
            have_body = True
            _, pairs = load(path, 'DB\\.oi')
            secs = vol.get('secs') or []
            n = min(len(pairs), len(secs))
            total += n + abs(len(pairs) - len(secs))
            bad += abs(len(pairs) - len(secs))
            for i in range(n):
                p = pairs[i]
                t = cl(p[0] if len(p) > 0 else '')
                x = cl(p[1] if len(p) > 1 else '')
                if not own_ok(secs[i], t, x):
                    bad += 1
                    if first_bad < 0:
                        first_bad = i
        if have_body:
            rows.append((base, total, bad, first_bad, bad == 0))
    ok = sum(1 for r in rows if r[4])
    print('BOOKS-ALIGNED %d/%d كتاب كل عنوان في فهرسه جاي من قسمه' % (ok, len(rows)))
    bad = sorted([r for r in rows if not r[4]], key=lambda r: -r[2])
    print('FAIL %d · أسوأ ١٥:' % len(bad))
    for b, t, n, fb, _ in bad[:15]:
        print('   %-14s أقسام=%-6d عنوان-مش-من-قسمه=%-6d أول-انحراف=%-6d' % (b, t, n, fb))
    if out_tsv:
        # 2026-12-21 (main، مقيس على الرن 50766727780): الأداة كانت بتقع بـFileNotFoundError
        # على `build/align-before.tsv` لأن مجلد `build/` مش موجود في الشيكأوت. البوابة تفضل
        # تحكم على الأرقام، لكن غياب مجلد مش سبب فشل.
        _d = os.path.dirname(out_tsv)
        if _d:
            os.makedirs(_d, exist_ok=True)
        with open(out_tsv, 'w', encoding='utf-8') as w:
            w.write('book\tsections\tbad\tfirst_bad\tok\n')
            for r in sorted(rows, key=lambda r: -r[2]):
                w.write('%s\t%d\t%d\t%d\t%s\n' % (r[0], r[1], r[2], r[3], 'OK' if r[4] else 'FAIL'))
    return 0 if ok == len(rows) else 1


if __name__ == '__main__':
    sys.exit(main())
