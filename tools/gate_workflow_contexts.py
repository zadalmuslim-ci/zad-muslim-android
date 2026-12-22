#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_workflow_contexts.py — بوابة: كل `${{ ... }}` جوه `name:` يستخدم سياق مسموح.

ليه (2026-12-22، مقاس): كتبت `name: shard ${{ matrix.shard }}/${{ env.SHARD_COUNT }}` في
`.github/workflows/app-tests.yml`. جيت هاب رفض **الملف كله**:
  Invalid workflow file: app-tests.yml (Line: 271, Col: 11): Unrecognized named-value: 'env'
النتيجة: رن `50971529883` اتعمل باسم الملف **بلا أي جوب** — صفر قياس، ومفيش خطوة واحدة اشتغلت
عشان تقول إيه الغلط. عشان كده البوابة دي لازم تتشغّل **قبل الدفع** (CI نفسه ما يقدرش يشوف
ملف اترفض؛ جيت هاب بيرفضه قبل ما يشغّل أي خطوة).

السياقات المسموحة في `jobs.<id>.name`: github · needs · strategy · matrix · vars · inputs
(ومعاها: job · runner · steps · env في مواضع تانية — هنا لأ).

  python3 tools/gate_workflow_contexts.py --tree .
  python3 tools/gate_workflow_contexts.py --canary
"""
import argparse
import os
import re
import sys

ALLOWED_IN_NAME = {'github', 'needs', 'strategy', 'matrix', 'vars', 'inputs'}
EXPR = re.compile(r'\$\{\{(.*?)\}\}')
# أول توكن في التعبير = اسم السياق (`env.X`, `matrix.shard`)
FIRST = re.compile(r'\s*([A-Za-z_][A-Za-z0-9_]*)')
# دول دوال مش سياقات
FUNCS = {'fromJSON', 'toJSON', 'format', 'join', 'contains', 'startsWith', 'endsWith',
         'hashFiles', 'success', 'failure', 'always', 'cancelled', 'vars'}


def contexts_in(expr):
    # **أول توكن بس** — التعبير `matrix.shard` سياقه `matrix`، و`shard` جزء من المسار مش سياق.
    # النسخة الأولى كانت بتلم كل التوكنات، فطلعت ٤٥ إيجابية كاذبة على ملفات شغالة.
    m = FIRST.match(expr)
    if not m:
        return set()
    ctx = m.group(1)
    if ctx in FUNCS or ctx in ('true', 'false', 'null'):
        return set()
    return {ctx}


def check_text(text):
    """ترجّع [(رقم السطر, السياق الغلط, النص)] لكل `name:` فيه سياق مش مسموح."""
    bad = []
    for i, line in enumerate(text.splitlines(), 1):
        # **اسم الجوب بس** (مسافة ٤). أسماء الخطوات (مسافة ٦ أو `- name:`) مسموح فيها `env`
        # و`steps`، فمش شغل البوابة دي.
        indent = len(line) - len(line.lstrip())
        if indent != 4 or not re.match(r'\s*name:\s', line):
            continue
        for m in EXPR.finditer(line):
            for ctx in contexts_in(m.group(1)):
                if ctx not in ALLOWED_IN_NAME:
                    bad.append((i, ctx, line.strip()))
    return bad


def scan(root):
    wfdir = os.path.join(root, '.github', 'workflows')
    bad = []
    if not os.path.isdir(wfdir):
        return bad
    for fn in sorted(os.listdir(wfdir)):
        if not fn.endswith(('.yml', '.yaml')):
            continue
        p = os.path.join(wfdir, fn)
        for line, ctx, txt in check_text(open(p, encoding='utf-8', errors='replace').read()):
            bad.append((p, line, ctx, txt))
    return bad


def canary():
    """العيب الحقيقي اللي اتولدت البوابة عشانه، في الاتجاهين."""
    broken = 'jobs:\n  shard:\n    name: shard ${{ matrix.shard }}/${{ env.SHARD_COUNT }}\n'
    ok = 'jobs:\n  shard:\n    name: shard ${{ matrix.shard }}\n    runs-on: ${{ matrix.os }}\n'
    bad = check_text(broken)
    if not any(ctx == 'env' for _l, ctx, _t in bad):
        print('CANARY_FAIL — ما مسكتش env في name:')
        return 1
    print('CANARY_OK — مسكت env في name: (سطر %d)' % bad[0][0])
    if check_text(ok):
        print('CANARY_FAIL — رفضت ملف سليم')
        return 1
    print('CANARY_OK — قبلت name: بسياق matrix بس')
    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--tree', default='')
    ap.add_argument('--canary', action='store_true')
    a = ap.parse_args()
    if a.canary:
        return canary()
    if not a.tree:
        print('محتاج --tree أو --canary')
        return 2
    bad = scan(a.tree)
    if bad:
        for p, line, ctx, txt in bad:
            print('::error::WORKFLOW_BAD_CONTEXT %s:%d — سياق «%s» مش مسموح في name: | %s' % (p, line, ctx, txt))
        print('GATE_WORKFLOW_CONTEXTS=FAIL n=%d' % len(bad))
        return 1
    print('GATE_WORKFLOW_CONTEXTS=OK — كل name: في الـworkflows بيستخدم سياق مسموح')
    return 0


if __name__ == '__main__':
    sys.exit(main())
