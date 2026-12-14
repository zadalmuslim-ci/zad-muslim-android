#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""كاناري G192 — يتأكد إن البوابة بتمسك، مش بس موجودة.

الحاجة اللي بيحمي منها: `applied = 0` على الشجرة الحقيقية، فالبوابة خضرا دايمًا. لو محدش
قاس إنها بتحمرّ لما يحمرّ، تبقى سطر في ملف.

الحالات:
  ١) صف `applied` والكلمة القديمة لسه في نص الفقرة ⇒ **لازم تفشل** وتسمّي الملف والكلمة.
  ٢) نفس الصف بـ`pending` ⇒ **لازم تعدّي** (ما اشتغلتش ≠ رجعت).
  ٣) صف `applied` والكلمة القديمة اختفت ⇒ **لازم تعدّي**.
  ٤) لوج بلا عمود `status` ⇒ **لازم تفشل** (إعداد ناقص، مش تخطّي).
  ٥) `status` بقيمة غريبة ⇒ **لازم تفشل**.
  ٦) `status` شبه الصح (`appliedd` · `PENDING`) ⇒ **لازم تفشل** — النص الغلط القريب أخطر من الغياب.
"""
import json
import lzma
import os
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from g192_status import G192

BOOK = 'app/src/main/assets/vol/data/oi_lz/t1.lzma'


def make_tree(status, body_text, with_status=True, header_status='status'):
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
    open(os.path.join(root, 'spelling_log.csv'), 'w', encoding='utf-8').write(head + '\n' + line + '\n')
    return root


CASES = [
    ('applied + الكلمة لسه موجودة', 'applied', 'قال المؤلف لاكن الصواب', False),
    ('pending + الكلمة لسه موجودة', 'pending', 'قال المؤلف لاكن الصواب', True),
    ('applied + الكلمة اتصلحت', 'applied', 'قال المؤلف لكن الصواب', True),
    ('applied + status مش معروف', 'تم', 'قال المؤلف لاكن الصواب', False),
    # النص الغلط اللي شبه الصح أخطر من الغياب: قيمة معروفة الشكل ومش من الأربعة
    ('appliedd (شبه applied)', 'appliedd', 'قال المؤلف لكن الصواب', False),
    ('PENDING (حالة مختلفة)', 'PENDING', 'قال المؤلف لكن الصواب', False),
]

fails = []
for name, status, body, want_pass in CASES:
    root = make_tree(status, body)
    ok, msg = G192(root)
    shutil.rmtree(root, ignore_errors=True)
    got = bool(ok)
    print('%-32s want=%-5s got=%-5s | %s' % (name, want_pass, got, msg[:90]))
    if got != want_pass:
        fails.append(name)

root = make_tree('applied', 'قال المؤلف لاكن الصواب', with_status=False)
ok, msg = G192(root)
shutil.rmtree(root, ignore_errors=True)
print('%-32s want=%-5s got=%-5s | %s' % ('لوج بلا عمود status', False, bool(ok), msg[:90]))
if ok:
    fails.append('no-status-column')

print('CANARY ' + ('PASS' if not fails else 'FAIL: ' + ', '.join(fails)))
sys.exit(0 if not fails else 1)
