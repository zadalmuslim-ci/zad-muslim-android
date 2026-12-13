#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G344 — G-LIC-UNVERIFIED — كتاب رخصته غير موثّقة لازم يبان للمستخدم، مش يتشال ومش يتخبّى.

السبب الجذري اللي البوابة دي بتمنعه (2026-12-13): `mkht` · `mysr` · `hisn` نصّهم مشحون في التطبيق
ورخصتهم «غير موثّقة» (سجل `tools/UNVERIFIED_LICENSES.tsv`). القاعدة عند محمد: مفيش حذف ومفيش إخفاء
بلا سبب ظاهر — فالكتاب يفضل في المكتبة، بس **المستخدم يعرف** إن رخصته غير موثّقة.

اللي بتقيسه:
  لكل صف في `tools/UNVERIFIED_LICENSES.tsv`:
    1. الصف موجود في `oi_books.json`           (مش اختفى)
    2. مش مخفي (`hidden` فاضي/false)            (مش اتخبّى)
    3. `flag` فيه نص العلامة                   (العلم ظاهر — `OiLib.kt:516` بيرسم `flag` في صف المكتبة)
  + صف في السجل مالوش كتاب = FAIL بالاسم.

صفر مدخلات = MISSING مش PASS: سجل فاضي معناه «مفيش حاجة نقيسها»، مش «كله تمام».

  python3 tools/gate_unverified_licences.py            # PASS/FAIL
  python3 tools/gate_unverified_licences.py --selftest # كاناري: يشيل العلامة ⇒ لازم FAIL
"""
import argparse
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CAT = os.path.join(ROOT, 'app/src/main/assets/oi_books.json')
REG = os.path.join(ROOT, 'tools/UNVERIFIED_LICENSES.tsv')
MARK = 'غير موثّقة'


def load_reg(path=REG):
    out = []
    for line in open(path, encoding='utf-8'):
        if line.startswith('#') or not line.strip():
            continue
        p = line.rstrip('\n').split('\t')
        out.append({'key': p[0].strip(), 'marker': (p[5].strip() if len(p) > 5 else MARK)})
    return out


def run(cat_path=CAT, reg_path=REG):
    reg = load_reg(reg_path)
    if not reg:
        return 'MISSING', ['السجل فاضي — مفيش صف نقيسه']
    books = {b.get('key'): b for b in json.load(open(cat_path, encoding='utf-8')).get('books') or []}
    bad = []
    for r in reg:
        b = books.get(r['key'])
        if b is None:
            bad.append('%s: الصف مش في الكتالوج' % r['key'])
            continue
        if b.get('hidden'):
            bad.append('%s: مخفي (hidden) — الإخفاء مش علامة' % r['key'])
        flag = (b.get('flag') or '')
        if MARK not in flag:
            bad.append('%s: flag=%r مفيهوش العلامة «%s» — المستخدم مش هيعرف' % (r['key'], flag, MARK))
    return ('PASS' if not bad else 'FAIL'), bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--selftest', action='store_true')
    a = ap.parse_args()
    if a.selftest:
        import tempfile
        reg = load_reg()
        if not reg:
            print('CANARY: السجل فاضي — مش قادر أزرع الغلطة')
            return 2
        cat = json.load(open(CAT, encoding='utf-8'))
        for b in cat['books']:
            if b.get('key') == reg[0]['key']:
                b['flag'] = ''                      # نزرع الغلطة: نشيل العلامة
        tmp = tempfile.mkdtemp()
        p = os.path.join(tmp, 'oi_books.json')
        json.dump(cat, open(p, 'w', encoding='utf-8'), ensure_ascii=False)
        verdict, bad = run(cat_path=p)
        print('CANARY: علامة متشالة (%s) ⇒ %s %s' % (reg[0]['key'], verdict, bad[:2]))
        return 0 if verdict == 'FAIL' else 1
    verdict, bad = run()
    print('G-LIC-UNVERIFIED %s rows=%d bad=%d' % (verdict, len(load_reg()), len(bad)))
    for b in bad:
        print('  ' + b)
    return 0 if verdict == 'PASS' else 1


if __name__ == '__main__':
    sys.exit(main())
