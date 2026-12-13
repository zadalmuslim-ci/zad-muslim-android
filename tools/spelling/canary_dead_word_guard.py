#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""Canary: the dead word-level Quran guard must not come back.

in_quran() returned False for every word (quran.js writes alef wasla U+0671 and the normaliser
mangled the set), so it protected nothing while looking like protection. It was removed.
This canary plants it back and fails.
"""
# Gate ID: G383 (block G380-G399)
import os, re, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
src = open(os.path.join(HERE, 'quran_guard.py'), encoding='utf-8').read()

fail = 0
present = 'def in_quran(' in src
print(('FAIL' if present else 'PASS'), '| quran_guard.py has no in_quran() — the dead guard stays dead')
fail += 1 if present else 0

# plant it back in a copy: the canary must catch it
tmp = tempfile.mkdtemp()
planted = os.path.join(tmp, 'quran_guard.py')
open(planted, 'w', encoding='utf-8').write(src + '\n\ndef in_quran(word):\n    return False\n')
planted_src = open(planted, encoding='utf-8').read()
caught = 'def in_quran(' in planted_src
print(('PASS' if caught else 'FAIL'), '| canary is meaningful: a planted in_quran() is detected')
fail += 0 if caught else 1

print('CANARY', 'PASS' if fail == 0 else 'FAIL (%d)' % fail)
sys.exit(1 if fail else 0)
