#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""مولّد `tools/QURAN_PINS.tsv` — البصمات تتولّد، ما تتكتبش بالإيد.

السبب: `QURAN_PINS.tsv` كان مكتوب بالإيد جنب أصل مشحون، وفضل مثبّت النسخة القديمة
(`20a02bf2…/1368358`) بعد ما `quran.js` رجع لـ`6bf16474…/1368557`، فبوابة
`gate_quran_untouched` بقت تفشل على الشجرة الصح.

**الملف ده مش بيكتب أي أصل.** بيقرا الملفات اللي في السجل ويحسب بصمتها ويكتب السجل بس.
و`--check` بيرجع ١ لو السجل متأخر — فالـCI يشترط صفر تغيير.

  python3 tools/gen_quran_pins.py --tree .            # يكتب السجل من الشجرة
  python3 tools/gen_quran_pins.py --tree . --check    # ٠ = متزامن · ١ = متأخر
كود الخروج: ٢ = مدخل ناقص (مفيش سجل ولا أصل) — مش PASS.
"""
import argparse, hashlib, io, os, sys

PINS = os.path.join('tools', 'QURAN_PINS.tsv')
CANON = [
    'app/src/main/assets/quran.js',
    'app/src/main/assets/pages.js',
    'app/src/main/assets/quran_pages.json',
    'app/src/main/assets/mushaf_pages.pack',
    'app/src/main/assets/quran_quote_no_brackets.tsv',
    'core/src/main/kotlin/zadcore/Quran.kt',
]


def sha256(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for b in iter(lambda: f.read(1 << 20), b''):
            h.update(b)
    return h.hexdigest()


def paths_of(tree):
    p = os.path.join(tree, PINS)
    out = []
    if os.path.isfile(p):
        for line in io.open(p, encoding='utf-8'):
            f = line.strip().split('\t')
            if len(f) >= 3 and not line.startswith('sha256') and not line.startswith('#'):
                out.append(f[2].strip())
    return out or list(CANON)


def build(tree):
    rows = []
    for rel in paths_of(tree):
        p = os.path.join(tree, rel)
        if not os.path.isfile(p):
            return None, 'أصل مش موجود: ' + rel
        rows.append((sha256(p), os.path.getsize(p), rel))
    return rows, ''


def render(rows):
    out = ['sha256\tbytes\tpath']
    for h, n, rel in rows:
        out.append('%s\t%d\t%s' % (h, n, rel))
    return '\n'.join(out) + '\n'


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--check', action='store_true')
    a = ap.parse_args()
    rows, err = build(a.tree)
    if rows is None:
        print('MISSING: ' + err, file=sys.stderr)
        return 2
    want = render(rows)
    p = os.path.join(a.tree, PINS)
    have = io.open(p, encoding='utf-8').read() if os.path.isfile(p) else ''
    if a.check:
        if have == want:
            print('PASS — السجل متزامن مع الشجرة (%d ملف)' % len(rows))
            return 0
        diff = [r[2] for r in rows if r[0] + '\t' + str(r[1]) not in have]
        print('FAIL — السجل متأخر عن الشجرة: %s' % ', '.join(diff[:4]))
        return 1
    if have == want:
        print('متزامن أصلًا — صفر تغيير (%d ملف)' % len(rows))
        return 0
    io.open(p, 'w', encoding='utf-8', newline='\n').write(want)
    print('كتبت %s · %d ملف' % (PINS, len(rows)))
    for h, n, rel in rows:
        print('  %s  %d  %s' % (h[:16], n, rel))
    return 0


if __name__ == '__main__':
    sys.exit(main())
