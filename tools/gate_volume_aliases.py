#!/usr/bin/env python3
# © زاد المسلم · 2026
"""G_VOLUME — كل مفتاح مجلد في الكتالوج بيحلّ لكتاب موجود، وما بيوسّخش أسماء البحث.

السبب (٢١ ديسمبر ٢٠٢٦، قرار main): مفاتيح المجلدات (`omk1` · `ojl2` · `ibnqysalat1`) كانت
مش بتتحلّ، فـ٣١ مفتاح كانوا بيقفلوا على المستخدم. الحل خريطة تالتة (`volumeAliases`) يقراها
`book()` بس — **مش `aliases` ومش `aliasNames`**: لو دخلوا `aliasNames` هيبقى عندنا ١٢٥٠ اسم
بحث زبالة. البوابة دي بتفرض الاتنين.

  python3 tools/gate_volume_aliases.py --tree .
  python3 tools/gate_volume_aliases.py --canary
"""
import argparse
import json
import os
import shutil
import sys
import tempfile


def load(tree):
    d = json.load(open(os.path.join(tree, 'app/src/main/assets/oi_books.json'), encoding='utf-8'))
    rows = d.get('books', [])
    vol = [b for b in rows if b.get('volume_of')]
    keys = {str(b.get('key')) for b in rows if not b.get('volume_of')}
    return vol, keys


def check(tree, limit=10):
    vol, keys = load(tree)
    bad = []
    dangling = [v['key'] for v in vol if str(v.get('volume_of')) not in keys]
    if dangling:
        bad.append('%d مفتاح مجلد بيشاور على كتاب مش موجود: %s' % (len(dangling), ', '.join(map(str, dangling[:limit]))))
    # صف مجلد بيروح لـaliasNames ⇒ اسم بحث زبالة
    if any(v.get('alias') for v in vol):
        bad.append('%d صف مجلد فيه `alias` — ده بيغذّي aliasNames' % sum(1 for v in vol if v.get('alias')))
    if bad:
        return False, ' · '.join(bad)
    return True, 'volume_rows=%d · كلهم بيحلّوا · صفر منهم في aliasNames' % len(vol)


def canary():
    tmp = tempfile.mkdtemp(prefix='vol_canary_'); bad = 0
    try:
        def build(rows):
            os.makedirs(os.path.join(tmp, 'app/src/main/assets'), exist_ok=True)
            json.dump({'books': rows}, open(os.path.join(tmp, 'app/src/main/assets/oi_books.json'), 'w', encoding='utf-8'))

        build([{'key': 'a'}, {'key': 'a1', 'volume_of': 'ghost'}])
        ok, why = check(tmp)
        if ok: print('FAIL canary/dangling — البوابة قبلت مجلد بيشاور على كتاب مش موجود'); bad += 1
        else: print('PASS canary/dangling — %s' % why[:80])

        build([{'key': 'a'}, {'key': 'a1', 'volume_of': 'a', 'alias': 'a'}])
        ok, why = check(tmp)
        if ok: print('FAIL canary/alias — البوابة قبلت صف مجلد بيروح لـaliasNames'); bad += 1
        else: print('PASS canary/alias — %s' % why[:80])

        build([{'key': 'a'}, {'key': 'a1', 'volume_of': 'a'}, {'key': 'a2', 'volume_of': 'a'}])
        ok, why = check(tmp)
        if not ok: print('FAIL canary/positive — رفضت الشكل السليم: %s' % why[:80]); bad += 1
        else: print('PASS canary/positive — الشكل السليم عدّى')

        print('CANARY %s — %d حالة فشلت' % ('FAIL' if bad else 'OK', bad))
        return 1 if bad else 0
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='.')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.canary:
        return canary()
    ok, why = check(a.tree)
    print(('volume-aliases: PASS — ' if ok else 'volume-aliases: FAIL — ') + why)
    return 0 if ok else 1


if __name__ == '__main__':
    sys.exit(main())
