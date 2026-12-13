#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G365 — بوابة بصمات الحزم: الجدول = الملفات = CorpusImport.

`tools/pin_pack.py` كان أداة «بيشغّلها حد لما يفتكر». البوابة دي بتخليها بوابة: `--check` بيفشل
لو صف في `tools/PACK_SHA256.txt` مش مطابق للملف على الديسك، أو الحزمة المشحونة ناقصة، أو صف
`zad_corpus.pack` مش مطابق لـ`CorpusImport.EXPECTED_SHA/BYTES`. غياب الحزمة الخارجية بيتطبع
UNVERIFIED (مش PASS صامت)، والحداثة مسؤولية G364.
"""
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else (os.environ.get('ZAD_TREE') or '.')
    env = dict(os.environ)
    env['ZAD_ROOT'] = root
    p = subprocess.run([sys.executable, os.path.join(HERE, 'pin_pack.py'), '--check',
                        '--allow-absent-external'], capture_output=True, text=True, env=env)
    out = (p.stdout or '') + (p.stderr or '')
    for line in out.strip().split('\n')[-4:]:
        print(line)
    return p.returncode


if __name__ == '__main__':
    sys.exit(main())
