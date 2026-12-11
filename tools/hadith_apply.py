#!/usr/bin/env python3
# © زاد المسلم · 2026
"""تطبيق التصحيحات **المؤكدة** بس على كتب الحديث — بلا لمس المشكوك.

- المؤكد: زوج من spell_pairs.json، بره ﴿﴾ و«»، وبلا لمس تشكيل.
- المشكوك: يتساب زي ما هو (همزة/تشكيل/تاء/كلفظ مش في الجدول).
- كل صف مطبّق بيتسجل في applied.tsv: الملف · رقم الحديث · السطر · قبل · بعد.
- dry-run افتراضي: مفيش كتابة إلا بـ --apply.
"""
import argparse
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import spell_audit as SA  # noqa: E402
import spell_apply as AP  # noqa: E402
from hadith_audit import hadiths_of, classify  # noqa: E402

# أزواج «مشكوكة» مسموح تطبيقها: همزة قطع/وصل قاطعة، مش اجتهاد سياق
SAFE_EXTRA = {('بأذنه', 'بإذنه'), ('بأذنها', 'بإذنها'), ('بأذن', 'بإذن'),
              ('فان', 'فإن'), ('فانه', 'فإنه'), ('فانها', 'فإنها')}


def fix_hadith(body, freq, opts, out_rows, rel, num):
    lines = body.split('\n')
    changed = 0
    for ln, line in enumerate(lines, 1):
        fixes, _rev, _ex = SA.scan_line(line, freq, opts)
        spans = SA._spans(line)
        # أزواج SAFE_EXTRA بتيجي كـ«مراجعة» من المحرك — بناخدها هي بس
        fixes = list(fixes) + [r for r in _rev if (r[2], r[3]) in SAFE_EXTRA]
        todo = []
        for rule, col, orig, prop, why in fixes:
            in_q = any(a <= col < b for a, b, k in spans if k == 'q')
            cls, _typ = classify(rule, orig, prop, in_q)
            if cls != 'مؤكد' and (orig, prop) not in SAFE_EXTRA:
                continue
            if line[col:col + len(orig)] != orig:
                continue
            todo.append((col, orig, prop, rule))
        for col, orig, prop, rule in sorted(todo, key=lambda x: -x[0]):
            cur = lines[ln - 1]
            if cur[col:col + len(orig)] != orig:
                continue
            lines[ln - 1] = cur[:col] + prop + cur[col + len(orig):]
            out_rows.append({'file': rel, 'hadith': num, 'line': ln, 'rule': rule,
                             'before': orig, 'after': prop})
            changed += 1
    return '\n'.join(lines), changed


def main():
    ap = argparse.ArgumentParser(description='تطبيق التصحيحات المؤكدة على كتب الحديث')
    ap.add_argument('root', help='مجلد فيه ملفات الكتب (.js)')
    ap.add_argument('--out', required=True, help='مجلد الناتج (بنسخة الملفات المصححة)')
    ap.add_argument('--freq', default='')
    ap.add_argument('--apply', action='store_true', help='ينفّذ الكتابة (افتراضيًا dry-run)')
    ap.add_argument('--until-stable', action='store_true',
                    help='يلف لحد ما مفيش تغيير: نصوص الأحاديث، وبعدها كل الأقسام (عناوين)')
    ap.add_argument('--all-sections', action='store_true',
                    help='يصلّح كل الأقسام (عناوين الكتب والأبواب كمان) مش نصوص الأحاديث بس')
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    freq = SA.load_freq(a.freq) if a.freq else {}
    opts = {'min_freq': 25, 'vocalized': False}
    files = sorted(f for f in os.listdir(a.root) if f.endswith('.js'))
    if not files:
        print(json.dumps({'error': 'مفيش ملفات .js في ' + a.root}, ensure_ascii=False))
        return 1
    applied, per_file = [], []
    rounds = 0
    if a.until_stable:
        import subprocess
        cur = a.root
        last_written = ''
        while rounds < 6:
            rounds += 1
            out = os.path.join(a.out, '_r%d' % rounds)
            # كل جولة على **كل** الأقسام: نصوص الأحاديث + عناوين الكتب والأبواب.
            # مفيش توقف لأن الأحاديث نضيفة — العناوين بتتقاس في نفس الجولة.
            cmd = [sys.executable, os.path.abspath(__file__), cur, '--out', out,
                   '--freq', a.freq, '--apply', '--all-sections']
            r = subprocess.run(cmd, capture_output=True, text=True)
            if r.returncode != 0:
                print(r.stdout[-400:], r.stderr[-400:])
                return 1
            try:
                n = json.loads(r.stdout.strip().split('\n')[0])['applied_total']
            except Exception:
                n = 0
            print('جولة %d: %d تغيير' % (rounds, n))
            if not n:
                break
            cur = out
            last_written = out
        if last_written:
            print('wrote: ' + os.path.abspath(last_written))
        else:
            print('no changes — مفيش كتابة')
        return 0
    for fn in files:
        src = os.path.join(a.root, fn)
        txt = open(src, encoding='utf-8').read()
        before_n = len(applied)
        cursor = 0
        for _t, obj in SA.assignments(txt):
            _items = ([(pth, b, pth) for pth, b in SA.sections_of(obj)]
                      if a.all_sections else hadiths_of(obj))
            for num, body, _path in _items:
                enc = SA._enc(body)
                i = txt.find(enc, cursor)
                if i < 0:
                    continue
                new, n = fix_hadith(body, freq, opts, applied, fn, num)
                if n:
                    enc_new = SA._enc(new)
                    txt = txt[:i] + enc_new + txt[i + len(enc):]
                    cursor = i + len(enc_new)
                else:
                    cursor = i + len(enc)
        n_file = len(applied) - before_n
        per_file.append({'file': fn, 'applied': n_file})
        if n_file and a.apply:
            dst = os.path.abspath(os.path.join(a.out, fn))
            if not dst.startswith(os.path.abspath(a.out) + os.sep):
                print(json.dumps({'error': 'مسار الكتابة بره --out: ' + dst},
                                 ensure_ascii=False))
                return 1
            open(dst, 'w', encoding='utf-8').write(txt)
    with open(os.path.join(a.out, 'applied.tsv'), 'w', encoding='utf-8') as f:
        f.write('\t'.join(['الملف', 'رقم الحديث', 'السطر', 'القاعدة', 'قبل', 'بعد']) + '\n')
        for r in applied:
            f.write('\t'.join([r['file'], str(r['hadith']), str(r['line']), r['rule'],
                               str(r['before']).replace('\t', ' ')[:80],
                               str(r['after']).replace('\t', ' ')[:80]]) + '\n')
    summ = {'files': len(files), 'applied_total': len(applied),
            'files_changed': sum(1 for p in per_file if p['applied']),
            'dry_run': not a.apply, 'out': os.path.abspath(a.out),
            'top': sorted(per_file, key=lambda x: -x['applied'])[:5]}
    json.dump(summ, open(os.path.join(a.out, 'apply_summary.json'), 'w', encoding='utf-8'),
              ensure_ascii=False, indent=1)
    print(json.dumps(summ, ensure_ascii=False))
    print('wrote: ' + os.path.abspath(os.path.join(a.out, 'applied.tsv')))
    return 0


if __name__ == '__main__':
    sys.exit(main())
