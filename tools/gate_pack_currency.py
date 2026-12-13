#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""G364 — بوابة الحداثة: الفرع بيثبّت الحزمة اللي في release `corpus-v1` فعلًا.

ليه موجودة
----------
`:app:verifyCorpusSha` بوابة **اتساق**: بتثبت إن الملف اللي اتدّى للبناء هو اللي الفرع بيثبّته.
لو تثبيت الفرع نفسه قديم، البناء بيعدّي بالقديمة ومحدش يعرف. مقيس ٢٠٢٦-١٢-١٣:
`origin/main` بيثبّت `b512bbf7…` / 68,560,422 بينما أصل الحزمة في release `corpus-v1` هو
`9c7719d2…` / 118,043,939 — يعني main كان بيبني على حزمة قديمة بصمت.

المصدر الرسمي لـ«أحدث حزمة» = الـrelease اللي البناء بينزّل منه (`gh release download corpus-v1`
في app-tests.yml). الأرقام بتتقرا من GitHub API: `size` و`digest` (sha256) للأصل، مش تخمين.

الحكم:
  sha256 أو bytes مختلفين ⇒ FAIL باسم «الفرع بيثبّت حزمة مش اللي في corpus-v1»
  أصل مش موجود / مفيش digest / مفيش CorpusImport ⇒ MISSING (فشل) — صفر مدخلات مش نجاح
  `--severity warn` بيطبع WARN ويخرج 0 (لوضع main قبل التسليم)

الاستخدام:
  gate_pack_currency.py [TREE]                          # بيسحب من GitHub API (شبكة)
  gate_pack_currency.py [TREE] --release-json FILE      # نفس بيانات الـAPI محفوظة (بلا شبكة)
  gate_pack_currency.py [TREE] --corpusimport PATH      # يقيس تثبيت فرع تاني
  gate_pack_currency.py --canary                        # كاناري بلا شبكة ولا ملفات
"""
import argparse
import json
import os
import re
import sys

REPO = 'zadalmuslim-ci/zad-muslim-android'
TAG = 'corpus-v1'
ASSET = 'zad_corpus.pack'
API = 'https://api.github.com/repos/%s/releases/tags/%s'


def release_asset(release_json=None, repo=REPO, tag=TAG):
    """(size, sha256) لأصل الحزمة في الـrelease — من ملف محفوظ أو من GitHub API."""
    data = None
    if release_json:
        raw = open(release_json, encoding='utf-8').read()
        data = json.loads(raw)
        if isinstance(data, list) and data and isinstance(data[0], dict) and 'text' in data[0]:
            data = json.loads(data[0]['text'])
    else:
        import urllib.request
        with urllib.request.urlopen(API % (repo, tag), timeout=30) as r:
            data = json.loads(r.read().decode('utf-8'))
    for a in data.get('assets') or []:
        if a.get('name') != ASSET:
            continue
        dg = a.get('digest') or ''
        m = re.match(r'sha256:([0-9a-f]{64})$', dg)
        return a.get('size'), (m.group(1) if m else None), a.get('updated_at')
    return None, None, None


def branch_pins(path):
    if not os.path.isfile(path):
        return None, None
    src = open(path, encoding='utf-8').read()
    m = re.search(r'EXPECTED_SHA\s*=\s*"([0-9a-f]{64})"', src)
    b = re.search(r'BYTES\s*=\s*([0-9_]+)L', src)
    return (m.group(1) if m else None,
            int(b.group(1).replace('_', '')) if b else None)


def judge(rel_bytes, rel_sha, pin_sha, pin_bytes):
    """يرجّع (state, message). state: OK | FAIL | MISSING."""
    if rel_bytes is None or rel_sha is None:
        return 'MISSING', 'أصل %s مش في الـrelease أو مالوش digest sha256' % ASSET
    if pin_sha is None or pin_bytes is None:
        return 'MISSING', 'مفيش CorpusImport.EXPECTED_SHA/BYTES في الشجرة'
    if pin_sha != rel_sha or pin_bytes != rel_bytes:
        return 'FAIL', ('الفرع بيثبّت حزمة مش اللي في %s: الفرع %s / %d بايت · الـrelease %s / %d بايت'
                        % (TAG, pin_sha[:16], pin_bytes, rel_sha[:16], rel_bytes))
    return 'OK', 'الفرع بيثبّت نفس حزمة %s: %s / %d بايت' % (TAG, rel_sha[:16], rel_bytes)


def canary():
    cases = [
        ((100, 'a' * 64, 'a' * 64, 100), 'OK'),
        ((100, 'a' * 64, 'b' * 64, 100), 'FAIL'),   # sha مختلف
        ((100, 'a' * 64, 'a' * 64, 99), 'FAIL'),    # bytes مختلف
        ((None, None, 'a' * 64, 100), 'MISSING'),   # مفيش أصل
        ((100, 'a' * 64, None, None), 'MISSING'),   # مفيش تثبيت
    ]
    for i, (args, want) in enumerate(cases, 1):
        got, msg = judge(*args)
        if got != want:
            print('G364 canary case %d: متوقع %s وطلع %s — %s' % (i, want, got, msg))
            return 1
        print('G364 canary case %d: %s ⇒ %s' % (i, want, msg[:72]))
    print('G364 canary ok: 5 حالات (تطابق · sha · bytes · أصل غايب · تثبيت غايب)')
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('tree_pos', nargs='?', default=None)
    ap.add_argument('--tree', default=os.environ.get('ZAD_TREE') or '.')
    ap.add_argument('--release-json', default='')
    ap.add_argument('--corpusimport', default='')
    ap.add_argument('--repo', default=REPO)
    ap.add_argument('--tag', default=TAG)
    ap.add_argument('--severity', choices=('fail', 'warn'), default='fail')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.tree_pos:
        a.tree = a.tree_pos
    if a.canary:
        return canary()
    ci = a.corpusimport or os.path.join(
        a.tree, 'app/src/main/java/com/zadmuslim/app2/CorpusImport.kt')
    rel_bytes, rel_sha, rel_when = release_asset(a.release_json or None, a.repo, a.tag)
    pin_sha, pin_bytes = branch_pins(ci)
    state, msg = judge(rel_bytes, rel_sha, pin_sha, pin_bytes)
    print('G364 %s: %s' % (state, msg))
    if state == 'OK':
        return 0
    if state == 'MISSING':
        return 1
    if a.severity == 'warn':
        print('G364 WARN (--severity warn): الحزمة قديمة بس البناء مش متعطّل')
        return 0
    return 1


if __name__ == '__main__':
    sys.exit(main())
