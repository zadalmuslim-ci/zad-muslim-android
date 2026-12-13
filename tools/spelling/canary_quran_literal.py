#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary for the literal Quran gate. Both directions must be planted and both must pass:
a paragraph carrying a quote is skipped, and a paragraph without one is editable."""
# Gate ID: G385 (block G380-G399)
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from quran_literal import Gate

TREE = os.environ.get('ZAD_TREE', '.')
g = Gate(os.path.join(TREE, 'app/src/main/assets/quran.js'))

CASES = [
    # a real ayah with no marker anywhere near it — the case that started all this
    ('وقال تعالى في كتابه أن يقتلو ا أو يصلبو ا أو تقطع أيديهم وأرجلهم', True,
     'unmarked ayah (al-Ma\'idah 33 wording) must be protected'),
    ('قال تعالى {يا أيها الرسل كلوا من الطيبات}', True, 'braced ayah must be protected'),
    ('قوله عز وجل في سورة البقرة', True, 'marker phrase must be protected'),
    ('وأما بيع الثمر قبل بدو صلاحه فقد اختلف الفقهاء في جوازه على قولين مشهورين', False,
     'ordinary fiqh text with no quote must stay editable'),
    ('قال الشافعي رحمه الله في الأم باب بيع الغرر لا يصح', False,
     'hadith/fiqh wording outside the mushaf must stay editable'),
]

fail = 0
for text, want, why in CASES:
    got, reason = g.protected(text)
    ok = got == want
    fail += 0 if ok else 1
    print(('PASS' if ok else 'FAIL'), '|', why, '| protected =', got, '(expected', str(want) + ')', '|', reason[:60])

print('mushaf shingles:', len(g.shingles))
print('CANARY', 'PASS' if fail == 0 else 'FAIL (%d)' % fail)
sys.exit(1 if fail else 0)
