#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تدقيق إملائي للكتب المشحونة، بترقيم الحديث، وبلا أي كتابة.

لكل حديث: بيطلع صفوف (الملف · رقم الحديث · الكلمة الخاطئة · الصح · نوع الخطأ · التصنيف).
التصنيف تلاتة بس:
  مؤكد   — زوج من جدول spell_pairs.json (أو EXACT)، بره أي قوس آية/اقتباس، وبلا لمس تشكيل.
  مشكوك — أي تغيير تاني (همزة ملتبسة، كلمة ملزوقة، تاء/ألف، أو أي حرف جوّه اقتباس).
  مش خطأ — مسافات وترقيم (R011/R012/R013) — تنسيق مش إملاء.
مفيش كتابة على الشجرة إطلاقًا: القراءة بس، والنتيجة في --out.
"""
import argparse
import json
import os
import sys
from collections import Counter

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import spell_audit as SA  # noqa: E402
import spell_apply as AP  # noqa: E402

TYPING = {'R001': 'إملاء', 'R002': 'إملاء', 'R014': 'مسافة', 'R016': 'تشكيل',
          'R011': 'مسافة', 'R012': 'مسافة', 'R013': 'مسافة',
          'R020': 'إملاء', 'R021': 'إملاء', 'R022': 'إملاء', 'R023': 'إملاء',
          'R025': 'همزة', 'R026': 'همزة'}


def hadiths_of(obj):
    """[(رقم, نص, مسار)] من أي بنية كتب: [n,vol,bab,نص,…] أو [عنوان, نص]."""
    out, seen = [], set()

    def walk(node, path):
        if isinstance(node, list):
            rows = [x for x in node if isinstance(x, list)]
            if rows and len(rows) == len(node):
                for i, item in enumerate(node):
                    if len(item) >= 4 and isinstance(item[0], int) and isinstance(item[3], str):
                        k = (path, i, item[0])
                        if k not in seen:
                            seen.add(k)
                            out.append((item[0], item[3], path))
                    elif (len(item) == 2 and all(isinstance(x, str) for x in item)):
                        k = (path, i)
                        if k not in seen:
                            seen.add(k)
                            out.append((i + 1, item[1], path))
            for i, x in enumerate(node):
                if isinstance(x, (list, dict)):
                    walk(x, path)
        elif isinstance(node, dict):
            for k, v in node.items():
                walk(v, path + '/' + str(k))

    walk(obj, '')
    return out


def classify(rule, orig, prop, in_quote):
    if rule in ('R011', 'R012', 'R013', 'R014'):
        return 'مش خطأ', TYPING.get(rule, 'مسافة')
    ok, _why = AP.allowed(orig, prop)
    if not ok:
        return 'مشكوك', TYPING.get(rule, 'إملاء')
    if in_quote:
        return 'مشكوك', TYPING.get(rule, 'إملاء')
    if rule in ('R020', 'R021', 'R022', 'R023', 'R025', 'R026'):
        return 'مشكوك', TYPING.get(rule, 'إملاء')
    return 'مؤكد', TYPING.get(rule, 'إملاء')


def main():
    ap = argparse.ArgumentParser(description='تدقيق إملائي للكتب المشحونة — قراءة فقط')
    ap.add_argument('root', help='جذر الشجرة (أو مجلد فيه ملفات الكتب)')
    ap.add_argument('--only', default='', help='فلتر على المسار')
    ap.add_argument('--out', required=True)
    ap.add_argument('--freq', default='')
    ap.add_argument('--limit', type=int, default=0)
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    freq = SA.load_freq(a.freq) if a.freq else {}
    opts = {'min_freq': 25, 'vocalized': False}
    files, _sk = SA.tree_files(a.root)
    if not files:
        files = []
        for dp, _dn, fns in os.walk(a.root):
            for fn in sorted(fns):
                if fn.endswith(('.js', '.lzma')):
                    files.append(os.path.relpath(os.path.join(dp, fn), a.root))
        files.sort()
    if a.only:
        files = [f for f in files if a.only in f]
    if not files:
        print(json.dumps({'error': 'مفيش ملفات على المسار %s' % a.root, 'files': 0},
                         ensure_ascii=False))
        return 1
    rows, per_file, counts = [], [], Counter()
    for rel in files:
        txt, why = SA.read_unit(SA.__dict__.get('_SRC') or _src(a.root), rel) \
            if False else (None, '')
        txt, why = _read(a.root, rel)
        if txt is None:
            per_file.append({'file': rel, 'hadiths': 0, 'error': why})
            continue
        n_h = 0
        for _t, obj in SA.assignments(txt):
            for num, body, path in hadiths_of(obj):
                n_h += 1
                for ln, line in enumerate(body.split('\n'), 1):
                    fixes, reviews, exempts = SA.scan_line(line, freq, opts)
                    for rule, col, orig, prop, why2 in fixes:
                        in_q = any(a0 <= col < b0 for a0, b0, k in SA._spans(line) if k == 'q')
                        cls, typ = classify(rule, orig, prop, in_q)
                        counts[(cls, typ)] += 1
                        rows.append({'file': rel, 'hadith': num, 'line': ln,
                                     'rule': rule, 'before': orig, 'after': prop,
                                     'type': typ, 'class': cls, 'why': why2})
                    for rule, col, orig, prop, why2 in reviews:
                        if rule in ('R026', 'R020', 'R022', 'R023', 'R025'):
                            counts[('مشكوك', TYPING.get(rule, 'إملاء'))] += 1
                            rows.append({'file': rel, 'hadith': num, 'line': ln,
                                         'rule': rule, 'before': orig, 'after': prop,
                                         'type': TYPING.get(rule, 'إملاء'),
                                         'class': 'مشكوك', 'why': why2})
        per_file.append({'file': rel, 'hadiths': n_h})
        if a.limit and len(per_file) >= a.limit:
            break
    with open(os.path.join(a.out, 'hadith_audit.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(['الملف', 'رقم الحديث', 'السطر', 'القاعدة', 'الكلمة الخاطئة',
                           'الصح', 'نوع الخطأ', 'التصنيف', 'ليه']) + '\n')
        for r in rows:
            f.write('\t'.join([r['file'].replace('app/src/main/assets/', ''),
                               str(r['hadith']), str(r['line']), r['rule'],
                               str(r['before']).replace('\t', ' ')[:80],
                               str(r['after']).replace('\t', ' ')[:80],
                               r['type'], r['class'],
                               str(r['why']).replace('\t', ' ')[:90]]) + '\n')
    conf = [r for r in rows if r['class'] == 'مؤكد']
    susp = [r for r in rows if r['class'] == 'مشكوك']
    summ = {'files': len(per_file), 'hadiths': sum(p['hadiths'] for p in per_file),
            'confirmed': len(conf), 'confirmed_hadiths': len({(r['file'], r['hadith']) for r in conf}),
            'suspect': len(susp), 'suspect_hadiths': len({(r['file'], r['hadith']) for r in susp}),
            'not_error': len(rows) - len(conf) - len(susp),
            'by_type': {'%s/%s' % k: v for k, v in counts.items()}, 'out': os.path.abspath(a.out)}
    json.dump(summ, open(os.path.join(a.out, 'hadith_summary.json'), 'w', encoding='utf-8'),
              ensure_ascii=False, indent=1)
    print(json.dumps(summ, ensure_ascii=False))
    print('wrote: ' + os.path.abspath(os.path.join(a.out, 'hadith_audit.tsv')))
    return 0


def _read(root, rel):
    p = os.path.join(root, rel)
    if not os.path.isfile(p):
        return None, 'مفيش ملف'
    raw = open(p, 'rb').read()
    if rel.endswith('.lzma'):
        try:
            return SA.safe_decompress(raw).decode('utf-8', 'replace'), 'lzma'
        except Exception as e:
            return None, 'فك فشل: ' + str(e)[:60]
    return raw.decode('utf-8', 'replace'), 'text'


def _src(root):
    import corpus_lz as CL
    return CL.Source(root)


if __name__ == '__main__':
    sys.exit(main())
