#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_corpus_lock.py — مصدر واحد لحزمة الكوربس: tools/corpus.lock.

ليه (مقاس · ٢١ ديسمبر ٢٠٢٦): الـsha كان مكتوب في مكانين — `CorpusImport.kt:27` و`gh release download`
في ١٢ وركفلو. اتنين منهم بينزّلوا `corpus-v1` (sha `1e4e780c…` · ١١٤٬٧٤٣٬٩٠٠ بايت) والكود بيثبت
`corpus-v2` (`b71eec5e…` · ٢٤٨٬٩١٠٬١٤١ بايت)، فرن `App tests` فشل بـ`corpus sha256 mismatch`.
الرقم المكتوب مرتين بيتفرّق. البوابة دي بتخلي التفريق مستحيل: اللوك هو المرجع، وأي مكان بيخالفه بيحمرّ.
"""
import glob
import os
import re
import sys

LOCK = 'corpus.lock'   # 2026-12-21: الجذر — gate_governance:G2 بيقراه من الجذر وده العقد
CODE = 'app/src/main/java/com/zadmuslim/app2/CorpusImport.kt'
WF = '.github/workflows/*.yml'


def read_lock(path=LOCK):
    d = {}
    for ln in open(path, encoding='utf-8'):
        ln = ln.strip()
        if not ln or ln.startswith('#') or '=' not in ln:
            continue
        k, v = ln.split('=', 1)
        d[k.strip()] = v.strip()
    return d


def check(root='.'):
    bad = []
    root = root or '.'
    lock = read_lock(os.path.join(root, LOCK))
    for k in ('version', 'asset', 'sha256', 'bytes',
              'units.version', 'units.asset', 'units.sha256', 'units.bytes'):
        if not lock.get(k):
            bad.append('اللوك ناقص %s' % k)
    if bad:
        return bad, lock
    code = open(os.path.join(root, CODE), encoding='utf-8').read()
    m = re.search(r'EXPECTED_SHA\s*=\s*"([0-9a-f]{64})"', code)
    if not m:
        bad.append('%s: مفيش EXPECTED_SHA' % CODE)
    elif m.group(1) != lock['sha256']:
        bad.append('%s: EXPECTED_SHA=%s واللوك=%s' % (CODE, m.group(1)[:12], lock['sha256'][:12]))
    mb = re.search(r'EXPECTED_BYTES\s*=\s*(\d+)L?', code)
    if mb and mb.group(1) != lock['bytes']:
        bad.append('%s: EXPECTED_BYTES=%s واللوك=%s' % (CODE, mb.group(1), lock['bytes']))
    # كل وركفلو بينزّل الحزمة لازم ياخد نفس التاج
    allowed = {lock['version'], lock['units.version']}
    for f in sorted(glob.glob(os.path.join(root, WF))):
        txt = open(f, encoding='utf-8').read()
        for tag in set(re.findall(r'corpus-v\d+', txt)):
            if tag not in allowed:
                bad.append('%s: بينزّل %s واللوك %s' % (os.path.basename(f), tag, sorted(allowed)))
    return bad, lock


def main():
    if '--canary' in sys.argv:
        root = '/tmp/corpus_lock_canary'
        os.makedirs(os.path.join(root, 'app/src/main/java/com/zadmuslim/app2'), exist_ok=True)
        os.makedirs(os.path.join(root, '.github/workflows'), exist_ok=True)
        os.makedirs(os.path.join(root, 'tools'), exist_ok=True)
        open(os.path.join(root, LOCK), 'w', encoding='utf-8').write(
            'version=corpus-v2\nasset=zad_corpus.pack\nsha256=' + 'a' * 64 + '\nbytes=1\n')
        open(os.path.join(root, CODE), 'w', encoding='utf-8').write(
            'const val EXPECTED_SHA = "' + 'b' * 64 + '"\n')
        open(os.path.join(root, '.github/workflows/x.yml'), 'w', encoding='utf-8').write(
            'gh release download corpus-v1 --pattern zad_corpus.pack\n')
        bad, _ = check(root)
        if len(bad) >= 2:
            print('CANARY PASS — %d اختلاف متمسك: %s' % (len(bad), bad[0]))
            return 0
        print('CANARY FAIL — البوابة عدّت على لوك مخالف')
        return 1
    root = '.'
    if '--root' in sys.argv:
        root = sys.argv[sys.argv.index('--root') + 1]
    bad, lock = check(root)
    print('corpus.lock version=%s sha=%s bytes=%s' % (lock.get('version'), lock.get('sha256', '')[:12], lock.get('bytes')))
    if bad:
        for b in bad:
            print('::error::' + b)
        return 1
    print('CORPUS_LOCK_OK')
    return 0


if __name__ == '__main__':
    sys.exit(main())
