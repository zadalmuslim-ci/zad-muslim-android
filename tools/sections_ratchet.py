#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""sections_ratchet.py — بوابة الأقسام بسقف متحرك ودَين مسمّى (قرار المالك ١٢ ديسمبر ٢٠٢٦).

ليه بوابة وليه سقف متحرك
------------------------
`section_dup_gate.py` بحد ثابت ٢٫٥ كان هيبقى أحمر من أول يوم على `shifa01` (٢٫٧٣) — وده عيب معروف
ومعدود في G124. بوابة حمرا من أول يوم بتعلّم الناس يتجاهلوا الأحمر. وبوابة بتعدّي وهي مش شايفة حاجة
أسوأ. الحل: **السقف هو المقيس**، والدَين مكتوب بالاسم.

القواعد (كلها لازم تتحقق)
------------------------
 ١. كتاب نسبته زادت عن البيسلاين ولو ٠٫٠١ ⇒ **أحمر**. ده اللي بيمنع الانحدار.
 ٢. كتاب جديد (مش في البيسلاين) ونسبته ≥ ٢٫٥ ⇒ **أحمر**. مفيش كتاب متضخّم يدخل الشجرة.
 ٣. كتاب نسبته ≥ ٢٫٥ ومش في `tools/SECTIONS_DEBT.tsv` ⇒ **أحمر** (العيب لازم يكون مسمّى بسبب).
 ٤. البيسلاين **ينزل بس**: `--ratchet` بياخد الأقل بين الحالي والمقيس، ويرفض أي ارتفاع.

الاستخدام:
  sections_ratchet.py --scan DIR [--baseline F] [--debt F] [--csv OUT]
  sections_ratchet.py --scan DIR --ratchet
أكواد الخروج: ٠ تمام · ١ انحدار/دَين ناقص/كتاب جديد متضخّم · ٢ خطأ استخدام · ٣ محاولة رفع البيسلاين.
"""
import argparse
import csv
import os
import subprocess
import sys
import tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
SCAN = os.path.join(HERE, 'section_dup_gate.py')
DEFAULT_BASELINE = os.path.join(HERE, 'sections_baseline.tsv')
DEFAULT_DEBT = os.path.join(HERE, 'SECTIONS_DEBT.tsv')
MAX_RATIO = 2.5
TOLERANCE = 0.01


def read_tsv(path, min_cols=2):
    out = {}
    if not os.path.isfile(path):
        return out
    with open(path, encoding='utf-8') as fh:
        for ln in fh:
            if not ln.strip() or ln.startswith('#'):
                continue
            q = ln.rstrip('\n').split('\t')
            if len(q) < min_cols:
                continue
            try:
                out[q[0]] = float(q[1])
            except ValueError:
                continue
    return out


def scan(root, csv_out):
    r = subprocess.run([sys.executable, SCAN, '--scan', root, '--csv', csv_out],
                       capture_output=True, text=True)
    if not os.path.isfile(csv_out):
        sys.exit('sections_ratchet: الفحص ما كتبش CSV — rc=%d · %s' % (r.returncode, (r.stderr or r.stdout)[-300:]))
    rows = []
    with open(csv_out, encoding='utf-8') as fh:
        for q in csv.DictReader(fh):
            if q.get('parse') != 'ok':
                continue
            try:
                secs = int(q['sections']); ratio = float(q['ratio'])
            except (KeyError, ValueError):
                continue
            if secs <= 0:
                continue
            rows.append((q['file'], ratio))
    return rows, r


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--scan', required=True)
    ap.add_argument('--baseline', default=DEFAULT_BASELINE)
    ap.add_argument('--debt', default=DEFAULT_DEBT)
    ap.add_argument('--csv', default='')
    ap.add_argument('--ratchet', action='store_true')
    a = ap.parse_args()

    csv_out = a.csv or os.path.join(tempfile.mkdtemp(prefix='sections-'), 'scan.csv')
    rows, _r = scan(a.scan, csv_out)
    if not rows:
        sys.exit('sections_ratchet: صفر كتاب مقيس — البوابة مش قادرة تقيس')

    baseline = read_tsv(a.baseline)
    debt = read_tsv(a.debt, min_cols=2)

    if a.ratchet:
        raised = [n for n, v in rows if n in baseline and v > baseline[n] + 1e-9]
        if raised:
            sys.exit('sections_ratchet: رفض — البيسلاين ينزل بس. محاولة رفع: ' + ' · '.join(raised[:5]))
        new = dict(baseline)
        for n, v in rows:
            new[n] = min(new.get(n, v), v) if n in new else v
        with open(a.baseline, 'w', encoding='utf-8') as fh:
            fh.write('# file\tratio — البيسلاين المقيس. --ratchet بينزّل بس.\n')
            for n in sorted(new):
                fh.write('%s\t%.4f\n' % (n, new[n]))
        print('ratchet: %d كتاب · نزل %d · صفر رفع' %
              (len(new), sum(1 for n, v in rows if n in baseline and v < baseline[n])))
        return 0

    regress, new_fat, undeclared = [], [], []
    for n, v in sorted(rows):
        b = baseline.get(n)
        if b is None:
            if v >= MAX_RATIO:
                new_fat.append('%s %.2f' % (n, v))
            continue
        if v > b + TOLERANCE:
            regress.append('%s %.2f→%.2f' % (n, b, v))
        if v >= MAX_RATIO and n not in debt:
            undeclared.append('%s %.2f' % (n, v))
    head = 'كتب=%d · بيسلاين=%d · دَين=%d' % (len(rows), len(baseline), len(debt))
    if regress or new_fat or undeclared:
        parts = [head]
        if regress:
            parts.append('انحدار=%d (%s)' % (len(regress), ' · '.join(regress[:5])))
        if new_fat:
            parts.append('جديد فوق السقف=%d (%s)' % (len(new_fat), ' · '.join(new_fat[:5])))
        if undeclared:
            parts.append('فوق السقف وبلا سبب في SECTIONS_DEBT=%d (%s)' % (len(undeclared), ' · '.join(undeclared[:5])))
        print('FAIL: ' + ' — '.join(parts))
        return 1
    print('PASS: ' + head + ' — صفر انحدار · صفر كتاب جديد متضخّم · كل ما فوق السقف مسمّى')
    return 0


if __name__ == '__main__':
    sys.exit(main())
