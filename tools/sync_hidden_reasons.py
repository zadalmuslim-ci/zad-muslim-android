#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# © زاد المسلم · 2026
"""G184: الكتاب المخفي ونصّه مشحون لازم يكون له سبب مسجّل في `oi_books.json`.

السبب مش بيتألّف هنا — بيتنقل من `tools/HIDDEN.tsv` (السجل اللي فيه سبب مكتوب ودليل لكل صف مخفي).
الأداة بتضيف حقل `reason` للصفوف المخفية بس، وبتقف بخطأ لو كتاب مخفي مش موجود في السجل:
**صفر تغطية = FAIL، مش نجاح.**

  python3 tools/sync_hidden_reasons.py --tree .           # يكتب
  python3 tools/sync_hidden_reasons.py --tree . --check   # يقول هيتغيّر إيه بس
"""
import argparse, json, os, sys

LEDGER = os.path.join('tools', 'HIDDEN.tsv')
BOOKS = os.path.join('app', 'src', 'main', 'assets', 'oi_books.json')


def ledger(root):
    out = {}
    p = os.path.join(root, LEDGER)
    if not os.path.isfile(p):
        return None
    for ln in open(p, encoding='utf-8'):
        if ln.startswith('#') or not ln.strip():
            continue
        f = ln.rstrip('\n').split('\t')
        if not f or not f[0]:
            continue
        kind = f[2] if len(f) > 2 else ''
        # عمود `reason_source` هو المرجع: الصف المعتمد للنسخة التانية/المرادف، أو الموديول لصف الشاشة.
        # قبل كده كان بيتشال، فالسبب المكتوب في الـjson كان لافتة بلا مرجع («نسخة تانية» بلا اسم النسخة الأولى).
        src = f[3].strip() if len(f) > 3 else ''
        note = f[6] if len(f) > 6 else ''
        head = kind + (' [' + src + ']' if src else '')
        out[f[0]] = (head + ' — ' + note).strip(' —') if note else head
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--check', action='store_true')
    a = ap.parse_args()
    led = ledger(a.tree)
    if led is None:
        print('UNMEASURED: %s مش موجود — مفيش سبب يتنقل' % LEDGER)
        return 2
    bp = os.path.join(a.tree, BOOKS)
    doc = json.load(open(bp, encoding='utf-8'))
    books = doc.get('books') or []
    if not books:
        print('UNMEASURED: صفر كتاب في %s' % BOOKS)
        return 2
    hidden = [b for b in books if b.get('hidden')]
    missing = [b['key'] for b in hidden if b['key'] not in led]
    changed = 0
    for b in hidden:
        want = led.get(b['key'])
        if want and str(b.get('reason') or '') != want:
            b['reason'] = want
            changed += 1
    print('مخفي=%d · في السجل=%d · بلا سجل=%d · هيتكتب=%d' % (
        len(hidden), sum(1 for b in hidden if b['key'] in led), len(missing), changed))
    if missing:
        print('FAIL: مخفي بلا سجل — ' + ' · '.join(missing[:12]))
        return 1
    if a.check or not changed:
        return 0
    tmp = bp + '.tmp'
    with open(tmp, 'w', encoding='utf-8') as fh:
        json.dump(doc, fh, ensure_ascii=False, indent=1)
        fh.write('\n')
    os.replace(tmp, bp)
    print('اتكتب %d سبب في %s' % (changed, BOOKS))
    return 0


if __name__ == '__main__':
    sys.exit(main())
