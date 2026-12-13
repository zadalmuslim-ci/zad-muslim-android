#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G346 — G-HIDDEN-REASON — كتاب مخفي بلا سبب مصنّف = كتاب ضايع ومحدش عارف.

2026-12-13: `mkht` · `mysr` · `hisn` كانوا `hidden=True` ورخصتهم «غير موثّقة» — يعني المستخدم
مكانش شايفهم خالص بدل ما يشوفهم وعليهم علامة. القاعدة: **الإخفاء مش علامة**. الإخفاء مسموح
للمكرر بس (كتاب تاني مش موجود أصلًا)؛ الرخصة غير الموثّقة والنص الناقص يبانوا بعلامة.

اللي بتقيسه:
  1. كل صف `hidden=True` في الكتالوج له سطر في `tools/HIDDEN_BOOKS.tsv`  (مفيش مخفي مجهول)
  2. تصنيف السطر من المجموعة المسموحة: مكرر · رخصة غير موثّقة · نص ناقص
     («سبب تاني» = غير مصنّف ⇒ FAIL)
  3. أي سطر في القايمة مالوش صف مخفي في الكتالوج = FAIL بالاسم

صفر مدخلات = MISSING مش PASS.
  python3 tools/gate_hidden_reason.py
  python3 tools/gate_hidden_reason.py --selftest   # كاناري: يشيل سطر ⇒ لازم FAIL
"""
import argparse, json, os, re, sys
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAT = os.path.join(ROOT, 'app/src/main/assets/oi_books.json')
REG = os.path.join(ROOT, 'tools/HIDDEN_BOOKS.tsv')
ALLOWED = {'مكرر', 'رخصة غير موثّقة', 'نص ناقص'}


def load_reg(path=REG):
    out = {}
    for line in open(path, encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        p = line.rstrip('\n').split('\t')
        if len(p) >= 3:
            out[p[0].strip()] = (p[2].strip(), (p[4].strip() if len(p) > 4 else ''))
    return out


def run(cat_path=CAT, reg_path=REG):
    reg = load_reg(reg_path)
    if not reg:
        return 'MISSING', ['القايمة فاضية — مفيش حاجة نقيسها']
    books = {b.get('key'): b for b in (json.load(open(cat_path, encoding='utf-8')).get('books') or [])}
    hidden = {k: b for k, b in books.items() if b.get('hidden')}
    bad = []
    for k, b in hidden.items():
        if k not in reg:
            bad.append('%s: مخفي ومش في HIDDEN_BOOKS.tsv — سبب مجهول' % k)
        elif reg[k][0] not in ALLOWED:
            bad.append('%s: تصنيف غير مصنّف (%r) — يتصنّف أو يبان بعلامة' % (k, reg[k][0]))
        elif reg[k][0] == 'مكرر':
            # 2026-12-13: «مكرر» بلا اسم الزوج تصنيف ناقص — الزوج لازم يتسمّى ويكون ظاهر،
            # وإلا الكتابين ممكن يكونوا مخفيين مع بعض ومحدش شايف الكتاب أصلًا.
            m = re.search(r'مكرر لـ(\S+)', reg[k][1])
            if not m:
                bad.append('%s: مكرر بلا اسم الزوج في السبب (%r)' % (k, reg[k][1]))
            else:
                tw = m.group(1)
                if tw not in books:
                    bad.append('%s: الزوج %s مش في الكتالوج' % (k, tw))
                elif books[tw].get('hidden'):
                    bad.append('%s: الزوج %s مخفي كمان — مفيش نسخة ظاهرة' % (k, tw))
    for k in reg:
        if k not in hidden:
            bad.append('%s: في القايمة ومش مخفي في الكتالوج' % k)
    return ('PASS' if not bad else 'FAIL'), bad


def main():
    ap = argparse.ArgumentParser(); ap.add_argument('--selftest', action='store_true'); a = ap.parse_args()
    if a.selftest:
        import tempfile
        reg = load_reg()
        if not reg:
            print('CANARY: القايمة فاضية'); return 2
        lines = [l for l in open(REG, encoding='utf-8') if not l.startswith('#')]
        tmp = tempfile.mkdtemp(); p = os.path.join(tmp, 'h.tsv')
        open(p, 'w', encoding='utf-8').write(''.join(lines[1:]))     # نشيل أول سطر
        v, bad = run(reg_path=p)
        print('CANARY: سطر متشال ⇒ %s %s' % (v, bad[:1]))
        return 0 if v == 'FAIL' else 1
    v, bad = run()
    print('G-HIDDEN-REASON %s hidden=%d rows=%d bad=%d' % (v, sum(1 for b in json.load(open(CAT, encoding='utf-8')).get('books') or [] if b.get('hidden')), len(load_reg()), len(bad)))
    for x in bad:
        print('  ' + x)
    return 0 if v == 'PASS' else 1


if __name__ == '__main__':
    sys.exit(main())
