#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""seal_and_record — الخطوة الواحدة: تختم · تولّد البصمات · تسجّل الملفات المولّدة.

ليه (أمر main 2026-12-14): السلسلة كانت نصين — `sync_pins.py` بيولّد `Integrity.kt` و`assets_sha256.txt`،
و`tools/gate/gate_generated_files.py --record` بيكتب سجل `tools/gate/generated_files.tsv`.
**ومفيش حاجة كانت بتنادي الاتنين مع بعض**، فأي تغيير محتوى كان بيكتب البصمات ويسيب السجل قديم
⇒ G233 يقول `HAND_EDITED` ⇒ عيلة «اتغيّر بعد الختم» (G233 · G58 · G84 · G67) كلها حمرا.

القاعدة: مفيش كتابة بصمات من بره الخطوة دي. `sync_pins.py --write` بيرفض إلا لو
`ZAD_SEAL_RECORD=1` (اللي السكربت ده بيحطه).

  python3 tools/seal_and_record.py [tree] [--seal]
    --seal   كمان يشغّل tools/stage_packs.py (ختم الباكات + keys.bin) قبل التوليد
كود الخروج: ٠ = البصمات والسجل متزامنين · غير كده فشل.
"""
import os
import subprocess
import sys

ROOT = os.path.abspath(sys.argv[1]) if len(sys.argv) > 1 and not sys.argv[1].startswith('-') else os.getcwd()
TOOLS = os.path.join(ROOT, 'tools')


def run(args, env=None):
    e = dict(os.environ)
    e['ZAD_SEAL_RECORD'] = '1'
    if env:
        e.update(env)
    r = subprocess.run([sys.executable] + args, cwd=ROOT, capture_output=True, text=True, env=e)
    tail = (r.stdout or '').strip().splitlines()[-3:]
    for ln in tail:
        print('   ' + ln[:160])
    if r.returncode != 0:
        print('   stderr: ' + (r.stderr or '').strip().splitlines()[-1][:200] if (r.stderr or '').strip() else '')
    return r.returncode


def main():
    seal = '--seal' in sys.argv
    print('1/3 ' + ('seal packs' if seal else 'seal skipped (--seal مش مطلوب)'))
    if seal:
        if run([os.path.join(TOOLS, 'stage_packs.py')]) != 0:
            print('FAIL: stage_packs.py'); return 1
    print('2/3 generate pins (sync_pins --write)')
    if run([os.path.join(TOOLS, 'sync_pins.py'), '--write', ROOT]) != 0:
        print('FAIL: sync_pins --write'); return 1
    print('3/3 record generated files')
    if run([os.path.join(TOOLS, 'gate', 'gate_generated_files.py'), '--tree', ROOT, '--record']) != 0:
        print('FAIL: gate_generated_files --record'); return 1
    rc = run([os.path.join(TOOLS, 'gate', 'gate_generated_files.py'), '--tree', ROOT])
    print('SEAL_AND_RECORD ' + ('PASS' if rc == 0 else 'FAIL'))
    return rc


if __name__ == '__main__':
    sys.exit(main())
