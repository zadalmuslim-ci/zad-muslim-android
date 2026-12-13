#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary for the Quran brace guard in rule_corrector.

A gate that never fails on a planted defect is not a gate. This one plants the defect:
the v7 wrapper's `||{}` must NOT protect a book, and a real Quran brace MUST.
"""
# Gate ID: G381 (block G380-G399)
import sys, os
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from rule_corrector import rows_have_brace

CASES = [
    # (rows, expected, why)
    ([['', 'نص عادي بلا أقواس']], False, 'clean text is auditable'),
    ([['', 'قال تعالى: {يا أيها الناس} ثم كلام']], True, 'a Quran span in one row protects the file'),
    ([['', '{بداية الآية'], ['', 'نهاية الآية}']], True, 'a span crossing two rows still protects the file'),
    ([['', 'شىء من الكلام']], False, 'the word شىء is not a brace'),
]
# the defect this canary exists for: the raw-file check trips on the JS wrapper
WRAPPER = 'DB.oi=window.DB.oi||{};DB.oi["x"]=[["","نص عادي"]];'

fail = 0
for rows, want, why in CASES:
    got = rows_have_brace(rows)
    ok = got == want
    fail += 0 if ok else 1
    print(('PASS' if ok else 'FAIL'), '|', why, '| rows_have_brace =', got, 'expected', want)

wrapper_trips = any(ch in WRAPPER for ch in '{}')
print(('PASS' if wrapper_trips else 'FAIL'), '| canary is meaningful: the raw-file check WOULD trip on the v7 wrapper')
fail += 0 if wrapper_trips else 1

print('CANARY', 'PASS' if fail == 0 else 'FAIL (%d)' % fail)
sys.exit(1 if fail else 0)
