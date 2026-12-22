#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""gate_shard_matrix.py — بوابة: عدد الشاردات في `matrix.shard` = `SHARD_COUNT`.

ليه (2026-12-22، عيب مقيس كلّف رن كامل): كانت في بوابة بتقارن **اسم الجوب** بالرقم.
الاسم اتغيّر بأمر من main (لأن `env` مش مسموح في `jobs.<id>.name`)، فالبوابة وقعت على شجرة
سليمة، والشاردات ١٢ و١٤ وقعوا في ٧ ثواني قبل أول تست — التجربة كلها ضاعت.

القاعدة اللي اتعلمناها (رابع مرة في يوم): **البوابة تقيس الحاجة اللي بتتحكم فعلًا في التنفيذ.**
اسم الجوب مالهوش أي تأثير على اللي بيتنفّذ؛ اللي بيتحكم هو `matrix.shard` (كل عنصر = جوب شارد)
و`SHARD_COUNT` (المقام اللي التوزيع round-robin بيتحسب عليه). لو العددين اختلفوا، شاردات
بتاعة `SHARD_COUNT` مش هتتنفّذ، وكلاساتها تبقى **«لم تُقس»** بلا ما حد يقول.

الاستخدام:
  python3 tools/gate_shard_matrix.py --tree .
  python3 tools/gate_shard_matrix.py --canary

الاستثناء الوحيد المسموح: تشغيل جزئي مقصود (زي فرع تجربة) — لازم يعلن عن نفسه في `env`:
  SHARD_SUBSET_REASON: "تجربة forkEvery على شاردين"
وساعتها البوابة بتطبع `SHARD_MATRIX_SUBSET` بالعدد والسبب، ومش بتفشل. الاستثناء بيتطبع،
فمش بيعدّي بصمت.
"""
import argparse
import os
import re
import sys

WF = '.github/workflows/app-tests.yml'


def parse(text):
    """(shard_count, matrix_len, matrix) — من نص الـworkflow نفسه، لا من الاسم ولا من تعليق."""
    m = re.search(r'^  SHARD_COUNT:\s*(\d+)\s*$', text, re.M)
    count = int(m.group(1)) if m else -1
    m2 = re.search(r'^\s+shard:\s*\[([0-9,\s]+)\]\s*$', text, re.M)
    matrix = [int(x) for x in m2.group(1).split(',')] if m2 else []
    return count, len(matrix), matrix


def check(text, subset_reason=''):
    count, n, matrix = parse(text)
    problems = []
    if count <= 0:
        problems.append('SHARD_COUNT مش متعرّف — مفيش مقام للتوزيع')
    if n == 0:
        problems.append('matrix.shard مش موجود — مفيش شاردات هتتنفّذ')
    if count > 0 and n > 0 and n != count:
        if n < count:
            if subset_reason.strip():
                return count, n, matrix, [], subset_reason.strip()
            problems.append('مصفوفة أقصر من SHARD_COUNT: %d شارد هيتنفّذوا من %d — '
                            'الباقي «لم يُقس» بلا ما حد يقول' % (n, count))
        else:
            problems.append('مصفوفة أطول من SHARD_COUNT: %d عنصر مقابل %d — توزيع مكرر'
                            % (n, count))
    return count, n, matrix, problems, ''


def canary():
    """البوابة لازم تفشل على ٢٣ وتعدّى على ٢٤ — غير كده مش بوابة."""
    def wf(count, shards):
        return ('env:\n  SHARD_COUNT: %d\njobs:\n  shard:\n    name: shard ${{ matrix.shard }}\n'
                '    strategy:\n      matrix:\n        shard: [%s]\n'
                % (count, ', '.join(str(s) for s in shards)))

    bad = wf(24, range(1, 24))          # ٢٣
    ok = wf(24, range(1, 25))           # ٢٤
    c, n, _m, problems, _s = check(bad)
    if not problems:
        print('CANARY_FAIL — عدّى على مصفوفة ٢٣ وSHARD_COUNT ٢٤')
        return 1
    print('CANARY_OK — فشل على %d/%d: %s' % (n, c, problems[0]))
    c2, n2, _m2, p2, _s2 = check(ok)
    if p2:
        print('CANARY_FAIL — فشل على شجرة سليمة ٢٤/٢٤: %s' % p2[0])
        return 1
    print('CANARY_OK — عدّى على %d/%d' % (n2, c2))
    # استثناء معلن: ٢ من ٢٤ مع سبب مكتوب ⇒ يعدّى ويطبع
    c3, n3, _m3, p3, reason = check(wf(24, [12, 14]), subset_reason='تجربة')
    if p3 or not reason:
        print('CANARY_FAIL — الاستثناء المعلن ما اشتغلش')
        return 1
    print('CANARY_OK — قبل الاستثناء المعلن %d/%d (%s)' % (n3, c3, reason))
    # ونفس الحالة بلا سبب ⇒ تفشل
    if not check(wf(24, [12, 14]))[3]:
        print('CANARY_FAIL — قبل تشغيل جزئي بلا سبب معلن')
        return 1
    print('CANARY_OK — رفض التشغيل الجزئي بلا سبب')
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
    p = os.path.join(a.tree, WF)
    if not os.path.isfile(p):
        print('::error::SHARD_MATRIX — مش لاقي %s' % p)
        return 1
    count, n, matrix, problems, reason = check(open(p, encoding='utf-8').read(),
                                               os.environ.get('SHARD_SUBSET_REASON', ''))
    print('SHARD_MATRIX count=%d matrix=%d first=%s last=%s'
          % (count, n, matrix[0] if matrix else '-', matrix[-1] if matrix else '-'))
    if reason:
        print('SHARD_MATRIX_SUBSET — تشغيل جزئي معلن: %d من %d · السبب: %s' % (n, count, reason))
    for b in problems:
        print('::error::SHARD_MATRIX_FAIL — %s' % b)
    if problems:
        return 1
    print('SHARD_MATRIX_OK — كل شارد في SHARD_COUNT ليه جوب')
    return 0


if __name__ == '__main__':
    sys.exit(main())
