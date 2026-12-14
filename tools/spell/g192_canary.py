#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاناري G192 — يتأكد إن البوابة بتمسك، مش بس موجودة.

الحاجة اللي بيحمي منها: `applied` بيبقى صفر على الشجرة الحقيقية، فالبوابة خضرا دايمًا. لو
محدش قاس إنها بتحمرّ لما يحمرّ، تبقى سطر في ملف.

الحالات:
  ١) صف `applied` والكلمة القديمة لسه في نص الفقرة ⇒ **لازم تفشل** وتسمّي الملف والكلمة.
  ٢) نفس الصف بـ`pending` ⇒ **لازم تعدّي** (ما اشتغلتش ≠ رجعت).
  ٣) صف `applied` والكلمة القديمة اختفت ⇒ **لازم تعدّي**.
  ٤) لوج بلا عمود `status` ⇒ **لازم تفشل** (إعداد ناقص، مش تخطّي).
  ٥) `status` بقيمة غريبة ⇒ **لازم تفشل**.
  ٦) `status` شبه الصح (`appliedd` · `PENDING`) ⇒ **لازم تفشل** — النص الغلط القريب أخطر من الغياب.
  ٧) الحالات اللي مش بتتقاس (`rejected-by-source` · `unmeasured` · `stale` · `rejected-by-ratio` ·
     `excluded-by-policy`) والكلمة القديمة **لسه موجودة** ⇒ **لازم تعدّي**، والكلمة القديمة تفضل
     زي ما هي — البوابة مش بتصلّح ولا بتقيس اللي مصدره مش موجود.
  ٨) والعدادات لازم تبان في السطر: `unmeasured` و`stale` عمرهم ما يتخفّوا ورا أخضر.
"""
import json
import lzma
import os
import re
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from g192_status import G192

BOOK = 'app/src/main/assets/vol/data/oi_lz/t1.lzma'


def make_tree(status, body_text, with_status=True, header_status='status', note=None):
    root = tempfile.mkdtemp(prefix='g192c-')
    p = os.path.join(root, BOOK)
    os.makedirs(os.path.dirname(p), exist_ok=True)
    rows = [["باب", body_text]]
    raw = ('window.DB=window.DB||{};DB.oi=DB.oi||{};DB.oi["t1"]='
           + json.dumps(rows, ensure_ascii=False) + ';')
    open(p, 'wb').write(lzma.compress(raw.encode('utf-8'), format=lzma.FORMAT_ALONE))
    head = 'path,line,kind,before,after,count'
    line = BOOK + ',0,كلمة,لاكن,لكن,1'
    if with_status:
        head += ',' + header_status
        line += ',' + status
    if note is not None:
        head += ',note'
        line += ',' + note
    open(os.path.join(root, 'spelling_log.csv'), 'w', encoding='utf-8').write(head + '\n' + line + '\n')
    return root


# (اسم الحالة، status، نص الفقرة، لازم تعدّي؟، كلمة لازم تظهر في الرسالة)
CASES = [
    ('applied + الكلمة لسه موجودة', 'applied', 'قال المؤلف لاكن الصواب', False, 'رجعت غلط'),
    ('pending + الكلمة لسه موجودة', 'pending', 'قال المؤلف لاكن الصواب', True, 'pending=1'),
    ('applied + الكلمة اتصلحت', 'applied', 'قال المؤلف لكن الصواب', True, 'applied=1'),
    ('applied + status مش معروف', 'تم', 'قال المؤلف لاكن الصواب', False, 'مش معروف'),
    # النص الغلط اللي شبه الصح أخطر من الغياب: قيمة معروفة الشكل ومش من السبع
    ('appliedd (شبه applied)', 'appliedd', 'قال المؤلف لكن الصواب', False, 'مش معروف'),
    ('PENDING (حالة مختلفة)', 'PENDING', 'قال المؤلف لكن الصواب', False, 'مش معروف'),
    # اللي مش بيتقاس: الكلمة القديمة تفضل في النص والبوابة تعدّي، والعدد يبان
    ('rejected-by-source + الكلمة موجودة', 'rejected-by-source', 'قال المؤلف لاكن الصواب', True,
     'rejected-by-source=1'),
    ('unmeasured + الكلمة موجودة', 'unmeasured', 'قال المؤلف لاكن الصواب', True, 'unmeasured=1'),
    ('rejected-by-ratio + الكلمة موجودة', 'rejected-by-ratio', 'قال المؤلف لاكن الصواب', True,
     'rejected-by-ratio=1'),
    ('excluded-by-policy + الكلمة موجودة', 'excluded-by-policy', 'قال المؤلف لاكن الصواب', True,
     'excluded-by-policy=1'),
]

fails = []
for name, status, body, want_pass, must in CASES:
    root = make_tree(status, body)
    ok, msg = G192(root)
    shutil.rmtree(root, ignore_errors=True)
    got = bool(ok)
    good = got == want_pass and (must in msg)
    print('%-38s want=%-5s got=%-5s %s | %s' % (name, want_pass, got, 'OK' if good else 'BAD', msg[:95]))
    if not good:
        fails.append(name)

# stale + note: يعدّي، والسبب يبان في السطر
root = make_tree('stale', 'قال المؤلف لاكن الصواب', note='word-elsewhere')
ok, msg = G192(root)
shutil.rmtree(root, ignore_errors=True)
good = bool(ok) and 'stale=1' in msg and 'word-elsewhere=1' in msg
print('%-38s want=%-5s got=%-5s %s | %s' % ('stale + note', True, bool(ok), 'OK' if good else 'BAD', msg[:95]))
if not good:
    fails.append('stale+note')

# طبقة إملاء فوق نص الكتب ⇒ لازم تفشل مهما كان اللوج نضيف
root = make_tree('applied', 'قال المؤلف لكن الصواب')
lp = os.path.join(root, 'app/src/main/assets/vol/data/oi_fix')
os.makedirs(lp, exist_ok=True)
open(os.path.join(lp, 't1.json'), 'w', encoding='utf-8').write(
    json.dumps({'v': 1, 'book': 'x', 'cat': 'x', 'edits': [[0, 1, 0, 'لاكن', 'لكن']]}, ensure_ascii=False))
ok, msg = G192(root)
shutil.rmtree(root, ignore_errors=True)
good = (not ok) and 'طبقة' in msg
print('%-38s want=%-5s got=%-5s %s | %s' % ('طبقة إملاء موجودة', False, bool(ok), 'OK' if good else 'BAD', msg[:95]))
if not good:
    fails.append('layer-present')

root = make_tree('applied', 'قال المؤلف لاكن الصواب', with_status=False)
ok, msg = G192(root)
shutil.rmtree(root, ignore_errors=True)
print('%-38s want=%-5s got=%-5s | %s' % ('لوج بلا عمود status', False, bool(ok), msg[:95]))
if ok:
    fails.append('no-status-column')

print('CANARY ' + ('PASS' if not fails else 'FAIL: ' + ', '.join(fails)))
sys.exit(0 if not fails else 1)
