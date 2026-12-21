#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""بوابة FOOTNOTE_SPANS.tsv — القايمة مطابقة للمولّد، وكل span جوه حدوده، وصفر تداخل.

تفشل لو:
  · عدد الأسطر مختلف عن اللي المولّد بيطلّعه من نفس الشجرة (قايمة قديمة أو معدّلة بالإيد)
  · span خارج حدود متن القسم، أو from >= to
  · spanين متداخلين في نفس (key, vol, sec)
  · سطر مش موجود في الشجرة (كتاب/مجلد/قسم مش موجود)

  python3 tools/gate_footnote_spans.py <tree>
"""
import json, lzma, os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_footnote_spans import spans_in, rows_of, volume_files

TSV = os.path.join('tools', 'FOOTNOTE_SPANS.tsv')


def main(root='.'):
    p = os.path.join(root, TSV)
    if not os.path.isfile(p):
        print('FAIL — مفيش %s' % TSV); return 1
    D = os.path.join(root, 'app/src/main/assets/vol/data/oi_lz')
    L = [l.rstrip('\n').split('\t') for l in open(p, encoding='utf-8') if l.strip()]
    if L[0][0] != 'key':
        print('FAIL — رأس الملف مش key'); return 1
    rows = L[1:]
    problems = []
    by = {}
    for c in rows:
        if len(c) != 6:
            problems.append('سطر ناقص الأعمدة: %s' % c[:2]); continue
        k, v, s, a, b = c[0], int(c[1]), int(c[2]), int(c[3]), int(c[4])
        by.setdefault((k, v, s), []).append((a, b))
    # خريطة (key, vol) → اسم الملف الحقيقي: الأصفار البادئة في الاسم مش بتتحوّل لرقم
    real = {}
    # 2026-12-12: نفس عيب المولّد بالحرف — الخريطة بقت من نفس الدالة (مفاتيح الكتالوج).
    for (k, v), path in volume_files(root).items():
        real[(k, v)] = path
    cache = {}
    for (k, v, s), rngs in by.items():
        f = real.get((k, v), '')
        if not os.path.isfile(f):
            problems.append('%s%d: الملف مش موجود' % (k, v)); continue
        if f not in cache:
            try:
                cache[f] = rows_of(f)
            except Exception as e:
                problems.append('%s: فك الملف فشل' % f); continue
        obj = cache[f]
        if s >= len(obj):
            problems.append('%s%d[%d]: القسم مش موجود' % (k, v, s)); continue
        body = obj[s][1] or ''
        rngs.sort()
        prev = -1
        for a, b in rngs:
            if a < 0 or b <= a or b > len(body):
                problems.append('%s%d[%d]: span خارج الحدود (%d..%d من %d)' % (k, v, s, a, b, len(body)))
            if a < prev:
                problems.append('%s%d[%d]: تداخل عند %d' % (k, v, s, a))
            prev = b
    # مطابقة المولّد
    files = {}
    for (k, v), path in volume_files(root).items():
        files.setdefault(k, []).append((v, os.path.basename(path)))
    fresh = 0
    for k in files:
        for v, f in sorted(files[k]):
            try:
                obj = rows_of(os.path.join(D, f))
            except Exception:
                continue
            for r in obj:
                fresh += len(spans_in(r[1] or ''))
    if fresh != len(rows):
        problems.append('العدد مختلف عن المولّد: الملف %d · المولّد %d' % (len(rows), fresh))
    print('G_FOOTNOTE_SPANS: %d span · %d كتاب · المولّد %d · مشاكل %d'
          % (len(rows), len({c[0] for c in rows}), fresh, len(problems)))
    for x in problems[:8]:
        print('  FAIL ' + x)
    print('RESULT: ' + ('FAIL' if problems else 'PASS'))
    return 1 if problems else 0


def canary() -> int:
    """كاناري في الاتجاهين على كتاب حقيقي من الشجرة: قايمة مطابقة للمولّد تعدّي، وspan خارج الحدود يحمر.

    بناخد أصغر مجلد في الشجرة (مش أرتيفاكت، ومش شجرة مصنوعة) عشان الكاناري يفضل سريع
    ومقيس على شكل البيانات الحقيقي.
    """
    import shutil, tempfile
    real = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    src = os.path.join(real, 'app/src/main/assets/vol/data/oi_lz')
    vols = []
    for f in os.listdir(src):
        if f.endswith('.lzma') and not f.endswith('_idx.lzma'):
            vols.append((os.path.getsize(os.path.join(src, f)), f))
    if not vols:
        print('CANARY gate_footnote_spans FAIL — مفيش مجلد في الشجرة')
        return 1
    vols.sort()
    # لازم كتاب فيه span حقيقي، وإلا الحالة الموجبة بتبقى ٠ = ٠ ومش بتقيس حاجة.
    # أسرع طريق: أول صف في القايمة الحقيقية بيقولنا كتاب فيه span، من غير ما نفك ٢٥ مجلد.
    pick = None
    try:
        _p = os.path.join(real, TSV)
        if os.path.isfile(_p):
            for _ln in open(_p, encoding='utf-8').read().splitlines()[1:3]:
                _c = _ln.split('\t')
                if len(_c) >= 2 and _c[1].strip().isdigit():
                    _k, _v = _c[0], int(_c[1])
                    for _sz, cand in vols:
                        _stem = cand[:-len('.lzma')]
                        _rest = _stem[len(_k):] if _stem.startswith(_k) else ''
                        if _rest.isdigit() and int(_rest) == _v:
                            pick = (cand, 0)
                            break
                if pick:
                    break
    except Exception:
        pick = None
    if pick is None:
        # الكتاب الكبير أقرب إن فيه حواشي، وبنوقف عند أول واحد عشان الكاناري يفضل سريع.
        for _sz, cand in sorted(vols, reverse=True)[:15]:
            try:
                obj = rows_of(os.path.join(src, cand))
            except Exception:
                continue
            if sum(len(spans_in(r[1] or '')) for r in obj):
                pick = (cand, 0)
                break
    if pick is None:
        print('CANARY gate_footnote_spans FAIL — مفيش مجلد فيه span')
        return 1
    name, _ = pick
    stem = name[:-len('.lzma')]
    key = re.sub(r'[0-9]+$', '', stem) or stem
    vol = int(stem[len(key):] or '1')
    ok = True
    with tempfile.TemporaryDirectory() as d:
        dst = os.path.join(d, 'app/src/main/assets/vol/data/oi_lz')
        os.makedirs(dst)
        shutil.copy(os.path.join(src, name), os.path.join(dst, name))
        json.dump({'books': [{'key': key, 'name': 'كاناري', 'n': 1}]},
                  open(os.path.join(d, 'app/src/main/assets/oi_books.json'), 'w', encoding='utf-8'),
                  ensure_ascii=False)
        rows = []
        for sec, r in enumerate(rows_of(os.path.join(dst, name))):
            for a, b in spans_in(r[1] or ''):
                rows.append((key, vol, sec, a, b, len(rows) + 1))
        tsv = os.path.join(d, TSV)
        os.makedirs(os.path.dirname(tsv))

        def write(extra=None):
            with open(tsv, 'w', encoding='utf-8') as f:
                f.write('key\tvol\tsec\tfrom\tto\tnote\n')
                for r in rows + ([extra] if extra else []):
                    f.write('\t'.join(str(x) for x in r) + '\n')

        def run(label, want_rc):
            nonlocal ok
            rc = main(d)
            hit = (rc == want_rc)
            ok = ok and hit
            print('CANARY gate_footnote_spans %-14s rc=%d متوقع=%d %s'
                  % (label, rc, want_rc, 'OK' if hit else 'FAIL — اتجاه غلط'))

        write()
        run('مطابق للمولّد', 0)
        write((key, vol, 0, 0, 10 ** 6, 999))
        run('span خارج الحدود', 1)
    print('CANARY gate_footnote_spans %s' % ('OK' if ok else 'FAIL'))
    return 0 if ok else 1


if __name__ == '__main__':
    if '--canary' in sys.argv:
        sys.exit(canary())
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else '.'))
