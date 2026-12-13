#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary: a truncated model answer must be REJECTED, and the reject must be counted."""
# Gate ID: G384 (block G380-G399)
import os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from model_output import Tally, parse_suggestions, Rejected

CASES = [
    ('[{"w":"إبن","fix":"ابن"}]', 'accept', 'complete json array'),
    ('[{"w":"إبن","fix":"ابن"}, {"w":"إسم","fix":"اس', 'reject', 'truncated json array'),
    ('إبن|ابن\nإسم|اسم', 'accept', 'line format'),
    ('إبن|ابن\nإسم|اس', 'accept', 'line format survives truncation by design'),
    ('', 'reject', 'empty response'),
    ('لا شيء', 'accept', 'explicit empty answer'),
]
fail = 0
for text, want, why in CASES:
    try:
        parse_suggestions(text)
        got = 'accept'
    except Rejected:
        got = 'reject'
    ok = got == want
    fail += 0 if ok else 1
    print(('PASS' if ok else 'FAIL'), '|', why, '|', got)

t = Tally()
t.parse('[{"w":"إبن","fix":"ابن"}, {"w":"إسم","fix":"اس')
t.parse('')
print(('PASS' if t.rejected == 2 else 'FAIL'), '| rejects are counted: %d (reasons %s)' % (t.rejected, list(t.reasons)))
fail += 0 if t.rejected == 2 else 1

print('CANARY', 'PASS' if fail == 0 else 'FAIL (%d)' % fail)
sys.exit(1 if fail else 0)
